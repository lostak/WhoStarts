package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Plain JVM tests for a player's head-to-head card. */
class HeadToHeadTest {
    private fun solo(name: String) = Team(players = listOf(name))

    /** Results at the given timestamps, winners paired with times. */
    private fun matchup(vararg teams: Team, games: List<Pair<Long, Int>> = emptyList()) =
        Matchup(teams = teams.toList(), history = games.map { GameResult(it.first, it.second) }.toMutableList())

    private fun inOrder(vararg winners: Int, from: Long = 0) = winners.mapIndexed { i, w -> from + i to w }

    @Test fun recordAgainstAnOpponentAddsUpAcrossMatchups() {
        val singles = matchup(solo("Ann"), solo("Bo"), games = inOrder(1, 1, 2))
        val doubles = matchup(
            Team(players = listOf("Ann", "Cy")), Team(players = listOf("Bo", "Di")),
            games = inOrder(2, 1, from = 10)
        )
        val ann = playerProfile(listOf(singles, doubles), "Ann")!!
        assertEquals(5, ann.games)
        assertEquals(3, ann.wins)
        assertEquals(
            listOf(Rivalry("Bo", games = 5, wins = 3, losses = 2), Rivalry("Di", games = 2, wins = 1, losses = 1)),
            ann.rivals
        )
        assertEquals(listOf(Partnership("Cy", games = 2, wins = 1)), ann.partners)
    }

    @Test fun inAThreeWayAGameWonBySomeoneElseIsNeitherAWinNorALoss() {
        val m = matchup(solo("Ann"), solo("Bo"), solo("Cy"), games = inOrder(1, 3, 3, 2))
        val vsBo = playerProfile(listOf(m), "Ann")!!.rivals.first { it.opponent == "Bo" }
        assertEquals(Rivalry("Bo", games = 4, wins = 1, losses = 1), vsBo)
        assertEquals(2, vsBo.othersWon)
        assertEquals("1–1 · 2 won by others", vsBo.recordLabel())
        assertEquals("Against Bo: 1 win, 1 loss, 2 games won by someone else", vsBo.spokenSummary())
    }

    @Test fun namesMatchIgnoringCaseKeepingFirstSpelling() {
        val a = matchup(solo("Ann"), solo("Bo"), games = inOrder(1))
        val b = matchup(solo(" ann "), solo("BO"), games = inOrder(2, from = 5))
        val profile = playerProfile(listOf(a, b), "ANN")!!
        assertEquals("Ann", profile.name)
        assertEquals(listOf(Rivalry("Bo", games = 2, wins = 1, losses = 1)), profile.rivals)
    }

    @Test fun rivalsAreOrderedByMostGamesThenName() {
        val m1 = matchup(solo("Ann"), solo("Cy"), games = inOrder(1))
        val m2 = matchup(solo("Ann"), solo("bo"), games = inOrder(1))
        val m3 = matchup(solo("Ann"), solo("Di"), games = inOrder(2, 2, 2))
        val names = playerProfile(listOf(m1, m2, m3), "Ann")!!.rivals.map { it.opponent }
        assertEquals(listOf("Di", "bo", "Cy"), names)
    }

    @Test fun formAndRunFollowTimeAcrossMatchups() {
        // Ann's games interleave across two matchups: W(1) L(2) W(3) W(4) W(5)
        val vsBo = matchup(solo("Ann"), solo("Bo"), games = listOf(1L to 1, 3L to 1, 5L to 1))
        val vsCy = matchup(solo("Cy"), solo("Ann"), games = listOf(2L to 1, 4L to 2))
        val ann = playerProfile(listOf(vsBo, vsCy), "Ann")!!
        assertEquals(listOf(true, false, true, true, true), ann.recentForm)
        assertEquals(3, ann.currentRun)
        assertEquals("Won the last 3 games", ann.runLabel())
        assertEquals("Last 5 games, oldest first: won 1, lost 1, won 3", ann.recentFormDescription())

        val cy = playerProfile(listOf(vsBo, vsCy), "Cy")!!
        assertEquals(listOf(true, false), cy.recentForm)
        assertEquals(-1, cy.currentRun)
        assertNull(cy.runLabel())
    }

    @Test fun formIsCappedToTheLatestGames() {
        val m = matchup(solo("Ann"), solo("Bo"), games = inOrder(1, 1, 2, 2, 2))
        val bo = playerProfile(listOf(m), "Bo", formLength = 3)!!
        assertEquals(listOf(true, true, true), bo.recentForm)
        val ann = playerProfile(listOf(m), "Ann")!!
        assertEquals(-3, ann.currentRun)
        assertEquals("Lost the last 3 games", ann.runLabel())
    }

    @Test fun aPlayerWithNoGamesHasAnEmptyCard() {
        val m = matchup(solo("Ann"), solo("Bo"))
        val ann = playerProfile(listOf(m), "Ann")!!
        assertEquals(0, ann.games)
        assertEquals(0, ann.currentRun)
        assertEquals(emptyList<Boolean>(), ann.recentForm)
        assertEquals(listOf(Rivalry("Bo", 0, 0, 0)), ann.rivals)
        assertEquals("No games recorded yet", ann.recentFormDescription())
    }

    @Test fun anUnknownPlayerHasNoCard() {
        val m = matchup(solo("Ann"), solo("Bo"), games = inOrder(1))
        assertNull(playerProfile(listOf(m), "Zed"))
        assertNull(playerProfile(emptyList(), "Ann"))
    }

    @Test fun teamsWithoutPlayersAreRivalsByTeamName() {
        val m = matchup(Team(name = "The Sharks"), solo("Bo"), games = inOrder(2, 2))
        val bo = playerProfile(listOf(m), "Bo")!!
        assertEquals(listOf(Rivalry("The Sharks", 2, 2, 0)), bo.rivals)
    }

    @Test fun labels() {
        val r = Rivalry("Bo", games = 6, wins = 4, losses = 2)
        assertEquals("4–2", r.recordLabel())
        assertEquals("Against Bo: 4 wins, 2 losses", r.spokenSummary())
        assertEquals("Against Bo: 1 win, 1 loss", Rivalry("Bo", 2, 1, 1).spokenSummary())

        val p = Partnership("Cy", games = 4, wins = 3)
        assertEquals("3–1", p.recordLabel())
        assertEquals("With Cy: 3 wins, 1 loss", p.spokenSummary())
        assertEquals("Last game: lost 1", PlayerProfile("A", 1, 0, emptyList(), emptyList(), listOf(false), -1).recentFormDescription())
    }
}
