import json
from datetime import date, datetime, timezone

import pytest

from pipeline import news, week

SUNDAY = date(2027, 1, 3)


def story(n):
    return {"id": f"s{n}", "headline": f"Headline {n}", "summary": f"{n} million people.", "why": "It matters.", "topic": "AI"}


def edition(day, *ids):
    return {"edition": day, "stories": [story(n) for n in ids]}


WEEK = [edition("2027-01-01", 1, 2), edition("2027-01-02", 3, 4), edition("2027-01-03", 5, 6)]


def pick(n, recap="It happened.", also=()):
    return {"id": f"s{n}", "recap": recap, "also": list(also)}


def test_the_week_ends_on_sunday():
    assert [week.last_sunday(date(2027, 1, d)) for d in (3, 4, 9, 10)] == [SUNDAY, SUNDAY, SUNDAY, date(2027, 1, 10)]


def test_only_editions_from_monday_to_sunday_count(tmp_path):
    for day in ("2026-12-27", "2026-12-28", "2027-01-03", "2027-01-04"):
        (tmp_path / f"{day}.json").write_text(json.dumps(edition(day, 1)))
    assert [e["edition"] for e in week.read_week(tmp_path, SUNDAY)] == ["2026-12-28", "2027-01-03"]


def test_picks_keep_the_story_and_its_day():
    got = week.check({"stories": [pick(3, "It  reached\n3 million.")]}, WEEK)
    assert got == [{"day": "2027-01-02", "recap": "It reached 3 million.", "story": story(3)}]


def test_facts_may_come_from_every_story_about_the_event():
    assert week.check({"stories": [pick(3, "From 1 to 3 million.", ["s1"])]}, WEEK)
    assert not week.check({"stories": [pick(3, "From 1 to 3 million.")]}, WEEK)


@pytest.mark.parametrize("bad", [pick(9), pick(1, ""), pick(1, None), pick(1, "x" * 501), pick(1, "See www.a.com"), "text", None])
def test_unusable_picks_are_dropped(bad):
    assert week.check({"stories": [bad]}, WEEK) == []


def test_repeats_and_odd_answers():
    assert len(week.check({"stories": [pick(1), pick(1), pick(2, also=["s1"])]}, WEEK)) == 2
    assert week.check({}, WEEK) == [] and week.check({"stories": "no"}, WEEK) == []


@pytest.fixture
def run(tmp_path, monkeypatch):
    def go(now, days):
        for e in days:
            news.save(tmp_path / "editions" / f"{e['edition']}.json", e)

        class Clock(datetime):
            @classmethod
            def now(cls, tz=None):
                return now
        monkeypatch.setattr(week, "datetime", Clock)
        monkeypatch.setattr(week, "OUT", tmp_path)
        monkeypatch.setenv("GEMINI_API_KEY", "k")
        asked = []
        monkeypatch.setattr(week.gemini, "ask_json", lambda *a: asked.append(1) or {"stories": [pick(n) for n in range(1, 7)]})
        week.main()
        path = tmp_path / "week.json"
        return json.loads(path.read_text())["week"] if path.exists() else None, len(asked)
    return go


SUNDAY_NIGHT = datetime(2027, 1, 2, 20, 47, tzinfo=timezone.utc)  # 02:17 on Sunday in India


def test_one_recap_a_week(run):
    assert run(SUNDAY_NIGHT, WEEK) == ("2027-01-03", 1)
    assert run(SUNDAY_NIGHT.replace(hour=22), WEEK) == ("2027-01-03", 0)


def test_it_waits_for_sundays_edition_until_monday(run):
    assert run(SUNDAY_NIGHT, [edition("2026-12-31", 7), *WEEK[:2]]) == (None, 0)
    assert run(SUNDAY_NIGHT.replace(day=3), []) == ("2027-01-03", 1)


def test_a_week_with_few_editions_has_no_recap(run):
    assert run(SUNDAY_NIGHT, WEEK[1:]) == (None, 0)


def test_too_few_picks_fails_the_run():
    with pytest.raises(SystemExit):
        week.build(SUNDAY, WEEK, lambda *a: {"stories": [pick(1)]})
