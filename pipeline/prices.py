"""Rechecks the prices in the AI model guide against the makers' own pages, every night.

prices.json holds each price as a person last confirmed it, the page that shows it, and the words around it there.
What the pages said since then is kept in public/v1/prices.json. Only prices are checked here: which plan includes
which model is still confirmed by hand, on the "plans_checked" date in makers.json."""
import html
import json
import re
import sys
import urllib.request
from copy import deepcopy
from datetime import date, timedelta
from pathlib import Path

RULES = Path(__file__).with_name("prices.json")
SHOW_CHANGE = timedelta(days=30)  # how long the app says what the price was before
UNSURE_AFTER = timedelta(days=14)  # without a successful check


def page_text(url: str) -> str:
    request = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (compatible; price-check/1.0)", "Accept-Language": "en"})
    with urllib.request.urlopen(request, timeout=30) as response:
        page = response.read().decode("utf-8", "replace")
    page = re.sub(r"(?s)<(script|style)\b.*?</\1>", " ", page)
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", page)))


def tidy(price: str) -> str:
    return re.sub(r"\s", "", price).replace("USD", "$").rstrip(".,")


def amount(price: str) -> float:
    return float(re.sub(r"[^\d.]", "", price))


def check(rules: dict, state: dict, checked_by_hand: str, today: date, get=page_text) -> dict:
    """The new state of every price. A page that can't be read, or has other wording, changes nothing."""
    pages, result = {}, {}
    for name, rule in rules.items():
        now = dict(state.get(name, {}))
        if now.get("base") != rule["price"]:  # new, or a person has just corrected it
            now = {"base": rule["price"], "price": rule["price"], "checked": checked_by_hand}
        result[name] = now
        if rule["url"] not in pages:
            try:
                pages[rule["url"]] = get(rule["url"])
            except (OSError, ValueError) as error:
                print(f"{rule['url']}: {type(error).__name__}: {error}", file=sys.stderr)
                pages[rule["url"]] = ""
        match = re.search(rule["find"], pages[rule["url"]])
        if not match:
            print(f"{name}: no price found", file=sys.stderr)
            continue
        found = tidy(match[1])
        if found == now["price"]:
            now["checked"] = today.isoformat()
            now.pop("seen", None)
        elif now.get("seen", {}).get("price") != found:
            # Wait for a second day, because a page can show a short offer or a mistake.
            print(f"{name}: {now['price']} may now be {found}", file=sys.stderr)
            now["seen"] = {"price": found, "date": today.isoformat()}
        elif now["seen"]["date"] < today.isoformat() and 0.5 <= amount(found) / amount(now["price"]) <= 2:
            print(f"{name}: changed from {now['price']} to {found}")
            now |= {"was": now["price"], "price": found, "changed": today.isoformat(), "checked": today.isoformat()}
            del now["seen"]
        # A price that halved or doubled stays "seen" until a person looks, because the page may mean another plan.
    return result


def facts(entry: dict, today: date) -> dict:
    """What the app says about one price."""
    said = {"price_checked": entry["checked"]}
    if "changed" in entry and today - date.fromisoformat(entry["changed"]) <= SHOW_CHANGE:
        said |= {"price_was": entry["was"], "price_changed": entry["changed"]}
    odd = "seen" in entry and date.fromisoformat(entry["seen"]["date"]) < today
    if odd or today - date.fromisoformat(entry["checked"]) > UNSURE_AFTER:
        said["price_unsure"] = True
    return said


def apply(makers: dict, state: dict, today: date) -> dict:
    """makers.json with the current prices filled in where it says {chatgpt-plus} and so on."""
    makers = deepcopy(makers)
    for rule in (r for maker in makers.values() for r in maker.get("models", [])):
        used = re.search(r"\{([\w-]+)\}", rule.get("cost", ""))
        for key in ("cost", "cost_note"):
            if key in rule:
                rule[key] = re.sub(r"\{([\w-]+)\}", lambda m: state[m[1]]["price"], rule[key])
        if used:
            rule |= facts(state[used[1]], today)
    return makers


def hand_checked(makers: dict) -> str:
    """The oldest date on which a person checked a maker's plans."""
    return min(m["plans_checked"] for m in makers.values() if "plans_checked" in m)


def update(makers: dict, path: Path, today: date, save, get=page_text) -> dict:
    """Checks every price once a day, remembers the result in [path], and returns makers with prices filled in."""
    kept = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    rules = json.loads(RULES.read_text(encoding="utf-8"))
    state = check(rules, kept.get("prices", {}), hand_checked(makers), today, get)
    save(path, {"schema": 1, "prices": state})
    return apply(makers, state, today)
