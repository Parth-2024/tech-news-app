import json
from datetime import datetime, timedelta, timezone
from pathlib import Path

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
    assert not models.is_fresh(path, NOW, MAKERS)
    path.write_text(json.dumps({"checked_at": NOW.isoformat(), "makers": models.digest(MAKERS)}))
    assert models.is_fresh(path, NOW + timedelta(days=5), MAKERS) and not models.is_fresh(path, NOW + timedelta(days=7), MAKERS)
    assert not models.is_fresh(path, NOW, {}), "changed prices are published straight away"


def test_costs_come_only_from_a_matching_rule():
    makers = {"openai": {"maker": "OpenAI", "app": "ChatGPT", "models": [
        {"match": "A$", "access": "paid", "cost": "Plus"}, {"match": "B|D", "access": "free", "cost": "Free"}]}}
    field = models.build(NOW, makers, get)["fields"][0]
    assert [m.get("cost") for m in field["top"]] == ["Plus", "Free", None]
    assert [(m["name"], m["rank"]) for m in field["free"]] == [("B", 3), ("D", 5)]
    assert [m["name"] for m in field["paid"]] == ["A"], "a model nobody has checked is in neither list"
    assert "models" not in field["top"][0] and "match" not in field["top"][0]


def test_the_real_price_rules():
    makers = json.loads((Path(models.__file__).with_name("makers.json")).read_text(encoding="utf-8"))
    def access(maker, name):
        return models.with_maker({"name": name, "maker_id": maker, "license": "Proprietary"}, makers).get("access")
    assert access("openai", "GPT-6.3 Astra") == "paid" and access("openai", "GPT-6.1 Terra") == "free"
    assert access("anthropic", "Claude Sonnet 5.6") == "free" and access("anthropic", "Claude Opus 5.6") == "paid"
    assert access("google", "Gemini Nano Banana 3") == "free" and access("google", "Gemini Omni 1.2 Flash") == "paid"
    assert access("openai", "GPT-Image-2.6 Flare") == "paid" and access("bytedance", "Dreamina Seedance 2.6") == "paid"
    assert access("openai", "GPT-7") is None, "a new model is never given an old price"
    for maker in makers.values():
        for rule in maker.get("models", []):
            assert rule["cost"] and rule["cost_note"] and rule.get("access") in (None, "free", "paid")
            assert rule.get("access") != "free" or rule.get("app", maker.get("app"))
