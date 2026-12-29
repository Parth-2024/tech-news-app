"""Refresh the AI model guide once a week from Arena's open rankings. Run: python -m pipeline.models"""
import hashlib
import json
import re
import sys
import time
import urllib.parse
import urllib.request
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

from pipeline import prices
from pipeline.news import INDIA, OUT, save
from pipeline.week import last_sunday

# (id, name shown, Arena board, what the board measures)
FIELDS = [
    ("daily", "Daily use", "text", "Everyday questions, writing and advice"),
    ("coding", "Coding", "webdev", "Building web apps from a description"),
    ("projects", "Building projects", "agent", "Longer jobs where the AI works through many steps"),
    ("research", "Web research", "search", "Answers that need a web search"),
    ("documents", "Documents", "document", "Questions about files you upload"),
    ("image", "Creating images", "text_to_image", "Pictures from a description"),
    ("image_edit", "Editing images", "image_edit", "Changing a picture you already have"),
    ("video", "Creating video", "text_to_video", "Video clips from a description"),
]
# Said when no ranked model is known to be free.
NO_FREE = {
    "documents": "ChatGPT's free plan reads a limited number of files, but the models it uses aren't ranked for this yet.",
}
API = "https://datasets-server.huggingface.co/filter?"
CREDIT = {"name": "Arena leaderboard dataset", "license": "CC BY 4.0",
          "url": "https://huggingface.co/datasets/lmarena-ai/leaderboard-dataset"}
COMPARE_DAYS = 7  # "what changed" looks back at least this far
FORMAT = 4  # raise it when the guide gets new fields, so it is rebuilt straight away


def fetch(board: str, where: str, split: str = "latest", order: str = '"rank"', offset: int = 0, attempts: int = 6) -> list[dict]:
    query = urllib.parse.urlencode({
        "dataset": "lmarena-ai/leaderboard-dataset", "config": board, "split": split,
        "where": f"\"category\"='overall' AND {where}", "orderby": order, "length": 100, "offset": offset})
    for attempt in range(attempts):
        try:
            with urllib.request.urlopen(API + query, timeout=30) as response:
                return [row["row"] for row in json.load(response)["rows"]]
        except (OSError, ValueError, KeyError) as error:
            print(f"{board}: {type(error).__name__}: {error}", file=sys.stderr)
            if attempt == attempts - 1:
                raise
            time.sleep(10 * (attempt + 1))  # the service can need a few minutes to load a board


def base_name(name: str) -> str:
    """'GPT-6.3 Astra (Max)' and 'kling-4.0-20261103' are settings or dates of one model."""
    return re.sub(r"-20\d{6}$", "", re.sub(r"\s*\([^)]*\)\s*$", "", name)).strip()


def same_name(name: str) -> str:
    """Arena restyles names, so 'gemini-omni-flash' and 'Gemini Omni Flash' are one model."""
    return re.sub(r"[^a-z0-9]", "", base_name(name).lower())


def distinct(rows: list[dict], count: int) -> list[dict]:
    found = {}
    for row in sorted(rows, key=lambda r: r["rank"]):
        found.setdefault(base_name(row["model_name"]), row)
    return [{"name": n, "maker_id": r["organization"], "rank": int(r["rank"]), "license": r["license"]}
            for n, r in list(found.items())[:count]]


def with_maker(model: dict, makers: dict) -> dict:
    """Adds the maker's app and the hand-checked cost of this model. No matching rule means no cost is claimed."""
    maker_id = model.pop("maker_id")
    maker = dict(makers.get(maker_id, {"maker": maker_id}))
    rule = next((r for r in maker.pop("models", []) if re.match(r["match"], model["name"])), {})
    return {**model, "open": model["license"] != "Proprietary", **maker, **{k: v for k, v in rule.items() if k != "match"}}


def with_access(models: list[dict], access: str, count: int = 5) -> list[dict]:
    """The best ranked models whose checked rule says "paid" or "free". Unchecked models are in neither list."""
    return [m for m in models if m.get("access") == access][:count]


