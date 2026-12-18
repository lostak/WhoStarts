package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

/** JVM tests for what the Copy actions put on the clipboard (CopyText.kt). */
class CopyTextTest {

    private fun at(h: Int, m: Int = 0) =
        LocalDateTime.of(2026, 12, 12, h, m).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun solo(name: String) = Team(players = listOf(name))

    // ---- A leaderboard row (long-press) ----

    @Test fun aLeaderboardRowCopiesItsPlaceNameRecordAndRate() {
        assertEquals("1. Ann · 12–8 · 60%", PlayerStanding("Ann", games = 20, wins = 12, matchups = 3).copyLine(1))
    }

    @Test fun aRowWithRacesCopiesThemToo() {
        assertEquals(
            "2. Bo · 3–1 · 75% · races 1 of 2",
            PlayerStanding("Bo", games = 4, wins = 3, matchups = 1, races = 2, racesWon = 1).copyLine(2)
        )
    }

    @Test fun anUnrankedRowCopiesWithoutAPlace() {
        assertEquals("Cy · 0–0 · 0%", PlayerStanding("Cy", games = 0, wins = 0, matchups = 1).copyLine(null))
    }

    @Test fun aLongNameIsCopiedInFullThoughTheRowCutsItShort() {
        // The row shows "Bartholomew-Fitzgerald…"; the clipboard gets every letter.
        val name = "Bartholomew-Fitzgerald the Third of Sheffield"
        assertEquals("3. $name · 1–1 · 50%", PlayerStanding(name, games = 2, wins = 1, matchups = 1).copyLine(3))
    }

    @Test fun eachRowCopiesWhatTheLeaderboardSharesForIt() {
        val standings = listOf(
            PlayerStanding("Ann", games = 4, wins = 3, matchups = 1),
            PlayerStanding("Bo", games = 4, wins = 1, matchups = 2)
        )
        val ranks = leaderboardRanks(standings)
        val shared = leaderboardShareText("December 2026 · 4 games", standings).lines()
        standings.forEachIndexed { i, s -> assertTrue(s.copyLine(ranks[i]) in shared) }
    }

    // ---- A player card (Copy button) ----

    private val card = PlayerProfile(
        name = "Ann",
        games = 20,
        wins = 12,
        rivals = listOf(
            Rivalry("Bo", games = 6, wins = 4, losses = 2),
            Rivalry("Cy", games = 5, wins = 3, losses = 1),
            Rivalry("Ed", games = 0, wins = 0, losses = 0)
        ),
        partners = listOf(Partnership("Di", games = 2, wins = 2)),
        recentForm = listOf(false, true, true, true),
        currentRun = 3
    )

    @Test fun aPlayerCardCopiesTheRecordRunOpponentsAndPartners() {
        assertEquals(
            """
            Ann · 12–8 · 60% · All time
            Won the last 3 games

            vs Bo 4–2
            vs Cy 3–1 · 1 won by others
            with Di 2–0
            """.trimIndent(),
            card.copyText("All time")
        )
    }

    @Test fun highlightsAreCopiedAsTitleAndValue() {
        val highlights = listOf(
            Highlight(HighlightKind.RATING, "Rating", "1084 · +24 this month", "Rating 1084"),
            Highlight(HighlightKind.BEST_RUN, "Best run", "6 in a row", "Best run: 6 in a row")
        )
        val lines = card.copyText("December 2026", highlights).lines()
        assertEquals("Ann · 12–8 · 60% · December 2026", lines[0])
        assertEquals("Won the last 3 games", lines[1])
        assertEquals("Rating · 1084 · +24 this month", lines[2])
        assertEquals("Best run · 6 in a row", lines[3])
        assertEquals("", lines[4])
    }

    @Test fun theAchievementsCountIsCopiedAfterTheHighlights() {
        val highlights = listOf(Highlight(HighlightKind.BEST_RUN, "Best run", "6 in a row", "Best run: 6 in a row"))
        val lines = card.copyText("All time", highlights, achievements = "9 of 20").lines()
        assertEquals("Best run · 6 in a row", lines[2])
        assertEquals("Achievements · 9 of 20", lines[3])
        assertEquals("", lines[4])
        // Without it, nothing is added.
        assertFalse(card.copyText("All time").contains("Achievements"))
    }

    @Test fun theCardsOwnWordingIsUsedForOpponentsAndPartners() {
        val text = card.copyText("All time", versus = { "contre $it" }, with = { "avec $it" })
        assertTrue("contre Bo 4–2" in text.lines())
        assertTrue("avec Di 2–0" in text.lines())
    }

    @Test fun opponentsWithNoGamesInThePeriodAreLeftOut() {
        assertFalse(card.copyText("All time").contains("Ed"))
    }

    @Test fun aShortRunIsNotCopiedAsARun() {
        val text = card.copy(currentRun = 1).copyText("All time")
        assertFalse(text.contains("Won the last"))
        assertEquals("Ann · 12–8 · 60% · All time", text.lines().first())
    }

    @Test fun aPlayerWithNoGamesCopiesJustTheirNameAndPeriod() {
        val empty = PlayerProfile("Fay", games = 0, wins = 0, rivals = emptyList(), partners = emptyList(), recentForm = emptyList(), currentRun = 0)
        assertEquals("Fay · This month", empty.copyText("This month"))
    }

    @Test fun aCardBuiltFromRealGamesCopiesTheRightNumbers() {
        // Ann beats Bo 3 of 4 one-on-one, then Ann & Cy beat Bo & Di once.
        val annBo = Matchup(
            teams = listOf(solo("Ann"), solo("Bo")),
            history = listOf(1, 2, 1, 1).mapIndexed { i, w -> GameResult(at(20, i * 10), w) }.toMutableList()
        )
        val doubles = Matchup(
            teams = listOf(Team(players = listOf("Ann", "Cy")), Team(players = listOf("Bo", "Di"))),
            history = mutableListOf(GameResult(at(21), 1))
        )
        val profile = playerProfile(listOf(annBo, doubles), "Ann")!!
        val text = profile.copyText("Tonight")
        assertEquals("Ann · 4–1 · 80% · Tonight", text.lines().first())
        assertTrue(text, "Won the last 3 games" in text.lines())
        assertTrue(text, "vs Bo 4–1" in text.lines()) // 3–1 one on one, 1–0 in the doubles
        assertTrue(text, "vs Di 1–0" in text.lines())
        assertTrue(text, "with Cy 1–0" in text.lines())
    }
}
