import json

import pytest

from pipeline import timeline


def story(n, **kw):
    return {"id": f"s{n}", "headline": f"Headline {n}", "summary": "S", "why": "W", **kw}


def event(n, day="2026-12-29"):
    return {"id": f"s{n}", "day": day, "headline": f"Headline {n}"}


def links(**pairs):
    return {"stories": [{"id": k, "continues": v} for k, v in pairs.items()]}


def test_a_timeline_grows_by_the_story_it_continues():
    past = [("2026-12-28", story(1, earlier=[])), ("2026-12-29", story(2, earlier=[event(1, "2026-12-28")])), ("2026-12-30", story(3)), ("2026-12-30", story(4))]
    edition = {"stories": [story(3), story(4)]}
    assert timeline.add(edition, past, lambda *a: links(s3="s2", s4="")) == 1
    assert edition["stories"][0]["earlier"] == [event(1, "2026-12-28"), event(2)] and edition["stories"][1]["earlier"] == []


def test_only_known_earlier_stories_count():
    known = [("2026-12-29", story(1))]
    got = timeline.check({"stories": [{"id": "s2", "continues": "s3"}, {"id": "s3", "continues": None}, {"id": "s9", "continues": "s1"}, "x",
                                      {"id": "s2", "continues": "s1"}]}, [story(2), story(3)], known)
    assert got == {"s2": [], "s3": []}


def test_a_long_timeline_keeps_the_newest():
    known = [("2026-12-29", story(50, earlier=[event(n) for n in range(10)]))]
    got = timeline.check(links(s60="s50"), [story(60)], known)["s60"]
    assert len(got) == timeline.MOST and got[-1]["id"] == "s50" and got[0]["id"] == "s1"


def test_an_evening_story_can_continue_the_morning():
    edition = {"stories": [story(1, earlier=[])], "evening": [story(2)]}
    sent = []
    def ask(system, text, schema):
        sent.append(json.loads(text))
        return links(s2="s1")
    timeline.add(edition, [("2026-12-30", story(1, earlier=[])), ("2026-12-30", story(2))], ask)
    assert [s["id"] for s in sent[0]["earlier"]] == ["s1"] and [s["id"] for s in sent[0]["new"]] == ["s2"]
    assert edition["evening"][0]["earlier"] == [event(1, "2026-12-30")]


def test_the_first_edition_needs_no_ai():
    edition = {"stories": [story(1)]}
    assert timeline.add(edition, [("2026-12-30", story(1))], None) == 0
    assert edition["stories"][0]["earlier"] == []


@pytest.mark.parametrize("bad", [{}, {"stories": None}, {"stories": ["x"]}])
def test_no_usable_answer_leaves_the_edition_alone(bad):
    edition = {"stories": [story(2)]}
    with pytest.raises(SystemExit):
        timeline.add(edition, [("2026-12-29", story(1)), ("2026-12-30", story(2))], lambda *a: bad)
    assert edition == {"stories": [story(2)]}


def test_both_files_are_written_and_a_missed_story_is_tried_again(tmp_path, monkeypatch):
    monkeypatch.setattr(timeline, "OUT", tmp_path)
    monkeypatch.setenv("GEMINI_API_KEY", "k")
    asked = []
    def ask(system, text, schema, key):
        asked.append([s["id"] for s in json.loads(text)["new"]])
        return links(**{f"s{len(asked) + 1}": "s1"})
    monkeypatch.setattr(timeline.gemini, "ask_json", ask)
    timeline.save(tmp_path / "editions" / "2026-12-29.json", {"edition": "2026-12-29", "stories": [story(1)]})
    for path in ("news.json", "editions/2026-12-30.json"):
        timeline.save(tmp_path / path, {"edition": "2026-12-30", "stories": [story(2, audio="a"), story(3)]})
    for _ in range(3):
        timeline.main()
    assert asked == [["s2", "s3"], ["s3"]], "nothing is asked once every story is linked"
    news = json.loads((tmp_path / "news.json").read_text(encoding="utf-8"))
    assert news == json.loads((tmp_path / "editions" / "2026-12-30.json").read_text(encoding="utf-8"))
    assert news["stories"][0]["earlier"] == [event(1)] and news["stories"][0]["audio"] == "a"
