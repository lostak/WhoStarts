package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Plain JVM tests for the "Tonight" session summary. */
class SessionTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val hour = 60 * 60 * 1000L
    private val minute = 60 * 1000L

    /** 12 Dec 2026 at [h]:[m] UTC, in epoch millis. */
    private fun at(h: Int, m: Int = 0, day: Int = 12) =
        LocalDateTime.of(2026, 12, day, h, m).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun solo(name: String) = Team(players = listOf(name))

    private fun matchup(vararg teams: Team, games: List<Pair<Long, Int>>) =
        Matchup(teams = teams.toList(), history = games.map { GameResult(it.first, it.second) }.toMutableList())

    @Test fun nothingPlayedMeansNoSession() {
        assertNull(currentSession(emptyList(), now = at(21)))
        assertNull(currentSession(listOf(matchup(solo("Ann"), solo("Bo"), games = emptyList())), now = at(21)))
    }

    @Test fun aSessionGoesStaleSixHoursAfterTheLastGame() {
        val m = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20) to 1))
        assertEquals(1, currentSession(listOf(m), now = at(20) + 6 * hour)?.games)
        assertNull(currentSession(listOf(m), now = at(20) + 6 * hour + 1))
    }

    @Test fun aLongBreakStartsANewSessionAcrossAllMatchups() {
        val annBo = matchup(
            solo("Ann"), solo("Bo"),
            // Last night's games, then tonight's.
            games = listOf(at(21, day = 11) to 2, at(22, day = 11) to 2, at(19) to 1, at(20, 30) to 1, at(21, 10) to 2)
        )
        val annCy = matchup(solo("Ann"), solo("Cy"), games = listOf(at(19, 45) to 1))
        val boDi = matchup(solo("Bo"), solo("Di"), games = listOf(at(23, day = 11) to 1))

        val s = currentSession(listOf(annBo, annCy, boDi), now = at(21, 30))!!
        assertEquals(at(19), s.start)
        assertEquals(at(21, 10), s.end)
        assertEquals(4, s.games)
        // Matchups trimmed to tonight; Bo vs Di wasn't played tonight.
        assertEquals(listOf(3, 1), s.matchups.map { it.history.size })
        assertEquals(listOf(annBo.id, annCy.id), s.matchups.map { it.id })
        // Di didn't play tonight so isn't listed.
        assertEquals(listOf("Ann 3–1", "Bo 1–2", "Cy 0–1"), s.standings.map { it.sessionChip() })
    }

    @Test fun gamesExactlyAtTheGapStayInTheSameSession() {
        val m = matchup(solo("Ann"), solo("Bo"), games = listOf(at(18) to 1, at(21) to 2, at(21) + 3 * hour + minute to 1))
        assertEquals(1, currentSession(listOf(m), now = at(23, 59) + 2 * hour)?.games)
        val close = matchup(solo("Ann"), solo("Bo"), games = listOf(at(18) to 1, at(21) to 2))
        assertEquals(2, currentSession(listOf(close), now = at(22))?.games)
    }

    @Test fun titleDependsOnWhenTheSessionStarted() {
        fun startingAt(h: Int, m: Int = 0) =
            currentSession(listOf(matchup(solo("A"), solo("B"), games = listOf(at(h, m) to 1))), now = at(h, m))!!
        assertEquals("Tonight", startingAt(17).title(utc))
        assertEquals("Tonight", startingAt(23, 59).title(utc))
        assertEquals("Tonight", startingAt(4, 59).title(utc))
        assertEquals("Today", startingAt(5).title(utc))
        assertEquals("Today", startingAt(16, 59).title(utc))
        // The same moment is evening in Los Angeles.
        assertEquals("Tonight", startingAt(3).title(ZoneId.of("America/Los_Angeles")))
        assertEquals("Today · 1 game", startingAt(12).subtitle(utc))
    }

    @Test fun headlineNamesTheLeaderOrTheTie() {
        fun session(vararg m: Matchup) = currentSession(m.toList(), now = at(23))!!
        val ann = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20) to 1, at(21) to 1, at(22) to 2))
        assertEquals("Ann leads with 2 wins", session(ann).headline())

        val level = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20) to 1, at(21) to 2))
        assertEquals("Ann and Bo lead with 1 win each", session(level).headline())

        val doubles = matchup(
            Team(players = listOf("Ann", "Bo")), Team(players = listOf("Cy", "Di")),
            games = listOf(at(20) to 2, at(21) to 2)
        )
        assertEquals("Cy and Di lead with 2 wins each", session(doubles).headline())

        val threeWay = matchup(solo("Ann"), solo("Bo"), solo("Cy"), games = listOf(at(20) to 1, at(21) to 2, at(22) to 3))
        assertEquals("Ann, Bo and Cy lead with 1 win each", session(threeWay).headline())

        val four = matchup(
            Team(players = listOf("Ann", "Bo")), Team(players = listOf("Cy", "Di")),
            games = listOf(at(20) to 1, at(21) to 2)
        )
        assertEquals("4 players share the lead on 1 win", session(four).headline())
    }

    @Test fun spokenSummaryReadsTheWholeCard() {
        val m = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20) to 1, at(21) to 1, at(22) to 2))
        val s = currentSession(listOf(m), now = at(22, 5))!!
        assertEquals("Tonight · 3 games", s.subtitle(utc))
        assertEquals(
            "Tonight, 3 games. Ann leads with 2 wins. Ann 2 won, 1 lost. Bo 1 won, 2 lost.",
            s.spokenSummary(utc)
        )
    }
}
