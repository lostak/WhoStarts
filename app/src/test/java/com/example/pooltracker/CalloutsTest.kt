package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests for what's said after a result, and the home-screen order. */
class CalloutsTest {
    private val ann = Team(name = "Ann")
    private val bo = Team(name = "Bo")
    private val cy = Team(name = "Cy")

    /** A matchup whose history is [winners], oldest first, the last one just recorded. */
    private fun played(winners: String, teams: List<Team> = listOf(ann, bo)) =
        Matchup(teams = teams, history = winners.mapIndexed { i, c -> GameResult(i.toLong(), c.digitToInt()) }.toMutableList())

    @Test fun milestonesAreRoundNumbers() {
        assertEquals(listOf(10, 25, 50, 100, 150, 200), (1..200).filter { isMilestone(it) })
        assertFalse(isMilestone(75))
        assertTrue(isMilestone(1000))
    }

    @Test fun anOrdinaryGameSaysJustWhoWon() {
        assertEquals(emptyList<String>(), played("1").latestResultCallouts())
        assertEquals("Ann won", played("1").resultMessage())
        assertEquals("Bo won", played("1212").resultMessage())
    }

    @Test fun aRunOfThreeOrMoreIsCalledOut() {
        assertEquals(emptyList<String>(), played("211").latestResultCallouts())
        assertEquals(listOf("3 in a row"), played("111").latestResultCallouts())
        assertEquals("Bo won · 4 in a row", played("12222").resultMessage())
    }

    @Test fun breakingSomeoneElsesRunIsCalledOut() {
        assertEquals(listOf("ends Ann's 3-game run"), played("1112").latestResultCallouts())
        assertEquals("Bo won · ends Ann's 3-game run", played("1112").resultMessage())
        // Two wins isn't a run worth mentioning.
        assertEquals(emptyList<String>(), played("112").latestResultCallouts())
    }

    @Test fun roundNumbersOfGamesAndWinsAreCalledOut() {
        // Game 10, level at 5 each.
        assertEquals(listOf("10 games played"), played("2121212121").latestResultCallouts())
        // Ann's 10th win, in game 19.
        assertEquals(listOf("10th win"), played("1212121212121212121").latestResultCallouts())
        // Both at once, most notable first, capped at two phrases (the 10-game run is dropped).
        val both = played("2".repeat(40) + "1".repeat(10))
        assertEquals(listOf("50 games played", "10th win"), both.latestResultCallouts())
        assertEquals("Ann won · 50 games played · 10th win", both.resultMessage())
    }

    @Test fun takingTheLeadForTheFirstTime() {
        // Level at 2, 3 and 4 each, then Ann goes 5-4 up: her first lead.
        assertEquals(listOf("takes the lead"), played("221121211").latestResultCallouts())
        assertEquals("Ann won · takes the lead · 4 in a row", played("2221111").resultMessage())
        // Too early in a matchup to be news.
        assertEquals(emptyList<String>(), played("21").latestResultCallouts())
    }

    @Test fun swappingTheLeadEveryOtherGameStaysQuiet() {
        // Ann led after game 5, so being back in front after game 7 isn't news.
        assertEquals(emptyList<String>(), played("1212121").latestResultCallouts())
    }

    @Test fun backInFrontAfterAWhileWithoutTheLead() {
        // Ann led 2-0 and 2-1, then didn't lead for ten games; 7-6 puts her back ahead.
        assertEquals(listOf("back in front"), played("1122221211211").latestResultCallouts())
    }

    @Test fun drawingLevelAfterTrailingByThree() {
        assertEquals(listOf("draws level from 3 down", "3 in a row"), played("222111").latestResultCallouts())
        // Only 2 down since they were last level: not a comeback.
        assertEquals(emptyList<String>(), played("122211").latestResultCallouts())
    }

    @Test fun threeWayLeadsWork() {
        val three = listOf(ann, bo, cy)
        // Cy goes from nothing to 3 wins against 2 and 2.
        assertEquals(listOf("takes the lead", "3 in a row"), played("1122333", three).latestResultCallouts())
        // Draw-level comebacks are head-to-head only.
        assertEquals(listOf("3 in a row"), played("111333", three).latestResultCallouts())
    }

    @Test fun homeOrderPutsNewMatchupsFirstThenMostRecentlyPlayed() {
        fun m(id: String, vararg times: Long) =
            Matchup(id = id, teams = listOf(ann, bo), history = times.map { GameResult(it, 1) }.toMutableList())
        val list = listOf(
            m("old", 10, 20),
            m("unplayedA"),
            m("recent", 5, 90),
            m("middle", 50),
            m("unplayedB")
        )
        assertEquals(listOf("unplayedB", "unplayedA", "recent", "middle", "old"), homeOrder(list))
        assertEquals(emptyList<String>(), homeOrder(emptyList()))
    }

    @Test fun homeOrderKeepsSavedOrderOnTies() {
        fun m(id: String, t: Long) = Matchup(id = id, teams = listOf(ann, bo), history = mutableListOf(GameResult(t, 1)))
        assertEquals(listOf("a", "b", "c"), homeOrder(listOf(m("a", 5), m("b", 5), m("c", 1))))
    }

    @Test fun aBigResultBuzzesTwiceAnOrdinaryOneOnce() {
        assertEquals(ResultFeel.ORDINARY, played("1").resultFeel())
        assertEquals(ResultFeel.ORDINARY, played("1212").resultFeel())
        assertEquals(ResultFeel.BIG, played("111").resultFeel())      // 3 in a row
        assertEquals(ResultFeel.BIG, played("1112").resultFeel())     // ends a run
        assertEquals(1, ResultFeel.ORDINARY.pulses)
        assertEquals(2, ResultFeel.BIG.pulses)
    }
}
