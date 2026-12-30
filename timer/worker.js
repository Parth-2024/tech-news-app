// The news timer. It runs on Cloudflare and starts the "Nightly edition" job on GitHub, whose own timer can be hours late.
// The job ends early when nothing is due, so the later starts only matter if an earlier one failed.
//
// Settings in Cloudflare:
//   Cron trigger: 35 12,13,20,21,22,23 * * *   (UTC, so 18:05, 19:05, 02:05, 03:05, 04:05 and 05:05 in India)
//   Secret: GITHUB_KEY, a fine-grained GitHub token for this repository only, with "Actions: read and write"
const START = "https://api.github.com/repos/Parth-2024/tech-news-app/actions/workflows/nightly.yml/dispatches";
const TRIES = 3;

export default {
  async scheduled(controller, env) {
    let problem;
    for (let n = 1; n <= TRIES; n++) {
      if (n > 1) await new Promise((done) => setTimeout(done, 5000));
      try {
        const answer = await fetch(START, {
          method: "POST",
          headers: {
            Accept: "application/vnd.github+json",
            Authorization: `Bearer ${env.GITHUB_KEY}`,
            "Content-Type": "application/json",
            "User-Agent": "news-timer",
          },
          body: JSON.stringify({ ref: "main" }),
        });
        if (answer.ok) return console.log("started the news job");
        problem = `GitHub answered ${answer.status}`;
        // A wrong or expired key won't start working by asking again.
        if (answer.status < 500 && answer.status !== 429) break;
      } catch (error) {
        problem = `could not reach GitHub: ${error.message}`;
      }
    }
    // Failing here marks the run as failed in Cloudflare's list of cron events.
    throw new Error(problem);
  },
};
