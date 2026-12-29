import json
from datetime import date

import pytest

from pipeline import voice


def story(n, **more):
    return {"id": f"s{n}", "headline": f"Headline {n}", "summary": "One.\n\nTwo is a little longer.", "why": "It matters.", **more}


def sound(text, per_second=15):
    return bytes(2 * int(voice.RATE * len(text) / per_second))


def keep(story_id, pcm):
    return f"https://x/{story_id}.mp3"


def test_the_script_ends_the_headline_once():
    assert voice.script(story(1)) == "Headline 1.\n\nOne.\n\nTwo is a little longer.\n\nWhy it matters. It matters."
    assert voice.script(story(1, headline="Really?")).startswith("Really?\n")


def test_the_second_model_takes_over_and_finished_stories_are_left_alone():
    used = []

    def speak(text, model):
        if model == voice.MODELS[0] and len(used) == 2:
            raise voice.Unavailable("HTTP 429")
        used.append(model)
        return sound(text)

    stories = [story(0, audio="https://x/old.mp3"), *map(story, range(1, 5))]
    assert voice.record_all(stories, keep, speak, wait=lambda s: None) == 4
    assert used == [voice.MODELS[0]] * 2 + [voice.MODELS[1]] * 2
    assert stories[0]["audio"] == "https://x/old.mp3" and all(s["audio_seconds"] > 0 for s in stories[1:])


def test_a_cut_recording_is_not_published():
    stories = [story(1), story(2)]
    made = voice.record_all(stories, keep, lambda t, m: sound(t, 60) if "Headline 1" in t else sound(t), wait=lambda s: None)
    assert made == 1 and "audio" not in stories[0] and stories[1]["audio"]


def test_no_model_left_leaves_the_rest_for_later():
    def speak(text, model):
        raise voice.Unavailable("HTTP 429")

    stories = [story(1), story(2)]
    assert voice.record_all(stories, keep, speak, wait=lambda s: None) == 0 and "audio" not in stories[0]


def test_only_recordings_older_than_the_kept_days_are_removed():
    names = ["2026-12-14-a.mp3", "2026-12-15-b.mp3", "2026-12-29-c.mp3", "2026-01-01-notes.txt"]
    assert voice.outdated(names, date(2026, 12, 29)) == ["2026-12-14-a.mp3"]


def test_progress_is_saved_when_an_upload_breaks(tmp_path, monkeypatch):
    today = voice.datetime.now(voice.timezone.utc).astimezone(voice.INDIA).date()
    edition = {"schema": 1, "edition": str(today), "stories": [story(1), story(2)]}
    path = tmp_path / "editions" / f"{today}.json"
    voice.save(path, edition)
    voice.save(tmp_path / "news.json", edition)
    monkeypatch.setattr(voice, "OUT", tmp_path)
    monkeypatch.setattr(voice, "GAP", 0)
    monkeypatch.setattr(voice, "gh", lambda *c: "")
    monkeypatch.setattr(voice, "record", lambda text, model, key: sound(text))
    monkeypatch.setenv("GEMINI_API_KEY", "test")

    def publish(day, story_id, pcm):
        if story_id == "s2":
            raise OSError("upload failed")
        return keep(story_id, pcm)

    monkeypatch.setattr(voice, "publish", publish)
    with pytest.raises(OSError):
        voice.main()
    for file in (path, tmp_path / "news.json"):
        assert [s.get("audio") for s in json.loads(file.read_text())["stories"]] == ["https://x/s1.mp3", None]
