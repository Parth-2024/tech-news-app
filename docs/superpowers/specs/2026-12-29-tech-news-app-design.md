# Tech News app: design

Approved by Parth on 2026-12-29: friends first and everyone later, a free Gemini model, a public GitHub repository.

## Why
Parth wants the day's important tech news ready each morning without hunting for it, and a current answer to "which AI should I use for this?"

## Goals
1. A nightly edition of 10 to 15 stories, shown at a time the user sets.
2. Top AI models per field, with paid and free options, refreshed weekly.
3. Save a story, and read saved stories offline.

**Not goals:** accounts, comments, live or breaking news, iOS, reading full articles inside the app.

**Would count as failure:** an invented story or ranking, a story without a working source link, or the AI key ending up in the app or the repository.

## Approaches
- **Scheduled GitHub job that publishes a file (chosen).** Free on a public repository. One AI run serves everyone, and the key stays in GitHub's secrets. The start time can drift, and GitHub pauses schedules after 60 days without repository activity.
- **AI on each phone.** No server, but the key would ship in the app and usage would grow with every user.
- **Own server.** Exact timing, but costs money and needs upkeep.

## Nightly job (Python, `pipeline/`)
1. Fetch the feeds in `pipeline/feeds.json`. One failing feed never stops the run.
2. Keep items from the last 36 hours, drop duplicates, and drop stories used in the last 7 editions.
3. Send titles and short feed descriptions to Gemini with a fixed output format. It returns item ids, a headline, a 2 to 3 sentence summary, "why it matters" and a topic. Feed text is treated as data, never instructions.
4. Check the answer: every id must be one we sent. Links, source names and dates come from the feed, never from the AI.
5. Write `public/v1/news.json`. If fewer than 5 stories pass, keep yesterday's file and fail the run so it is visible.

It runs at 02:17 India time, with a second try at 04:17 that does nothing if the edition already exists. Nights with failures leave the last good edition in place, and the app shows its date.

## AI Models (weekly, same job)
- Rankings come from Arena's open dataset (CC BY 4.0), so the AI never decides who is on top. The AI only writes the one-line reason, from the ranking rows it is given.
- Fields: daily use, coding, building projects, web research, documents, image creation, image editing, video creation.
- Voice has no ranking in this dataset, so it waits until there is a source we may republish.
- Each field shows the top 3 overall and the best open-weight model. A hand-checked file, `pipeline/makers.json`, maps each company to its app, whether it has a free plan, and the page that says so, with the date checked.
- Every field shows the ranking date and a link to Arena.
- Ruled out: Artificial Analysis' free data (no redistribution) and Gemini's Google Search grounding (results may not be stored or shown to others).

## Changes Parth asked for on 2026-12-29
- News cards show a photo and the headline only. Tapping one opens a scrollable page with the full summary and links to every source.
- The job merges feed items about one event and writes up to four paragraphs from what the feeds say. It doesn't send article pages to the AI.
- Only a photo's address is published. Phones load it from the publisher, with credit. Saving a story keeps its photo on that phone.
- BBC News and The Guardian were removed as sources, because their robots.txt files refuse AI use.

- Costs come from `pipeline/makers.json`, checked by hand on each company's own price page. Each rule names the models it covers. A model without a rule shows "Price not confirmed", so a new model never gets an old price. Changing the file rebuilds the guide the next time the job runs.
- Each use has a Paid and a Free tab, with a model in only one. Free means an app's free plan is known to include it. Paid means a paid plan is needed, or it is sold in paid plans and free use isn't promised. Unconfirmed models are in neither list.
- The app reads `public/v1/app.json` and offers a newer version. It only opens links to this repository's releases, and Android only installs an update signed with the same key.

## App
- Kotlin, Compose, Material 3, MVVM, Hilt, Room, DataStore, WorkManager. Minimum Android 8 (API 26).
- Overnight work downloads the edition. The app reveals it once the chosen time has passed, worked out from the clock, so opening the app is always right even when an alarm is late.
- Default time 7:00. Notification at that time if allowed. "Alarms & reminders" is optional and explained when the user picks a time. Without it the alarm is approximate.
- Alarms are set again after a restart, a time zone change or an app update.
- If the edition has not arrived by the chosen time, show the previous one with its date and fetch again.
- States for every screen: first run, loading, offline, old edition, nothing saved.
- Only `https` links open, in the browser.

## Ownership and privacy
The app has no accounts, analytics or keys. The repository holds code and the published files.

## Left to the builder
Module layout, exact library versions, and the feed list, within each feed's terms.

## Before opening it to everyone
Recheck feed terms, Gemini's free-tier terms and limits, and Play Store rules.
