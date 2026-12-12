package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests for the "Highlights" on a player card. */
class HighlightsTest {
    private fun solo(name: String) = Team(players = listOf(name))

    private fun matchup(vararg teams: Team, games: List<Pair<Long, Int>> = emptyList()) =
        Matchup(teams = teams.toList(), history = games.map { GameResult(it.first, it.second) }.toMutableList())

    private fun inOrder(vararg winners: Int, from: Long = 0) = winners.mapIndexed { i, w -> from + i to w }

    private fun List<Highlight>.of(kind: HighlightKind) = firstOrNull { it.kind == kind }

    @Test fun longestWinRunCountsTheBestStretch() {
        assertEquals(0, longestWinRun(emptyList()))
        assertEquals(0, longestWinRun(listOf(false, false)))
        assertEquals(3, longestWinRun(listOf(true, false, true, true, true, false, true)))
    }

    @Test fun bestRunSpansMatchupsInTimeOrder() {
        // Ann wins at t=1, 3, 5 against Bo and at t=2, 4 against Cy: five in a row overall.
        val vsBo = matchup(solo("Ann"), solo("Bo"), games = listOf(1L to 1, 3L to 1, 5L to 1, 7L to 2))
        val vsCy = matchup(solo("Ann"), solo("Cy"), games = listOf(0L to 2, 2L to 1, 4L to 1))
        val run = playerProfile(listOf(vsBo, vsCy), "Ann")!!.highlights().of(HighlightKind.BEST_RUN)!!
        assertEquals("5 in a row", run.value)
        assertEquals("Best run: 5 wins in a row", run.spoken)
    }

    @Test fun bestRunSaysWhenItIsStillGoing() {
        val m = matchup(solo("Ann"), solo("Bo"), games = inOrder(2, 1, 1, 1))
        val run = playerProfile(listOf(m), "Ann")!!.highlights().of(HighlightKind.BEST_RUN)!!
        assertEquals("3 in a row · still going", run.value)
        assertEquals("Best run: 3 wins in a row, and it's still going", run.spoken)
    }

    @Test fun noBestRunForASingleWin() {
        val m = matchup(solo("Ann"), solo("Bo"), games = inOrder(1, 2, 1, 2))
        assertNull(playerProfile(listOf(m), "Ann")!!.highlights().of(HighlightKind.BEST_RUN))
    }

    @Test fun favouriteAndToughestOpponents() {
        val vsBo = matchup(solo("Ann"), solo("Bo"), games = inOrder(1, 1, 1, 2))          // 3–1
        val vsCy = matchup(solo("Ann"), solo("Cy"), games = inOrder(2, 2, 1, 2, from = 10)) // 1–3
        val vsDi = matchup(solo("Ann"), solo("Di"), games = inOrder(1, 1, 2, from = 20))    // 2–1
        val h = playerProfile(listOf(vsBo, vsCy, vsDi), "Ann")!!.highlights()

        val fav = h.of(HighlightKind.FAVOURITE_OPPONENT)!!
        assertEquals("Bo · 3–1", fav.value)
        assertEquals("Favourite opponent: Bo, 3 wins, 1 loss", fav.spoken)
        assertTrue(fav.good)

        val tough = h.of(HighlightKind.TOUGHEST_OPPONENT)!!
        assertEquals("Cy · 1–3", tough.value)
        assertEquals("Toughest opponent: Cy, 1 win, 3 losses", tough.spoken)
        assertFalse(tough.good)
    }

    @Test fun opponentHighlightsNeedTwoOpponentsWithEnoughGames() {
        val vsBo = matchup(solo("Ann"), solo("Bo"), games = inOrder(1, 1, 1, 2))
        val vsCy = matchup(solo("Ann"), solo("Cy"), games = inOrder(2, 2, from = 10)) // only 2 games
        val h = playerProfile(listOf(vsBo, vsCy), "Ann")!!.highlights()
        assertNull(h.of(HighlightKind.FAVOURITE_OPPONENT))
        assertNull(h.of(HighlightKind.TOUGHEST_OPPONENT))
    }

    @Test fun anEvenRecordIsNeitherFavouriteNorToughest() {
        val vsBo = matchup(solo("Ann"), solo("Bo"), games = inOrder(1, 2, 1, 2))
        val vsCy = matchup(solo("Ann"), solo("Cy"), games = inOrder(1, 1, 2, from = 10))
        val h = playerProfile(listOf(vsBo, vsCy), "Ann")!!.highlights()
        assertEquals("Cy · 2–1", h.of(HighlightKind.FAVOURITE_OPPONENT)!!.value)
        assertNull(h.of(HighlightKind.TOUGHEST_OPPONENT))
    }

    @Test fun tiesGoToTheBiggerRecordThenTheName() {
        val vsBo = matchup(solo("Ann"), solo("Bo"), games = inOrder(1, 1, 1))              // 3–0
        val vsCy = matchup(solo("Ann"), solo("Cy"), games = inOrder(1, 1, 1, 1, from = 10)) // 4–0
        val vsAl = matchup(solo("Ann"), solo("Al"), games = inOrder(1, 1, 1, 1, from = 20)) // 4–0
        val h = playerProfile(listOf(vsBo, vsCy, vsAl), "Ann")!!.highlights()
        assertEquals("Al · 4–0", h.of(HighlightKind.FAVOURITE_OPPONENT)!!.value)
    }

