package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneId
import java.time.ZoneOffset

/** Plain JVM tests for the year in review: its champion, MVP, best run, biggest night, rivalry, races and share text. */
class YearReviewTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val hour = 60 * 60 * 1000L

    private fun at(month: Int, day: Int, h: Int, m: Int = 0, year: Int = 2026) =
        LocalDateTime.of(year, month, day, h, m).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun solo(name: String) = Team(players = listOf(name))
    private fun pair(a: String, b: String) = Team(players = listOf(a, b))

    private fun matchup(vararg teams: Team, games: List<Pair<Long, Int>>, races: List<Race> = emptyList()) =
        Matchup(
            teams = teams.toList(),
            history = games.map { GameResult(it.first, it.second) }.toMutableList(),
            races = races
        )

    private val dec15 = at(12, 15, 12)

    /**
     * Three nights in 2026 and one game in 2025:
     * - Sat 3 Oct, Ann vs Bo 20:00–22:00: Ann 3–1.
     * - Fri 9 Oct, Ann vs Cy 20:00–21:30: Cy 3–1 (Ann wins the last).
     * - Sat 14 Nov, Ann vs Bo 21:00 to 01:30: Ann 5–1, so Ann's run reaches 5 across nights.
     * - 1 Jun 2025, Ann vs Cy: Cy wins.
     */
    private fun season(): List<Matchup> {
        val annBo = matchup(
            solo("Ann"), solo("Bo"),
            games = listOf(
                at(10, 3, 20) to 1, at(10, 3, 20, 30) to 1, at(10, 3, 21) to 2, at(10, 3, 22) to 1,
                at(11, 14, 21) to 1, at(11, 14, 22) to 1, at(11, 14, 23) to 1, at(11, 14, 23, 30) to 1,
                at(11, 15, 0, 30) to 2, at(11, 15, 1, 30) to 1
            )
        )
        val annCy = matchup(
            solo("Ann"), solo("Cy"),
            games = listOf(
                at(6, 1, 20, year = 2025) to 2,
                at(10, 9, 20) to 2, at(10, 9, 20, 30) to 2, at(10, 9, 21) to 2, at(10, 9, 21, 30) to 1
            )
        )
        return listOf(annBo, annCy)
    }

    @Test fun yearsWithGamesNewestFirst() {
        assertEquals(listOf(2026, 2025), reviewYears(season(), utc))
        assertEquals(emptyList<Int>(), reviewYears(emptyList(), utc))
        assertNull(yearReview(season(), 2024, dec15, utc))
    }

    @Test fun januaryOpensOnLastYear() {
        val years = listOf(2027, 2026, 2025)
        assertEquals(2026, defaultReviewYear(years, at(1, 10, 12, year = 2027), utc))
        assertEquals(2027, defaultReviewYear(years, at(2, 1, 12, year = 2027), utc))
        assertEquals(2027, defaultReviewYear(listOf(2027, 2025), at(1, 10, 12, year = 2027), utc))
        assertEquals(2026, defaultReviewYear(listOf(2026), dec15, utc))
        assertNull(defaultReviewYear(emptyList(), dec15, utc))
    }

    @Test fun onlyThatYearsGamesCount() {
        val m = matchup(solo("Ann"), solo("Bo"), games = listOf(at(12, 31, 23, 30) to 1, at(1, 1, 0, 30, year = 2027) to 2))
        val y2026 = yearReview(listOf(m), 2026, dec15, utc)!!
        assertEquals(1, y2026.games)
        assertEquals("Ann", y2026.championName())
        val y2027 = yearReview(listOf(m), 2027, dec15, utc)!!
        assertEquals(1, y2027.games)
        assertEquals("Bo", y2027.championName())
    }

    @Test fun headlineNumbersAndChampion() {
        val r = yearReview(season(), 2026, dec15, utc)!!
        assertEquals("2026 in review", r.title())
        assertEquals(14, r.games)
        assertEquals(3, r.nights)
        assertEquals("14 games · 3 nights · 8 hr", r.subtitle())
        assertEquals("Ann", r.championName())
        assertEquals("9–5 · 64%", r.championStat())
        assertEquals(listOf("Ann", "Cy", "Bo"), r.standings.map { it.name })
    }

    @Test fun theFactsInOrder() {
        val facts = yearReview(season(), 2026, dec15, utc)!!.facts(utc)
        assertEquals(
            listOf(
                YearFactKind.MVP to "Ann · 2 of 3 nights",
                YearFactKind.BEST_RUN to "Ann · 5 in a row",
                YearFactKind.BIGGEST_NIGHT to "Saturday 14 Nov · 6 games · 4 hr 30 min",
                YearFactKind.RIVALRY to "Ann vs Bo · 10 games · Ann leads 8–2",
                YearFactKind.BUSIEST_MONTH to "October · 8 games"
            ),
            facts.map { it.kind to it.value }
        )
        assertEquals("Ann against Bo, 10 games. Ann leads 8 to 2", facts.first { it.kind == YearFactKind.RIVALRY }.spoken)
    }

    @Test fun aNightThatCouldStillBeGoingDoesNotCrownAnMvpYet() {
        val justAfter = at(11, 15, 1, 30) + hour
        val r = yearReview(season(), 2026, justAfter, utc)!!
        assertEquals(listOf("Ann", "Cy"), r.mvps)
        assertEquals("Ann and Cy · 1 night each", r.facts(utc).first { it.kind == YearFactKind.MVP }.value)
    }

    @Test fun aQuietYearSaysOnlyWhatItCan() {
        val r = yearReview(season(), 2025, dec15, utc)!!
        assertEquals("1 game · 1 night", r.subtitle())
        assertEquals("Cy", r.championName())
        assertEquals("1–0 · 100%", r.championStat())
        assertEquals(emptyList<YearFact>(), r.facts(utc))
    }

    @Test fun doublesPartnersShareTheTitle() {
        val m = matchup(
            pair("Ann", "Bo"), pair("Cy", "Di"),
            games = listOf(at(3, 1, 20) to 1, at(3, 1, 20, 30) to 2, at(3, 1, 21) to 1, at(3, 1, 21, 30) to 1)
        )
        val r = yearReview(listOf(m), 2026, dec15, utc)!!
        assertEquals("Ann and Bo", r.championName())
        assertEquals("3–1 · 75% each", r.championStat())
        assertEquals(
            "Champion of 2026: Ann and Bo, 3 wins, 1 loss each, 75 percent.",
            r.championSpoken()
        )
        // Partners on the same team are never each other's rivalry.
        assertEquals("Ann vs Cy", r.rivalry!!.let { "${it.a} vs ${it.b}" })
    }

    @Test fun rivalryOfTheYearNeedsThreeGamesAndPrefersTheCloserScore() {
        val annBo = matchup(solo("Ann"), solo("Bo"), games = listOf(at(3, 1, 20) to 1, at(3, 1, 21) to 1, at(3, 1, 22) to 1))
        val cyDi = matchup(solo("Cy"), solo("Di"), games = listOf(at(4, 1, 20) to 1, at(4, 1, 21) to 2, at(4, 1, 22) to 1))
        val r = rivalryOfTheYear(listOf(annBo, cyDi))!!
        assertEquals("Cy", r.a)
        assertEquals("Di", r.b)
        assertEquals("Cy leads 2–1", r.headline())

        val short = matchup(solo("Ann"), solo("Bo"), games = listOf(at(3, 1, 20) to 1, at(3, 1, 21) to 2))
        assertNull(rivalryOfTheYear(listOf(short)))
    }

    @Test fun racesFinishedAndWhoWonMost() {
        val one = matchup(
            solo("Ann"), solo("Bo"),
            games = listOf(at(5, 1, 20) to 1, at(5, 1, 20, 30) to 2, at(5, 1, 21) to 1),
            races = listOf(Race(target = 2, startedAt = at(5, 1, 19)))
        )
        val r1 = yearReview(listOf(one), 2026, dec15, utc)!!
        assertEquals("1 race · Ann won it", r1.facts(utc).first { it.kind == YearFactKind.RACES }.value)

        val two = one.copy(
            history = (one.history + listOf(GameResult(at(5, 1, 22), 2), GameResult(at(5, 1, 22, 30), 2))).toMutableList(),
            races = one.races + Race(target = 2, startedAt = at(5, 1, 21, 30))
        )
        val r2 = yearReview(listOf(two), 2026, dec15, utc)!!
        assertEquals("2 races · Ann and Bo won 1 each", r2.facts(utc).first { it.kind == YearFactKind.RACES }.value)
    }

    @Test fun biggestNightTieGoesToTheLaterNightAndSmallHoursCountAsTheNightBefore() {
        val m = matchup(
            solo("Ann"), solo("Bo"),
            games = listOf(
                at(2, 6, 20) to 1, at(2, 6, 21) to 2, // Fri 6 Feb
                at(2, 14, 1) to 1, at(2, 14, 2) to 2  // the small hours of Sat 14 Feb: Friday 13 Feb's night
            )
        )
        val r = yearReview(listOf(m), 2026, dec15, utc)!!
        val night = r.facts(utc).first { it.kind == YearFactKind.BIGGEST_NIGHT }
        assertEquals("Friday 13 Feb · 2 games · 1 hr", night.value)
        assertEquals("Friday 13 Feb, 2 games over 1 hr", night.spoken)
        // One month only: no busiest month to speak of.
        assertTrue(r.facts(utc).none { it.kind == YearFactKind.BUSIEST_MONTH })
        assertNull(r.busiestMonth)
    }

    @Test fun busiestMonthTieGoesToTheEarlierMonth() {
        val m = matchup(solo("Ann"), solo("Bo"), games = listOf(at(3, 1, 20) to 1, at(7, 1, 20) to 2))
        assertEquals(Month.MARCH, yearReview(listOf(m), 2026, dec15, utc)!!.busiestMonth)
    }

    @Test fun tableTime() {
        assertNull(tableTimeLabel(0))
        assertEquals("45 min", tableTimeLabel(45))
        assertEquals("1 hr", tableTimeLabel(60))
        assertEquals("2 hr", tableTimeLabel(90))
        assertEquals("96 hr", tableTimeLabel(96 * 60 + 10))
    }

    @Test fun spokenSummary() {
        assertEquals(
            "2026 in review: 14 games over 3 nights, 8 hr at the table. Champion of 2026: Ann, 9 wins, 5 losses, 64 percent.",
            yearReview(season(), 2026, dec15, utc)!!.spokenSummary()
        )
    }

    @Test fun shareText() {
        assertEquals(
            """
            WhoStarts · 2026 in review
            14 games · 3 nights · 8 hr
            Champion: Ann · 9–5 · 64%
            MVP of the year: Ann · 2 of 3 nights
            Best run: Ann · 5 in a row
            Biggest night: Saturday 14 Nov · 6 games · 4 hr 30 min
            Rivalry of the year: Ann vs Bo · 10 games · Ann leads 8–2
            Busiest month: October · 8 games

            1. Ann · 9–5 · 64%
            2. Cy · 3–1 · 75%
            3. Bo · 2–8 · 20%
            """.trimIndent(),
            yearReview(season(), 2026, dec15, utc)!!.shareText(utc)
        )
    }

    @Test fun recapStillFindsTheNightsBestRun() {
        // The run helper the review shares with the night's recap.
        val runs = longestRuns(season(), listOf("Ann", "Bo", "Cy"))
        assertEquals(mapOf("Ann" to 5, "Bo" to 1, "Cy" to 4), runs)
    }
}
