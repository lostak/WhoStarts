package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Plain JVM tests for keeping results, solids and the coin toss on the right
 * team when teams are edited in settings.
 */
class TeamIdsTest {
    private val ann = Team(players = listOf("Ann"))
    private val bo = Team(players = listOf("Bo"))
    private val cy = Team(players = listOf("Cy"))

    private fun matchup(vararg winners: Int, teams: List<Team> = listOf(ann, bo, cy)) =
        Matchup(teams = teams, history = winners.mapIndexed { i, w -> GameResult(1_000L + i, w) }.toMutableList())

    @Test fun theTossIsRememberedByTeamId() {
        val m = matchup().withFirstBreaker(3)
        assertEquals(cy.id, m.firstBreakerId)
        assertEquals(3, m.firstBreaker)
        // Unknown team, or the same team again: nothing changes.
        assertSame(m, m.withFirstBreaker(4))
        assertSame(m, m.withFirstBreaker(3))
    }

    @Test fun removingAnEarlierTeamKeepsTheTossWithTheSameTeam() {
        // Cy won the toss; Ann is removed, so Cy moves from position 3 to 2.
        val m = matchup().withFirstBreaker(3).withTeams(listOf(bo, cy))
        assertEquals(2, m.firstBreaker)
        assertEquals("Cy breaks first", m.nextBreakLabel())
    }

    @Test fun removingTheTossWinnerClearsTheToss() {
        val m = matchup().withFirstBreaker(2).withTeams(listOf(ann, cy))
        assertNull(m.firstBreakerId)
        assertNull(m.firstBreaker)
        assertNull(m.nextBreakLabel())
    }

    @Test fun reorderingTeamsKeepsTheTossAndEveryResultWithItsTeam() {
        val m = matchup(1, 3, 3, 2).withFirstBreaker(1).withTeams(listOf(cy, ann, bo))
        assertEquals(2, m.firstBreaker)
        assertEquals(listOf(2, 1, 1, 3), m.history.map { it.winnerTeam })
        assertEquals(2, m.winsFor(1)) // Cy
        // Timestamps (and so game order) are untouched.
        assertEquals(listOf(1_000L, 1_001L, 1_002L, 1_003L), m.history.map { it.timestamp })
    }

    @Test fun removingTheMiddleTeamDropsOnlyItsResults() {
        // Before team ids, Bo's two wins would have been handed to Cy and Cy's dropped.
        val m = matchup(1, 2, 3, 2, 3).withTeams(listOf(ann, cy))
        assertEquals(listOf(1, 2, 2), m.history.map { it.winnerTeam })
        assertEquals("Cy", m.teamName(2))
        assertEquals(2, m.winsFor(2))
    }

    @Test fun renamingAndAddingTeamsKeepsEverything() {
        val renamed = ann.copy(name = "The Sharks")
        val di = Team(players = listOf("Di"))
        val m = matchup(1, 2, 1, teams = listOf(ann, bo)).withFirstBreaker(2).withTeams(listOf(renamed, bo, di))
        assertEquals(listOf(1, 2, 1), m.history.map { it.winnerTeam })
        assertEquals("The Sharks", m.teamName(1))
        assertEquals(2, m.firstBreaker)
    }

    @Test fun solidsFollowsItsTeamAndOnlyWhileHeadToHead() {
        val twoWay = matchup(teams = listOf(ann, bo)).copy(solidsTeam = 2)
        // Adding a third team ends solids/stripes.
        assertNull(twoWay.withTeams(listOf(ann, bo, cy)).solidsTeam)
        // Once Ann leaves, Bo v Cy is head-to-head and Bo (now team 1) keeps solids.
        val threeWay = matchup().copy(solidsTeam = 2)
        assertEquals(1, threeWay.withTeams(listOf(bo, cy)).solidsTeam)
        // Recolouring a head-to-head team keeps its ball group.
        assertEquals(2, twoWay.withTeams(listOf(ann, bo.copy(colorArgb = 0xFF00FF00.toInt()))).solidsTeam)
    }

    @Test fun teamsWithoutTheOldIdsFallBackToPositions() {
        // A caller that rebuilt the teams without ids must not wipe the history.
        val fresh = listOf(Team(players = listOf("Ann")), Team(players = listOf("Bo")))
        val m = matchup(1, 2, 3, 2).withFirstBreaker(2).withTeams(fresh)
        assertEquals(listOf(1, 2, 2), m.history.map { it.winnerTeam })
        assertEquals(fresh[1].id, m.firstBreakerId)
    }
}
