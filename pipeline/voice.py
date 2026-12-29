"""Record today's stories being read aloud, after the edition is out. The nightly workflow runs these in turn:

python -m pipeline.voice missing    prints the ids of the stories that have no recording, and "headlines" for the headlines
python -m pipeline.voice speak ID   reads one of them aloud into recordings/ID.pcm (slow, so one machine each)
python -m pipeline.voice attach     publishes what is in recordings/ and links it from the edition

The voice is Aiden from Qwen3-TTS (Apache 2.0). It runs on the job's own machine, so it has no daily limit.
The recordings go on the "audio" release, not into git, which would keep every one of them forever."""
import json
import os
import subprocess
import sys
import tempfile
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

from pipeline.news import INDIA, KEPT_DAYS, OUT, all_stories, save

MODEL = "Qwen/Qwen3-TTS-12Hz-1.7B-CustomVoice"
REVISION = "0c0e3051f131929182e2c023b9537f8b1c68adfe"
VOICE = "Aiden"
STYLE = "Calm, warm newsreader at a natural pace."
PAUSE = 0.45  # seconds between paragraphs
RATE = 24_000  # samples a second, 2 bytes each
RELEASE = "audio"
FOLDER = Path("recordings")
HEADLINES = "headlines"  # stands in for a story id


def sentence(headline: str) -> str:
    headline = headline.rstrip()
    return headline if headline[-1:] in ".?!" else headline + "."


def headlines(edition: dict) -> str:
    """Only the headlines, one after another."""
    day = date.fromisoformat(edition["edition"])
    return "\n\n".join([f"Here are the headlines for {day:%A}, {day:%B} {day.day}.", *(sentence(s["headline"]) for s in edition["stories"])])


def script(story: dict) -> str:
    return f"{sentence(story['headline'])}\n\n{story['summary']}\n\nWhy it matters. {story['why']}"


def plausible(text: str, pcm: bytes) -> bool:
    """A voice reads 8 to 25 characters a second. Anything else was cut short or ran on."""
    seconds = len(pcm) / 2 / RATE
    return seconds > 0 and 8 <= len(text) / seconds <= 25


def today() -> date:
    return datetime.now(timezone.utc).astimezone(INDIA).date()


def edition_path() -> Path:
    return OUT / "editions" / f"{today()}.json"


def read_edition() -> dict | None:
    path = edition_path()
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else None


def missing(edition: dict | None) -> list[str]:
    if not edition:
        return []
    return [s["id"] for s in all_stories(edition) if not s.get("audio")] + ([] if edition.get("headlines_audio") else [HEADLINES])


def load_voice():
    """A function that turns a paragraph into sound. Needs the qwen-tts package, which only the recording job has."""
    import numpy as np
    import torch
    from qwen_tts import Qwen3TTSModel

    model = Qwen3TTSModel.from_pretrained(MODEL, revision=REVISION, device_map="cpu", dtype=torch.float32)

    def say(paragraph: str) -> bytes:
        waves, rate = model.generate_custom_voice(text=paragraph, language="English", speaker=VOICE, instruct=STYLE)
        if rate != RATE:
            raise SystemExit(f"the voice came out at {rate} samples a second")
        return (np.clip(np.asarray(waves[0], dtype=np.float32), -1, 1) * 32767).astype("<i2").tobytes()

    return say


def speak(text: str, say, tries: int = 2) -> bytes:
    """The raw sound of [text], or nothing if every try came out with the wrong length."""
    silence = bytes(2 * int(RATE * PAUSE))
    for _ in range(tries):
        pcm = silence.join(say(p) for p in text.split("\n\n") if p.strip())
        if plausible(text, pcm):
            return pcm
        print("the recording has the wrong length", file=sys.stderr)
    return b""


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


def outdated(names: list[str], now: date) -> list[str]:
    """Recordings of editions the app no longer keeps."""
    oldest = (now - timedelta(days=KEPT_DAYS)).isoformat()
    return [n for n in names if n.endswith(".mp3") and n[:10] < oldest]


def attach(folder: Path) -> None:
    edition = read_edition()
    wanted = missing(edition)
    if not wanted:
        print("everything already has a recording")
        return
    try:
        gh("release", "view", RELEASE)
    except subprocess.CalledProcessError:
        gh("release", "create", RELEASE, "--prerelease", "--title", "Recordings", "--notes", "Stories read by an AI voice. The app plays these.")
    made = 0
    try:
        stories = {s["id"]: s for s in all_stories(edition)}
        for name in wanted:
            file = folder / f"{name}.pcm"
            if not file.exists():
                continue
            pcm = file.read_bytes()
            url = publish(edition["edition"], name, pcm)
            if name == HEADLINES:
                edition["headlines_audio"] = url
            else:
                stories[name] |= {"audio": url, "audio_seconds": round(len(pcm) / 2 / RATE)}
            made += 1
    finally:
        # Even if something breaks halfway, the recordings made so far are used.
        save(edition_path(), edition)
        latest = OUT / "news.json"
        if json.loads(latest.read_text(encoding="utf-8")).get("edition") == edition["edition"]:
            save(latest, edition)
    names = [a["name"] for a in json.loads(gh("release", "view", RELEASE, "--json", "assets"))["assets"]]
    for name in outdated(names, today()):
        gh("release", "delete-asset", RELEASE, name, "--yes")
    print(f"recorded {made} of {len(wanted)}")
    if made < len(wanted):
        raise SystemExit("some recordings are still missing")


def main(args: list[str]) -> None:
    match args:
        case ["missing"]:
            print(json.dumps(missing(read_edition())))
        case ["speak", story_id]:
            edition = read_edition()
            text = headlines(edition) if story_id == HEADLINES else script(next(s for s in all_stories(edition) if s["id"] == story_id))
            pcm = speak(text, load_voice())
            if not pcm:
                raise SystemExit("no usable recording")
            FOLDER.mkdir(exist_ok=True)
            (FOLDER / f"{story_id}.pcm").write_bytes(pcm)
        case ["attach"]:
            attach(FOLDER)
        case _:
            raise SystemExit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
