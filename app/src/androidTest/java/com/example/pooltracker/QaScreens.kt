package com.example.pooltracker

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.random.Random

/**
 * A quality check, not store art: opens every main screen and dialog with a busy
 * set of games (long names, races, a handicap, tournaments, an archive, a long
 * history) and with an empty first run, in the dark and light themes at 100% and
 * 200% font, and saves a screenshot of each (scrolled through to the end) plus
 * the window's layout, for a person to look over. It also notes how long each
 * screen took to open.
 *
 * Run by .github/workflows/screenshots.yml with suite "qa"; nothing is committed.
 */
@RunWith(AndroidJUnit4::class)
class QaScreens {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val outDir = File(context.getExternalFilesDir(null), "qa").apply { mkdirs() }
    private val log = StringBuilder()

    private fun argb(i: Int) = TeamColorChoices[i % TeamColorChoices.size].let {
        (0xFF shl 24) or ((it.red * 255).toInt() shl 16) or ((it.green * 255).toInt() shl 8) or (it.blue * 255).toInt()
    }

    private val now = System.currentTimeMillis()
    private val minute = 60_000L
    private val hour = 60 * minute
    private val day = 24 * hour

    /** [n] games ending [endsAgo] ms ago, in nights of [perNight] games [gapDays] apart. */
    private fun games(n: Int, teams: Int, seed: Int, endsAgo: Long, perNight: Int = 6, gapDays: Int = 3, bias: Double = 0.55): MutableList<GameResult> {
        val rnd = Random(seed)
        var last = 1
        return (0 until n).map { i ->
            val back = n - 1 - i
            val ts = now - endsAgo - (back / perNight) * gapDays * day - (back % perNight) * 12 * minute
            val w = if (teams == 2) (if (rnd.nextDouble() < bias) 1 else 2) else rnd.nextInt(teams) + 1
            GameResult(ts, w, last).also { last = w }
        }.toMutableList()
    }

    private fun team(vararg players: String, name: String? = null, color: Int) =
        Team(name = name, players = players.toList(), colorArgb = argb(color))

    /** Plays [winners] in [m] at [at], 7 minutes apart. */
    private fun Matchup.play(at: Long, vararg winners: String): Matchup {
        var m = this
        winners.forEachIndexed { i, w -> m = m.withResultRecorded(m.teamOfPlayer(w)!!, at + i * 7 * minute)!!.first }
        return m
    }