def mark_changes(board: str, ranking_date: str, shown: list[dict], get) -> str | None:
    """Says how each shown model moved since the ranking a week or more earlier. Returns that ranking's date.
    A ranking that can't be read means no marks, never a wrong one."""
    try:
        before = (date.fromisoformat(ranking_date[:10]) - timedelta(days=COMPARE_DAYS)).isoformat()
        newest = get(board, f"\"leaderboard_publish_date\"<='{before}'", split="full", order='"leaderboard_publish_date" DESC', attempts=3)
        if not newest:
            return None
        then = newest[0]["leaderboard_publish_date"]
        old, offset = {}, 0
        # Read on until every shown model is found, or the old ranking ends and the rest really are new.
        while any(same_name(m["name"]) not in old for m in shown):
            rows = get(board, f"\"leaderboard_publish_date\"='{then}'", split="full", offset=offset, attempts=3)
            for row in rows:
                old.setdefault(same_name(row["model_name"]), int(row["rank"]))
            offset += len(rows)
            if len(rows) < 100:
                break
    except (OSError, ValueError, KeyError) as error:
        print(f"{board}: no comparison: {type(error).__name__}: {error}", file=sys.stderr)
        return None
    if not old:
        return None
    for model in shown:
        if same_name(model["name"]) in old:
            model["change"] = old[same_name(model["name"])] - model["rank"]
        else:
            model["new"] = True
    return then[:10]


def digest(makers: dict) -> str:
    """Changes when something readers see changes. A price that was checked again and stayed the same doesn't count."""
    text = re.sub(r'"price_checked": "[^"]*"', "", json.dumps(makers, sort_keys=True))
    return hashlib.sha256(text.encode() + f"{NO_FREE}{FORMAT}".encode()).hexdigest()[:12]


def side_by_side(fields: list[dict], places: dict[str, dict[str, int]]) -> list[dict]:
    """Every model the guide shows, once, with its rank in each field whose first 100 places have it."""
    found = {}
    for field in fields:
        for model in [*field["top"], *field["paid"], *field["free"], *filter(None, [field["best_open"]])]:
            found.setdefault(same_name(model["name"]), {k: v for k, v in model.items() if k not in ("change", "new")})
    return [{"model": model, "ranks": {f: ranks[key] for f, ranks in places.items() if key in ranks}} for key, model in found.items()]


def build(now: datetime, makers: dict, get=fetch) -> dict:
    fields, places = [], {}
    for field_id, name, board, about in FIELDS:
        rows = get(board, '"rank"<=120')
        ranked = distinct(rows, len(rows))
        top = ranked[:3]
        costed = [with_maker(dict(m), makers) for m in ranked]
        if len(top) < 3:
            raise SystemExit(f"{board}: only {len(top)} models; keeping the last guide")
        open_rows = get(board, "\"license\"<>'Proprietary'")
        unknown = {m["maker_id"] for m in top} | {r["organization"] for r in open_rows[:1]}
        unknown -= makers.keys()
        if unknown:
            print(f"{board}: add to makers.json: {sorted(unknown)}", file=sys.stderr)
        best = distinct(open_rows, 1)
        ranking_date = max(r["leaderboard_publish_date"] for r in rows)
        lists = {"top": costed[:3], "paid": with_access(costed, "paid"), "free": with_access(costed, "free")}
        best_open = with_maker(best[0], makers) if best else None
        shown = {id(m): m for models in lists.values() for m in models}
        compared_to = mark_changes(board, ranking_date, [*shown.values(), *filter(None, [best_open])], get)
        places[field_id] = {}
        for m in [*ranked, *best]:  # the best ranked setting of a model counts, and the best open one can be below the first 100
            places[field_id].setdefault(same_name(m["name"]), m["rank"])
        fields.append({
            "id": field_id, "name": name, "about": about,
            "ranking_date": ranking_date, "compared_to": compared_to,
            "source_url": "https://arena.ai/leaderboard",
            **lists,
            "no_free": NO_FREE.get(field_id),
            "best_open": best_open})
    return {"schema": 1, "checked_at": now.isoformat(timespec="seconds"), "makers": digest(makers), "credit": CREDIT, "fields": fields,
            "compare": side_by_side(fields, places)}


def is_fresh(path: Path, now: datetime, makers: dict) -> bool:
    """Made since Sunday began in India, with the current makers.json. So the weekly recap has new rankings."""
    if not path.exists():
        return False
    guide = json.loads(path.read_text(encoding="utf-8"))
    return guide.get("makers") == digest(makers) and datetime.fromisoformat(guide["checked_at"]).astimezone(INDIA).date() >= last_sunday(now.astimezone(INDIA).date())


def main() -> None:
    now, path = datetime.now(timezone.utc), OUT / "models.json"
    makers = json.loads(Path(__file__).with_name("makers.json").read_text(encoding="utf-8"))
    makers = prices.update(makers, OUT / "prices.json", now.astimezone(INDIA).date(), save)
    if is_fresh(path, now, makers):
        print("the model guide is from this week")
        return
    save(path, build(now, makers))
    print("wrote the model guide")


if __name__ == "__main__":
    main()
