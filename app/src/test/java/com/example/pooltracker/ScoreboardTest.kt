package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The full-screen scoreboard's numbers, worked out by hand, and how it fits the screen. */
class ScoreboardTest {

    private val min = 60_000L

    private fun matchup(vararg names: String, wins: List<Pair<Long, Int>> = emptyList(), races: List<Race> = emptyList()) = Matchup(
        id = "m",
        teams = names.map { Team(players = listOf(it), id = it) },
        history = wins.map { (t, w) -> GameResult(timestamp = t * min, winnerTeam = w) }.toMutableList(),
        races = races
    )

    private fun Scoreboard.scores() = sides.map { it.score }

    @Test fun withNoGamesItsNilAllWithNothingToUndo() {
        val b = matchup("Ann", "Bo").scoreboard(null, 5 * min)
        assertEquals(listOf(0, 0), b.scores())
        assertEquals("This session", b.title)
        assertEquals("Tap a side when they win a game", b.status)
        assertNull(b.undo)
        assertNull(b.undoName)
        assertFalse(b.isOver)
    }

    @Test fun withoutARaceItCountsThisSessionAndSaysTheAllTimeScore() {
        // Ann 3, Bo 1 on an older night; tonight from minute 1000: Bo, Ann, Bo.
        val m = matchup("Ann", "Bo", wins = listOf(1L to 1, 2L to 1, 3L to 2, 4L to 1, 1000L to 2, 1010L to 1, 1020L to 2))
        val b = m.scoreboard(1000 * min, 1021 * min)
        assertEquals(listOf(1, 2), b.scores())
        assertEquals("All time 4–3", b.status)
        assertEquals(1020 * min, b.undo?.timestamp)
        assertEquals("Bo", b.undoName)
        assertEquals(listOf(null, null), b.sides.map { it.target })
        assertEquals(listOf(0, 0), b.sides.map { it.pips })
        // Winner breaks: Bo won the last one.
        assertEquals(listOf(false, true), b.sides.map { it.breaks })
    }

    @Test fun aFreshNightStartsAtNilAndCantUndoAnOlderNight() {
        val m = matchup("Ann", "Bo", wins = listOf(1L to 1, 2L to 1))
        for (start in listOf(null, 1000 * min)) {
            val b = m.scoreboard(start, 1001 * min)
            assertEquals(listOf(0, 0), b.scores())
            assertEquals("All time 2–0", b.status)
            assertNull(b.undo)
        }
    }

    @Test fun aRaceShowsItsOwnScoreNotTheNights() {
        // Two games before the race began, then Ann, Ann, Bo, Ann, Ann in a race to 5.
        val m = matchup(
            "Ann", "Bo",
            wins = listOf(10L to 2, 20L to 2, 31L to 1, 32L to 1, 33L to 2, 34L to 1, 35L to 1),
            races = listOf(Race(5, 30 * min))
        )
        val b = m.scoreboard(10 * min, 36 * min)
        assertEquals(listOf(4, 1), b.scores())
        assertEquals("Race to 5", b.title)
        assertEquals("Ann on the hill", b.status)
        assertEquals(listOf(true, false), b.sides.map { it.onTheHill })
        assertEquals(listOf(5, 5), b.sides.map { it.pips })
        assertEquals("Ann, 4 of 5, on the hill, breaks next", b.sides[0].description())
        assertEquals("Bo, 1 of 5", b.sides[1].description())
    }

    @Test fun aRaceJustStartedCantUndoTheGameBeforeIt() {
        val m = matchup("Ann", "Bo", wins = listOf(10L to 2, 20L to 2), races = listOf(Race(5, 30 * min)))
        val b = m.scoreboard(10 * min, 31 * min)
        assertEquals(listOf(0, 0), b.scores())
        assertEquals("First to 5", b.status)
        assertNull(b.undo)
    }

