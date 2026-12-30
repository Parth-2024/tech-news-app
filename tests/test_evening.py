import json
from datetime import datetime, timedelta, timezone

import pytest

from pipeline import evening, news, terms, voice, week
from tests.test_news import item, pick

MORNING = datetime(2026, 12, 28, 20, 47, tzinfo=timezone.utc)
NOW = datetime(2026, 12, 29, 12, 50, tzinfo=timezone.utc)
LATER = MORNING + timedelta(hours=9)


def edition():
    return {"schema": 1, "edition": "2026-12-29", "generated_at": MORNING.isoformat(), "stories": [
        {"id": "m1", "headline": "Morning", "summary": "Told.", "why": "W", "topic": "AI", "sources": [{"id": "m1", "name": "A", "url": "https://a.com/m"}]}]}


def items():
    return [item(1, published=LATER), item(2, published=LATER, source="B"), item(3, published=LATER), item(4, source="B", published=MORNING - timedelta(hours=1))]


def test_a_story_needs_two_publications():
    picks = [pick(1, also=["id2"]), pick(3, also=[])]
    got = evening.build(edition(), items(), set(), lambda *a: {"stories": picks}, lambda i: "https://a.com/p.jpg")
    assert [s["id"] for s in got] == ["id1"] and got[0]["image"]


def test_only_news_since_the_morning_is_offered_next_to_what_was_told():
    asked = []
    evening.build(edition(), items(), {"id3"}, lambda s, text, schema: asked.append(json.loads(text)) or {"stories": []}, None, [{"headline": "Morning"}])
    assert [i["id"] for i in asked[0]["items"]] == ["id1", "id2"] and asked[0]["told"][0]["headline"] == "Morning"


def test_nothing_new_asks_nothing_and_a_broken_answer_is_not_a_quiet_day():
    assert evening.build(edition(), [], set(), None, None) == []
    with pytest.raises(SystemExit):
        evening.build(edition(), items(), set(), lambda *a: {}, None)


@pytest.fixture
def out(tmp_path, monkeypatch):
    for module in (evening, terms, voice):
        monkeypatch.setattr(module, "OUT", tmp_path)
    monkeypatch.setenv("GEMINI_API_KEY", "k")
    monkeypatch.setattr(evening.feeds, "collect", lambda now: items())
    monkeypatch.setattr(evening.feeds, "photo", lambda i: "")
    news.save(tmp_path / "editions" / "2026-12-29.json", edition())
    news.save(tmp_path / "news.json", edition())
    return tmp_path


def answer(monkeypatch, *picks):
    asked = []
    monkeypatch.setattr(evening.gemini, "ask_json", lambda *a: asked.append(1) or {"stories": list(picks)})
    return asked


def test_a_big_evening_joins_the_day_everywhere(out, monkeypatch):
    asked = answer(monkeypatch, pick(1, also=["id2"]))
    evening.main(NOW)
    evening.main(NOW + timedelta(hours=1))
    day = json.loads((out / "news.json").read_text(encoding="utf-8"))
    assert len(asked) == 1 and day == json.loads((out / "editions" / "2026-12-29.json").read_text(encoding="utf-8"))
    assert [s["id"] for s in day["evening"]] == ["id1"] and len(day["stories"]) == 1
    assert json.loads((out / "editions" / "index.json").read_text())["evenings"] == ["2026-12-29"]
    assert news.seen_ids(out / "editions") == {"m1", "id1", "id2"}, "the next morning doesn't repeat it"
    assert voice.missing(day) == ["m1", "id1", "headlines"]
    assert "id1" in terms.check({"stories": [{"id": "id1", "terms": []}]}, news.all_stories(day))
    assert week.check({"stories": [{"id": "id1", "also": [], "recap": "It happened."}]}, [day])[0]["day"] == "2026-12-29"


def test_a_quiet_evening_is_remembered(out, monkeypatch):
    asked = answer(monkeypatch)
    evening.main(NOW)
    evening.main(NOW)
    assert len(asked) == 1 and json.loads((out / "news.json").read_text())["evening"] == []
    assert json.loads((out / "editions" / "index.json").read_text())["evenings"] == []


def test_it_waits_for_the_evening_and_the_edition(out, monkeypatch):
    asked = answer(monkeypatch)
    evening.main(NOW - timedelta(hours=2))
    evening.main(NOW + timedelta(days=1))
    assert not asked and "evening" not in json.loads((out / "news.json").read_text())
