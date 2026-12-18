package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/**
 * Calendar and boundary cases, every expected value worked out by hand: months
 * and years in a zone with daylight saving, leap years, the exact millisecond a
 * period or session starts, the 5pm/5am "tonight" line, and rounding at .5.
 */
class CalendarAndBoundaryTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val newYork: ZoneId = ZoneId.of("America/New_York")
    private val tokyo: ZoneId = ZoneId.of("Asia/Tokyo")
    private val day = 86_400_000L
    private val hour = 3_600_000L

    private fun utcAt(y: Int, mo: Int, d: Int, h: Int = 0, mi: Int = 0) =
        LocalDateTime.of(y, mo, d, h, mi).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun iso(s: String) = Instant.parse(s).toEpochMilli()

    private fun solo(name: String) = Team(players = listOf(name), id = "id-$name")

    private fun annBo(vararg games: Pair<Long, Int>) =
        Matchup(id = "ab", teams = listOf(solo("Ann"), solo("Bo")), history = games.map { GameResult(it.first, it.second) }.toMutableList())

    private fun session(start: Long, end: Long = start) = Session(start, end, 1, emptyList(), emptyList())

    // ---- Periods in a daylight-saving zone ----

    @Test fun monthAndYearStartAtLocalMidnightWhateverTheOffset() {
        // 1 March 2026 00:00 in New York is still EST (UTC-5); DST starts 8 March.
        assertEquals(iso("2026-03-01T05:00:00Z"), Period.THIS_MONTH.start(iso("2026-03-15T16:00:00Z"), newYork))
        // 1 November 2026 00:00 is still EDT (UTC-4): the clocks go back at 2am that day.
        assertEquals(iso("2026-11-01T04:00:00Z"), Period.THIS_MONTH.start(iso("2026-11-20T16:00:00Z"), newYork))
        assertEquals(iso("2026-01-01T05:00:00Z"), Period.THIS_YEAR.start(iso("2026-07-04T16:00:00Z"), newYork))
        // 03:30 UTC on 1 Nov is still 31 October in New York: the month is October.
        assertEquals(iso("2026-10-01T04:00:00Z"), Period.THIS_MONTH.start(iso("2026-11-01T03:30:00Z"), newYork))
        assertEquals("October 2026", Period.THIS_MONTH.title(iso("2026-11-01T03:30:00Z"), newYork, Locale.UK))
    }

    @Test fun aGameExactlyAtThePeriodStartCountsAndOneMillisecondEarlierDoesNot() {
        val start = Period.THIS_MONTH.start(utcAt(2026, 12, 12), utc)!!
        assertEquals(utcAt(2026, 12, 1), start)
        val m = annBo(start - 1 to 1, start to 2, start + 1 to 2)
        val month = listOf(m).playedSince(start).single()
        assertEquals(listOf(start, start + 1), month.history.map { it.timestamp })
        assertEquals("December 2026 · 2 of 3 games", m.historyScopeLabel(Period.THIS_MONTH, utcAt(2026, 12, 12), utc, Locale.UK))
        assertEquals(listOf("Bo" to 2, "Ann" to 0), periodStandings(listOf(m), Period.THIS_MONTH, utcAt(2026, 12, 12), utc).map { it.name to it.wins })
    }

    @Test fun leapYears() {
        val feb29 = utcAt(2028, 2, 29, 21)
        assertEquals("February 2028", Period.THIS_MONTH.title(feb29, utc, Locale.UK))
        assertEquals(utcAt(2028, 2, 1), Period.THIS_MONTH.start(feb29, utc))
        assertEquals(utcAt(2028, 1, 1), Period.THIS_YEAR.start(feb29, utc))
        // 2028 has 366 days, 2026 has 365, and 2100 isn't a leap year.
        assertEquals(366 * day, yearBounds(2028, utc).let { it.last - it.first + 1 })
        assertEquals(365 * day, yearBounds(2026, utc).let { it.last - it.first + 1 })
        assertEquals(365 * day, yearBounds(2100, utc).let { it.last - it.first + 1 })
        assertEquals(366 * day, yearBounds(2000, utc).let { it.last - it.first + 1 })
        // The 1 March game of a leap year is in March, and the 29 Feb one isn't.
        val m = annBo(feb29 to 1, utcAt(2028, 3, 1) to 2)
        assertEquals(listOf(2), m.inPeriod(Period.THIS_MONTH, utcAt(2028, 3, 2), utc).history.map { it.winnerTeam })
    }

    @Test fun aYearInADaylightSavingZoneIsStill365WholeDays() {
        // The hour lost in March comes back in November.
        val bounds = yearBounds(2026, newYork)
        assertEquals(iso("2026-01-01T05:00:00Z"), bounds.first)
        assertEquals(iso("2027-01-01T05:00:00Z") - 1, bounds.last)
        assertEquals(365 * day, bounds.last - bounds.first + 1)
    }

    @Test fun theYearAGameBelongsToFollowsTheZone() {
        // 23:30 UTC on New Year's Eve is already 2027 in Tokyo.
        val m = annBo(iso("2026-12-31T23:30:00Z") to 1, iso("2026-06-01T12:00:00Z") to 2)
        assertEquals(listOf(2026), reviewYears(listOf(m), utc))
        assertEquals(listOf(2027, 2026), reviewYears(listOf(m), tokyo))
        assertEquals(1, yearReview(listOf(m), 2027, iso("2027-02-01T00:00:00Z"), tokyo)!!.games)
        assertNull(yearReview(listOf(m), 2027, iso("2027-02-01T00:00:00Z"), utc))
    }

    @Test fun januaryOpensOnLastYearInTheLocalCalendar() {
        val years = listOf(2027, 2026)
        // 00:30 UTC on 1 Jan 2027 is still 31 Dec 2026 in New York.
        val now = iso("2027-01-01T00:30:00Z")
        assertEquals(2026, defaultReviewYear(years, now, utc))
        assertEquals(2027, defaultReviewYear(years, now, newYork))
        assertNull(defaultReviewYear(emptyList(), now, utc))
        // January with no games last year: the latest year with games.
        assertEquals(2027, defaultReviewYear(listOf(2027), now, utc))
    }

    @Test fun backupFileNamesUseTheLocalDate() {
        val lateNye = iso("2026-12-31T23:30:00Z")
        assertEquals("WhoStarts backup 2026-12-31.json", backupFileName(lateNye, utc))
        assertEquals("WhoStarts backup 2027-01-01.json", backupFileName(lateNye, tokyo))
        assertEquals("WhoStarts backup 2026-12-31.json", backupFileName(lateNye, newYork))
    }

    // ---- Tonight or today, and how long it lasted ----

    @Test fun tonightStartsAt5pmAndRunsTo5am() {
        fun title(h: Int, mi: Int) = session(utcAt(2026, 12, 12, h, mi)).title(utc)
        assertEquals("Today", title(16, 59))
        assertEquals("Tonight", title(17, 0))
        assertEquals("Tonight", title(23, 59))
        assertEquals("Tonight", title(0, 0))
        assertEquals("Tonight", title(4, 59))
        assertEquals("Today", title(5, 0))
        assertEquals("Today", title(12, 0))
        // The same instant can be tonight in one zone and today in another: 22:00 UTC is 17:00 in New York.
        assertEquals("Tonight", session(iso("2026-12-12T22:00:00Z")).title(newYork))
        assertEquals("Today", session(iso("2026-12-12T21:59:00Z")).title(newYork))
    }

    @Test fun recapTitlesCountSmallHoursAsTheNightBefore() {
        // 12 Dec 2026 is a Saturday.
        val satNight = utcAt(2026, 12, 12, 21)
        val smallHoursSun = utcAt(2026, 12, 13, 1, 30)
        assertEquals("Earlier tonight", session(satNight).recapTitle(utcAt(2026, 12, 12, 23), utc))
        // Saturday's 1:30am-on-Sunday session, seen on Sunday afternoon, was last night.
        assertEquals("Last night", session(smallHoursSun).recapTitle(utcAt(2026, 12, 13, 15), utc))
        // A 9pm Saturday session seen on Monday morning was two days ago: named by its night.
        assertEquals("Saturday night", session(satNight).recapTitle(utcAt(2026, 12, 14, 9), utc))
        assertEquals("Saturday night", session(smallHoursSun).recapTitle(utcAt(2026, 12, 15, 12), utc))
        assertEquals("Earlier today", session(utcAt(2026, 12, 12, 14)).recapTitle(utcAt(2026, 12, 12, 16), utc))
        assertEquals("Yesterday", session(utcAt(2026, 12, 12, 14)).recapTitle(utcAt(2026, 12, 13, 9), utc))
        assertEquals("Saturday", session(utcAt(2026, 12, 12, 14)).recapTitle(utcAt(2026, 12, 14, 9), utc))
    }

    @Test fun durationsAreRealTimeEvenWhenTheClocksGoBack() {
        assertNull(session(0, 59_999).durationLabel())
        assertEquals("1 min", session(0, 60_000).durationLabel())
        assertEquals("59 min", session(0, 59 * 60_000L + 59_999).durationLabel())
        assertEquals("1 hr", session(0, hour).durationLabel())
        assertEquals("1 hr 1 min", session(0, hour + 60_000).durationLabel())
        assertEquals("26 hr", session(0, 26 * hour).durationLabel())
        // 00:30 EDT to 03:30 EST on 1 Nov 2026 reads 3 hours on the wall clock, but four really passed.
        val start = iso("2026-11-01T04:30:00Z")
        val end = iso("2026-11-01T08:30:00Z")
        assertEquals("00:30", Instant.ofEpochMilli(start).atZone(newYork).toLocalTime().toString())
        assertEquals("03:30", Instant.ofEpochMilli(end).atZone(newYork).toLocalTime().toString())
        assertEquals("4 hr", session(start, end).durationLabel())
    }

    @Test fun aSessionBreakOfExactlyThreeHoursKeepsGoingAndOneMoreMillisecondSplitsIt() {
        val first = utcAt(2026, 12, 12, 20)
        val together = annBo(first to 1, first + SESSION_GAP_MS to 2)
        assertEquals(1, allSessions(listOf(together)).size)
        val apart = annBo(first to 1, first + SESSION_GAP_MS + 1 to 2)
        assertEquals(listOf(1, 1), allSessions(listOf(apart)).map { it.games })
        // Stale: six hours after the last game the Tonight card goes, not a millisecond before.
        val last = first + SESSION_GAP_MS + 1
        assertEquals(1, currentSession(listOf(apart), now = last + SESSION_STALE_MS)!!.games)
        assertNull(currentSession(listOf(apart), now = last + SESSION_STALE_MS + 1))
    }

    // ---- Rounding and ranks ----

    @Test fun winRatesRoundHalvesUp() {
        fun pct(wins: Int, games: Int) = PlayerStanding("A", games = games, wins = wins, matchups = 1).winPercent
        assertEquals(63, pct(5, 8))   // 62.5
        assertEquals(38, pct(3, 8))   // 37.5
        assertEquals(4, pct(7, 200))  // 3.5
        assertEquals(1, pct(1, 200))  // 0.5
        assertEquals(0, pct(1, 201))  // 0.497...
        assertEquals(50, pct(1, 2))
        assertEquals(0, pct(0, 0))
    }

    @Test fun onlyIdenticalRecordsShareAPlace() {
        val standings = listOf(
            PlayerStanding("Ann", games = 4, wins = 3, matchups = 1),
            PlayerStanding("Bo", games = 5, wins = 3, matchups = 1),   // same wins, more games: next place
            PlayerStanding("Cy", games = 5, wins = 3, matchups = 2),   // same as Bo: shares 2nd
            PlayerStanding("Di", games = 3, wins = 1, matchups = 1),
            PlayerStanding("Ed", games = 0, wins = 0, matchups = 1)
        )
        assertEquals(listOf(1, 2, 2, 4, null), leaderboardRanks(standings))
        assertEquals(
            listOf("1. Ann · 3–1 · 75%", "2. Bo · 3–2 · 60%", "2. Cy · 3–2 · 60%", "4. Di · 1–2 · 33%"),
            leaderboardShareText("x", standings).lines().drop(3)
        )
    }

    @Test fun theLeaderboardSortIsStableUnderInputOrder() {
        val m1 = annBo(1L to 1, 2L to 2, 3L to 1)
        val m2 = Matchup(id = "cd", teams = listOf(solo("Cy"), solo("Di")), history = mutableListOf(GameResult(4, 1), GameResult(5, 2)))
        val m3 = Matchup(id = "ef", teams = listOf(solo("Ed"), solo("Fay")), history = mutableListOf(GameResult(6, 2), GameResult(7, 1)))
        // Ann 2/3 first, then 1/2s by name, then Bo 1/3.
        assertEquals(listOf("Ann", "Cy", "Di", "Ed", "Fay", "Bo"), playerStandings(listOf(m1, m2, m3)).map { it.name })
        assertEquals(playerStandings(listOf(m1, m2, m3)), playerStandings(listOf(m3, m2, m1)))
    }

    // ---- Who breaks, counted by hand ----

    @Test fun takingTurnsWrapsRoundFromWhoeverWonTheToss() {
        val teams = listOf(solo("Ann"), solo("Bo"), solo("Cy"))
        var m = Matchup(id = "abc", teams = teams, breakRule = BreakRule.ALTERNATE).withFirstBreaker(2)
        val breakers = mutableListOf<Int?>()
        repeat(7) { i ->
            breakers += m.nextBreaker()
            m = m.withResultRecorded(1 + i % 3, 1_000L + i)!!.first
        }
        // Bo, Cy, Ann, Bo, Cy, Ann, Bo: and each saved game remembers who broke it.
        assertEquals(listOf(2, 3, 1, 2, 3, 1, 2), breakers)
        assertEquals(breakers, m.history.map { it.breakerTeam })
        assertEquals(3, m.nextBreaker())
    }

    @Test fun loserBreaksFallsBackToWinnerBreaksWithAThirdTeam() {
        val two = annBo(1L to 1).copy(breakRule = BreakRule.LOSER)
        assertEquals(2, two.nextBreaker())
        val three = two.withTeams(two.teams + solo("Cy"))
        assertEquals(BreakRule.WINNER, three.effectiveBreakRule)
        assertEquals(1, three.nextBreaker())
        // The saved rule is kept, so removing the third team brings "Loser breaks" back.
        assertEquals(BreakRule.LOSER, three.breakRule)
        assertEquals(2, three.withTeams(three.teams.take(2)).nextBreaker())
    }

    // ---- Handicapped race labels ----

    @Test fun aHandicappedRaceReadsFromEachSide() {
        val m = annBo(10L to 1, 11L to 2, 12L to 2).withRaceStarted(listOf(5, 3), 10L)
        val s = m.currentRace()!!
        assertEquals("5/3", s.lengthLabel())
        assertEquals("3/5", s.lengthFrom(2))
        assertEquals("5/3", s.lengthFrom(1))
        assertEquals(listOf(1, 2), s.scores)
        assertEquals(4, s.needs(1))
        assertEquals(1, s.needs(2))
        assertEquals(listOf(2), s.onTheHill)
        // Bo takes the next game: Bo wins the race 3–1 while Ann was still on 1 of 5.
        val done = m.withResultRecorded(2, 13L)!!.first.raceStates().single()
        assertEquals(2, done.winner)
        assertEquals(13L, done.endedAt)
        assertEquals(listOf(1, 3), done.scores)
        assertEquals(emptyList<Int>(), done.onTheHill)
    }
}
