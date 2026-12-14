package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/** Plain JVM tests for the rivalry between two players. */
class RivalriesTest {
    private val utc = ZoneOffset.UTC
    private fun solo(name: String) = Team(players = listOf(name))
    private fun pair(a: String, b: String) = Team(players = listOf(a, b))

    private fun matchup(vararg teams: Team, games: List<GameResult>) =
        Matchup(teams = teams.toList(), history = games.toMutableList())

    /** Games won by [winners] in order, one a minute from [from]. */
    private fun wins(vararg winners: Int, from: Long = 0) = winners.mapIndexed { i, w -> GameResult(from + i * 60_000L, w) }

    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(utc).toInstant().toEpochMilli()

    @Test fun addsUpOneOnOneDoublesAndThreeWaysAndMatchesThePlayerCard() {
        val singles = matchup(solo("Ann"), solo("Bo"), games = wins(1, 1, 2, 1))
        val doubles = matchup(pair("Ann", "Cy"), pair("Bo", "Di"), games = wins(2, 2, 1, from = 1_000_000))
        val threeWay = matchup(solo("Ann"), solo("Bo"), solo("Ed"), games = wins(3, 1, from = 2_000_000))
        val all = listOf(singles, doubles, threeWay)

        val r = pairRivalry(all, "Ann", "Bo")!!
        assertEquals(9, r.games)
        assertEquals(5, r.aWins)
        assertEquals(3, r.bWins)
        assertEquals(1, r.othersWon)
        assertEquals(RivalryRecord(4, 3, 1), r.oneOnOne)
        assertEquals(RivalryRecord(5, 2, 2), r.teamGames)
        assertEquals("Ann leads 5–3", r.headline())

        // Same totals as the "vs Bo" row on Ann's player card.
        val row = playerProfile(all, "Ann")!!.rivals.first { it.opponent == "Bo" }
        assertEquals(row.games, r.games)
        assertEquals(row.wins, r.aWins)
        assertEquals(row.losses, r.bWins)
    }

    @Test fun partnersAreNotRivalsAndUnknownOrSamePlayerGivesNull() {
        val doubles = matchup(pair("Ann", "Bo"), pair("Cy", "Di"), games = wins(1, 2))
        assertNull(pairRivalry(listOf(doubles), "Ann", "Bo"))
        assertNull(pairRivalry(listOf(doubles), "Ann", "Zed"))
        assertNull(pairRivalry(listOf(doubles), "Ann", " ann "))
        val unplayed = matchup(solo("Ann"), solo("Bo"), games = emptyList())
        assertNull(pairRivalry(listOf(unplayed), "Ann", "Bo"))
    }

    @Test fun namesMatchIgnoringCaseAndKeepTheFirstSpelling() {
        val a = matchup(solo("Ann"), solo("Bo"), games = wins(1))
        val b = matchup(solo("BO"), solo(" ann "), games = wins(1, from = 10_000_000))
        val r = pairRivalry(listOf(a, b), "ANN", "bo")!!
        assertEquals("Ann", r.a)
        assertEquals("Bo", r.b)
        assertEquals(listOf(Meeting.A, Meeting.B), r.meetings)
        assertEquals("All square at 1–1", r.headline())
    }

    @Test fun gamesFromDifferentMatchupsAreInterleavedByTime() {
        val singles = matchup(solo("Ann"), solo("Bo"), games = listOf(GameResult(10, 1), GameResult(30, 1)))
        val doubles = matchup(pair("Bo", "Cy"), pair("Ann", "Di"), games = listOf(GameResult(20, 1), GameResult(40, 1)))
        val r = pairRivalry(listOf(singles, doubles), "Ann", "Bo")!!
        assertEquals(listOf(Meeting.A, Meeting.B, Meeting.A, Meeting.B), r.meetings)
        assertEquals(10L, r.firstPlayed)
        assertEquals(40L, r.lastPlayed)
    }

    @Test fun runsSkipGamesASomeoneElseWon() {
        val m = matchup(solo("Ann"), solo("Bo"), solo("Cy"), games = wins(1, 1, 1, 2, 3, 2, 3, 2, 1))
        val r = pairRivalry(listOf(m), "Ann", "Bo")!!
        assertEquals(Meeting.A to 1, r.currentRun)
        assertEquals(3, r.bestRun(Meeting.A))
        assertEquals(3, r.bestRun(Meeting.B)) // Cy's wins in between don't break Bo's run
        assertNull(r.runLabel())

        val hot = pairRivalry(listOf(matchup(solo("Ann"), solo("Bo"), games = wins(1, 2, 2, 2))), "Ann", "Bo")!!
        assertEquals("Bo has won the last 3", hot.runLabel())
        assertEquals("Bo leads 3–1", hot.headline())
        assertEquals("Best run · Ann 1 · Bo 3", hot.bestRunsLabel())
        assertEquals("Longest run of wins: Ann 1 in a row, Bo 3 in a row", hot.bestRunsSpoken())
    }

    @Test fun sharesAddUpTo100AndAreEvenBeforeAnyoneWins() {
        val r = pairRivalry(listOf(matchup(solo("Ann"), solo("Bo"), games = wins(1, 1, 2))), "Ann", "Bo")!!
        assertEquals(67 to 33, r.shares())
        val onlyOthers = pairRivalry(listOf(matchup(solo("Ann"), solo("Bo"), solo("Cy"), games = wins(3))), "Ann", "Bo")!!
        assertEquals(50 to 50, onlyOthers.shares())
        assertNull(onlyOthers.currentRun)
    }

