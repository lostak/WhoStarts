package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Plain JVM tests for "who breaks next". */
class BreaksTest {
    private fun matchup(
        teams: Int = 2,
        winners: List<Int> = emptyList(),
        rule: BreakRule = BreakRule.WINNER,
        first: Int? = null
    ): Matchup {
        val roster = listOf("Ann", "Bo", "Cy", "Di").take(teams).map { Team(players = listOf(it)) }
        return Matchup(
            teams = roster,
            history = winners.mapIndexed { i, w -> GameResult(1_000L + i, w) }.toMutableList(),
            breakRule = rule,
            // The toss is kept by team id; a position past the end stands for a team that has gone.
            firstBreakerId = first?.let { roster.getOrNull(it - 1)?.id ?: "removed-team" }
        )
    }

    @Test fun winnerBreaksIsTheDefault() {
        val m = matchup(winners = listOf(1, 2))
        assertEquals(BreakRule.WINNER, m.breakRule)
        assertEquals(2, m.nextBreaker())
        assertEquals("Bo breaks next", m.nextBreakLabel())
    }

    @Test fun loserBreaksHandsTheBreakToTheOtherSide() {
        assertEquals(1, matchup(winners = listOf(1, 2), rule = BreakRule.LOSER).nextBreaker())
        assertEquals(2, matchup(winners = listOf(1), rule = BreakRule.LOSER).nextBreaker())
    }

    @Test fun beforeTheFirstGameItIsWhoeverWonTheToss() {
        assertNull(matchup().nextBreaker())
        assertNull(matchup().nextBreakLabel())
        assertEquals(2, matchup(first = 2).nextBreaker())
        assertEquals(2, matchup(first = 2, rule = BreakRule.LOSER).nextBreaker())
        assertEquals("Bo breaks first", matchup(first = 2).nextBreakLabel())
    }

    @Test fun onceGamesArePlayedTheTossNoLongerMattersForWinnerOrLoser() {
        assertEquals(1, matchup(winners = listOf(1), first = 2).nextBreaker())
        assertEquals(2, matchup(winners = listOf(1), first = 2, rule = BreakRule.LOSER).nextBreaker())
    }

    @Test fun takingTurnsCountsOnFromTheFirstBreaker() {
        // Nobody tossed: team 1 breaks game 1, team 2 game 2, and so on.
        assertEquals(1, matchup(rule = BreakRule.ALTERNATE).nextBreaker())
        assertEquals("Ann breaks first", matchup(rule = BreakRule.ALTERNATE).nextBreakLabel())
        assertEquals(2, matchup(winners = listOf(1), rule = BreakRule.ALTERNATE).nextBreaker())
        assertEquals(1, matchup(winners = listOf(1, 1), rule = BreakRule.ALTERNATE).nextBreaker())
        // Bo won the toss: Bo, Ann, Bo...
        assertEquals(2, matchup(rule = BreakRule.ALTERNATE, first = 2).nextBreaker())
        assertEquals(1, matchup(winners = listOf(2), rule = BreakRule.ALTERNATE, first = 2).nextBreaker())
    }

    @Test fun takingTurnsWrapsRoundThreeTeams() {
        val order = (0..4).map { n -> matchup(teams = 3, winners = List(n) { 1 }, rule = BreakRule.ALTERNATE, first = 2).nextBreaker() }
        assertEquals(listOf(2, 3, 1, 2, 3), order)
    }

    @Test fun loserBreaksIsOnlyOfferedHeadToHead() {
        assertEquals(BreakRule.values().toList(), matchup().availableBreakRules())
        assertEquals(listOf(BreakRule.WINNER, BreakRule.ALTERNATE), matchup(teams = 3).availableBreakRules())
        // A saved "loser breaks" falls back to the winner once a third team joins.
        val threeWay = matchup(teams = 3, winners = listOf(3), rule = BreakRule.LOSER)
        assertEquals(BreakRule.WINNER, threeWay.effectiveBreakRule)
        assertEquals(3, threeWay.nextBreaker())
    }

    @Test fun aTossForATeamThatNoLongerExistsIsIgnored() {
        assertNull(matchup(first = 4).nextBreaker())
        assertEquals(1, matchup(rule = BreakRule.ALTERNATE, first = 4).nextBreaker())
    }

    @Test fun talkBackHearsTheBreakAndTheRule() {
        assertEquals(
            "Next break: Ann. House rule: loser breaks",
            matchup(winners = listOf(2), rule = BreakRule.LOSER).nextBreakDescription()
        )
        assertEquals("First break: Bo. House rule: winner breaks", matchup(first = 2).nextBreakDescription())
        assertEquals("Nobody's broken yet. House rule: winner breaks", matchup().nextBreakDescription())
        assertEquals("First break: Ann. House rule: take turns", matchup(rule = BreakRule.ALTERNATE).nextBreakDescription())
    }

    @Test fun rulesRoundTripThroughTheirStorageKey() {
        for (rule in BreakRule.values()) assertEquals(rule, BreakRule.fromStorage(rule.storageKey))
        // Saves from before break rules existed have no key at all.
        assertEquals(BreakRule.WINNER, BreakRule.fromStorage(null))
        assertEquals(BreakRule.WINNER, BreakRule.fromStorage(""))
        assertEquals(BreakRule.WINNER, BreakRule.fromStorage("something-new"))
    }

    @Test fun theWonBarSaysWhoBreaksWhenItIsNotTheWinner() {
        assertEquals("Bo won", matchup(winners = listOf(2)).resultMessageWithBreak())
        assertEquals("Bo won · Ann breaks next", matchup(winners = listOf(2), rule = BreakRule.LOSER).resultMessageWithBreak())
        // Taking turns: Ann breaks game 3 and also won game 2, so nothing extra to say.
        assertEquals("Ann won", matchup(winners = listOf(2, 1), rule = BreakRule.ALTERNATE).resultMessageWithBreak())
        assertEquals("Ann won · Bo breaks next", matchup(winners = listOf(1), rule = BreakRule.ALTERNATE).resultMessageWithBreak())
    }
}
