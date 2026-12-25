# Store listing: WhoStarts (free)

Package: `com.lostak.whostarts`
Play Console path: **Grow users > Store presence > Main store listing**

Each box below is ready to copy and paste. Character counts are checked against Play's limits.

## App name (30 max)

```
WhoStarts: Pool Game Tracker
```

## Short description (80 max)

```
Track pool wins, races, tournaments and who breaks next for your whole crew.
```

## Full description (4,000 max)

```
Who won last game? Who's on solids? Who breaks? WhoStarts settles it, right at the table.

WhoStarts is a pool scoreboard built for the bar, the basement and league night. Set up your regular matchups once, then record every game with a single tap. No sign-up, no internet, no fuss.

TRACK EVERY RIVALRY
• One-on-one, doubles, or up to 8 teams in a single matchup
• Name your teams ("The Sharks") or just use player names, and give each a color
• Tap the winner, confirm, and feel a buzz (a double one for a big result)
• "Bo won · ends Ann's 4-game run": the result bar calls out runs, lead changes and milestones
• Mis-tapped? Undo it, or fix any past game in History
• Archive old matchups to tidy up without losing a single game

SETTLE THE BREAK
• Flip the 3D coin head-to-head, or spin the wheel for a crowd (tiebreakers never count as a game)
• Every card says who breaks next under your house rule: winner breaks, loser breaks or take turns
• Rematch starts the next game with the right person breaking
• Home-screen widget: who breaks next and the score, with a button to record each win (and Undo)
• Break stats show whether breaking really pays off at your table

RACES
• Play a set: race to 3, 5, 7 or any length up to 25
• Handicap races: give a newer player a head start (race to 5 against 3), or let the skill ratings work out a fair race
• The card keeps the score, calls "on the hill" and "hill-hill", and crowns the winner
• Full-screen scoreboard to stand beside the table: huge numbers, tap a side to log the win, with a shot clock
• Races won count on the leaderboard and player cards

TOURNAMENTS
• Knockout for 3 to 16 players (the top seeds get byes) or a round robin where everyone plays everyone
• Seed by skill rating or a random draw; every match is a race (or a single game), handicapped by rating if you like
• The bracket shows who's on the table and who plays next, moves winners on by itself and crowns the champion
• Every match counts on the leaderboard, ratings and rivalries; titles won show on player cards, rivalries and the year in review
• Share the final bracket and champion with the group chat

KNOW WHO'S REALLY ON TOP
• Player leaderboard across every matchup, for all time, this month or this year
• Player cards: current run, last 10 games, record against each opponent and partner
• Rivalries: tap an opponent for the two of you head-to-head: who leads, who's on a run, the last 10 games, best runs and how you each do on your own break
• Highlights like best run, heating up or cooling off, and your easiest and toughest opponent
• Tonight card: the night's games, leader and everyone's record at a glance
• Night recap the morning after: the MVP, the best run and the races, ready to share
• Win share, streaks, momentum chart and a full timestamped history for each matchup

SHARE AND BACK UP
• Share the standings or tonight's results as text to the group chat
• Back up everything to a file you choose (Downloads, Drive, an SD card)
• Restore on a new phone, or merge a backup into this one: it adds only the games you don't have yet, shows you what's coming first, and you can undo

SOLIDS OR STRIPES
• Tap the chip on each matchup to mark who's on solids and who's on stripes, so nobody "forgets" mid-rack

WORKS FOR EVERYONE
• Full TalkBack support: results, charts and stats are read out in plain sentences

PRIVATE BY DESIGN
• Everything stays on your phone
• No account, no tracking, no internet permission: works with no signal in the back of the bar

Rack 'em up.
```

## Graphics

| Asset | File | Play spec |
|---|---|---|
| App icon | `launch/graphics/icon-512.png` | 512 x 512 PNG |
| Feature graphic | `launch/graphics/feature-graphic-free.png` | 1024 x 500 PNG |
| Phone screenshots | `launch/graphics/phone-framed/1..9` | 1080 x 1920, upload in order 1 to 9 |
| 7-inch tablet screenshots | `store/screenshots/tablet-7in/1..9` | 1206 x 2144 |
| 10-inch tablet screenshots | `store/screenshots/tablet-10in/1..9` | 2640 x 1485 |

Phone screenshot captions (baked into the framed images):

1. Matchups list: "Every rivalry, one tap away"
2. History dialog: "See who's really on top"
3. Coin flip: "Settle the break with a coin flip"
4. Wheel spin: "A whole crew? Spin the wheel"
5. Night recap: "Last night's MVP, in one card"
6. Player card: "Every player's highlights"
7. Rivalry: "Settle the rivalry"
8. Light theme: "Light or dark, your call"
9. Tournament bracket: "Knockout night? Run the bracket"

Unframed phone shots are in `store/screenshots/phone/` if you'd rather use those. To re-render the graphics after a UI change, run `python3 tools/make_store_graphics.py`.

## Store settings

Play Console path: **Grow users > Store presence > Store settings**

- **App or game:** App
- **Category:** Sports
- **Tags:** pick up to 5 from Play's list. Best fits to look for: sports scoreboard or score keeping, billiards or pool, sports tracking, tournaments.
- **Email:** the address you want shown publicly on the listing (required)
- **Website:** `https://lostak.github.io/WhoStarts/` (optional, works once GitHub Pages is on)
- **Phone:** leave blank
