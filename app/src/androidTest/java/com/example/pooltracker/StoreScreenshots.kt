package com.example.pooltracker

import android.content.Context
import android.graphics.Bitmap
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Captures Play Store screenshots on an emulator with sample games loaded.
 * Run by .github/workflows/screenshots.yml, not part of the normal build.
 */
@RunWith(AndroidJUnit4::class)
class StoreScreenshots {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val outDir = File(context.getExternalFilesDir(null), "screens").apply { mkdirs() }

    private fun argb(i: Int) = TeamColorChoices[i].let {
        (0xFF shl 24) or ((it.red * 255).toInt() shl 16) or ((it.green * 255).toInt() shl 8) or (it.blue * 255).toInt()
    }

    /**
     * Builds a history where results follow [pattern] (1-based winners), spread over recent
     * weeks, the last game [endedMinutesAgo] minutes ago. The home screen lists the most
     * recently played matchup first, so this sets the order the screenshots show.
     */
    private fun history(pattern: String, endedMinutesAgo: Long = 20): MutableList<GameResult> {
        val now = System.currentTimeMillis()
        val hour = 3_600_000L
        val n = pattern.length
        return pattern.mapIndexed { i, c ->
            // Sessions of ~5 games, a few days apart, the latest one tonight.
            val session = (n - 1 - i) / 5
            val inSession = (n - 1 - i) % 5
            // Winner breaks (the default rule), so each game's breaker is the last game's winner.
            val breaker = if (i == 0) 1 else pattern[i - 1].digitToInt()
            GameResult(now - session * 72 * hour - inSession * hour / 3 - endedMinutesAgo * 60_000L, c.digitToInt(), breaker)
        }.toMutableList()
    }

    private val rivalry = Matchup(
        teams = listOf(
            Team(players = listOf("Mike"), colorArgb = argb(1)),
            Team(players = listOf("Dave"), colorArgb = argb(2))
        ),
        history = history("1211221121212211112121112"),
        solidsTeam = 1
    )
    private val doubles = Matchup(
        teams = listOf(
            Team(name = "The Sharks", players = listOf("Jess", "Tony"), colorArgb = argb(3)),
            Team(name = "Corner Pocket", players = listOf("Sam", "Rico"), colorArgb = argb(6))
        ),
        history = history("21122121221", endedMinutesAgo = 25),
        solidsTeam = 2
    )
    private val threeWay = Matchup(
        teams = listOf(
            Team(players = listOf("Kev"), colorArgb = argb(4)),
            Team(players = listOf("Luis"), colorArgb = argb(5)),
            Team(players = listOf("Andre"), colorArgb = argb(8))
        ),
        history = history("1323121332213", endedMinutesAgo = 30)
    )

    /** Mike's second rival, so his player card has a favourite and a toughest opponent. */
    private val mikeLuis = Matchup(
        teams = listOf(
            Team(players = listOf("Mike"), colorArgb = argb(1)),
            Team(players = listOf("Luis"), colorArgb = argb(5))
        ),
        history = history("2122121222", endedMinutesAgo = 35)
    )

    /** The same tables, last played [hoursAgo] hours ago, for the next day's recap card. */
    private fun playedHoursAgo(hoursAgo: Long) = listOf(
        // Mike goes 4-1 on the night, so the recap has a clear MVP.
        rivalry.copy(history = history("1211221121212211112111211", endedMinutesAgo = hoursAgo * 60)),
        doubles.copy(history = history("21122121221", endedMinutesAgo = hoursAgo * 60 + 5)),
        threeWay.copy(history = history("1323121332213", endedMinutesAgo = hoursAgo * 60 + 10))
    )

