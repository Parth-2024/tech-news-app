import gzip
import json
from datetime import datetime, timedelta, timezone

import pytest

from pipeline import feeds, gemini, news

NOW = datetime(2026, 12, 28, 20, 47, tzinfo=timezone.utc)
RSS = b"""<rss><channel><item><title><![CDATA[Chip &amp; <b>phone</b>]]></title>
<link>https://a.com/x?utm_source=rss&amp;id=2#top</link><pubDate>Mon, 28 Dec 2026 10:00:00 GMT</pubDate>
<description>&lt;p&gt;Costs $1,299&lt;/p&gt;</description></item>
<item><title>Plain http</title><link>http://a.com/y</link><pubDate>Mon, 28 Dec 2026 10:00:00 GMT</pubDate></item>
<item><title>No date</title><link>https://a.com/z</link></item></channel></rss>"""
ATOM = b"""<feed xmlns="http://www.w3.org/2005/Atom"><entry><title>Atom story</title>
<link rel="edit" href="https://a.com/edit"/><link href="https://a.com/atom"/>
<published>2026-12-28T12:00:00-05:00</published><summary>Hi</summary></entry></feed>"""


def item(n, **kw):
    base = dict(id=f"id{n}", title=f"Story {n}", text="It costs $1,299.", url=f"https://a.com/{n}", source="A", published=NOW)
    return feeds.Item(**{**base, **kw})


def pick(n, **kw):
    return {"id": f"id{n}", "headline": "A headline", "summary": "It costs 1299.", "why": "It matters.", "topic": "AI", **kw}


def test_rss_is_cleaned_and_unusable_items_are_skipped():
    [got] = feeds.parse_feed(RSS, "A")
    assert (got.title, got.text, got.url) == ("Chip & phone", "Costs $1,299", "https://a.com/x?id=2")


def test_atom_link_and_time_zone():
    [got] = feeds.parse_feed(ATOM, "A")
    assert got.url == "https://a.com/atom"
    assert got.published == datetime(2026, 12, 28, 17, tzinfo=timezone.utc)


def test_recent_drops_old_future_and_repeated():
    items = [item(1), item(2, title="story 1!"), item(3, published=NOW - timedelta(hours=37)), item(4, published=NOW + timedelta(days=1))]
    assert [i.id for i in feeds.recent(items, NOW)] == ["id1"]


def test_one_feed_cannot_crowd_out_the_rest():
    items = [item(n) for n in range(50)] + [item(99, source="B", published=NOW - timedelta(hours=9))]
    got = feeds.recent(items, NOW)
    assert len(got) == feeds.MAX_PER_FEED + 1 and got[-1].source == "B"


@pytest.mark.parametrize("data", [b"", b"<html><p>broken", b"\xff\xfe"])
def test_a_broken_feed_gives_nothing(monkeypatch, data):
    class Reply:
        def __enter__(self): return self
        def __exit__(self, *a): return False
        def read(self, n): return data
    monkeypatch.setattr(feeds.urllib.request, "urlopen", lambda *a, **k: Reply())
    assert feeds._fetch({"source": "A", "url": "https://a.com"}) == []


def test_a_compressed_feed_is_read(monkeypatch):
    class Reply:
        def __enter__(self): return self
        def __exit__(self, *a): return False
        def read(self, n): return gzip.compress(RSS)
    monkeypatch.setattr(feeds.urllib.request, "urlopen", lambda *a, **k: Reply())
    assert len(feeds._fetch({"source": "A", "url": "https://a.com"})) == 1


def test_link_source_and_date_come_from_the_feed():
    [got] = news.check({"stories": [pick(1, url="https://evil.com", source="Fake")]}, [item(1)])
    assert (got["url"], got["source"], got["published_at"]) == ("https://a.com/1", "A", NOW.isoformat())


@pytest.mark.parametrize("bad", [
    {"id": "nope"}, {"summary": ""}, {"summary": None}, {"summary": "It sold 5 million."},
    {"why": "See https://evil.com"}, {"headline": "x" * 141}])
def test_bad_stories_are_dropped(bad):
    assert news.check({"stories": [pick(1, **bad)]}, [item(1)]) == []


def test_items_on_one_event_become_one_story_with_every_source():
    items = [item(1), item(2, text="It has 7 parts.", source="B"), item(3)]
    [got] = news.check({"stories": [
        pick(1, also=["id2", "nope", "id1"], summary="It costs 1299.\nIt has 7 parts."), pick(2)]}, items)
    assert [s["name"] for s in got["sources"]] == ["A", "B"]
    assert got["summary"] == "It costs 1299.\n\nIt has 7 parts."


