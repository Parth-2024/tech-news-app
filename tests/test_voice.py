import json
from datetime import date

import pytest

from pipeline import voice


def story(n, **more):
    return {"id": f"s{n}", "headline": f"Headline {n}", "summary": "One.\n\nTwo is a little longer.", "why": "It matters.", **more}


def sound(text, per_second=15):
    return bytes(2 * int(voice.RATE * len(text) / per_second))


def test_the_script_ends_the_headline_once():
    assert voice.script(story(1)) == "Headline 1.\n\nOne.\n\nTwo is a little longer.\n\nWhy it matters. It matters."
    assert voice.script(story(1, headline="Really?")).startswith("Really?\n")


def test_only_stories_without_a_recording_are_missing():
    stories = [story(1, audio="https://x/1.mp3"), story(2)]
    assert voice.missing({"stories": stories, "headlines_audio": "https://x/h.mp3"}) == ["s2"]
    assert voice.missing({"stories": stories}) == ["s2", "headlines"]
    assert voice.missing(None) == []


def test_the_headlines_recording_has_nothing_but_headlines():
    text = voice.headlines({"edition": "2026-12-29", "stories": [story(1), story(2, headline="Really?")]})
    assert text == "Here are the headlines for Tuesday, December 29.\n\nHeadline 1.\n\nReally?"


def test_each_paragraph_is_read_with_a_pause_between():
    said = []
    text = voice.script(story(1))
    pcm = voice.speak(text, lambda p: said.append(p) or sound(p))
    assert said == text.split("\n\n")
    assert len(pcm) > sum(len(sound(p)) for p in said)


def test_a_cut_recording_is_tried_again_then_given_up():
    text = voice.script(story(1))
    tries = []
    assert voice.speak(text, lambda p: tries.append(p) or b"") == b"" and len(tries) == 2 * len(text.split("\n\n"))
    rates = iter([60] * 4 + [15] * 4)
    assert voice.speak(text, lambda p: sound(p, next(rates)))


def test_only_recordings_older_than_the_kept_days_are_removed():
    names = ["2026-12-14-a.mp3", "2026-12-15-b.mp3", "2026-12-29-c.mp3", "2026-01-01-notes.txt"]
    assert voice.outdated(names, date(2026, 12, 29)) == ["2026-12-14-a.mp3"]


@pytest.fixture
def edition(tmp_path, monkeypatch):
    """Two stories to record, both of them read already."""
    stories = [story(0, audio="https://x/old.mp3"), story(1), story(2)]
    monkeypatch.setattr(voice, "OUT", tmp_path)
    monkeypatch.setattr(voice, "gh", lambda *c: '{"assets": []}')
    monkeypatch.setattr(voice, "publish", lambda day, story_id, pcm: f"https://x/{story_id}.mp3")
    files = [voice.edition_path(), tmp_path / "news.json"]
    for file in files:
        voice.save(file, {"schema": 1, "edition": str(voice.today()), "stories": stories})
    (tmp_path / "headlines.pcm").write_bytes(sound("Headline 0. Headline 1. Headline 2."))
    for s in stories[1:]:
        (tmp_path / f"{s['id']}.pcm").write_bytes(sound(voice.script(s)))
    return lambda: [[s.get("audio") for s in json.loads(f.read_text())["stories"]] for f in files]


def test_recordings_are_linked_from_both_files(edition, tmp_path):
    voice.attach(tmp_path)
    assert edition() == [["https://x/old.mp3", "https://x/s1.mp3", "https://x/s2.mp3"]] * 2


def test_the_headlines_are_linked_from_the_edition(edition, tmp_path):
    voice.attach(tmp_path)
    assert json.loads((tmp_path / "news.json").read_text())["headlines_audio"] == "https://x/headlines.mp3"


def test_a_story_whose_recording_failed_waits_for_the_next_run(edition, tmp_path):
    (tmp_path / "s1.pcm").unlink()
    with pytest.raises(SystemExit):
        voice.attach(tmp_path)
    assert edition() == [["https://x/old.mp3", None, "https://x/s2.mp3"]] * 2


def test_progress_is_saved_when_an_upload_breaks(edition, tmp_path, monkeypatch):
    def publish(day, story_id, pcm):
        if story_id == "s2":
            raise OSError("upload failed")
        return f"https://x/{story_id}.mp3"

    monkeypatch.setattr(voice, "publish", publish)
    with pytest.raises(OSError):
        voice.attach(tmp_path)
    assert edition() == [["https://x/old.mp3", "https://x/s1.mp3", None]] * 2
