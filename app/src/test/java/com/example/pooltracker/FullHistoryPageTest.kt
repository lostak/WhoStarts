package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Test

/** History's "Full history" lists the newest games a page at a time. */
class FullHistoryPageTest {

    private fun matchup(games: Int) = Matchup(
        teams = listOf(Team(players = listOf("Ann")), Team(players = listOf("Bo"))),
        history = (1..games).map { GameResult(it * 1_000L, if (it % 3 == 0) 2 else 1) }.toMutableList()
    )

    @Test
    fun listsTheNewestFirstAndCountsTheRest() {
        val (listed, older) = matchup(120).fullHistoryPage(FULL_HISTORY_PAGE)
        assertEquals(50, listed.size)
        assertEquals(120_000L, listed.first().timestamp)
        assertEquals(71_000L, listed.last().timestamp)
        assertEquals(70, older)
    }

    @Test
    fun showMoreAddsAPageUntilEverythingIsListed() {
        val m = matchup(120)
        assertEquals(20, m.fullHistoryPage(2 * FULL_HISTORY_PAGE).second)
        val (all, none) = m.fullHistoryPage(3 * FULL_HISTORY_PAGE)
        assertEquals(120, all.size)
        assertEquals(1_000L, all.last().timestamp)
        assertEquals(0, none)
    }

    @Test
    fun aShortHistoryIsListedWhole() {
        val (listed, older) = matchup(7).fullHistoryPage(FULL_HISTORY_PAGE)
        assertEquals(listOf(7_000L, 6_000L, 5_000L, 4_000L, 3_000L, 2_000L, 1_000L), listed.map { it.timestamp })
        assertEquals(0, older)
        assertEquals(0 to 0, matchup(0).fullHistoryPage(FULL_HISTORY_PAGE).let { it.first.size to it.second })
    }
}

/** Round badges with a letter or number in them grow with the phone's font size. */
class BadgeSizeTest {
    @Test
    fun badgesGrowWithLargeTextUpToAPoint() {
        assertEquals(26f, badgeSizeDp(26f, 1f), 0.01f)
        assertEquals(26f, badgeSizeDp(26f, 0.85f), 0.01f) // never smaller than designed
        assertEquals(39f, badgeSizeDp(26f, 1.5f), 0.01f)
        assertEquals(51f, badgeSizeDp(30f, 2f), 0.01f) // capped at 1.7x at 200%
    }
}

/** History's Momentum chart dots every game only while there's room between them. */
class ChartDotsTest {
    @Test
    fun aShortHistoryGetsADotPerGameALongOneDoesNot() {
        // A 300px chart, dots 12px apart at least.
        assertEquals(true, chartShowsEveryDot(1, 300f, 12f))
        assertEquals(true, chartShowsEveryDot(20, 300f, 12f))
        assertEquals(true, chartShowsEveryDot(26, 300f, 12f)) // exactly 12px apart
        assertEquals(false, chartShowsEveryDot(27, 300f, 12f))
        assertEquals(false, chartShowsEveryDot(909, 300f, 12f))
    }
}
