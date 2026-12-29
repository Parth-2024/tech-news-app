# Tech News

An Android app with one short tech news edition each morning and a weekly guide to the top AI models.

- `pipeline/` picks the news and refreshes the model guide. GitHub Actions runs it every night.
- `public/v1/` holds the files the app reads.
- `docs/` has the design and the plan.

Run the tests with `python -m pytest tests`. `python -m pipeline.news` needs a free `GEMINI_API_KEY`.

Model rankings come from the [Arena leaderboard dataset](https://huggingface.co/datasets/lmarena-ai/leaderboard-dataset) (CC BY 4.0).

## Building the app
Needs JDK 17 or newer and Android SDK 36. Run `./gradlew :app:testDebugUnitTest :app:assembleRelease`. The release build is signed with the key in `tech-news-signing` in your home folder, which is never committed. Without that folder the release APK is unsigned.

## Releasing a version
Raise `versionCode` and `versionName`, build the release, copy the signed APK to `release/tech-news.apk`, and describe the change in `release/version.json`. Pushing them publishes the download, and then tells the installed apps about it.
