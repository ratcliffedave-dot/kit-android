# iPhone trial (28 Dec 2026)

Answers one question: can the BlueLiner Android apps be built for iPhone from the same code? Trial only, not a release.

- `build.gradle.kts` takes Kit's core, its core tests and 9 app files from the Android folders and builds them for iPhone with Compose Multiplatform. None of those files is changed or copied into git.
- `src/standins/` answers the few Android and Java names those files use (dates, sharing, links, date picker).
- `src/app/` holds the iPhone versions of saving, settings and the start-up screen.
- Not in the trial: menu, backup, reminders, app lock, donations, file import.
- `.github/workflows/ios-trial.yml` runs the core tests on an iPhone simulator, starts the app, takes pictures and measures the size.