    /**
     * The busy phone: a long rivalry (about 900 games over a year and a half), long
     * names in a handicap race, doubles, a three-way, an archived matchup, a finished
     * knockout where Mike beat Dave in the final, and a tournament on the table tonight.
     */
    private fun busy(): Pair<List<Matchup>, List<Tournament>> {
        var mikeDave = Matchup(teams = listOf(team("Mike", color = 1), team("Dave", color = 2)),
            history = games(900, 2, 1, endsAgo = 5 * day, perNight = 5, gapDays = 2), solidsTeam = 1)
        var mikeLuis = Matchup(teams = listOf(team("Mike", color = 1), team("Luis", color = 5)),
            history = games(60, 2, 2, endsAgo = 5 * day, bias = 0.4))
        var long = Matchup(teams = listOf(
            team("Alexandria Montgomery-Wells", color = 3),
            team("Bartholomew Fitzgerald", color = 6)
        ), history = games(40, 2, 3, endsAgo = 5 * day), breakRule = BreakRule.LOSER)
        val doubles = Matchup(teams = listOf(
            team("Jess", "Tony", name = "The Sharks", color = 3),
            team("Sam", "Rico", name = "Corner Pocket Legends", color = 6)
        ), history = games(30, 2, 4, endsAgo = 2 * hour), solidsTeam = 2)
        val threeWay = Matchup(teams = listOf(team("Kev", color = 4), team("Luis", color = 5), team("Andre", color = 8)),
            history = games(45, 3, 5, endsAgo = 3 * hour))
        val archived = Matchup(teams = listOf(team("Old Pete", color = 7), team("Sal", color = 0)),
            history = games(40, 2, 6, endsAgo = 200 * day), archived = true)
        var others = listOf(
            Matchup(teams = listOf(team("Kev", color = 4), team("Jess", color = 3)), history = games(25, 2, 7, endsAgo = 6 * day)),
            Matchup(teams = listOf(team("Andre", color = 8), team("Dave", color = 2)), history = games(25, 2, 8, endsAgo = 6 * day))
        )
        var matchups = listOf(mikeDave, mikeLuis, long, doubles, threeWay, archived) + others

        // Friday Cup, four days ago: Mike and Dave win every match they're in and meet in the final.
        var clock = now - 4 * day
        var cup = newTournament("Friday Cup", TournamentFormat.KNOCKOUT, listOf("Mike", "Dave", "Luis", "Kev", "Andre", "Jess"),
            Seeding.RATING, 3, false, playerRatings(matchups), clock)!!
        while (!cup.state().isFinished) {
            val st = cup.state()
            val match = st.upNext.first()
            val (a, b) = match.seeds!!.map { st.playerName(it) }
            val winner = when {
                a == "Mike" || b == "Mike" -> "Mike"
                a == "Dave" || b == "Dave" -> "Dave"
                else -> a
            }
            val loser = if (winner == a) b else a
            val start = cup.startMatch(match.id, matchups, emptyMap(), ++clock)!!
            var m = start.matchups.first { it.id == start.matchupId }
            m = m.play(clock + minute, winner, loser, winner, winner)
            clock += hour
            matchups = start.matchups.map { if (it.id == m.id) m else it }
            cup = start.tournament.synced(matchups)
        }

        // Tonight: a handicap race between the long names, a few games, and a knockout on the table.
        long = matchups.first { it.id == long.id }
        long = long.copy(races = long.races + raceOf(listOf(5, 3), now - 80 * minute))
            .play(now - 75 * minute, "Alexandria Montgomery-Wells", "Bartholomew Fitzgerald", "Alexandria Montgomery-Wells")
        mikeDave = matchups.first { it.id == mikeDave.id }
        mikeDave = mikeDave.copy(races = mikeDave.races + raceOf(listOf(5, 5), now - 60 * minute))
            .play(now - 55 * minute, "Mike", "Dave", "Dave", "Mike", "Dave")
        matchups = matchups.map { if (it.id == long.id) long else if (it.id == mikeDave.id) mikeDave else it }

        clock = now - 40 * minute
        var league = newTournament("Sunday Night Knockout Championship", TournamentFormat.KNOCKOUT,
            listOf("Kev", "Luis", "Andre", "Jess", "Tony"), Seeding.RATING, 3, true, playerRatings(matchups), clock)!!
        val first = league.state().upNext.first()
        val start = league.startMatch(first.id, matchups, playerRatings(matchups), ++clock)!!
        val (a, b) = first.seeds!!.map { league.state().playerName(it) }
        var m = start.matchups.first { it.id == start.matchupId }
        m = m.play(clock + minute, a, b)
        matchups = start.matchups.map { if (it.id == m.id) m else it }
        league = start.tournament.synced(matchups)
        return matchups to listOf(cup.synced(matchups), league)
    }

    /** The night after: the same tables, last played 10 hours ago, for the recap card. */
    private fun nightAfter(): List<Matchup> = listOf(
        Matchup(teams = listOf(team("Mike", color = 1), team("Dave", color = 2)), history = games(14, 2, 11, endsAgo = 10 * hour, perNight = 14)),
        Matchup(teams = listOf(team("Jess", "Tony", name = "The Sharks", color = 3), team("Sam", "Rico", name = "Corner Pocket Legends", color = 6)),
            history = games(9, 2, 12, endsAgo = 10 * hour + 5 * minute, perNight = 9)),
        Matchup(teams = listOf(team("Kev", color = 4), team("Luis", color = 5), team("Andre", color = 8)),
            history = games(6, 3, 13, endsAgo = 10 * hour + 10 * minute, perNight = 6))
    )

    /** A matchup nobody has played: the coin toss and the getting-started tip. */
    private fun fresh(): List<Matchup> = listOf(
        Matchup(teams = listOf(team("Mike", color = 1), team("Dave", color = 2))),
        Matchup(teams = listOf(team("Kev", color = 4), team("Luis", color = 5), team("Andre", color = 8)))
    )

