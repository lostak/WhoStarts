package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests for the cross-matchup player leaderboard. */
class LeaderboardTest {
    private fun results(vararg winners: Int) =
        winners.mapIndexed { i, w -> GameResult(i.toLong(), w) }.toMutableList()

    private fun matchup(vararg teams: Team, winners: IntArray = intArrayOf()) =
        Matchup(teams = teams.toList(), history = results(*winners))

    private fun solo(name: String) = Team(players = listOf(name))

    @Test fun countsGamesAndWinsAcrossMatchups() {
        val annVsBo = matchup(solo("Ann"), solo("Bo"), winners = intArrayOf(1, 1, 2))
        val annVsCy = matchup(solo("Ann"), solo("Cy"), winners = intArrayOf(2, 1))
        val table = playerStandings(listOf(annVsBo, annVsCy)).associateBy { it.name }

        assertEquals(PlayerStanding("Ann", games = 5, wins = 3, matchups = 2), table["Ann"])
        assertEquals(PlayerStanding("Bo", games = 3, wins = 1, matchups = 1), table["Bo"])
        assertEquals(PlayerStanding("Cy", games = 2, wins = 1, matchups = 1), table["Cy"])
        assertEquals(2, table.getValue("Ann").losses)
        assertEquals(60, table.getValue("Ann").winPercent)
    }

    @Test fun everyPlayerOnADoublesTeamSharesTheWin() {
        val doubles = matchup(
            Team(name = "Sharks", players = listOf("Ann", "Bo")),
            Team(players = listOf("Cy", "Di")),
            winners = intArrayOf(1, 1, 2)
        )
        val table = playerStandings(listOf(doubles)).associateBy { it.name }
        assertEquals(2, table.getValue("Ann").wins)
        assertEquals(2, table.getValue("Bo").wins)
        assertEquals(1, table.getValue("Cy").wins)
        assertEquals(3, table.getValue("Di").games)
        // Players are listed, not the team name.
        assertTrue("Sharks" !in table)
    }

    @Test fun aTeamWithNoPlayersCountsUnderItsTeamName() {
        val m = matchup(Team(name = "The Sharks"), solo("Bo"), winners = intArrayOf(1))
        val names = playerStandings(listOf(m)).map { it.name }
        assertEquals(listOf("The Sharks", "Bo"), names)
    }

    @Test fun namesMatchIgnoringCaseAndSpacesKeepingFirstSpelling() {
        val first = matchup(solo("Ann"), solo("Bo"), winners = intArrayOf(1))
        val second = matchup(solo(" ann "), solo("BO"), winners = intArrayOf(1))
        val standings = playerStandings(listOf(first, second))
        assertEquals(2, standings.size)
        assertEquals(PlayerStanding("Ann", games = 2, wins = 2, matchups = 2), standings[0])
        assertEquals(PlayerStanding("Bo", games = 2, wins = 0, matchups = 2), standings[1])
    }

    @Test fun aPlayerOnTwoTeamsOfOneMatchupCountsEachGameOnce() {
        // Odd, but possible to enter: Ann plays in both teams of a three-way.
        val m = matchup(solo("Ann"), Team(players = listOf("Ann", "Bo")), solo("Cy"), winners = intArrayOf(1, 2, 3))
        val ann = playerStandings(listOf(m)).first { it.name == "Ann" }
        assertEquals(3, ann.games)
        assertEquals(2, ann.wins)
        assertEquals(1, ann.matchups)
    }

    @Test fun sortsByWinsThenWinRateThenFewerGamesThenName() {
        val m1 = matchup(solo("Ann"), solo("Bo"), winners = intArrayOf(1, 1, 1, 2, 2, 2))  // Ann 3/6, Bo 3/6
        val m2 = matchup(solo("Cy"), solo("Di"), winners = intArrayOf(1, 1, 1, 2))        // Cy 3/4, Di 1/4
        val m3 = matchup(solo("Eve"), solo("Fay"))                                      // no games
        val order = playerStandings(listOf(m1, m2, m3)).map { it.name }
        assertEquals(listOf("Cy", "Ann", "Bo", "Di", "Eve", "Fay"), order)
    }

    @Test fun ranksShareAPlaceOnIdenticalRecordsAndSkipPlayersWithoutGames() {
        val m1 = matchup(solo("Ann"), solo("Bo"), winners = intArrayOf(1, 1, 1, 2, 2, 2))
        val m2 = matchup(solo("Cy"), solo("Di"), winners = intArrayOf(1, 1, 1, 2))
        val m3 = matchup(solo("Eve"), solo("Fay"))
        val standings = playerStandings(listOf(m1, m2, m3))
        assertEquals(listOf(1, 2, 2, 4, null, null), leaderboardRanks(standings))
        assertEquals(emptyList<Int?>(), leaderboardRanks(emptyList()))
    }

    @Test fun winPercentRoundsToNearestWhole() {
        assertEquals(0, PlayerStanding("A", 0, 0, 1).winPercent)
        assertEquals(67, PlayerStanding("A", 3, 2, 1).winPercent)
        assertEquals(33, PlayerStanding("A", 3, 1, 1).winPercent)
        assertEquals(100, PlayerStanding("A", 2, 2, 1).winPercent)
    }

    @Test fun recordLabelAndSpokenSummary() {
        val ann = PlayerStanding("Ann", games = 20, wins = 12, matchups = 3)
        assertEquals("12–8 · 60% · 3 matchups", ann.recordLabel())
        assertEquals("1st, Ann: 12 wins, 8 losses, 60 percent, across 3 matchups", ann.spokenSummary(1))

        val bo = PlayerStanding("Bo", games = 2, wins = 1, matchups = 1)
        assertEquals("1–1 · 50% · 1 matchup", bo.recordLabel())
        assertEquals("2nd, Bo: 1 win, 1 loss, 50 percent, in 1 matchup", bo.spokenSummary(2))

        val cy = PlayerStanding("Cy", games = 0, wins = 0, matchups = 1)
        assertEquals("No games yet", cy.recordLabel())
        assertEquals("Cy: no games yet", cy.spokenSummary(null))
    }

    @Test fun ordinalsHandleTheTeens() {
        assertEquals(
            listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "23rd", "101st", "111th"),
            listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 101, 111).map { ordinal(it) }
        )
    }

    @Test fun noMatchupsMeansAnEmptyBoard() {
        assertTrue(playerStandings(emptyList()).isEmpty())
    }
}
