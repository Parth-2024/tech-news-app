import json
from datetime import datetime, timedelta, timezone

import pytest

from pipeline import models

NOW = datetime(2026, 12, 28, 20, 47, tzinfo=timezone.utc)
MAKERS = {"openai": {"maker": "OpenAI", "free_plan": True}}


def row(name, rank, org="openai", licence="Proprietary"):
    return {"model_name": name, "organization": org, "license": licence, "rank": float(rank), "leaderboard_publish_date": "2026-12-24"}


ROWS = [row("B (High)", 3), row("A (Max)", 1), row("A (Low)", 2), row("kling-4.0-20261103", 4, "kling"), row("D", 5)]


def get(board, where):
    return [row("Open-20260101 (Max)", 20, "new", "MIT")] if "license" in where else ROWS


def test_settings_and_dates_of_one_model_count_once():
    assert [(m["name"], m["rank"]) for m in models.distinct(ROWS, 3)] == [("A", 1), ("B", 3), ("kling-4.0", 4)]


def test_guide_has_every_field_with_sources():
    guide = models.build(NOW, MAKERS, get)
    assert len(guide["fields"]) == len(models.FIELDS)
    field = guide["fields"][0]
    assert field["ranking_date"] == "2026-12-24" and field["source_url"].startswith("https://")
    assert field["top"][0] == {"name": "A", "rank": 1, "license": "Proprietary", "open": False, "maker": "OpenAI", "free_plan": True}
    assert field["best_open"] == {"name": "Open", "rank": 20, "license": "MIT", "open": True, "maker": "new"}


def test_no_open_model_is_allowed_but_an_empty_ranking_is_not():
    assert models.build(NOW, MAKERS, lambda b, w: [] if "license" in w else ROWS)["fields"][0]["best_open"] is None
    with pytest.raises(SystemExit):
        models.build(NOW, MAKERS, lambda b, w: [])


def test_guide_is_refreshed_weekly(tmp_path):
    path = tmp_path / "models.json"
    assert not models.is_fresh(path, NOW)
    path.write_text(json.dumps({"checked_at": NOW.isoformat()}))
    assert models.is_fresh(path, NOW + timedelta(days=5)) and not models.is_fresh(path, NOW + timedelta(days=7))