    private data class Config(val theme: ThemeMode, val font: Float) {
        val tag get() = "${theme.name.lowercase()}-${(font * 100).toInt()}"
    }

    private var config = Config(ThemeMode.DARK, 1f)

    /** "-e only scoreboard": just the screens whose name matches, for a quick look at one new thing. */
    private val only: Regex? = InstrumentationRegistry.getArguments().getString("only")?.takeIf { it.isNotBlank() }?.let { Regex(it) }

    /**
     * Opens the app on [seed], runs [open] to reach the screen, then saves it as
     * [name], scrolling through it [pages] times when it scrolls. A screen that
     * can't be reached is logged with its layout and the run goes on.
     */
    private fun screen(
        name: String,
        seed: List<Matchup>,
        tournaments: List<Tournament> = emptyList(),
        tips: Boolean = false,
        pages: Int = 6,
        nights: List<GameNight> = emptyList(),
        open: () -> Unit = {}
    ) {
        if (only != null && !only.containsMatchIn(name)) return
        Storage.save(context, seed)
        Storage.saveTournaments(context, tournaments)
        Storage.saveGameNights(context, nights)
        Storage.saveThemeMode(context, config.theme)
        Storage.saveDismissedTips(context, if (tips) emptySet() else setOf(Tip.ALL_KEY))
        ActivityScenario.launch(MainActivity::class.java).use {
            try {
                device.wait(Until.hasObject(By.textContains("WhoStarts")), 10_000)
                Thread.sleep(800)
                dismissSystemDialogs()
                open()
                device.waitForIdle()
                Thread.sleep(700)
                shootPages("${config.tag}-$name", pages)
            } catch (t: Throwable) {
                // What the screen showed when the step failed, while the app is still open.
                log.append("${config.tag} $name FAILED: ${t.message}\n")
                runCatching { device.dumpWindowHierarchy(File(outDir, "FAILED-${config.tag}-$name.xml")) }
                runCatching { save("FAILED-${config.tag}-$name") }
            }
        }
    }

