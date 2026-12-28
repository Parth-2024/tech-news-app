# Tech News App Implementation Plan

**Goal:** A nightly news file and weekly model rankings, and an Android app that shows them.
**Architecture:** A Python job on GitHub Actions writes `public/v1/*.json`. The app downloads those files, keeps them in Room, and reveals an edition at the user's time.
**Tech Stack:** Python 3 standard library and pytest; Kotlin, Compose, Hilt, Room, DataStore, WorkManager.
**Spec:** `docs/superpowers/specs/2026-12-29-tech-news-app-design.md`

## Global Constraints
- No AI key in the app, the repository or any log.
- Links, sources and dates come from feeds, never from the AI. `https` only.
- 10 to 15 stories; fewer than 5 valid ones fails the run and keeps the last file.
- Minimum Android API 26. No accounts or analytics.

## Review Focus
- A feed is down, malformed or empty: the run continues with the others.
- The AI returns unknown ids, repeats or numbers that are not in the source: those stories are dropped.
- The phone is offline at reveal time: the last edition shows with its date.
- The user changes the time zone or reveal time after today's reveal: the edition does not vanish.
- Exact alarms are refused: opening the app after the chosen time still shows the edition.

### Task 1: News job
Files: `pipeline/{feeds,gemini,news}.py`, `pipeline/feeds.json`, `tests/test_news.py`.
- `feeds.parse_feed(data: bytes, source: str) -> list[Item]`; `feeds.collect(now) -> list[Item]`
- `gemini.ask_json(system: str, text: str, schema: dict, key: str) -> dict`
- `news.check(answer: dict, items: list[Item]) -> list[dict]`; `news.build(now, items, seen, ask) -> dict`

### Task 2: Models job
Files: `pipeline/models.py`, `pipeline/makers.json`, `tests/test_models.py`.
- `models.top(rows: list[dict]) -> list[dict]`; `models.build(now, fetch) -> dict`

### Task 3: Schedule
File: `.github/workflows/nightly.yml`. Runs both jobs, tests first, commits changed files. Needs the repository and `GEMINI_API_KEY`.

### Task 4: App data layer
Gradle project with build output outside OneDrive. `EditionRepository` (`edition: Flow<Edition?>`, `suspend refresh()`), `SavedRepository`, `ModelsRepository`, `RevealClock.isRevealed(edition: LocalDate, now: ZonedDateTime, time: LocalTime): Boolean`. Unit tests for each, using the job's real output as a fixture.

### Task 5: Overnight download and morning alarm
`DownloadWorker`, `RevealAlarm`, a receiver for restart, time and time zone changes, and the notification.

### Task 6: Screens
Starts once Parth picks a look. News, AI Models, Saved, morning time. Every state in the spec, light and dark, large text, TalkBack.

### Task 7: Check and hand over
Tests, emulator run with screenshots, a signed file for friends to install, install notes.
