package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Plain JVM tests for fixing or deleting a past game from History. */
class EditResultTest {
    private val teams = listOf(Team(name = "Ann"), Team(name = "Bo"), Team(name = "Cy"))

    private fun played(vararg winners: Int) =
        Matchup(teams = teams, history = winners.mapIndexed { i, w -> GameResult(100L + i, w) }.toMutableList())

    @Test fun changingTheWinnerKeepsTimeAndOrder() {
        val m = played(1, 1, 2, 1)
        val target = m.history[1]
        val fixed = m.withWinnerChanged(target, 3)
        assertEquals(listOf(1, 3, 2, 1), fixed.history.map { it.winnerTeam })
        assertEquals(m.history.map { it.timestamp }, fixed.history.map { it.timestamp })
        // The original is untouched (Compose needs a new list to notice the change).
        assertEquals(listOf(1, 1, 2, 1), m.history.map { it.winnerTeam })
        assertEquals(m.id, fixed.id)
    }

    @Test fun changingTheWinnerUpdatesStatsAndStreaks() {
        val m = played(2, 1, 1)
        val fixed = m.withWinnerChanged(m.history[0], 1)
        assertEquals(3, fixed.winsFor(1))
        assertEquals(0, fixed.winsFor(2))
        assertEquals(Streak(team = 1, length = 3), fixed.currentStreak())
        assertEquals("Last winner: Ann · 3 in a row", fixed.lastWinnerLabel())
    }

    @Test fun changingTheWinnerIsANoOpWhenNothingWouldChange() {
        val m = played(1, 2)
        assertSame(m, m.withWinnerChanged(m.history[0], 1))          // already Ann
        assertSame(m, m.withWinnerChanged(m.history[0], 4))          // no team 4
        assertSame(m, m.withWinnerChanged(m.history[0], 0))
        assertSame(m, m.withWinnerChanged(GameResult(999L, 1), 2))   // not in history
    }

    @Test fun deletingAnOlderGameRemovesJustThatOne() {
        val m = played(1, 2, 3, 2)
        val gone = m.withoutResult(m.history[1])
        assertEquals(listOf(100L, 102L, 103L), gone.history.map { it.timestamp })
        assertEquals(1, gone.winsFor(2))
    }

    @Test fun gameNumberIsOneBasedOldestFirst() {
        val m = played(1, 2, 3)
        assertEquals(1, m.gameNumberOf(m.history[0]))
        assertEquals(3, m.gameNumberOf(m.history[2]))
        assertNull(m.gameNumberOf(GameResult(5L, 1)))
        // After the game is deleted it has no number, so History closes its edit dialog.
        assertNull(m.withoutResult(m.history[2]).gameNumberOf(m.history[2]))
    }
}