    private fun save(name: String): Bitmap {
        val shot = instrumentation.uiAutomation.takeScreenshot()
        File(outDir, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return shot
    }

    /**
     * Saves the screen, then scrolls the front-most scroller and saves again, until a
     * scroll leaves the screen as it was (the end) or [pages] are saved.
     */
    private fun shootPages(name: String, pages: Int) {
        var last = save("$name-1")
        device.dumpWindowHierarchy(File(outDir, "$name-1.xml"))
        for (page in 2..pages) {
            val scroller = frontScroller() ?: return
            runCatching { scroller.scroll(Direction.DOWN, 0.8f) }
            Thread.sleep(600)
            val shot = instrumentation.uiAutomation.takeScreenshot()
            if (shot.sameAs(last)) return
            last = shot
            File(outDir, "$name-$page.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
            device.dumpWindowHierarchy(File(outDir, "$name-$page.xml"))
        }
    }

    /** The dialog's scroller if one is open (the smallest tall one), else the home list. */
    private fun frontScroller() = device.findObjects(By.scrollable(true))
        .filter { it.visibleBounds.height() >= device.displayHeight / 5 }
        .minByOrNull { it.visibleBounds.width() * it.visibleBounds.height() }

    private fun dismissSystemDialogs() {
        repeat(3) {
            val wait = device.findObject(By.text("Wait")) ?: return
            if (!device.hasObject(By.textContains("isn't responding"))) return
            wait.click()
            Thread.sleep(1_000)
        }
    }

    private fun tap(selector: BySelector) {
        val target = device.wait(Until.findObject(selector), 5_000) ?: run {
            // A slow emulator's "isn't responding" box can cover the app at any step.
            dismissSystemDialogs()
            device.wait(Until.findObject(selector), 10_000)
        }
        (target ?: error("Couldn't find $selector")).click()
        Thread.sleep(400)
    }

    /** Taps [selector], scrolling the front-most scroller until it's in view. */
    private fun tapScrolling(selector: BySelector) {
        device.wait(Until.hasObject(selector), 3_000)
        repeat(30) {
            dismissSystemDialogs()
            val clicked = runCatching {
                val target = device.findObject(selector)
                if (target != null && target.visibleBounds.height() >= 40) {
                    target.click()
                    true
                } else false
            }.getOrDefault(false)
            if (clicked) {
                Thread.sleep(400)
                return
            }
            runCatching { frontScroller()?.scroll(Direction.DOWN, 0.5f) }
            Thread.sleep(400)
        }
        tap(selector)
    }

    /** How long [selector] took to show after [action], noted in the log. */
    private fun timed(label: String, selector: BySelector, action: () -> Unit) {
        val started = System.currentTimeMillis()
        action()
        val shown = device.wait(Until.hasObject(selector), 20_000)
        log.append("${config.tag} TIMING $label: ${System.currentTimeMillis() - started} ms${if (shown) "" else " (never showed)"}\n")
    }

    private fun menu(item: String) {
        tap(By.desc("More options"))
        tap(By.text(item))
    }

    private fun leaderboard() {
        tap(By.desc("Player leaderboard"))
        device.wait(Until.hasObject(By.text("Tap a player for head-to-head records")), 10_000)
    }

    private fun playerCard(player: String) {
        leaderboard()
        tapScrolling(By.descContains("$player: "))
        device.wait(Until.hasObject(By.text("Highlights")), 10_000)
    }

    private fun busySuite() {
        val (matchups, tournaments) = busy()
        fun shot(name: String, pages: Int = 6, open: () -> Unit = {}) = screen(name, matchups, tournaments, pages = pages, open = open)

        shot("01-home", pages = 8)
        shot("02-menu", pages = 1) { tap(By.desc("More options")) }
        // The biggest table: its History lists the newest games and offers the rest a page at a time.
        val big = "History (${matchups.maxOf { it.history.size }})"
        shot("03-history", pages = 14) {
            timed("history of ${matchups.maxOf { it.history.size }} games", By.text("Momentum")) { tapScrolling(By.text(big)) }
        }
        shot("04-fix-result", pages = 2) {
            tapScrolling(By.textStartsWith("History ("))
            device.wait(Until.hasObject(By.text("Momentum")), 15_000)
            tapScrolling(By.textContains(" won · "))
        }
        shot("05-leaderboard", pages = 4) {
            timed("leaderboard", By.text("Tap a player for head-to-head records")) { tap(By.desc("Player leaderboard")) }
        }
        shot("06-leaderboard-rating", pages = 3) { leaderboard(); tap(By.text("Rating")) }
        shot("07-player-card", pages = 6) {
            leaderboard()
            timed("player card", By.text("Highlights")) { tapScrolling(By.descContains("Mike: ")) }
        }
        shot("08-rivalry", pages = 6) {
            playerCard("Mike")
            tapScrolling(By.descStartsWith("Against Dave"))
            device.wait(Until.hasObject(By.text("Best run")), 10_000)
        }
        shot("09-rename", pages = 2) { playerCard("Mike"); tap(By.desc("Rename Mike")) }
        shot("10-year-review", pages = 6) {
            tap(By.desc("More options"))
            timed("year in review", By.textContains("in review")) { tap(By.text("Year in review")) }
        }
        shot("11-tournaments", pages = 3) { menu("Tournaments") }
        shot("12-bracket-live", pages = 5) { tapScrolling(By.descStartsWith("Tournament Sunday")) }
        shot("13-bracket-finished", pages = 5) { menu("Tournaments"); tapScrolling(By.descStartsWith("Friday Cup")) }
        shot("14-new-tournament", pages = 6) { menu("Tournaments"); tap(By.text("New tournament")) }
        shot("15-start-race", pages = 4) { tapScrolling(By.desc("Start a race")) }
        // From the long-press menu: at 200% the + button can sit over the card's gear.
        shot("16-matchup-settings", pages = 5) {
            device.wait(Until.findObject(By.textContains("  vs  ")), 10_000)!!.longClick()
            tap(By.text("Matchup settings"))
        }
        shot("17-add-matchup", pages = 3) { tap(By.desc("Add matchup")) }
        shot("18-quick-menu", pages = 1) {
            device.wait(Until.findObject(By.textContains("  vs  ")), 10_000)!!.longClick()
            Thread.sleep(600)
        }
        shot("19-archive", pages = 2) { tapScrolling(By.textStartsWith("Archived (")) }
        shot("20-theme", pages = 2) { menu("Theme") }
        shot("21-result-bar", pages = 1) {
            tapScrolling(By.text("Corner Pocket Legends"))
            tap(By.text("Corner Pocket Legends won"))
            Thread.sleep(800)
        }
        // The full-screen scoreboard: a handicap race, with the shot clock, on its side, and a game saved from it.
        val board = { tapScrolling(By.desc("Scoreboard")); device.wait(Until.hasObject(By.desc("Close the scoreboard")), 10_000) }
        val clockOn = { tap(By.desc("Shot clock settings")); tap(By.text("30 seconds")); device.wait(Until.hasObject(By.descStartsWith("Shot clock, 30")), 10_000) }
        shot("31-scoreboard", pages = 1) { board() }
        shot("32-scoreboard-clock", pages = 1) {
            board()
            clockOn()
            tap(By.descStartsWith("Shot clock, 30"))
            Thread.sleep(3_000)
        }
        shot("33-scoreboard-saved", pages = 1) {
            board()
            tap(By.descContains("breaks next"))
            check(device.wait(Until.hasObject(By.descStartsWith("Undo: take back")), 10_000)) { "No Undo after a game saved from the scoreboard" }
        }
        try {
            shot("34-scoreboard-sideways", pages = 1) {
                // Opened upright: scrolling the short sideways list can catch the phone's own swipe-up for recent apps.
                board()
                device.setOrientationLeft()
                Thread.sleep(2_000)
                check(device.wait(Until.hasObject(By.desc("Close the scoreboard")), 10_000)) { "The scoreboard closed when the phone turned" }
            }
        } finally {
            device.setOrientationNatural()
            device.unfreezeRotation()
        }
        Storage.saveShotClock(context, 0)
        shot("26-achievements", pages = 4) {
            tap(By.desc("More options"))
            timed("achievements", By.text("Latest unlocks")) { tap(By.text("Achievements")) }
        }
        shot("27-player-achievements", pages = 6) {
            menu("Achievements")
            tapScrolling(By.descStartsWith("Mike: "))
            device.wait(Until.hasObject(By.textStartsWith("Still to get")), 10_000)
        }
        shot("28-player-card-achievements", pages = 6) {
            playerCard("Mike")
            tapScrolling(By.text("See all achievements"))
            device.wait(Until.hasObject(By.textStartsWith("Earned (")), 10_000)
        }
        // Game night: on (with guests who aren't on the list), its screen, a pairing, ending it, starting one, and its recap.
        val roster = listOf("Mike", "Dave", "Luis", "Kev", "Andre", "Jess")
        val on = listOf(GameNight(id = "qa-night", startedAt = now - 150 * minute, players = roster))
        val ended = listOf(on[0].copy(endedAt = now - minute))
        fun night(name: String, pages: Int = 6, nights: List<GameNight> = on, open: () -> Unit = {}) =
            screen(name, matchups, tournaments, pages = pages, nights = nights, open = open)
        val openNight = { timed("game night", By.text("Standings")) { tap(By.descStartsWith("Game night, ")) } }
        night("29-game-night-home", pages = 2)
        night("30-game-night", pages = 8) { openNight() }
        night("31-game-night-pairing", pages = 2) { openNight(); tapScrolling(By.text("Add a pairing")) }
        night("32-game-night-logged", pages = 1) { openNight(); tapScrolling(By.text("Mike won")); Thread.sleep(600) }
        night("33-game-night-end", pages = 1) { openNight(); tapScrolling(By.text("End night")) }
        night("34-game-night-start", pages = 4, nights = emptyList()) { menu("Game night") }
        night("35-game-night-recap", pages = 2, nights = ended)
        // Winner stays on: setting it up, the table and its line, a chip's menu, and a win with how it was won.
        val line = listOf(on[0].copy(stays = WinnerStays(startedAt = now - 150 * minute, order = roster + "Christopher-James", maxRun = 3)))
        night("36-winner-stays-setup", pages = 3) { openNight(); tap(By.text("Set up")); tap(By.text("Luis")); tap(By.text("Jess")) }
        night("37-winner-stays", pages = 2, nights = line) { openNight() }
        night("38-winner-stays-menu", pages = 1, nights = line) { openNight(); tapScrolling(By.descContains("1st in line")) }
        night("39-winner-stays-won", pages = 1, nights = line) { openNight(); tap(By.descStartsWith("Record a win for ")); tap(By.text("Lost on the 8")); Thread.sleep(600) }
        // Killer: setting it up with the night's players, a game going, and one won.
        val startKiller = { menu("Killer"); tapScrolling(By.text("1 life")); tap(By.text("Start")) }
        night("50-killer-setup", pages = 3) { menu("Killer") }
        night("51-killer", pages = 1) { startKiller(); listOf("Missed", "Potted").forEach { tap(By.text(it)); Thread.sleep(800) } }
        night("52-killer-won", pages = 1) { startKiller(); repeat(roster.size - 1) { tap(By.text("Missed")); Thread.sleep(800) } }
        screen("22-recap", nightAfter(), pages = 2)
        screen("23-coin-flip", fresh(), tips = true, pages = 1) { tapScrolling(By.textContains("Flip a coin")); tap(By.text("Flip")); Thread.sleep(3_500) }
        screen("24-first-matchup-tip", fresh(), tips = true, pages = 2)
        screen("25-wheel", fresh().reversed(), pages = 1) { tapScrolling(By.textContains("Spin to decide")); tap(By.text("Spin")); Thread.sleep(4_000) }
    }

    private fun emptySuite() {
        screen("40-empty-home", emptyList(), tips = true, pages = 1)
        screen("41-empty-menu", emptyList(), pages = 1) { tap(By.desc("More options")) }
        screen("42-empty-leaderboard", emptyList(), pages = 1) { menu("Player leaderboard") }
        // A first game: Off the mark, and the trophy room with one player in it.
        val first = listOf(Matchup(teams = listOf(team("Mike", color = 1), team("Dave", color = 2)), history = games(1, 2, 3, endsAgo = 10 * day)))
        screen("48-first-achievement", first, pages = 2) { menu("Achievements") }
        screen("43-empty-new-tournament", emptyList(), pages = 4) { tap(By.text("Start a tournament")) }
        screen("44-empty-add-matchup", emptyList(), pages = 2) { tap(By.text("Add your first matchup")) }
        // Played, but not this month: the leaderboard's and History's empty periods.
        val old = listOf(Matchup(teams = listOf(team("Mike", color = 1), team("Dave", color = 2)), history = games(20, 2, 9, endsAgo = 70 * day)))
        screen("45-empty-month-leaderboard", old, pages = 1) { leaderboard(); tap(By.text("This month")) }
        screen("46-empty-month-history", old, pages = 1) { tap(By.textStartsWith("History (")); tap(By.text("This month")) }
        screen("47-all-archived", listOf(old[0].copy(archived = true)), pages = 1)
    }

    @Test
    fun captureAll() {
        // The workflow runs one theme and font size at a time (-e theme dark -e font 2.0), so
        // each run is short enough to pull its shots before the next; with neither, all four.
        val args = InstrumentationRegistry.getArguments()
        val themes = args.getString("theme")?.let { listOf(ThemeMode.valueOf(it.uppercase())) } ?: listOf(ThemeMode.DARK, ThemeMode.LIGHT)
        val fonts = args.getString("font")?.let { listOf(it.toFloat()) } ?: listOf(1f, 2f)
        val configs = themes.flatMap { t -> fonts.map { f -> Config(t, f) } }
        try {
            for (c in configs) {
                config = c
                device.executeShellCommand("settings put system font_scale ${c.font}")
                Thread.sleep(1_000)
                busySuite()
                emptySuite()
            }
        } finally {
            device.executeShellCommand("settings put system font_scale 1.0")
            File(outDir, "log-${configs.joinToString("+") { it.tag }}.txt").writeText(log.toString())
        }
    }
}