    @Test fun subtitleGivesGamesAndDateSpan() {
        val sameYear = matchup(
            solo("Ann"), solo("Bo"),
            games = listOf(GameResult(day(2026, 3, 3), 1), GameResult(day(2026, 12, 12), 2))
        )
        assertEquals("2 games · 3 Mar – 12 Dec 2026", pairRivalry(listOf(sameYear), "Ann", "Bo")!!.subtitle(utc, Locale.UK))

        val oneDay = matchup(solo("Ann"), solo("Bo"), solo("Cy"), games = wins(1, 3, from = day(2026, 12, 12)))
        assertEquals(
            "2 games · 12 Dec 2026 · 1 won by others",
            pairRivalry(listOf(oneDay), "Ann", "Bo")!!.subtitle(utc, Locale.UK)
        )

        val years = matchup(
            solo("Ann"), solo("Bo"),
            games = listOf(GameResult(day(2025, 11, 30), 1))
        )
        val later = matchup(solo("Ann"), solo("Bo"), games = listOf(GameResult(day(2026, 1, 2), 1)))
        assertEquals(
            "2 games · 30 Nov 2025 – 2 Jan 2026",
            pairRivalry(listOf(years, later), "Ann", "Bo")!!.subtitle(utc, Locale.UK)
        )
    }

    @Test fun badgesUseTwoLettersWhenInitialsClash() {
        fun badges(a: String, b: String) =
            pairRivalry(listOf(matchup(solo(a), solo(b), games = wins(1))), a, b)!!.badges()
        assertEquals("A" to "B", badges("Ann", "Bo"))
        assertEquals("Al" to "Ad", badges("Alice", "Adam"))
        assertEquals("A1" to "A2", badges("Ann", "Anna"))
    }

    @Test fun recentStripIsSpokenWithRunsGrouped() {
        val m = matchup(solo("Ann"), solo("Bo"), solo("Cy"), games = wins(2, 1, 1, 1, 2, 3, 1))
        val r = pairRivalry(listOf(m), "Ann", "Bo")!!
        assertEquals(6, r.recent(6).size)
        assertEquals("Last 6 games, oldest first: Ann 3 times, Bo, someone else, Ann", r.recentSpoken(6))
        assertEquals("Last game: Ann", r.recentSpoken(1))
        assertEquals(
            "Ann 4 wins, Bo 2 wins, 1 game won by someone else. Ann leads 4–2",
            r.spokenSummary()
        )
    }

    @Test fun formatLinesOnlyWhenTheyHavePlayedBothWays() {
        val singles = matchup(solo("Ann"), solo("Bo"), games = wins(1, 2))
        assertTrue(pairRivalry(listOf(singles), "Ann", "Bo")!!.formatLines().isEmpty())
        val doubles = matchup(pair("Ann", "Cy"), pair("Bo", "Di"), games = wins(1, from = 1_000_000))
        val lines = pairRivalry(listOf(singles, doubles), "Ann", "Bo")!!.formatLines()
        assertEquals(listOf("One-on-one", "Doubles & three-ways"), lines.map { it.first })
        assertEquals(listOf("1–1", "1–0"), lines.map { it.second.label() })
    }

    @Test fun breakLinesNeedEnoughKnownBreaks() {
        val games = listOf(
            GameResult(1, 1, breakerTeam = 1),
            GameResult(2, 1, breakerTeam = 1),
            GameResult(3, 2, breakerTeam = 1),
            GameResult(4, 2, breakerTeam = 2),
            GameResult(5, 1, breakerTeam = null)
        )
        val r = pairRivalry(listOf(matchup(solo("Ann"), solo("Bo"), games = games)), "Ann", "Bo")!!
        assertEquals(RivalryRecord(3, 2, 1), r.aBreaks)
        assertEquals(RivalryRecord(1, 0, 1), r.bBreaks)
        assertEquals(listOf("Ann's break · Ann won 2 of 3", "Bo's break · Bo won 1 of 1"), r.breakLines())
        assertTrue(r.breakLines(minGames = 5).isEmpty())
    }

    @Test fun matchupsAreListedMostGamesFirst() {
        val singles = matchup(solo("Ann"), solo("Bo"), games = wins(1))
        val doubles = matchup(pair("Ann", "Cy"), pair("Bo", "Di"), games = wins(2, 2, 1, from = 1_000_000))
        val r = pairRivalry(listOf(singles, doubles), "Ann", "Bo")!!
        assertEquals(
            listOf(
                RivalryMatchup("Ann & Cy vs Bo & Di", RivalryRecord(3, 1, 2)),
                RivalryMatchup("Ann vs Bo", RivalryRecord(1, 1, 0))
            ),
            r.matchups
        )
    }

    @Test fun shareTextReadsLikeTheDialog() {
        val m = matchup(
            solo("Ann"), solo("Bo"),
            games = listOf(GameResult(day(2026, 12, 12), 2), GameResult(day(2026, 12, 12) + 60_000, 1), GameResult(day(2026, 12, 12) + 120_000, 1))
        )
        assertEquals(
            "WhoStarts · Ann vs Bo\nAnn leads 2–1\n3 games · 12 Dec 2026\nAnn has won the last 2\nBest run · Ann 2 · Bo 1",
            pairRivalry(listOf(m), "Ann", "Bo")!!.shareText(utc, Locale.UK)
        )
    }
}
