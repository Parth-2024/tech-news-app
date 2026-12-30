"""Say whether a scheduled run has anything to do. Run: python -m pipeline.due

GitHub can start a scheduled run hours late, or never. So a Cloudflare timer (timer/worker.js) starts it on time, with a
half-hourly GitHub schedule as the backup, and this looks at the clock and at what is already published. Prints "due=true" or "due=false" for the workflow."""
import json
from datetime import datetime, timezone
from pathlib import Path

from pipeline.evening import FROM_HOUR
from pipeline.news import INDIA, MORNING_HOUR, OUT, all_stories
from pipeline.voice import missing

RETRY_HOURS = 4  # how long after each edition's hour to keep trying what failed


def due(now: datetime, folder: Path) -> bool:
    here = now.astimezone(INDIA)
    if here.hour < MORNING_HOUR:
        return False
    path = folder / "editions" / f"{here.date()}.json"
    if not path.exists():
        return True
    edition = json.loads(path.read_text(encoding="utf-8"))
    if here.hour >= FROM_HOUR and "evening" not in edition:
        return True
    if not any(start <= here.hour < start + RETRY_HOURS for start in (MORNING_HOUR, FROM_HOUR)):
        return False
    return any("terms" not in s or "earlier" not in s for s in all_stories(edition)) or bool(missing(edition))


if __name__ == "__main__":
    print(f"due={str(due(datetime.now(timezone.utc), OUT)).lower()}")
