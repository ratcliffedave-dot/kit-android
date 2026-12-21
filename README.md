# BlueLiner Kit

Packing lists and repeat checklists for Android, with military-style checks made for everyday trips.
No account, no ads, no subscription, works offline, and your lists stay on the phone. Free, with
optional donations.

- `core/` plain Kotlin: trips built from saved lists, conditions, activities and people; quantities
  (per night, washing day); packing views and bag weights; before-you-go jobs; the door check;
  lists that learn (review, suggestions, versions); paste-a-list parsing; repeat checklists;
  backup, CSV and LighterPack import. Tested with `./gradlew -PcoreOnly=true :core:test`.
- `app/` the Android app (Jetpack Compose).
- `docs/spec.md` what version 0.1 covers, from the agreed design.

## Licence and name

The source code is licensed under the GNU General Public License v3.0 (see `LICENSE`).
The names "BlueLiner" and "BlueLiner Kit", the BlueLiner logo and the app icons are **not**
covered by that licence and may not be used for other apps or forks.

## Feedback

In the app: Menu > Report a problem or suggest an idea. Or email BlueLiner.apps@protonmail.com.
We use your feedback to improve our service.