def test_every_source_of_a_past_story_counts_as_seen(tmp_path):
    (tmp_path / "2026-12-28.json").write_text(json.dumps({"stories": [{"id": "a", "sources": [{"id": "a"}, {"id": "b"}]}, {"id": "c"}]}))
    assert news.seen_ids(tmp_path) == {"a", "b", "c"}


def test_photos_come_from_the_feed_or_the_link_preview(monkeypatch):
    rss = b"""<rss xmlns:media="http://search.yahoo.com/mrss/"><channel><item><title>T</title><link>https://a.com/1</link>
<pubDate>Mon, 28 Dec 2026 10:00:00 GMT</pubDate><description>Short</description><content>Much longer text</content>
<media:content url="https://a.com/v.mp4" type="video/mp4" width="999"/><media:thumbnail url="https://a.com/s.jpg" width="100"/>
<media:content url="https://a.com/l.jpg" medium="image" width="800"/></item></channel></rss>"""
    [got] = feeds.parse_feed(rss, "A")
    assert (got.image, got.text) == ("https://a.com/l.jpg", "Much longer text")
    pages = {"https://a.com/robots.txt": b"User-agent: *\nAllow: /", "https://a.com/1": b"<meta content='/p.jpg?a=1&amp;b=2' property='og:image'>"}
    monkeypatch.setattr(feeds, "_get", lambda url: pages[url])
    assert feeds.photo(got) == "https://a.com/p.jpg?a=1&b=2"
    pages["https://a.com/robots.txt"] = b"User-agent: *\nDisallow: /"
    assert feeds.photo(got) == "https://a.com/l.jpg"
    pages.clear()
    assert feeds.photo(got) == "https://a.com/l.jpg"


def test_repeats_and_odd_answers():
    assert len(news.check({"stories": [pick(1), pick(1), "text", None]}, [item(1)])) == 1
    assert news.check({}, [item(1)]) == [] and news.check({"stories": "no"}, [item(1)]) == []


def test_edition_is_dated_in_india_and_skips_seen_stories():
    sent = []
    def ask(system, text, schema):
        sent.extend(json.loads(text)["items"])
        return {"stories": [pick(n) for n in range(20)]}
    got = news.build(NOW, [item(n) for n in range(20)], {"id0"}, ask, lambda i: "https://a.com/1.jpg" if i.id == "id1" else "")
    assert got["edition"] == "2026-12-29"
    assert got["stories"][0]["image"] == "https://a.com/1.jpg" and "image" not in got["stories"][1]
    assert len(got["stories"]) == 15 and "id0" not in {s["id"] for s in sent}


def test_too_few_stories_fails_the_run():
    with pytest.raises(SystemExit):
        news.build(NOW, [item(1)], set(), lambda *a: {"stories": [pick(1)]}, lambda i: "")


def test_gemini_answer_is_read_and_problems_are_errors():
    def reply(text, status="completed"):
        return {"status": status, "steps": [{"type": "thought"}, {"type": "model_output", "content": [{"type": "text", "text": text}]}]}
    assert gemini.read_answer(reply('{"a": 1}')) == {"a": 1}
    for bad in (reply("nope"), reply("[]"), reply("{}", "failed"), {}):
        with pytest.raises(gemini.GeminiError):
            gemini.read_answer(bad)


def test_index_lists_the_newest_days_first_and_never_itself(tmp_path):
    for day in range(1, 21):
        (tmp_path / f"2026-12-{day:02}.json").write_text('{"stories": []}')
    news.save_index(tmp_path)
    news.save_index(tmp_path)
    index = json.loads((tmp_path / "index.json").read_text())
    assert index["editions"][0] == "2026-12-20" and len(index["editions"]) == 14
    assert news.seen_ids(tmp_path) == set()


def test_the_ai_is_told_what_readers_already_know(tmp_path):
    story = {"id": "a", "summary": "x" * 900}
    for day in range(1, 8):
        news.save(tmp_path / f"2026-12-0{day}.json", {"stories": [{**story, "headline": f"Day {day}"}], "evening": [{**story, "headline": "Late"}]})
    told = news.told_lately(tmp_path)
    assert [t["headline"] for t in told] == [h for day in range(3, 8) for h in (f"Day {day}", "Late")]
    assert told[0]["day"] == "2026-12-03" and len(told[0]["summary"]) == 500
    asked = []
    picks = {"stories": [pick(n) for n in range(6)]}
    news.build(NOW, [item(n) for n in range(6)], set(), lambda s, text, schema: asked.append(json.loads(text)) or picks, lambda i: "", told)
    assert asked[0]["told"] == told and len(asked[0]["items"]) == 6