    private fun shoot(
        name: String,
        seed: List<Matchup>,
        theme: ThemeMode = ThemeMode.DARK,
        action: () -> Unit = {}
    ) {
        Storage.save(context, seed)
        Storage.saveThemeMode(context, theme)
        // Keep the getting-started tips out of the store shots.
        Storage.saveDismissedTips(context, setOf(Tip.ALL_KEY))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            device.wait(Until.hasObject(By.textContains("WhoStarts")), 10_000)
            Thread.sleep(1_500)
            dismissSystemDialogs()
            action()
            device.waitForIdle()
            dismissSystemDialogs()
            // Crop off the nav bar / tablet taskbar so only the status bar and app show.
            var navBottom = 0
            scenario.onActivity { activity ->
                val insets = WindowInsetsCompat.toWindowInsetsCompat(activity.window.decorView.rootWindowInsets)
                navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            }
            val shot = instrumentation.uiAutomation.takeScreenshot()
            val cropped = Bitmap.createBitmap(shot, 0, 0, shot.width, shot.height - navBottom)
            File(outDir, "$name.png").outputStream().use { cropped.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Slow emulators sometimes pop "X isn't responding"; tap Wait so it's gone. */
    private fun dismissSystemDialogs() {
        repeat(3) {
            val wait = device.findObject(By.text("Wait")) ?: return
            if (!device.hasObject(By.textContains("isn't responding"))) return
            wait.click()
            Thread.sleep(1_000)
        }
    }

    private fun tap(selector: androidx.test.uiautomator.BySelector) {
        device.wait(Until.findObject(selector), 10_000)!!.click()
    }

    /**
     * Taps [selector] in a scrolling dialog, scrolling the dialog (not the screen behind
     * it, and never by touching outside it, which would close it) until it's in view.
     */
    private fun tapInDialog(selector: androidx.test.uiautomator.BySelector) {
        device.wait(Until.hasObject(selector), 10_000)
        repeat(6) {
            val target = device.findObject(selector)
            if (target != null && target.visibleBounds.height() >= 40) {
                target.click()
                return
            }
            // The dialog's scroller is the smallest tall scrollable on screen: the home list
            // behind it is bigger, and rows like Recent form only scroll sideways.
            val scroller = device.findObjects(By.scrollable(true))
                .filter { it.visibleBounds.height() >= device.displayHeight / 5 }
                .minByOrNull { it.visibleBounds.width() * it.visibleBounds.height() }
                ?: return@repeat
            scroller.scroll(Direction.DOWN, 0.5f)
            Thread.sleep(600)
        }
        val target = device.wait(Until.findObject(selector), 5_000)
        if (target == null) {
            // Leave the screen's layout next to the shots (uploaded as a workflow artifact) to debug from.
            device.dumpWindowHierarchy(File(outDir, "missing-${selector.hashCode()}.xml"))
            error("Couldn't find $selector")
        }
        target.click()
    }

    /** Opens the leaderboard from the top bar's star, then [player]'s card. */
    private fun openPlayerCard(player: String) {
        tap(By.desc("Player leaderboard"))
        device.wait(Until.hasObject(By.text("Tap a player for head-to-head records")), 10_000)
        tapInDialog(By.descContains("$player: "))
        device.wait(Until.hasObject(By.text("Highlights")), 10_000)
    }

    @Test
    fun captureAll() {
        shoot("1-matchups", listOf(rivalry, doubles, threeWay))

        shoot("2-history", listOf(rivalry, doubles, threeWay)) {
            val history = device.wait(Until.findObject(By.textStartsWith("History (")), 10_000)!!
            val c = history.visibleCenter
            device.executeShellCommand("input tap ${c.x} ${c.y}")
            // Retry once if the dialog didn't open.
            if (!device.wait(Until.hasObject(By.text("Momentum")), 4_000)) {
                device.executeShellCommand("input tap ${c.x} ${c.y}")
            }
            Thread.sleep(2_500)
        }

        shoot("3-coin-flip", listOf(
            Matchup(teams = listOf(
                Team(players = listOf("Mike"), colorArgb = argb(1)),
                Team(players = listOf("Dave"), colorArgb = argb(2))
            )),
            doubles
        )) {
            tap(By.textContains("Flip a coin"))
            tap(By.text("Flip"))
            Thread.sleep(4_000)
        }

        shoot("4-wheel-spin", listOf(
            Matchup(teams = listOf(
                Team(players = listOf("Kev"), colorArgb = argb(4)),
                Team(players = listOf("Luis"), colorArgb = argb(5)),
                Team(players = listOf("Andre"), colorArgb = argb(8)),
                Team(players = listOf("Jess"), colorArgb = argb(3))
            )),
            rivalry
        )) {
            tap(By.textContains("Spin to decide"))
            tap(By.text("Spin"))
            Thread.sleep(4_000)
        }

        // The next day: the night's recap with its MVP and best run.
        shoot("5-recap", playedHoursAgo(10)) {
            device.wait(Until.hasObject(By.descContains("recap:")), 10_000)
            Thread.sleep(1_000)
        }

        // A player card: highlights, recent form and head-to-head.
        shoot("6-player-card", listOf(rivalry, mikeLuis, doubles, threeWay)) {
            openPlayerCard("Mike")
            Thread.sleep(1_500)
        }

        // Two players' rivalry, opened from the player card.
        shoot("7-rivalry", listOf(rivalry, mikeLuis, doubles, threeWay)) {
            openPlayerCard("Mike")
            tapInDialog(By.descStartsWith("Against Dave"))
            device.wait(Until.hasObject(By.text("Best run")), 10_000)
            Thread.sleep(1_500)
        }

        // The light theme, for daylight and bright rooms.
        shoot("8-light-theme", listOf(rivalry, doubles, threeWay), theme = ThemeMode.LIGHT)
    }
}
