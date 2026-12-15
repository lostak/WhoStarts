package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/** Plain JVM tests for the leaderboard's All time / This month / This year filter. */
class PeriodsTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val now = at(2026, 12, 12, 21)

    private fun at(y: Int, mo: Int, d: Int, h: Int = 20) =
        LocalDateTime.of(y, mo, d, h, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun solo(name: String) = Team(players = listOf(name))

    private fun matchup(a: String, b: String, vararg games: Pair<Long, Int>) =
        Matchup(teams = listOf(solo(a), solo(b)), history = games.map { GameResult(it.first, it.second) }.toMutableList())

    // Ann v Bo: two games last year, one in November, two this month (Bo won both).
    private val annBo = matchup(
        "Ann", "Bo",
        at(2025, 6, 1) to 1, at(2025, 12, 31, 23) to 1,
        at(2026, 11, 30, 23) to 1,
        at(2026, 12, 1, 0) to 2, at(2026, 12, 11) to 2
    )
    // Ann v Cy: only played last year.
    private val annCy = matchup("Ann", "Cy", at(2025, 3, 3) to 2)
    // Di v Ed: never played.
    private val diEd = matchup("Di", "Ed")
    private val all = listOf(annBo, annCy, diEd)

    @Test fun periodsStartAtMidnightOnTheFirst() {
        assertNull(Period.ALL_TIME.start(now, utc))
        assertEquals(at(2026, 12, 1, 0), Period.THIS_MONTH.start(now, utc))
        assertEquals(at(2026, 1, 1, 0), Period.THIS_YEAR.start(now, utc))
    }

    @Test fun periodsFollowTheLocalCalendar() {
        // 23:30 UTC on 30 Nov is already 1 Dec in Tokyo.
        val tokyo = ZoneId.of("Asia/Tokyo")
        val lateNov = at(2026, 11, 30, 23) + 30 * 60_000L
        assertEquals("December 2026", Period.THIS_MONTH.title(lateNov, tokyo, Locale.UK))
        assertEquals("November 2026", Period.THIS_MONTH.title(lateNov, utc, Locale.UK))
    }

    @Test fun playedSinceTrimsHistoryAndDropsEmptyMatchups() {
        val month = all.playedSince(Period.THIS_MONTH.start(now, utc))
        assertEquals(listOf(annBo.id), month.map { it.id })
        assertEquals(listOf(2, 2), month[0].history.map { it.winnerTeam })
        // The originals aren't touched.
        assertEquals(5, annBo.history.size)
        assertEquals(all, all.playedSince(null))
    }

    @Test fun thisMonthListsOnlyWhoPlayed() {
        val month = periodStandings(all, Period.THIS_MONTH, now, utc)
        assertEquals(listOf("Bo" to 2, "Ann" to 0), month.map { it.name to it.wins })
        assertEquals(listOf(2, 2), month.map { it.games })
    }

    @Test fun thisYearIncludesNovemberButNotLastYear() {
        val year = periodStandings(all, Period.THIS_YEAR, now, utc)
        assertEquals(listOf("Bo" to 2, "Ann" to 1), year.map { it.name to it.wins })
        assertEquals(3, year.first { it.name == "Ann" }.games)
    }

    @Test fun allTimeKeepsEveryoneLikeBefore() {
        assertEquals(playerStandings(all), periodStandings(all, Period.ALL_TIME, now, utc))
        assertEquals(5, periodStandings(all, Period.ALL_TIME, now, utc).size)
    }

    @Test fun scopeLabelNamesThePeriodAndItsGames() {
        assertEquals("Across all 3 matchups", periodScopeLabel(all, Period.ALL_TIME, now, utc, Locale.UK))
        assertEquals("Across 1 matchup", periodScopeLabel(listOf(annBo), Period.ALL_TIME, now, utc, Locale.UK))
        // A first run: the leaderboard from the menu before any matchup exists.
        assertEquals("No matchups yet", periodScopeLabel(emptyList(), Period.ALL_TIME, now, utc, Locale.UK))
        assertEquals("December 2026 · 2 games", periodScopeLabel(all, Period.THIS_MONTH, now, utc, Locale.UK))
        assertEquals("2026 · 3 games", periodScopeLabel(all, Period.THIS_YEAR, now, utc, Locale.UK))
        val january = at(2027, 1, 2)
        assertEquals("January 2027 · no games yet", periodScopeLabel(all, Period.THIS_MONTH, january, utc, Locale.UK))
        assertEquals("No games in January 2027 yet. Switch to All time to see every result.",
            Period.THIS_MONTH.emptyMessage(january, utc, Locale.UK))
    }
}
