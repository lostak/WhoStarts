package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Test

/** Plain JVM tests for the History charts' data and their screen-reader summaries. */
class ChartDescriptionsTest {
    private val a = Team(name = "Ann")
    private val b = Team(name = "Bo")
    private val c = Team(name = "Cy")
    private val d = Team(name = "Dee")
    private val threeWay = listOf(a, b, c)

    /** Builds a matchup whose history is the given winners, oldest first. */
    private fun played(vararg winners: Int, teams: List<Team> = listOf(a, b)) =
        Matchup(teams = teams, history = winners.mapIndexed { i, w -> GameResult(i.toLong(), w) }.toMutableList())

    @Test fun momentumIsTheRunningDifferential() {
        assertEquals(emptyList<Int>(), played().momentum())
        assertEquals(listOf(-1, 0, 1), played(2, 1, 1).momentum())
    }

    @Test fun cumulativeWinsStartAtZeroForEveryTeam() {
        assertEquals(listOf(listOf(0), listOf(0), listOf(0)), played(teams = threeWay).cumulativeWins())
        assertEquals(
            listOf(listOf(0, 1, 1, 2), listOf(0, 0, 0, 0), listOf(0, 0, 1, 1)),
            played(1, 3, 1, teams = threeWay).cumulativeWins()
        )
    }

    @Test fun momentumDescriptionGivesStandingAndBiggestLeads() {
        assertEquals("No games recorded yet", played().momentumDescription())
        // Differential: -1, 0, 1, 2, 3, 2, 1, 2
        assertEquals(
            "Momentum chart, 8 games: Ann ahead by 2. Biggest leads: Ann by 3 at game 5, Bo by 1 at game 1",
            played(2, 1, 1, 1, 1, 2, 2, 1).momentumDescription()
        )
        assertEquals(
            "Momentum chart, 2 games: level. Biggest lead: Ann by 1 at game 1",
            played(1, 2).momentumDescription()
        )
        assertEquals(
            "Momentum chart, 3 games: Bo ahead by 3. Biggest lead: Bo by 3 at game 3",
            played(2, 2, 2).momentumDescription()
        )
        assertEquals(
            "Momentum chart, 1 game: Ann ahead by 1. Biggest lead: Ann by 1 at game 1",
            played(1).momentumDescription()
        )
    }

    @Test fun cumulativeWinsDescriptionRanksTeamsAndSaysHowLongTheLeaderHasLed() {
        assertEquals("No games recorded yet", played(teams = threeWay).cumulativeWinsDescription())
        // Ann is tied with Bo after game 5, then alone in front from game 6 on.
        assertEquals(
            "Cumulative wins chart, 9 games: Ann 5, Bo 2, Cy 2. Ann has led since game 6",
            played(2, 1, 1, 3, 2, 1, 3, 1, 1, teams = threeWay).cumulativeWinsDescription()
        )
        assertEquals(
            "Cumulative wins chart, 3 games: Cy 2, Ann 1, Bo 0. Cy has led from the start",
            played(3, 3, 1, teams = threeWay).cumulativeWinsDescription()
        )
    }

    @Test fun cumulativeWinsDescriptionHandlesTies() {
        assertEquals(
            "Cumulative wins chart, 5 games: Ann 2, Bo 2, Cy 1. Ann and Bo tied for the lead",
            played(1, 2, 3, 1, 2, teams = threeWay).cumulativeWinsDescription()
        )
        assertEquals(
            "Cumulative wins chart, 3 games: Ann 1, Bo 1, Cy 1. All level",
            played(1, 2, 3, teams = threeWay).cumulativeWinsDescription()
        )
        assertEquals(
            "Cumulative wins chart, 3 games: Ann 1, Bo 1, Cy 1, Dee 0. Ann, Bo and Cy tied for the lead",
            played(1, 2, 3, teams = listOf(a, b, c, d)).cumulativeWinsDescription()
        )
    }
}
