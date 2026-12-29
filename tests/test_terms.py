import json

import pytest

from pipeline import terms


def story(n, summary="A zero-day in the CLI let attackers in. It scored 9.8.", **kw):
    return {"id": f"s{n}", "headline": "Patch now", "summary": summary, "why": "It affects firmware.", **kw}


def answer(*pairs, n=1):
    return {"id": f"s{n}", "terms": [{"term": t, "meaning": m} for t, m in pairs]}


def checked(*pairs, **kw):
    return terms.check({"stories": [answer(*pairs)]}, [story(1, **kw)])["s1"]


def test_terms_follow_the_order_of_the_story_and_appear_once():
    got = checked(("firmware", "Built-in  software."), ("CLI", "Typed commands."), ("cli", "Again."), ("Zero-day", "A flaw with no fix yet."))
    assert [t["term"] for t in got] == ["Zero-day", "CLI", "firmware"] and got[2]["meaning"] == "Built-in software."


@pytest.mark.parametrize("term, meaning", [
    ("ransomware", "Not in the story."), ("firm", "Only part of a word."), ("CLI", "See https://a.com"), ("CLI", "<b>Bold</b>"),
    ("CLI", "Used by 40 million people."), ("CLI", ""), ("CLI", None), ("CLI", "x" * 301), (None, "No term.")])
def test_a_bad_explanation_is_dropped(term, meaning):
    assert checked((term, meaning)) == []


def test_a_number_in_the_term_may_be_repeated():
    assert checked(("5G", "Also 5G, the newest phone network."), summary="It has 5G.")


def test_a_story_gets_at_most_five():
    words = "alpha beta gamma delta epsilon zeta".split()
    assert [t["term"] for t in checked(*((w, "A word.") for w in reversed(words)), summary=" ".join(words))] == words[:5]


@pytest.mark.parametrize("bad", [{}, {"stories": None}, {"stories": ["x", {"id": "other", "terms": []}]}])
def test_no_usable_answer_leaves_the_edition_alone(bad):
    edition = {"stories": [story(1)]}
    with pytest.raises(SystemExit):
        terms.add(edition, lambda *a: bad)
    assert edition == {"stories": [story(1)]}


def test_both_files_are_written_and_a_missed_story_is_tried_again(tmp_path, monkeypatch):
    monkeypatch.setattr(terms, "OUT", tmp_path)
    monkeypatch.setenv("GEMINI_API_KEY", "k")
    asked = []
    def ask(system, text, schema, key):
        asked.append([s["id"] for s in json.loads(text)])
        return {"stories": [answer(("CLI", "Typed commands."), n=len(asked))]}
    monkeypatch.setattr(terms.gemini, "ask_json", ask)
    terms.save(tmp_path / "news.json", {"edition": "2026-12-30", "stories": [story(1, audio="a"), story(2)]})
    for _ in range(3):
        terms.main()
    assert asked == [["s1", "s2"], ["s2"]], "nothing is asked once every story is explained"
    news = json.loads((tmp_path / "news.json").read_text(encoding="utf-8"))
    assert news == json.loads((tmp_path / "editions" / "2026-12-30.json").read_text(encoding="utf-8"))
    assert news["stories"][0]["audio"] == "a" and news["stories"][1]["terms"][0]["term"] == "CLI"
