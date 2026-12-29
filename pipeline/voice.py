"""Record today's stories being read aloud. Run after pipeline.news: python -m pipeline.voice

The recordings go on the "audio" release, not into git, which would keep every one of them forever."""
import base64
import json
import os
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

from pipeline.gemini import URL
from pipeline.news import INDIA, KEPT_DAYS, OUT, save

VOICE = "Kore"
STYLE = "calm, warm newsreader at a natural pace"
# Each has its own free allowance of 10 recordings a day (checked 2026-12-29). An edition has up to 15 stories.
MODELS = ["gemini-3.8-flash-tts", "gemini-3.8-flash-lite-tts"]
GAP = 21  # seconds between requests, for the free limit per minute
RATE = 24_000  # samples a second, 2 bytes each
RELEASE = "audio"


class Unavailable(Exception):
    """This model can't record any more for now."""


def script(story: dict) -> str:
    headline = story["headline"].rstrip()
    stop = "" if headline[-1:] in ".?!" else "."
    return f"{headline}{stop}\n\n{story['summary']}\n\nWhy it matters. {story['why']}"


def plausible(text: str, pcm: bytes) -> bool:
    """A voice reads 8 to 25 characters a second. Anything else was cut short or ran on."""
    seconds = len(pcm) / 2 / RATE
    return seconds > 0 and 8 <= len(text) / seconds <= 25


def record(text: str, model: str, key: str) -> bytes:
    """The raw sound. Raises Unavailable if the model is out of its allowance or down."""
    body = {
        "model": model, "store": False,
        "input": [{"type": "user_input", "content": [
            {"type": "text", "text": text, "annotations": [{"type": "speech_metadata", "style": STYLE}]}]}],
        "response_format": {"type": "audio", "mime_type": "audio/l16", "sample_rate": RATE},
        "generation_config": {"speech_config": [{"voice": VOICE}]},
    }
    request = urllib.request.Request(URL, json.dumps(body).encode(), {"x-goog-api-key": key, "Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(request, timeout=240) as response:
            answer = json.load(response)
    except urllib.error.HTTPError as error:
        raise Unavailable(f"HTTP {error.code}: {error.read(300).decode(errors='replace')}") from error
    except (OSError, ValueError) as error:
        raise Unavailable(f"{type(error).__name__}: {error}") from error
    parts = [p["data"] for s in answer.get("steps", []) if s.get("type") == "model_output"
             for p in s.get("content", []) if p.get("type") == "audio" and p.get("data")]
    return base64.b64decode(parts[-1]) if parts else b""


def record_all(stories: list[dict], keep, speak, wait=time.sleep) -> int:
    """Records every story that has no recording yet. [keep] stores one and returns its address."""
    models, made = list(MODELS), 0
    for story in [s for s in stories if not s.get("audio")]:
        text = script(story)
        while models:
            try:
                pcm = speak(text, models[0])
            except Unavailable as error:
                print(f"{models[0]}: {error}", file=sys.stderr)
                models.pop(0)
                continue
            wait(GAP)
            if plausible(text, pcm):
                story["audio"] = keep(story["id"], pcm)
                story["audio_seconds"] = round(len(pcm) / 2 / RATE)
                made += 1
            else:
                print(f"{story['id']}: the recording has the wrong length", file=sys.stderr)
            break
    return made


def gh(*command: str) -> str:
    return subprocess.run(["gh", *command], check=True, capture_output=True, text=True).stdout


def publish(day: str, story_id: str, pcm: bytes) -> str:
    name = f"{day}-{story_id}.mp3"
    with tempfile.TemporaryDirectory() as folder:
        path = Path(folder) / name
        subprocess.run(
            ["ffmpeg", "-v", "error", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-",
             "-af", "loudnorm=I=-16:TP=-1.5", "-ar", str(RATE), "-b:a", "48k", str(path)], input=pcm, check=True)
        gh("release", "upload", RELEASE, str(path), "--clobber")
    return f"https://github.com/{os.environ['GITHUB_REPOSITORY']}/releases/download/{RELEASE}/{name}"


def outdated(names: list[str], today: date) -> list[str]:
    """Recordings of editions the app no longer keeps."""
    oldest = (today - timedelta(days=KEPT_DAYS)).isoformat()
    return [n for n in names if n.endswith(".mp3") and n[:10] < oldest]


def main() -> None:
    today = datetime.now(timezone.utc).astimezone(INDIA).date()
    path = OUT / "editions" / f"{today}.json"
    if not path.exists():
        print("there is no edition today")
        return
    edition = json.loads(path.read_text(encoding="utf-8"))
    missing = sum(not s.get("audio") for s in edition["stories"])
    if not missing:
        print("every story already has a recording")
        return
    key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not key:
        raise SystemExit("GEMINI_API_KEY is not set")
    try:
        gh("release", "view", RELEASE)
    except subprocess.CalledProcessError:
        gh("release", "create", RELEASE, "--prerelease", "--title", "Recordings", "--notes", "Stories read by an AI voice. The app plays these.")

    def keep(story_id: str, pcm: bytes) -> str:
        return publish(str(today), story_id, pcm)

    try:
        made = record_all(edition["stories"], keep, lambda text, model: record(text, model, key))
    finally:
        # Even if something breaks halfway, the recordings made so far are used.
        save(path, edition)
        latest = OUT / "news.json"
        if json.loads(latest.read_text(encoding="utf-8")).get("edition") == edition["edition"]:
            save(latest, edition)
    names = [a["name"] for a in json.loads(gh("release", "view", RELEASE, "--json", "assets"))["assets"]]
    for name in outdated(names, today):
        gh("release", "delete-asset", RELEASE, name, "--yes")
    print(f"recorded {made} of {missing} stories")
    if made < missing:
        raise SystemExit("some stories have no recording yet")


if __name__ == "__main__":
    main()
