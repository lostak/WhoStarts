package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests for the matchup model: names, win counts and the solids/stripes rule. */
class ModelsTest {
    private val sharks = Team(name = "The Sharks", players = listOf("Ann", "Bo"))
    private val duo = Team(players = listOf("Cy", "Di"))

    @Test fun displayNamePrefersCustomNameThenPlayersThenUnnamed() {
        assertEquals("The Sharks", sharks.displayName())
        assertEquals("Cy & Di", duo.displayName())
        assertEquals("Unnamed", Team().displayName())
        assertEquals("Cy & Di", Team(name = "  ", players = listOf("Cy", "Di")).displayName())
    }

    @Test fun winsAndLastWinnerFollowHistory() {
        val m = Matchup(teams = listOf(sharks, duo), history = mutableListOf(GameResult(1, 1), GameResult(2, 2), GameResult(3, 1)))
        assertEquals(2, m.winsFor(1))
        assertEquals(1, m.winsFor(2))
        assertEquals(1, m.lastWinner)
        assertNull(Matchup(teams = listOf(sharks, duo)).lastWinner)
    }

    @Test fun teamNameFallsBackForUnknownIndex() {
        val m = Matchup(teams = listOf(sharks, duo))
        assertEquals("The Sharks", m.teamName(1))
        assertEquals("Team 3", m.teamName(3))
    }

    @Test fun stripesIsTheOtherTeamOnlyHeadToHead() {
        assertEquals(2, Matchup(teams = listOf(sharks, duo), solidsTeam = 1).stripesTeam)
        assertEquals(1, Matchup(teams = listOf(sharks, duo), solidsTeam = 2).stripesTeam)
        assertNull(Matchup(teams = listOf(sharks, duo)).stripesTeam)
        val three = Matchup(teams = listOf(sharks, duo, Team(name = "Third")), solidsTeam = 1)
        assertFalse(three.isHeadToHead)
        assertNull(three.stripesTeam)
        assertTrue(Matchup(teams = listOf(sharks, duo)).isHeadToHead)
    }
}
