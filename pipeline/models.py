"""Refresh the AI model guide once a week from Arena's open rankings. Run: python -m pipeline.models"""
import hashlib
import json
import re
import sys
import time
import urllib.parse
import urllib.request
from datetime import datetime, timedelta, timezone
from pathlib import Path

from pipeline.news import OUT, save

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
MAX_AGE = timedelta(days=6)


def fetch(board: str, where: str) -> list[dict]:
    query = urllib.parse.urlencode({
        "dataset": "lmarena-ai/leaderboard-dataset", "config": board, "split": "latest",
        "where": f"\"category\"='overall' AND {where}", "orderby": '"rank"', "length": 100})
    for attempt in range(6):
        try:
            with urllib.request.urlopen(API + query, timeout=30) as response:
                return [row["row"] for row in json.load(response)["rows"]]
        except (OSError, ValueError, KeyError) as error:
            print(f"{board}: {type(error).__name__}: {error}", file=sys.stderr)
            if attempt == 5:
                raise
            time.sleep(10 * (attempt + 1))  # the service can need a few minutes to load a board


def base_name(name: str) -> str:
    """'GPT-6.3 Astra (Max)' and 'kling-4.0-20261103' are settings or dates of one model."""
    return re.sub(r"-20\d{6}$", "", re.sub(r"\s*\([^)]*\)\s*$", "", name)).strip()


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


def free_picks(models: list[dict], count: int = 2) -> list[dict]:
    """The best ranked models that an app's free plan is known to include, one for each app."""
    found = {}
    for model in models:
        if model.get("access") == "free":
            found.setdefault(model["app"], model)
    return list(found.values())[:count]


def digest(makers: dict) -> str:
    return hashlib.sha256(json.dumps(makers, sort_keys=True).encode() + str(NO_FREE).encode()).hexdigest()[:12]


def build(now: datetime, makers: dict, get=fetch) -> dict:
    fields = []
    for field_id, name, board, about in FIELDS:
        rows = get(board, '"rank"<=120')
        ranked = distinct(rows, len(rows))
        top = ranked[:3]
        if len(top) < 3:
            raise SystemExit(f"{board}: only {len(top)} models; keeping the last guide")
        open_rows = get(board, "\"license\"<>'Proprietary'")
        unknown = {m["maker_id"] for m in top} | {r["organization"] for r in open_rows[:1]}
        unknown -= makers.keys()
        if unknown:
            print(f"{board}: add to makers.json: {sorted(unknown)}", file=sys.stderr)
        best = distinct(open_rows, 1)
        fields.append({
            "id": field_id, "name": name, "about": about,
            "ranking_date": max(r["leaderboard_publish_date"] for r in rows),
            "source_url": "https://arena.ai/leaderboard",
            "top": [with_maker(dict(m), makers) for m in top],
            "free": free_picks([with_maker(dict(m), makers) for m in ranked]),
            "no_free": NO_FREE.get(field_id),
            "best_open": with_maker(best[0], makers) if best else None})
    return {"schema": 1, "checked_at": now.isoformat(timespec="seconds"), "makers": digest(makers), "credit": CREDIT, "fields": fields}


def is_fresh(path: Path, now: datetime, makers: dict) -> bool:
    """Under a week old and made with the current makers.json."""
    if not path.exists():
        return False
    guide = json.loads(path.read_text(encoding="utf-8"))
    return guide.get("makers") == digest(makers) and now - datetime.fromisoformat(guide["checked_at"]) < MAX_AGE


def main() -> None:
    now, path = datetime.now(timezone.utc), OUT / "models.json"
    makers = json.loads(Path(__file__).with_name("makers.json").read_text(encoding="utf-8"))
    if is_fresh(path, now, makers):
        print("the model guide is less than a week old")
        return
    save(path, build(now, makers))
    print("wrote the model guide")


if __name__ == "__main__":
    main()
