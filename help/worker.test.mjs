// node --test help/worker.test.mjs
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { beforeEach, test } from "node:test";
import worker from "./worker.js";

/** The few parts of Cloudflare's database that the worker uses, on a real SQLite. */
function database() {
  const db = new DatabaseSync(":memory:");
  db.exec(readFileSync(new URL("schema.sql", import.meta.url), "utf8"));
  const statement = (sql, values = []) => ({
    bind: (...v) => statement(sql, v),
    all: async () => ({ results: db.prepare(sql).all(...values) }),
    run: async () => ({ results: db.prepare(sql).all(...values) }),
    first: async (column) => db.prepare(sql).get(...values)?.[column],
  });
  return { raw: db, prepare: (sql) => statement(sql), batch: (all) => Promise.all(all.map((s) => s.all())) };
}

const story = { id: "abc123def456", headline: "Robots learn to fold", summary: "A lab showed it.", why: "Laundry.", source: "Paper", published_at: "2026-12-29T10:00:00+00:00", sources: [], terms: [] };
const pair = await crypto.subtle.generateKey({ name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" }, true, ["sign", "verify"]);
const jwk = { ...(await crypto.subtle.exportKey("jwk", pair.publicKey)), kid: "k1" };
const part = (value) => Buffer.from(typeof value === "string" ? value : JSON.stringify(value)).toString("base64url");

async function token(claims = {}, head = {}) {
  const now = Math.floor(Date.now() / 1000);
  const body = `${part({ alg: "RS256", kid: "k1", ...head })}.${part({ aud: "news", iss: "https://securetoken.google.com/news", sub: "boss", iat: now, exp: now + 3600, ...claims })}`;
  return `${body}.${Buffer.from(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", pair.privateKey, new TextEncoder().encode(body))).toString("base64url")}`;
}

let env, asked;
beforeEach(() => {
  asked = [];
  env = { PROJECT: "news", OWNER: "boss", DB: database(), AI: { run: async (model, input) => (asked.push(input), { choices: [{ message: { content: " It folds. " } }] }) } };
  globalThis.fetch = async (url) => {
    if (url.includes("googleapis")) return Response.json({ keys: [jwk] });
    if (url.endsWith("news.json")) return Response.json({ stories: [] });
    if (url.endsWith("editions/2026-12-30.json")) return Response.json({ stories: [], evening: [story] });
    return new Response("", { status: 404 });
  };
});

async function call(method, path, body, headers = {}) {
  const request = new Request(`https://help${path}`, { method, headers: { "CF-Connecting-IP": "1.2.3.4", ...headers }, body: body && JSON.stringify(body) });
  const answer = await worker.fetch(request, env);
  return [answer.status, await answer.json()];
}
const question = { story: story.id, day: "2026-12-29", question: "What folds?" };

test("answers from the published story, not from what the phone says", async () => {
  assert.deepEqual(await call("POST", "/ask", { ...question, summary: "Lies" }), [200, { answer: "It folds." }]);
  const sent = asked[0].messages[1].content;
  assert.ok(sent.includes("A lab showed it.") && sent.includes("What folds?") && !sent.includes("Lies"));
});

test("refuses unknown stories and bad questions without asking the AI", async () => {
  assert.equal((await call("POST", "/ask", { ...question, story: "ffffffffffff" }))[0], 404);
  assert.equal((await call("POST", "/ask", { ...question, story: "../../x" }))[0], 400);
  assert.equal((await call("POST", "/ask", { ...question, day: "2026-99-99" }))[0], 404);
  assert.equal((await call("POST", "/ask", { ...question, question: "  " }))[0], 400);
  assert.equal((await call("POST", "/ask", { ...question, question: "x".repeat(301) }))[0], 413);
  assert.equal((await call("GET", "/ask"))[0], 404);
  assert.equal(asked.length, 0);
});

test("one phone gets 30 answers a day, and everyone together 250", async () => {
  for (let n = 0; n < 30; n++) assert.equal((await call("POST", "/ask", question))[0], 200);
  assert.deepEqual(await call("POST", "/ask", question), [429, { error: "yours" }]);
  const from = (ip) => call("POST", "/ask", question, { "CF-Connecting-IP": ip });
  for (let n = 0; n < 220; n++) assert.equal((await from(`9.9.${n >> 4}.${n}`))[0], 200);
  assert.deepEqual(await from("8.8.8.8"), [429, { error: "everyone" }]);
  assert.equal(asked.length, 250);
  assert.ok(!JSON.stringify(env.DB.raw.prepare("SELECT * FROM uses").all()).includes("1.2.3.4"));
});

test("yesterday's counts are forgotten", async () => {
  env.DB.raw.exec("INSERT INTO uses VALUES ('2020-01-01', 'ask all', 999); INSERT INTO salts VALUES ('2020-01-01', 's')");
  assert.equal((await call("POST", "/ask", question))[0], 200);
  assert.equal(env.DB.raw.prepare("SELECT count(*) n FROM uses WHERE day = '2020-01-01'").get().n, 0);
  assert.equal(env.DB.raw.prepare("SELECT count(*) n FROM salts").get().n, 1);
});

test("a failing AI is an error the app can show", async () => {
  env.AI.run = async () => { throw new Error("out of units"); };
  assert.deepEqual(await call("POST", "/ask", question), [503, { error: "failed" }]);
});

test("feedback reaches the owner, who can put it away", async () => {
  assert.equal((await call("POST", "/feedback", { text: " Wrong date ", story: story.id, headline: story.headline, app: "0.18.0, Android 15" }))[0], 200);
  assert.equal((await call("POST", "/feedback", { text: "" }))[0], 400);
  assert.equal((await call("POST", "/feedback", { text: "x".repeat(2001) }))[0], 413);
  const me = { Authorization: `Bearer ${await token()}` };
  const [code, { feedback }] = await call("GET", "/feedback", undefined, me);
  assert.equal(code, 200);
  assert.equal(feedback.length, 1);
  assert.equal(feedback[0].text, "Wrong date");
  assert.equal((await call("POST", "/feedback/done", { id: feedback[0].id }, me))[0], 200);
  assert.deepEqual((await call("GET", "/feedback", undefined, me))[1], { feedback: [] });
});

test("nobody else reads or removes feedback", async () => {
  await call("POST", "/feedback", { text: "Private" });
  const good = await token();
  const forged = `${good.split(".")[0]}.${part({ aud: "news", iss: "https://securetoken.google.com/news", sub: "boss", iat: 1, exp: 9e9 })}.${good.split(".")[2]}`;
  const bad = [undefined, "x", "a.b.c", forged, await token({ sub: "friend" }), await token({ aud: "other" }), await token({ iss: "https://evil" }), await token({ exp: 1 }), await token({}, { alg: "none" }), await token({}, { kid: "k2" })];
  for (const t of bad) {
    const headers = t ? { Authorization: `Bearer ${t}` } : {};
    assert.equal((await call("GET", "/feedback", undefined, headers))[0], 403);
    assert.equal((await call("POST", "/feedback/done", { id: 1 }, headers))[0], 403);
  }
  assert.equal(env.DB.raw.prepare("SELECT count(*) n FROM feedback").get().n, 1);
});
