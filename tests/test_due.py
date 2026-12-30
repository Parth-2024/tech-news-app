import json
from datetime import datetime

import pytest

from pipeline import news
from pipeline.due import due

DONE = {"id": "a", "terms": [], "earlier": [], "audio": "https://x/a.mp3"}
FULL = {"stories": [DONE], "headlines_audio": "https://x/h.mp3"}


@pytest.mark.parametrize("time, edition, expected", [
    ("00:40", None, False), ("01:59", None, False), ("02:07", None, True), ("08:40", None, True), ("23:40", None, True),
    ("02:37", FULL, False), ("17:59", FULL, False), ("18:07", FULL, True), ("23:37", FULL, True), ("18:37", {**FULL, "evening": []}, False),
    ("03:07", {**FULL, "stories": [{"id": "a", "audio": "x"}]}, True), ("03:07", {"stories": [DONE]}, True), ("09:07", {"stories": [DONE]}, False),
    ("19:07", {**FULL, "evening": [{"id": "b", "terms": [], "earlier": []}]}, True), ("23:07", {**FULL, "evening": [{"id": "b", "terms": [], "earlier": []}]}, False)])
def test_a_late_or_repeated_run_does_only_what_is_missing(tmp_path, time, edition, expected):
    if edition:
        news.save(tmp_path / "editions" / "2026-12-30.json", edition)
    assert due(datetime.fromisoformat(f"2026-12-30T{time}+05:30"), tmp_path) is expected


def test_no_edition_is_made_just_after_midnight(tmp_path, monkeypatch, capsys):
    class Clock(datetime):
        @classmethod
        def now(cls, zone):
            return datetime.fromisoformat("2026-12-30T00:40+05:30").astimezone(zone)
    monkeypatch.setattr(news, "datetime", Clock)
    monkeypatch.setattr(news, "OUT", tmp_path)
    news.main()
    assert "too early" in capsys.readouterr().out
