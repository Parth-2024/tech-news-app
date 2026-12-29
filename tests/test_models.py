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


def get(board, where, split="latest", **more):
    if split == "full":
        return []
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
    assert models.build(NOW, MAKERS, lambda b, w, **more: [] if "license" in w or more else ROWS)["fields"][0]["best_open"] is None
    with pytest.raises(SystemExit):
        models.build(NOW, MAKERS, lambda b, w, **more: [])


def test_guide_is_refreshed_weekly(tmp_path):
    path = tmp_path / "models.json"
    assert not models.is_fresh(path, NOW, MAKERS)
    path.write_text(json.dumps({"checked_at": NOW.isoformat(), "makers": models.digest(MAKERS)}))
    assert models.is_fresh(path, NOW + timedelta(days=4), MAKERS), "Tuesday to Saturday"
    assert not models.is_fresh(path, NOW + timedelta(days=5), MAKERS), "Sunday, before the weekly recap"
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


def old_ranking(rows, asked=None):
    def answer(board, where, split="latest", order="", offset=0, attempts=6):
        if split == "latest":
            return get(board, where)
        if asked is not None:
            asked.append((where, offset))
        page = rows if "<=" not in where else rows[:1]
        return [{**r, "leaderboard_publish_date": "2026-12-15"} for r in page[offset:offset + 100]]
    return answer


def test_models_say_how_they_moved_since_the_week_before():
    asked = []
    field = models.build(NOW, MAKERS, old_ranking([row("B", 1), row("A (Max)", 4), row("A (Low)", 6), row("Open", 20)], asked))["fields"][0]
    assert field["compared_to"] == "2026-12-15" and "<='2026-12-17'" in asked[0][0]
    assert [(m["name"], m.get("change"), m.get("new")) for m in field["top"]] == [("A", 3, None), ("B", -2, None), ("kling-4.0", None, True)]
    assert field["best_open"]["change"] == 0


def test_a_model_is_new_only_after_the_whole_old_ranking_was_read():
    old = [row(f"X{i}", i) for i in range(1, 131)] + [row("A", 131), row("B", 132), row("kling-4.0", 133), row("Open", 134)]
    field = models.build(NOW, MAKERS, old_ranking(old))["fields"][0]
    assert [m["change"] for m in field["top"]] == [130, 129, 129]


def test_a_restyled_name_is_not_a_new_model():
    assert models.same_name("Gemini Omni Flash") == models.same_name("gemini-omni-flash")
    assert models.same_name("Kling 4.0") == models.same_name("kling-4.0-20261103") != models.same_name("Kling 4.1")


def test_no_old_ranking_means_no_marks():
    def broken(board, where, split="latest", **more):
        if split == "full":
            raise OSError("503")
        return get(board, where)
    for source in (broken, old_ranking([])):
        field = models.build(NOW, MAKERS, source)["fields"][0]
        assert field["compared_to"] is None and not any("change" in m or "new" in m for m in field["top"])


def test_every_shown_model_can_be_compared_in_every_field():
    boards = {"text": ROWS, "webdev": [row("X", 1), row("Y", 2), row("Z", 3), row("a (High)", 7), row("A", 9)]}
    def two(board, where, split="latest", **more):
        return get(board, where, split) if split == "full" or "license" in where else boards.get(board, ROWS)
    guide = models.build(NOW, MAKERS, two)
    found = {c["model"]["name"]: c for c in guide["compare"]}
    assert len(found) == len(guide["compare"]) and {"A", "B", "X", "Open"} <= found.keys()
    assert found["A"]["ranks"]["daily"] == 1 and found["A"]["ranks"]["coding"] == 7, "its best setting there, though it isn't in that top three"
    assert "daily" not in found["X"]["ranks"] and found["Open"]["ranks"]["daily"] == 20
    assert "change" not in found["A"]["model"]
