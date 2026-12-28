"""Read RSS and Atom feeds into one list of recent items."""
import gzip
import hashlib
import html
import io
import json
import re
import sys
import urllib.request
import xml.etree.ElementTree as ET
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from email.utils import parsedate_to_datetime
from pathlib import Path
from urllib.parse import parse_qsl, urlencode, urlsplit, urlunsplit

MAX_AGE = timedelta(hours=36)
MAX_PER_FEED = 20
MAX_BYTES = 5_000_000


@dataclass(frozen=True)
class Item:
    id: str
    title: str
    text: str
    url: str
    source: str
    published: datetime


def clean(value: str) -> str:
    value = re.sub(r"<[^>]+>", " ", html.unescape(value or ""))
    return re.sub(r"\s+", " ", html.unescape(value)).strip()


def clean_url(url: str) -> str:
    """Drop tracking parameters and fragments. Returns "" unless it is https."""
    parts = urlsplit((url or "").strip())
    if parts.scheme != "https" or not parts.netloc:
        return ""
    query = [(k, v) for k, v in parse_qsl(parts.query) if not k.lower().startswith(("utm_", "at_"))]
    return urlunsplit((parts.scheme, parts.netloc, parts.path, urlencode(query), ""))


def parse_date(value: str):
    value = (value or "").strip()
    try:
        date = parsedate_to_datetime(value)
    except (TypeError, ValueError):
        try:
            date = datetime.fromisoformat(value)
        except ValueError:
            return None
    return (date if date.tzinfo else date.replace(tzinfo=timezone.utc)).astimezone(timezone.utc)


def _name(node) -> str:
    return node.tag.rsplit("}", 1)[-1] if isinstance(node.tag, str) else ""


def parse_feed(data: bytes, source: str) -> list[Item]:
    items = []
    for entry in ET.fromstring(data).iter():
        if _name(entry) not in ("item", "entry"):
            continue
        fields, link = {}, ""
        for child in entry:
            name = _name(child)
            if name == "link":
                if child.get("rel", "alternate") == "alternate":
                    link = link or child.get("href") or child.text or ""
            else:
                fields.setdefault(name, "".join(child.itertext()))
        title, url = clean(fields.get("title", "")), clean_url(link)
        date = parse_date(fields.get("pubDate") or fields.get("published") or fields.get("updated") or fields.get("date"))
        if title and url and date:
            text = clean(fields.get("description") or fields.get("summary") or fields.get("content") or "")
            items.append(Item(hashlib.sha256(url.encode()).hexdigest()[:12], title, text[:400], url, source, date))
    return items


def _fetch(feed: dict) -> list[Item]:
    try:
        request = urllib.request.Request(feed["url"], headers={"User-Agent": "Mozilla/5.0 (compatible; tech-news-digest)"})
        with urllib.request.urlopen(request, timeout=20) as response:
            data = response.read(MAX_BYTES)
        if data[:2] == b"\x1f\x8b":  # some servers compress without being asked
            data = gzip.GzipFile(fileobj=io.BytesIO(data)).read(MAX_BYTES)
        return parse_feed(data, feed["source"])
    except Exception as error:  # one bad feed must not stop the edition
        print(f"feed failed: {feed['source']}: {type(error).__name__}: {error}", file=sys.stderr)
        return []


def recent(items: list[Item], now: datetime) -> list[Item]:
    """Newest first, inside the time window, without repeats, no feed crowding out the rest."""
    kept, urls, titles, counts = [], set(), set(), {}
    for item in sorted(items, key=lambda i: i.published, reverse=True):
        title = re.sub(r"\W+", "", item.title.lower())
        if not now - MAX_AGE <= item.published <= now + timedelta(hours=1):
            continue
        if item.url in urls or title in titles or counts.get(item.source, 0) >= MAX_PER_FEED:
            continue
        urls.add(item.url)
        titles.add(title)
        counts[item.source] = counts.get(item.source, 0) + 1
        kept.append(item)
    return kept


def collect(now: datetime) -> list[Item]:
    feeds = json.loads(Path(__file__).with_name("feeds.json").read_text(encoding="utf-8"))
    with ThreadPoolExecutor(8) as pool:
        return recent([item for items in pool.map(_fetch, feeds) for item in items], now)