    @Test fun theWinnerStopsTheBoardUntilUndoOrANewRace() {
        val m = matchup("Ann", "Bo", wins = listOf(31L to 1, 32L to 2, 33L to 1), races = listOf(Race(2, 30 * min)))
        val b = m.scoreboard(31 * min, 34 * min)
        assertTrue(b.isOver)
        assertEquals(listOf(2, 1), b.scores())
        assertEquals("Ann won the race to 2 · 2–1", b.status)
        assertEquals(listOf(true, false), b.sides.map { it.won })
        assertEquals("nobody breaks once it's over", listOf(false, false), b.sides.map { it.breaks })
        assertEquals("Ann, 2 of 2, won the race", b.sides[0].description())
        // Undo the deciding game: the race is on again at 1–1, both on the hill.
        val undone = m.withoutResult(b.undo!!).scoreboard(31 * min, 35 * min)
        assertFalse(undone.isOver)
        assertEquals(listOf(1, 1), undone.scores())
        assertEquals(listOf(true, true), undone.sides.map { it.onTheHill })
        // The same race again starts from nothing.
        val again = m.withRaceStarted(2, 35 * min).scoreboard(31 * min, 36 * min)
        assertFalse(again.isOver)
        assertEquals(listOf(0, 0), again.scores())
    }

    @Test fun aHandicapRaceGivesEachSideItsOwnNumber() {
        val m = matchup("Ann", "Bo", wins = listOf(31L to 1, 32L to 2, 33L to 2), races = listOf(raceOf(listOf(5, 3), 30 * min)))
        val b = m.scoreboard(31 * min, 34 * min)
        assertEquals("Race to 5/3", b.title)
        assertEquals(listOf(5, 3), b.sides.map { it.target })
        assertEquals(listOf(5, 3), b.sides.map { it.pips })
        assertEquals("Bo on the hill", b.status)
        assertEquals(listOf(false, true), b.sides.map { it.onTheHill })
    }

    @Test fun threeTeamsEachGetASide() {
        val m = matchup("Ann", "Bo", "Cy", wins = listOf(1L to 3, 2L to 3, 3L to 1))
        val b = m.scoreboard(1 * min, 4 * min)
        assertEquals(listOf(1, 0, 2), b.scores())
        assertEquals("3 games", b.status)
        assertEquals(listOf("Ann", "Bo", "Cy"), b.sides.map { it.name })
    }

    @Test fun aLongRaceShowsNumbersWithoutPips() {
        fun pips(n: Int) = matchup("Ann", "Bo", races = listOf(Race(n, 0))).scoreboard(null, min).sides[0].pips
        assertEquals(11, pips(11))
        assertEquals(0, pips(12))
        assertEquals(0, pips(25))
    }

    @Test fun oneGameReadsInTheSingular() {
        val b = matchup("Ann", "Bo", wins = listOf(1L to 1)).scoreboard(min, 2 * min)
        assertEquals("1 game", b.status)
        assertEquals("Ann, 1 game, breaks next", b.sides[0].description())
        assertEquals("Bo, 0 games", b.sides[1].description())
    }

    @Test fun aBouncedTapIsNotASecondGame() {
        assertTrue(scoreboardTakesTap(null, 10_000))
        assertFalse(scoreboardTakesTap(10_000, 10_000))
        assertFalse(scoreboardTakesTap(10_000, 11_499))
        assertTrue(scoreboardTakesTap(10_000, 11_500))
        assertTrue("the phone restarted since", scoreboardTakesTap(10_000, 500))
    }

    @Test fun everySideHasAPlaceOnTheScreen() {
        assertEquals(listOf(1, 1), scoreboardRows(2, landscape = false))
        assertEquals(listOf(2), scoreboardRows(2, landscape = true))
        assertEquals(listOf(1, 1, 1), scoreboardRows(3, landscape = false))
        assertEquals(listOf(2, 2, 1), scoreboardRows(5, landscape = false))
        assertEquals(listOf(3, 2), scoreboardRows(5, landscape = true))
        for (n in 1..MAX_TEAMS) for (l in listOf(true, false)) {
            val rows = scoreboardRows(n, l)
            assertEquals(n, rows.sum())
            assertTrue(rows.all { it in 1..4 })
        }
    }

    @Test fun theScoreFillsItsSideWithoutTouchingTheEdges() {
        // Tall and narrow is limited by width, short and wide by height.
        assertEquals(200f / 1.18f, scoreSizeDp(400f, 200f, 1), 0.01f)
        assertEquals(200f / 1.28f, scoreSizeDp(200f, 600f, 2), 0.01f)
        for (w in 80..900 step 40) for (h in 40..900 step 40) for (d in 1..3) {
            val s = scoreSizeDp(w.toFloat(), h.toFloat(), d)
            if (s > 28f) {
                assertTrue("$w x $h, $d digits", s * 0.62f * d <= w)
                assertTrue("$w x $h, $d digits", s * 1.1f <= h)
            }
        }
    }
}
