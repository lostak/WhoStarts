# WhoStarts (Android)

A simple Android app to track who won the last game of pool.

## Features
- Scrollable list of matchups (e.g. "Alice vs Bob" or "Alice & Carl vs Bob & Dana")
- Add a new matchup by entering comma-separated player names for each team
- A switch on each matchup row marks who won the last game
- Tap "History" on a matchup to see every past result and the overall win count
- Mis-tapped a result? Hit **Undo** on the "X won" bar that pops up right after saving
- Each card shows the current winning streak ("3 in a row"), and History shows every team's best streak and win share (percentages always add up to 100)
- Screen-reader friendly History: TalkBack reads "Recent form" as one sentence ("Last 5 games, oldest first: Ann, Bo 3 times, Ann") and announces the win-share bar; teams that start with the same letter get two-letter badges ("Al" / "Ad") so recent form never relies on colour alone
- The History charts speak too: TalkBack reads the Momentum chart as "Ann ahead by 2. Biggest leads: Ann by 3 at game 5, Bo by 1 at game 1" and the Cumulative wins chart as "Ann 5, Bo 2, Cy 2. Ann has led since game 6"; section titles are headings so you can jump between them
- Record results with TalkBack or Switch Access: each team on the "who won" tile is a button that reads its state ("Ann, Won the last 3 games, double-tap to pick as winner"), then confirm with the "Ann won" button

## How data is stored
Everything is saved locally on-device using SharedPreferences (JSON), so it
persists between app launches. No account or internet connection needed.

## How to build it
This is a standard Gradle-based Android Studio project.

1. Install [Android Studio](https://developer.android.com/studio) (this also
   installs the Android SDK and Gradle).
2. Unzip this project.
3. Open Android Studio → **File > Open** → select the unzipped `PoolTracker` folder.
4. Let Gradle sync (first sync downloads dependencies, needs internet).
5. Plug in an Android phone (with USB debugging on) or start an emulator.
6. Click the green **Run ▶** button.

To produce an installable APK without a phone plugged in:
**Build > Build Bundle(s) / APK(s) > Build APK(s)**, then find the `.apk`
under `app/build/outputs/apk/debug/` and transfer it to a phone to install
(you'll need to allow "install from unknown sources" if not using the Play Store).

## Project structure
- `MainActivity.kt` — the whole UI (Jetpack Compose): matchup list, add-matchup
  dialog, history dialog, and the win-toggle switch.
- `Models.kt` — `Matchup`, `Team` and `GameResult` data classes, plus the plain-Kotlin stats (streaks, win percentages, undo) covered by the JVM unit tests in `app/src/test`.
- `Storage.kt` — saves/loads matchups as JSON in SharedPreferences.
- `PoolViewModel.kt` — holds app state and talks to `Storage`.

## Extending it later
- Swap `Storage` for a Room database if the list grows large.
- Add editing of existing matchups (currently: delete and re-add).
- Add a stats screen aggregating wins across all matchups.

## Launching on Google Play
See [`launch/README.md`](launch/README.md) for the store listings, Data safety and content rating answers, graphics, and the release checklist. The privacy policy lives in `docs/privacy.html` (served by GitHub Pages) and `PRIVACY.md`.
