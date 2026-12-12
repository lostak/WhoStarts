package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests for Rematch: starting the next rack with the right breaker. */
class RematchTest {
    private val minute = 60_000L

    private fun matchup(
        teams: Int = 2,
        winners: List<Int> = emptyList(),
        rule: BreakRule = BreakRule.WINNER,
        first: Int? = null,
        solids: Int? = null,
        startedAt: Long? = null
    ): Matchup {
        val roster = listOf("Ann", "Bo", "Cy").take(teams).map { Team(players = listOf(it)) }
        return Matchup(
            teams = roster,
            // Games ten minutes apart, the last one finishing at 10 * minute * winners.size.
            history = winners.mapIndexed { i, w -> GameResult((i + 1) * 10 * minute, w) }.toMutableList(),
            breakRule = rule,
            firstBreakerId = first?.let { roster[it - 1].id },
            solidsTeam = solids,
            rackStartedAt = startedAt
        )
    }

    @Test fun rematchUsesTheHouseRuleForWhoBreaks() {
        val now = 100 * minute
        assertEquals("Rematch · Bo breaks", matchup(winners = listOf(1, 2)).rematchLabel(now))
        assertEquals("Rematch · Ann breaks", matchup(winners = listOf(1, 2), rule = BreakRule.LOSER).rematchLabel(now))
        // Take turns, Bo won the toss: Bo broke game 1, Ann game 2, so Bo breaks game 3.
        assertEquals(
            "Rematch · Bo breaks",
            matchup(winners = listOf(1, 1), rule = BreakRule.ALTERNATE, first = 2).rematchLabel(now)
        )
        // Three teams taking turns from team 1: game 4 goes back to Ann.
        assertEquals(
            "Rematch · Ann breaks",
            matchup(teams = 3, winners = listOf(2, 3, 2), rule = BreakRule.ALTERNATE).rematchLabel(now)
        )
    }

    @Test fun talkBackHearsTheGameNumberAndBreaker() {
        val m = matchup(winners = listOf(1, 2, 2, 1, 1, 2, 1, 2))
        assertEquals(9, m.nextGameNumber)
        assertEquals("Rematch: start game 9, Bo breaks", m.rematchDescription(200 * minute))
    }

    @Test fun beforeTheFirstGameItStartsGameOneAfterTheToss() {
        val tossed = matchup(first = 2)
        assertTrue(tossed.canRematch)
        assertEquals("Start game 1 · Bo breaks", tossed.rematchLabel(0))
        assertEquals("Start game 1, Bo breaks", tossed.rematchDescription(0))
    }

    @Test fun withNobodyToBreakThereIsNoRematch() {
        val fresh = matchup()
        assertFalse(fresh.canRematch)
        assertSame(fresh, fresh.withRematch(5 * minute))
        assertEquals("Start game 1", fresh.rematchLabel(0))
    }

    @Test fun aRematchIsAnOpenTableAndMarksTheRackStarted() {
        val m = matchup(winners = listOf(1), solids = 2)
        val next = m.withRematch(15 * minute)
        assertNull(next.solidsTeam)
        assertEquals(15 * minute, next.rackStartedAt)
        assertTrue(next.rackInProgress(20 * minute))
        // History and the rule are untouched.
        assertEquals(m.history, next.history)
        assertEquals(m.breakRule, next.breakRule)
    }

    @Test fun theStartedMessageSaysWhoBreaksAndWhenTheBallsWereReset() {
        assertEquals("Game 2 · Ann breaks · open table", matchup(winners = listOf(1), solids = 1).rematchStartedMessage())
        assertEquals("Game 3 · Bo breaks", matchup(winners = listOf(1, 2)).rematchStartedMessage())
        assertEquals("Game 1 · Ann breaks", matchup(first = 1).rematchStartedMessage())
    }

    @Test fun savingTheResultEndsTheRackAndUndoingItBringsItBack() {
        val started = matchup(winners = listOf(1)).withRematch(15 * minute)
        assertTrue(started.rackInProgress(16 * minute))

        val result = GameResult(25 * minute, 2)
        val finished = started.copy(history = (started.history + result).toMutableList())
        assertFalse(finished.rackInProgress(26 * minute))
        assertEquals("Bo breaks next", finished.breakPillLabel(26 * minute))

        val undone = finished.withoutResult(result)
        assertTrue(undone.rackInProgress(27 * minute))
    }

    @Test fun anAbandonedRackStopsCountingAfterTheNightIsOver() {
        val started = matchup(winners = listOf(1)).withRematch(15 * minute)
        assertTrue(started.rackInProgress(15 * minute + RACK_STALE_MS))
        assertFalse(started.rackInProgress(15 * minute + RACK_STALE_MS + 1))
        assertEquals("Ann breaks next", started.breakPillLabel(15 * minute + RACK_STALE_MS + 1))
    }

    @Test fun thePillShowsTheGameUnderWay() {
        val now = 20 * minute
        val m = matchup(winners = listOf(1), rule = BreakRule.LOSER).withRematch(15 * minute)
        assertEquals("Game 2 · Bo's break", m.breakPillLabel(now))
        assertEquals("Game 2 under way, Bo's break. House rule: loser breaks", m.breakPillDescription(now))
        // Rematch again while it's under way re-racks the same game.
        assertEquals("Re-rack game 2 · Bo breaks", m.rematchLabel(now))
        assertEquals("Re-rack game 2, Bo breaks", m.rematchDescription(now))
    }

    @Test fun withoutARematchThePillIsUnchanged() {
        val m = matchup(winners = listOf(1, 2), rule = BreakRule.LOSER)
        assertEquals(m.nextBreakLabel(), m.breakPillLabel(100 * minute))
        assertEquals(m.nextBreakDescription(), m.breakPillDescription(100 * minute))
    }

    @Test fun aRackStartedBeforeTheLastResultIsNotUnderWay() {
        // Started at 5 min, but a result was saved at 10 min: that rack is over.
        assertFalse(matchup(winners = listOf(1), startedAt = 5 * minute).rackInProgress(11 * minute))
    }

    @Test fun rematchSurvivesASaveAndReload() {
        val m = matchup(winners = listOf(1, 2), solids = 1).withRematch(25 * minute)
        val reloaded = Storage.decode(Storage.encode(listOf(m))).single()
        assertEquals(25 * minute, reloaded.rackStartedAt)
        assertNull(reloaded.solidsTeam)
        assertTrue(reloaded.rackInProgress(30 * minute))
        // Older saves have no rack in progress.
        assertNull(Storage.decode(Storage.encode(listOf(matchup(winners = listOf(1))))).single().rackStartedAt)
    }
}
