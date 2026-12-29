import json
import re
from datetime import date, timedelta

import pytest

from pipeline import models, prices

DAY = date(2027, 1, 5)
RULES = {"plus": {"price": "₹1,999", "url": "https://a.com", "find": r"Plus (₹ ?[\d,]+)"}}
MAKERS = {"openai": {"maker": "OpenAI", "plans_checked": "2026-12-29", "models": [
    {"match": "A$", "access": "paid", "cost": "Plus, {plus} a month", "cost_note": "At {plus}."}, {"match": "B$", "cost": "Free"}]}}


def run(page, state=None, day=DAY):
    def get(url):
        if page is None:
            raise OSError("down")
        return page
    return prices.check(RULES, state or {}, "2026-12-29", day, get)


def test_an_unchanged_price_gets_a_new_date():
    assert run("Plus ₹ 1,999 a month")["plus"] == {"base": "₹1,999", "price": "₹1,999", "checked": "2027-01-05"}


@pytest.mark.parametrize("page", [None, "", "Plus is great"])
def test_a_page_that_cannot_be_read_changes_nothing(page):
    assert run(page)["plus"] == {"base": "₹1,999", "price": "₹1,999", "checked": "2026-12-29"}


def test_a_new_price_counts_on_the_second_day():
    first = run("Plus ₹2,199")
    assert first["plus"]["price"] == "₹1,999"
    assert run("Plus ₹2,199", first)["plus"]["price"] == "₹1,999", "the second run of the same night isn't a second day"
    second = run("Plus ₹2,199", first, DAY + timedelta(days=1))["plus"]
    assert (second["price"], second["was"], second["changed"]) == ("₹2,199", "₹1,999", "2027-01-06") and "seen" not in second


def test_a_one_day_offer_is_forgotten():
    assert "seen" not in run("Plus ₹1,999", run("Plus ₹1,499"), DAY + timedelta(days=1))["plus"]


def test_a_price_that_doubled_is_flagged_but_not_shown():
    state = run("Plus ₹19,900")
    state = run("Plus ₹19,900", state, DAY + timedelta(days=1))
    rule = prices.apply(MAKERS, state, DAY + timedelta(days=1))["openai"]["models"][0]
    assert rule["cost"] == "Plus, ₹1,999 a month" and rule["price_unsure"]


def test_a_correction_by_hand_wins():
    state = {"plus": {"base": "₹1,499", "price": "₹1,599", "was": "₹1,499", "changed": "2027-01-01", "checked": "2027-01-04"}}
    assert run(None, state)["plus"] == {"base": "₹1,999", "price": "₹1,999", "checked": "2026-12-29"}


def test_the_app_is_told_what_changed_for_a_month():
    state = {"plus": {"base": "₹1,999", "price": "₹2,199", "was": "₹1,999", "changed": "2027-01-05", "checked": "2027-02-10"}}
    rule = prices.apply(MAKERS, state, DAY)["openai"]["models"][0]
    assert rule["cost"] == "Plus, ₹2,199 a month" and rule["cost_note"] == "At ₹2,199." and rule["price_was"] == "₹1,999"
    assert "price_was" not in prices.apply(MAKERS, state, DAY + timedelta(days=31))["openai"]["models"][0]


def test_a_price_nobody_could_check_for_two_weeks_is_flagged():
    state = run(None)
    assert "price_unsure" not in prices.apply(MAKERS, state, DAY)["openai"]["models"][0]
    assert prices.apply(MAKERS, state, date(2027, 1, 13))["openai"]["models"][0]["price_unsure"]


def test_the_guide_is_rebuilt_only_when_a_price_changes():
    same, later = run("Plus ₹1,999"), run("Plus ₹1,999", day=DAY + timedelta(days=1))
    assert models.digest(prices.apply(MAKERS, same, DAY)) == models.digest(prices.apply(MAKERS, later, DAY))
    later["plus"]["price"] = "₹2,199"
    assert models.digest(prices.apply(MAKERS, same, DAY)) != models.digest(prices.apply(MAKERS, later, DAY))


def test_every_price_in_the_real_files_has_a_working_rule():
    rules = json.loads(prices.RULES.read_text(encoding="utf-8"))
    makers = json.loads(prices.RULES.with_name("makers.json").read_text(encoding="utf-8"))
    used = set(re.findall(r"\{([\w-]+)\}", json.dumps(makers)))
    assert used == set(rules)
    assert all(prices.tidy(r["price"]) == r["price"] and re.compile(r["find"]).groups == 1 for r in rules.values())
