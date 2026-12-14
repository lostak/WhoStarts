package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** JVM tests for the text the leaderboard's Share button sends. */
class ShareTest {
    private val utc: ZoneId = ZoneOffset.UTC

    private fun at(h: Int, m: Int = 0) =
        LocalDateTime.of(2026, 12, 12, h, m).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun solo(name: String) = Team(players = listOf(name))

    @Test fun aPlayerLineHasTheirRecordAndRaces() {
        assertEquals("1. Ann · 12–8 · 60%", PlayerStanding("Ann", games = 20, wins = 12, matchups = 3).shareLine(1))
        assertEquals(
            "2. Bo · 3–1 · 75% · races 1 of 2",
            PlayerStanding("Bo", games = 4, wins = 3, matchups = 1, races = 2, racesWon = 1).shareLine(2)
        )
        assertEquals("Cy · 0–0 · 0%", PlayerStanding("Cy", games = 0, wins = 0, matchups = 1).shareLine(null))
    }

    @Test fun theLeaderboardSharesTiedPlacesAndSkipsPlayersWithNoGames() {
        val standings = listOf(
            PlayerStanding("Ann", games = 4, wins = 3, matchups = 1),
            PlayerStanding("Bo", games = 4, wins = 1, matchups = 2),
            PlayerStanding("Cy", games = 4, wins = 1, matchups = 1),
            PlayerStanding("Di", games = 0, wins = 0, matchups = 1)
        )
        assertEquals(
            """
            WhoStarts · Player leaderboard
            December 2026 · 6 games

            1. Ann · 3–1 · 75%
            2. Bo · 1–3 · 25%
            2. Cy · 1–3 · 25%
            """.trimIndent(),
            leaderboardShareText("December 2026 · 6 games", standings)
        )
    }

    @Test fun tonightSharesTheHeadlineTheRaceAndEveryonesRecord() {
        val annBo = Matchup(
            teams = listOf(solo("Ann"), solo("Bo")),
            history = listOf(1, 2, 1, 1).mapIndexed { i, w -> GameResult(at(20, i * 10), w) }.toMutableList(),
            races = listOf(Race(3, at(19, 59)))
        )
        val session = currentSession(listOf(annBo), now = at(21))!!
        assertEquals(
            """
            WhoStarts · Tonight · 4 games
            Ann leads with 3 wins
            Ann won the race to 3 · 3–1

            1. Ann · 3–1 · 75% · races 1 of 1
            2. Bo · 1–3 · 25% · races 0 of 1
            """.trimIndent(),
            session.shareText(utc)
        )
    }

    @Test fun aNightWithoutARaceLeavesThatLineOut() {
        val m = Matchup(teams = listOf(solo("Ann"), solo("Bo")), history = mutableListOf(GameResult(at(14), 2)))
        assertEquals(
            "WhoStarts · Today · 1 game\nBo leads with 1 win\n\n1. Bo · 1–0 · 100%\n2. Ann · 0–1 · 0%",
            currentSession(listOf(m), now = at(15))!!.shareText(utc)
        )
    }
}
