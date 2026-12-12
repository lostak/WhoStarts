package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/** Plain JVM tests for the All time / This month / This year filter on a matchup's History. */
class HistoryPeriodTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val now = at(2026, 12, 12, 21)

    private fun at(y: Int, mo: Int, d: Int, h: Int = 20) =
        LocalDateTime.of(y, mo, d, h, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    // Ann v Bo: Ann won all three games last year and in November; Bo won both in December.
    private val annBo = Matchup(
        teams = listOf(Team(name = "Ann"), Team(name = "Bo")),
        history = listOf(
            at(2025, 6, 1) to 1, at(2025, 12, 31, 23) to 1,
            at(2026, 11, 30, 23) to 1,
            at(2026, 12, 1, 0) to 2, at(2026, 12, 11) to 2
        ).map { GameResult(it.first, it.second) }.toMutableList()
    )

    @Test fun allTimeIsTheMatchupItself() {
        assertSame(annBo, annBo.inPeriod(Period.ALL_TIME, now, utc))
    }

    @Test fun aPeriodKeepsOnlyItsGamesAndTheirStats() {
        val december = annBo.inPeriod(Period.THIS_MONTH, now, utc)
        assertEquals(listOf(2, 2), december.history.map { it.winnerTeam })
        assertEquals(listOf(0, 100), december.winPercentages())
        assertEquals(2, december.longestStreakFor(2))
        assertEquals(0, december.longestStreakFor(1))
        // The same result objects, so one picked from the list is found in the full history.
        assertEquals(5, annBo.gameNumberOf(december.history.last()))
        val year = annBo.inPeriod(Period.THIS_YEAR, now, utc)
        assertEquals(listOf(1, 2, 2), year.history.map { it.winnerTeam })
        assertEquals(listOf(33, 67), year.winPercentages())
        // The original keeps every game.
        assertEquals(5, annBo.history.size)
    }

    @Test fun theScopeLineCountsThePeriodsGames() {
        assertEquals("All time · 5 games", annBo.historyScopeLabel(Period.ALL_TIME, now, utc, Locale.UK))
        assertEquals("December 2026 · 2 of 5 games", annBo.historyScopeLabel(Period.THIS_MONTH, now, utc, Locale.UK))
        assertEquals("2026 · 3 of 5 games", annBo.historyScopeLabel(Period.THIS_YEAR, now, utc, Locale.UK))
        val january = at(2027, 1, 3)
        assertEquals("January 2027 · no games yet", annBo.historyScopeLabel(Period.THIS_MONTH, january, utc, Locale.UK))
        // Every game falls in the period: no "5 of 5".
        val onlyDecember = annBo.inPeriod(Period.THIS_MONTH, now, utc)
        assertEquals("2026 · 2 games", onlyDecember.historyScopeLabel(Period.THIS_YEAR, now, utc, Locale.UK))
        val one = onlyDecember.copy(history = onlyDecember.history.take(1).toMutableList())
        assertEquals("All time · 1 game", one.historyScopeLabel(Period.ALL_TIME, now, utc, Locale.UK))
    }

    @Test fun anEmptyPeriodSaysHowToSeeEverything() {
        val january = at(2027, 1, 3)
        assertEquals(
            "No games in January 2027 yet. Switch to All time to see all 5 games.",
            annBo.historyEmptyMessage(Period.THIS_MONTH, january, utc, Locale.UK)
        )
        val one = annBo.copy(history = annBo.history.take(1).toMutableList())
        assertEquals(
            "No games in 2026 yet. Switch to All time to see the 1 earlier game.",
            one.historyEmptyMessage(Period.THIS_YEAR, now, utc, Locale.UK)
        )
        val none = annBo.copy(history = mutableListOf())
        assertEquals("No games recorded yet.", none.historyEmptyMessage(Period.THIS_MONTH, now, utc, Locale.UK))
    }

    @Test fun spokenSummariesNameThePeriod() {
        val scope = Period.THIS_MONTH.scopeOrNull(now, utc, Locale.UK)
        assertEquals("December 2026", scope)
        assertEquals(null, Period.ALL_TIME.scopeOrNull(now, utc, Locale.UK))
        val december = annBo.inPeriod(Period.THIS_MONTH, now, utc)
        assertEquals(
            "Momentum chart, December 2026, 2 games: Bo ahead by 2. Biggest lead: Bo by 2 at game 2",
            december.momentumDescription(scope)
        )
        assertEquals(
            "Cumulative wins chart, December 2026, 2 games: Bo 2, Ann 0. Bo has led from the start",
            december.cumulativeWinsDescription(scope)
        )
        assertEquals("Win share in December 2026: Ann 0%, Bo 100%", december.winShareDescription(scope))
        assertEquals("Last 2 games in December 2026, oldest first: Bo 2 times", december.recentFormDescription(12, scope))
        val one = december.copy(history = december.history.take(1).toMutableList())
        assertEquals("Last game in December 2026: Bo", one.recentFormDescription(12, scope))
        // All time reads exactly as before.
        assertEquals("Win share: Ann 60%, Bo 40%", annBo.winShareDescription())
        assertEquals("Last 5 games, oldest first: Ann 3 times, Bo 2 times", annBo.recentFormDescription())
    }
}
