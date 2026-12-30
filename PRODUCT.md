# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Stack
delegated: native Kotlin with Jetpack Compose, because Parth asked for an Android app and chose Compose skills.

## Users
Parth and friends first, installed directly. Later, anyone. They open the app in the morning to catch up on important tech news, and now and then to check which AI model to use for a task.

## Product Purpose
Every night an AI reads tech news sources and picks what matters. The app shows that edition at the time the reader chose. It also keeps a list of the top AI models per task, with paid and free options, and lets readers save stories.

## Positioning
One finite morning edition at the reader's own time, not an endless feed, plus an AI model guide that updates itself.

## Capabilities and Constraints
- Two tabs: News and AI Models. Saved opens from an icon in the top bar.
- The last 14 editions can be read again, including days the phone was off.
- Stories on the reader's favourite topics come first, also in the morning notification.
- 10 to 15 stories per edition, each with a short summary and a link to its source.
- A story readers already got in the last 5 editions is left out, unless something major and new happened. The headline then says what is new.
- Search covers the last 14 editions and saved stories. It works offline.
- AI Models show how each listed model moved since a ranking at least a week older.
- A home screen widget shows the latest edition's headlines from the reader's time.
- Each story can be listened to. An AI voice records it overnight, and the app says so. Saved stories keep their recording.
- AI Models refresh weekly and show a "last checked" date.
- One recording a night reads only the headlines. The floating Listen now button plays it.
- Readers can follow companies and products. Their stories come first, and a separate alert at the reader's time says which names are in the news.
- Each story can explain its technical words in plain language. AI writes the meanings at night from general knowledge, not from the sources, so they never cover the news itself. Saved stories keep them.
- Any two listed AI models can be compared by cost, what each is best at, and rank for every use.
- Prices are rechecked every night on the makers' own pages. A new price is shown once it was seen on two days. Which plan includes which model is still checked by hand.
- In the evening the job looks once more, and adds up to 4 stories to that day's edition only if something is big enough for a newspaper's front page and at least two publications report it. Most days get none. One alert follows, never after 10 PM and not if the reader already saw it.
- Every Sunday a recap retells the week's 5 to 7 biggest stories from editions already published, with no new sources. A week with fewer than 3 editions gets none. The model rankings refresh on Sundays too, so the recap and the AI Models tab agree.
- The voice is Aiden from Qwen3-TTS, a free open model that runs on GitHub, so it has no daily limit.
- The AI is a free Gemini model that reads a fixed list of news feeds. It does not search the whole web.
- Saved stories stay on the phone and work offline.
- An account is optional. Signing in with Google keeps settings and saved stories the same on every phone. The app does everything else without one. Signing in, signing out or deleting the account never removes what is on the phone.
- One settings page holds the news time, alerts, follows, appearance, listening speed, account and privacy.
- Inferred: summaries are original wording. Article text and photos are not copied.
- The app is called TechDawn, written with a capital D. Parth chose the name and the sunrise icon on 2026-12-30. The package name and the repository keep the old name, so updates and links keep working.

## Evidence on Hand
- Live feeds from major tech publications.
- Model rankings from the Arena leaderboard dataset (CC BY 4.0, credit required).
- No logo, testimonials or usage numbers exist. Do not invent them.

## Product Principles
- Every story and every ranking links to where it came from.
- An edition has an end.
- The reader sets the time.
- Say plainly when something is old, missing or could not be checked.

## Accessibility & Inclusion
Inferred: TalkBack labels, 48 dp touch targets, readable at large font sizes, light and dark themes.
