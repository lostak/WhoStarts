# WhoStarts (Android)

A simple Android app to track who won the last game of pool.

## Features
- Scrollable list of matchups (e.g. "Alice vs Bob" or "Alice & Carl vs Bob & Dana")
- Add a new matchup by entering comma-separated player names for each team
- A switch on each matchup row marks who won the last game
- Tap "History" on a matchup to see every past result and the overall win count. Chips at the top switch History between **All time**, **This month** and **This year** ("December 2026 · 5 of 40 games"): the win counts, win share, best streaks, chart, Recent form and Full history all follow, and TalkBack names the period ("Win share in December 2026: Ann 40%, Bo 60%"). A month with no games says so and points back to All time
- Mis-tapped a result? Hit **Undo** on the "X won" bar that pops up right after saving
- **Result callouts**: that bar also says when a game was a big one: "Bo won · ends Ann's 4-game run", "Ann won · takes the lead · 3 in a row", "Ann won · draws level from 3 down", "Bo won · 50 games played · 25th win". Swapping the lead every other game stays quiet, and TalkBack announces the bar
- The home screen opens with the matchups you played most recently at the top, and a brand-new matchup goes straight to the top. The order is set when the app opens (or you add or remove a matchup), so cards don't jump around mid-game
- First run: the empty home screen has an "Add your first matchup" button
- **Who breaks next**: every card shows "Bo breaks next" in Bo's colour, under the table's house rule. Tap the rule beside it to pick **Winner breaks**, **Loser breaks** (head-to-head) or **Take turns**. The coin flip (or wheel) before the first game is remembered, so the card says "Ann breaks first", and taking turns counts on from whoever won the toss. The toss stays with that team even if you remove another team in settings. Under loser breaks or taking turns, the "X won" bar adds who breaks next ("Bo won · Ann breaks next"). TalkBack reads the pill as "Next break: Ann. House rule: loser breaks"
- Each card shows the current winning streak ("3 in a row"), and History shows every team's best streak and win share (percentages always add up to 100)
- Screen-reader friendly History: TalkBack reads "Recent form" as one sentence ("Last 5 games, oldest first: Ann, Bo 3 times, Ann") and announces the win-share bar; teams that start with the same letter get two-letter badges ("Al" / "Ad") so recent form never relies on colour alone
- The History charts speak too: TalkBack reads the Momentum chart as "Ann ahead by 2. Biggest leads: Ann by 3 at game 5, Bo by 1 at game 1" and the Cumulative wins chart as "Ann 5, Bo 2, Cy 2. Ann has led since game 6"; section titles are headings so you can jump between them
- Fix an older mistake any time: in History, tap a game under "Full history" to change who won or delete it; win counts, streaks and charts update straight away
- **Player leaderboard** (star in the top bar): every player's wins, losses and win rate across all matchups, best first. Chips at the top switch between **All time**, **This month** and **This year** ("December 2026 · 23 games"); a month or year lists only the people who played in it, and the head-to-head cards follow the same period. Doubles wins count for both partners, names match regardless of capitalisation, and TalkBack reads each row as "1st, Ann: 12 wins, 8 losses, 60 percent, across 3 matchups"
- Record results with TalkBack or Switch Access: each team on the "who won" tile is a button that reads its state ("Ann, Won the last 3 games, double-tap to pick as winner"), then confirm with the "Ann won" button
- **Tonight card**: while you're playing, the top of the home screen sums up the session across every matchup: "Tonight · 7 games", "Ann leads with 4 wins" and everyone's won–lost ("Ann 4–2", "Bo 2–3"). A break of over 3 hours starts a new session, and the card hides 6 hours after the last game. Tap it for a leaderboard of just tonight's games
- **Head-to-head player cards**: tap anyone on the leaderboard to see their current run ("Won the last 3 games"), a W/L strip of their last 10 games across all matchups, their record against each opponent ("vs Bo 4–2", with three-way games someone else won shown separately) and with each doubles partner. TalkBack reads each line in full ("Against Bo: 4 wins, 2 losses")
- **Player highlights**: each player card opens with what's worth knowing at a glance: their **Best run** across every matchup ("6 in a row · still going"), whether they're **Heating up** or **Cooling off** ("8 of last 10 · 50% before", once they've played 20 games and the last 10 differ by 15 points or more), their **Favourite** and **Toughest opponent** ("Bo · 6–1") and **Best partner**. Opponent and partner highlights need at least 3 games and two or more people to choose between, and follow the leaderboard's period. TalkBack reads each tile as a sentence ("Toughest opponent: Cy, 1 win, 4 losses")
- **Rematch**: the "X won" bar has a **Rematch** button next to Undo. One tap starts the next game of that matchup with the right person breaking under the house rule: the card's pill turns into "Game 9 · Bo's break", solids/stripes is cleared for the open table, and the bar confirms "Game 9 · Bo breaks · open table". Saving the next result ends the game (Undo brings it back), and an abandoned game stops showing after 6 hours. TalkBack reads the button as "Rematch: start game 9, Bo breaks"
- **Races (first to N)**: tap **Race** on a card (or long-press it) to play a set: pick a race to 3, 5, 7, 9 or anything from 2 to 25. Only games from then on count. The card shows the score in each team's colour with where it stands ("Race to 5 · Ann on the hill", "Hill-hill · next game takes it"), the "X won" bar gives the score from the leader's side ("Bo won · Bo on the hill · 4–1 in the race to 5"), and the deciding game says "Ann wins the race to 5 · 5–3" with a double buzz. The card then shows the result with **Race again** until the next game. The score is worked out from the games themselves, so Undo, fixing a past winner or deleting a game keeps it right (undoing the deciding game reopens the race). Stop a race with the × on its strip (with Undo); its games stay. History has a **Races** section: races won by each team and the latest results, following the period chips. Races count on the **leaderboard** too ("Races won 2 of 3" under each player who's finished one, with doubles races counting for both partners), each player card gets a **Races won** highlight ("3 of 4 · last 2 straight"), and the **Tonight card** names the night's race ("Ann won the race to 5 · 5–3") or tallies several ("3 races · Ann 2, Bo 1"). This month / This year and Tonight only count races played entirely inside them; a race set up just before the first game still counts. TalkBack reads the strip as "Race to 5. Ann 4, Bo 1. Ann needs 1 more, Bo needs 4. Ann on the hill"
- **Long-press a matchup card** for quick actions: Rematch (or "Start game 1 · Ann breaks" after the coin toss, or the coin flip itself before it), Start a race (or stop the one being played), History, Matchup settings and Archive. TalkBack users get Rematch, Start a race (or Stop race) and Archive as actions on the matchup's title
- **Archive** a matchup you're done with (long-press, or Matchup settings > Archive matchup) to tidy the home screen without losing anything: its games stay on the leaderboard, Tonight card and player cards. "Archived (3)" under the list opens the archive, most recently played first ("40 games · last played 3 Mar 2026"), with History and Restore for each. Archiving has Undo too
- **The break**: every result now remembers who broke (the team the card said would break), and History has a section on whether breaking pays off at your table: "Breaker won 14 of 22 · 64%", a meter against an even share (50% head-to-head, 33% three ways), a verdict once there are 6 games ("Breaking pays off", "No real edge from the break", "Breaking doesn't help here") and each team's record on its own break and the other's ("Own break 8–3 · Bo's break 3–8"). It follows the period chips, Full history shows "Ann won · Bo broke", and tapping a game lets you fix who broke (or pick "Not sure"). Games saved before this update don't say who broke, so the stats start from your next game. TalkBack reads the section as one summary
- **On the break** highlight: once someone has broken 5 times, their player card shows how they do on their own break across every matchup ("7–3 · 70%"); doubles breaks count for both partners
- **Back up and restore**: More options > **Back up to a file** saves every matchup (archived ones too) with its whole history, races, colours and house rule as a dated file ("WhoStarts backup 2026-12-14.json") wherever you pick: Downloads, Drive, an SD card. **Restore from a backup** on a new phone (or after a reinstall) shows what the file holds before anything changes ("4 matchups · 120 games", "Backed up 14 Dec 2026 · last game 12 Dec 2026", the matchups it names) and what it will replace on this phone, then offers Undo. If this phone already has games, you choose **Merge into this phone** (the default) or **Replace everything**. Merging adds only what the phone doesn't have: the same matchup copied across, or the same teams set up on both phones (players in any order or case), gets just its missing games and races in time order; anything else comes in as a new matchup. Nothing already here is changed or removed, a game saved with a different winner on each phone keeps this phone's result, and merging the same file twice adds nothing. The dialog previews it first ("Adds 1 matchup and 37 games", "Cy vs Ed · new · 12 games", "Ann vs Bo · +25 games", "40 games are already here, so skipped"), and the "Merged 1 matchup · 37 games" bar has Undo. Backups also carry the **Vibrate on results** setting: Replace brings it across, Merge keeps this phone's (older backups without it leave it alone). Files that aren't backups, are empty, or come from a newer version of the app are refused with a plain reason. No storage permission: it uses Android's file picker
- **Share the standings**: the leaderboard has a **Share** button that sends the table as text to the group chat, for any period ("WhoStarts · Player leaderboard / December 2026 · 23 games / 1. Ann · 12–8 · 60% · races 2 of 3"). Opened from the Tonight card it shares the night instead: the headline, the race result and everyone's record
- **Home-screen widget**: add WhoStarts to your home screen (More options > **Add home-screen widget**, or the launcher's widget list) to see the matchup on the table without opening the app: who breaks next in their colour ("Bo breaks next", or "Game 9 · Bo's break" during a rematch), the record and any run ("Ann 12 · Bo 8 · Bo 3 in a row") or the race score ("Race to 5 · 3–2 · Ann on the hill"), and an "Ann won" / "Bo won" button for each team (up to three) that saves the result straight away, with who broke, just like the card. An **Undo** pill shows for about 15 minutes after a win saved from the widget. By default it follows whichever matchup was played, rematched or raced most recently (archived ones are skipped); when you place it, a **Widget shows** screen lets you keep that (**Latest matchup (follow)**) or pin this widget to one matchup, so two widgets can show two tables (Android 12+ can reopen it by long-pressing the widget). If a pinned matchup is archived or deleted, the widget shows the latest instead and says so ("Pinned matchup archived · showing latest · tap to change"), and tapping it reopens the picker; unarchiving brings the pin back. It refreshes whenever the app saves, and the app picks up widget results when you come back to it. TalkBack reads the whole widget as one summary ("Ann vs Bo. Next break: Bo. House rule: winner breaks. Ann 12 · Bo 8") and each button as "Record a win for Ann"
- **Getting-started tips**: a small card at the top of the home screen teaches one thing at a time: tap who won, the who-breaks pill and house rules, the long-press menu, and the widget (with an **Add widget** button). Each tip goes away by itself once you've done it (recorded a game, changed a rule or played 5 games, started a rematch or race, added the widget), or with its ×; **Hide tips** puts them all away
- **Feel each result**: saving a result gives a confirm buzz, and a double pulse when it's a big one (a run ended, the lead changed, a round number). Turn it off under More options > **Vibrate on results**; it also follows the phone's own touch-feedback setting

## How data is stored
Everything is saved locally on-device using SharedPreferences (JSON), so it
persists between app launches. No account or internet connection needed.
To move to a new phone, use More options > Back up to a file, then Restore
from a backup on the new one. To combine two phones' scores, restore one's
backup on the other and pick Merge into this phone.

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
- `Models.kt` — `Matchup`, `Team` and `GameResult` data classes, plus the plain-Kotlin stats (streaks, win percentages, undo, fixing a past result) covered by the JVM unit tests in `app/src/test`.
- `Leaderboard.kt` — the cross-matchup player standings and their labels, also unit-tested.
- `HeadToHead.kt` — a player's card: record against each opponent and partner, recent form and current run.
- `Highlights.kt` — the player card's highlights: best run, races won, hot/cold trend, favourite and toughest opponent, best partner.
- `Callouts.kt` — what the "X won" bar adds after a result (runs, lead changes, round numbers), how big a result feels (one buzz or two) and the home-screen order.
- `Rematch.kt` — starting the next game (Rematch): who breaks, the "Game 9 · Bo's break" pill while it's under way, and its TalkBack labels.
- `Archive.kt` — archiving matchups off the home screen: the archive's order and row summaries.
- `QuickActions.kt` — the Undo/Rematch bar, the long-press menu on a matchup card and the archive dialog.
- `BreakStats.kt` — the break stats: how often the breaker wins, each team's record on its own break, the verdict, and the "On the break" player highlight.
- `Races.kt` — races (first to N): each race's score worked out from the history, hill / hill-hill, what the card and "X won" bar say, and History's race summary. `RaceViews.kt` draws the race strip, the start-a-race dialog and History's Races section.
- `Breaks.kt` — the house break rule (winner breaks, loser breaks, take turns) and who breaks next.
- `Periods.kt` — the All time / This month / This year filter for the leaderboard and each matchup's History.
- `Session.kt` — finds tonight's session (games with no break over 3 hours) and its headline and standings.
- `Backup.kt` — the backup file (a small header around the saved matchup JSON), reading it back with friendly refusals, and the restore dialog's lines; `BackupViews.kt` holds the file and share-sheet plumbing and the restore dialog.
- `Merge.kt` — merging a backup into what's on the phone: pairing up matchups and teams, adding only missing games and races, and the merge preview's lines.
- `Share.kt` — the text the leaderboard's Share button sends, for a period or tonight's session.
- `Widget.kt` — the home-screen widget's content: which matchup it follows, its headline, score line, "won" buttons, Undo and TalkBack summary, and saving or undoing a result from it. `WhoStartsWidget.kt` is the AppWidgetProvider that draws it (`res/layout/widget_whostarts.xml`) and handles its taps; `WidgetConfigActivity.kt` is its "Widget shows" picker (follow the latest, or pin a matchup; the choice is kept per widget).
- `Tips.kt` — the getting-started tips: which one shows next and when each is done; `TipViews.kt` draws the card.
- `Storage.kt` — saves/loads matchups as JSON in SharedPreferences. Each team has a stable id, so removing a team in settings keeps every other team's results and the coin toss with the right team (older saves are given ids on load).
- `PoolViewModel.kt` — holds app state and talks to `Storage`.

## Extending it later
- Swap `Storage` for a Room database if the list grows large.

## Launching on Google Play
See [`launch/README.md`](launch/README.md) for the store listings, Data safety and content rating answers, graphics, and the release checklist. The privacy policy lives in `docs/privacy.html` (served by GitHub Pages) and `PRIVACY.md`.
