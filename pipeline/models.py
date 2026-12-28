"""Refresh the AI model guide once a week from Arena's open rankings. Run: python -m pipeline.models"""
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
API = "https://datasets-server.huggingface.co/filter?"
CREDIT = {"name": "Arena leaderboard dataset", "license": "CC BY 4.0",
          "url": "https://huggingface.co/datasets/lmarena-ai/leaderboard-dataset"}
MAX_AGE = timedelta(days=6)


def fetch(board: str, where: str) -> list[dict]:
    query = urllib.parse.urlencode({
        "dataset": "lmarena-ai/leaderboard-dataset", "config": board, "split": "latest",
        "where": f"\"category\"='overall' AND {where}", "orderby": '"rank"', "length": 40})
    for attempt in range(4):
        try:
            with urllib.request.urlopen(API + query, timeout=30) as response:
                return [row["row"] for row in json.load(response)["rows"]]
        except (OSError, ValueError, KeyError) as error:
            print(f"{board}: {type(error).__name__}: {error}", file=sys.stderr)
            if attempt == 3:
                raise
            time.sleep(5 * (attempt + 1))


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
    maker_id = model.pop("maker_id")
    return {**model, "open": model["license"] != "Proprietary", **makers.get(maker_id, {"maker": maker_id})}


def build(now: datetime, makers: dict, get=fetch) -> dict:
    fields = []
    for field_id, name, board, about in FIELDS:
        rows = get(board, '"rank"<=30')
        top = distinct(rows, 3)
        if len(top) < 3:
            raise SystemExit(f"{board}: only {len(top)} models; keeping the last guide")
        open_rows = get(board, "\"license\"<>'Proprietary'")
        unknown = {r["organization"] for r in rows[:3] + open_rows[:1]} - makers.keys()
        if unknown:
            print(f"{board}: add to makers.json: {sorted(unknown)}", file=sys.stderr)
        best = distinct(open_rows, 1)
        fields.append({
            "id": field_id, "name": name, "about": about,
            "ranking_date": max(r["leaderboard_publish_date"] for r in rows),
            "source_url": "https://arena.ai/leaderboard",
            "top": [with_maker(m, makers) for m in top],
            "best_open": with_maker(best[0], makers) if best else None})
    return {"schema": 1, "checked_at": now.isoformat(timespec="seconds"), "credit": CREDIT, "fields": fields}


def is_fresh(path: Path, now: datetime) -> bool:
    return path.exists() and now - datetime.fromisoformat(json.loads(path.read_text(encoding="utf-8"))["checked_at"]) < MAX_AGE


def main() -> None:
    now, path = datetime.now(timezone.utc), OUT / "models.json"
    if is_fresh(path, now):
        print("the model guide is less than a week old")
        return
    makers = json.loads(Path(__file__).with_name("makers.json").read_text(encoding="utf-8"))
    save(path, build(now, makers))
    print("wrote the model guide")


if __name__ == "__main__":
    main()