    @Test fun gamesAThirdTeamWonDontCountTowardsOpponentHighlights() {
        // Ann vs Bo vs Cy: Cy wins most, but against Bo Ann is 3–0 in the decided games.
        val threeWay = matchup(solo("Ann"), solo("Bo"), solo("Cy"), games = inOrder(1, 3, 1, 3, 1, 3, 3))
        val h = playerProfile(listOf(threeWay), "Ann")!!.highlights()
        assertEquals("Bo · 3–0", h.of(HighlightKind.FAVOURITE_OPPONENT)!!.value)
        assertEquals("Cy · 3–4", h.of(HighlightKind.TOUGHEST_OPPONENT)!!.value)
    }

    @Test fun bestPartnerAmongTwoOrMore() {
        val withBo = matchup(Team(players = listOf("Ann", "Bo")), solo("Cy"), games = inOrder(1, 1, 1, 2))
        val withDi = matchup(Team(players = listOf("Ann", "Di")), solo("Cy"), games = inOrder(1, 2, 2, from = 10))
        val best = playerProfile(listOf(withBo, withDi), "Ann")!!.highlights().of(HighlightKind.BEST_PARTNER)!!
        assertEquals("Bo · 3–1", best.value)
        assertEquals("Best partner: Bo, 3 wins together, 1 loss", best.spoken)

        // With only one regular partner the Partners list already says it all.
        assertNull(playerProfile(listOf(withBo), "Ann")!!.highlights().of(HighlightKind.BEST_PARTNER))
    }

    @Test fun heatingUpAfterAColdStart() {
        // 10 earlier games at 30%, then 8 of the last 10.
        val earlier = List(10) { if (it < 3) 1 else 2 }
        val recent = List(10) { if (it < 8) 1 else 2 }
        val m = matchup(solo("Ann"), solo("Bo"), games = inOrder(*(earlier + recent).toIntArray()))
        val ann = playerProfile(listOf(m), "Ann")!!.highlights()
        val trend = ann.of(HighlightKind.HEATING_UP)!!
        assertEquals("8 of last 10 · 30% before", trend.value)
        assertEquals("Heating up: won 8 of the last 10 games, up from 30 percent before that", trend.spoken)

        val bo = playerProfile(listOf(m), "Bo")!!.highlights().of(HighlightKind.COOLING_OFF)!!
        assertEquals("2 of last 10 · 70% before", bo.value)
        assertFalse(bo.good)
    }

    @Test fun noTrendWhenFormIsSteadyOrThereIsTooLittleToGoOn() {
        val steady = List(20) { if (it % 2 == 0) 1 else 2 }
        val m = matchup(solo("Ann"), solo("Bo"), games = inOrder(*steady.toIntArray()))
        val h = playerProfile(listOf(m), "Ann")!!.highlights()
        assertNull(h.of(HighlightKind.HEATING_UP))
        assertNull(h.of(HighlightKind.COOLING_OFF))

        // A 10-game hot streak after only 9 earlier games isn't enough history yet.
        val short = matchup(solo("Ann"), solo("Bo"), games = inOrder(*(List(9) { 2 } + List(10) { 1 }).toIntArray()))
        assertNull(playerProfile(listOf(short), "Ann")!!.highlights().of(HighlightKind.HEATING_UP))
    }

    @Test fun aSwingJustUnderTheThresholdIsSteady() {
        // Earlier 50%, last 10 at 60%: a 10-point move, not enough.
        val earlier = List(10) { if (it % 2 == 0) 1 else 2 }
        val recent = List(10) { if (it < 6) 1 else 2 }
        val m = matchup(solo("Ann"), solo("Bo"), games = inOrder(*(earlier + recent).toIntArray()))
        assertNull(playerProfile(listOf(m), "Ann")!!.highlights().of(HighlightKind.HEATING_UP))
    }

    @Test fun highlightsComeInCardOrder() {
        val earlier = List(10) { if (it < 3) 1 else 2 }
        val recent = List(10) { 1 }
        val vsBo = matchup(solo("Ann"), solo("Bo"), games = inOrder(*(earlier + recent).toIntArray()))
        val vsCy = matchup(solo("Ann"), solo("Cy"), games = inOrder(2, 2, 2, from = 100))
        val kinds = playerProfile(listOf(vsBo, vsCy), "Ann")!!.highlights().map { it.kind }
        assertEquals(
            listOf(HighlightKind.BEST_RUN, HighlightKind.HEATING_UP, HighlightKind.FAVOURITE_OPPONENT, HighlightKind.TOUGHEST_OPPONENT),
            kinds
        )
    }

    @Test fun nothingForAPlayerWithNoGames() {
        val m = matchup(solo("Ann"), solo("Bo"))
        assertEquals(emptyList<Highlight>(), playerProfile(listOf(m), "Ann")!!.highlights())
    }
}
