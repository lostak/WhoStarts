package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests for the getting-started tips: which shows, and when they go away. */
class TipsTest {
    private fun matchup(games: Int = 0, rule: BreakRule = BreakRule.WINNER, archived: Boolean = false): Matchup =
        Matchup(
            teams = listOf(Team(players = listOf("Ann")), Team(players = listOf("Bo"))),
            history = (1..games).map { GameResult(it * 1000L, 1 + it % 2) }.toMutableList(),
            breakRule = rule,
            archived = archived
        )

    @Test fun noTipsUntilThereIsAMatchupToTryThemOn() {
        assertNull(nextTip(emptyList(), widgetPlaced = false, dismissed = emptySet()))
        assertNull(nextTip(listOf(matchup(archived = true)), widgetPlaced = false, dismissed = emptySet()))
        assertEquals(Tip.RECORD, nextTip(listOf(matchup()), widgetPlaced = false, dismissed = emptySet()))
    }

    @Test fun eachTipGoesOnceItsBeenDone() {
        // One game recorded: on to who breaks.
        assertEquals(Tip.BREAK, nextTip(listOf(matchup(games = 1)), false, emptySet()))
        // A house rule changed, or enough games to have seen the pill: on to long-press.
        assertEquals(Tip.LONG_PRESS, nextTip(listOf(matchup(games = 1, rule = BreakRule.LOSER)), false, emptySet()))
        assertEquals(Tip.LONG_PRESS, nextTip(listOf(matchup(games = BREAK_TIP_GAMES)), false, emptySet()))
        // A rematch started: on to the widget.
        val rematched = matchup(games = BREAK_TIP_GAMES).withRematch(99_000L)
        assertEquals(Tip.WIDGET, nextTip(listOf(rematched), false, emptySet()))
        // A race or an archived matchup counts as finding the long-press menu too.
        assertEquals(Tip.WIDGET, nextTip(listOf(matchup(games = 5).withRaceStarted(3, 99_000L)), false, emptySet()))
        assertEquals(Tip.WIDGET, nextTip(listOf(matchup(games = 5), matchup(archived = true)), false, emptySet()))
        // The widget's on the home screen: nothing left to teach.
        assertNull(nextTip(listOf(rematched), true, emptySet()))
    }

    @Test fun gotItMovesOnAndHideTipsHidesEveryOne() {
        val m = listOf(matchup())
        assertEquals(Tip.BREAK, nextTip(m, false, setOf(Tip.RECORD.key)))
        assertEquals(Tip.WIDGET, nextTip(m, false, setOf("record", "break", "long_press")))
        assertNull(nextTip(m, false, setOf(Tip.ALL_KEY)))
    }

    @Test fun dismissedTipsSurviveSaving() {
        val keys = setOf("widget", "record")
        assertEquals("record,widget", encodeDismissedTips(keys))
        assertEquals(keys, decodeDismissedTips(encodeDismissedTips(keys)))
        assertEquals(emptySet<String>(), decodeDismissedTips(null))
        assertEquals(emptySet<String>(), decodeDismissedTips(""))
        assertEquals(setOf("all"), decodeDismissedTips(" all ,"))
        assertEquals(Tip.LONG_PRESS, Tip.fromKey("long_press"))
        assertNull(Tip.fromKey("nope"))
    }

    @Test fun theWidgetTipSaysHowToAddOneByHandWhenTheAppCant() {
        assertEquals(Tip.WIDGET.body, Tip.WIDGET.text(canPinWidget = true))
        assertTrue(Tip.WIDGET.text(canPinWidget = false).endsWith("tap Widgets and find WhoStarts."))
        assertEquals(Tip.RECORD.body, Tip.RECORD.text(canPinWidget = false))
        assertEquals("Tip 1 of 4", Tip.RECORD.position())
        assertEquals("Tip 4 of 4", Tip.WIDGET.position())
    }
}
