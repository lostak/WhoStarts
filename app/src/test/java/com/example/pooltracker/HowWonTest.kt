package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class HowWonTest {
    private fun matchup(vararg games: GameResult, id: String = "m") =
        Matchup(id = id, teams = listOf(Team(players = listOf("Ann"), id = "a"), Team(players = listOf("Bo"), id = "b")), history = games.toMutableList())

    private val hour = 60 * 60 * 1000L

    @Test fun onlyWhatFitsTheBreakIsOffered() {
        assertEquals(listOf(HowWon.BREAK_RUN, HowWon.ON_BREAK, HowWon.FOUL), HowWon.choices(winner = 1, breaker = 1))
        assertEquals(listOf(HowWon.RUN_OUT, HowWon.FOUL), HowWon.choices(winner = 1, breaker = 2))
        assertEquals(HowWon.entries.toList(), HowWon.choices(winner = 1, breaker = null))
    }

    @Test fun notingAGameKeepsTheRestOfItAndTheSameAgainClearsIt() {
        val g1 = GameResult(1, 1, 1)
        val g2 = GameResult(2, 2, 1)
        val (m, noted) = matchup(g1, g2).withHowWon(g1, HowWon.BREAK_RUN)!!
        assertEquals(GameResult(1, 1, 1, HowWon.BREAK_RUN), noted)
        assertEquals(listOf(noted, g2), m.history)
        // Undo takes back the game as it is now.
        assertEquals(listOf(g2), m.withoutResult(noted).history)
        assertEquals(matchup(g1, g2).history, m.withHowWon(noted, HowWon.BREAK_RUN)!!.first.history)
        assertEquals(HowWon.ON_BREAK, m.withHowWon(noted, HowWon.ON_BREAK)!!.second.how)
        // Bo won Ann's break: that can't be a break and run. Nor can a game that's gone be noted.
        assertNull(m.withHowWon(g2, HowWon.BREAK_RUN))
        assertNull(m.withHowWon(g1, HowWon.FOUL))
    }

    @Test fun fixingTheWinnerOrTheBreakDropsWhatNoLongerFits() {
        val run = GameResult(1, 1, 1, HowWon.BREAK_RUN)
        val foul = GameResult(2, 1, 1, HowWon.FOUL)
        val m = matchup(run, foul)
        assertNull(m.withResultFixed(run, 2, 1).history[0].how)
        assertNull(m.withResultFixed(run, 1, 2).history[0].how)
        assertEquals(HowWon.FOUL, m.withResultFixed(foul, 2, 1).history[1].how)
        assertEquals(HowWon.RUN_OUT, m.withResultFixed(run, 2, 1, HowWon.RUN_OUT).history[0].how)
        assertNull(m.withResultFixed(run, 1, 1, null).history[0].how)
        assertTrue("nothing changed, nothing saved", m === m.withResultFixed(run, 1, 1))
        assertNull(m.withWinnerChanged(run, 2).history[0].how)
        assertEquals(HowWon.FOUL, m.withWinnerChanged(foul, 2).history[1].how)
    }

    @Test fun itIsSavedAndNonsenseIsDropped() {
        val m = matchup(GameResult(1, 1, 1, HowWon.ON_BREAK), GameResult(2, 2, null, HowWon.BREAK_RUN), GameResult(3, 2, 1))
        val json = Storage.encode(listOf(m))
        assertEquals(m.history, Storage.decode(json).single().history)
        assertFalse("a game nobody noted is saved as before", "how" in Storage.encode(listOf(matchup(GameResult(3, 2, 1)))))
        assertNull(Storage.decode(json.replace("on_break", "by_magic")).single().history[0].how)
        // Won on the break by the side that didn't break: the game stays, the note goes.
        val wrong = Storage.decode(json.replace("on_break", "run_out")).single().history[0]
        assertEquals(GameResult(1, 1, 1), wrong)
    }

    @Test fun theBarComesBackWithItAfterTurningThePhone() {
        val bar = ResultBar("m", GameResult(5, 1, 1, HowWon.BREAK_RUN), 6)
        assertEquals(bar, decodeResultBar(encodeResultBar(bar)))
        assertEquals(bar.lifetimeMs, resultBarRemainingMs(bar, listOf(matchup(bar.result)), 6))
    }

    @Test fun aMergedBackupKeepsItEvenWithTheTeamsTheOtherWayRound() {
        val here = matchup(GameResult(1, 1, 1))
        val there = Matchup(
            id = "m2",
            teams = listOf(Team(players = listOf("Bo")), Team(players = listOf("Ann"))),
            history = mutableListOf(GameResult(1, 2, 2), GameResult(9, 1, 1, HowWon.BREAK_RUN))
        )
        val merged = mergeBackup(listOf(here), listOf(there)).matchups.single()
        assertEquals(listOf(GameResult(1, 1, 1), GameResult(9, 2, 2, HowWon.BREAK_RUN)), merged.history)
    }

    @Test fun theBarSaysIt() {
        assertEquals("Ann won · break and run", matchup(GameResult(1, 1, 1, HowWon.BREAK_RUN)).resultMessage())
        assertEquals("Bo won · Ann lost it on the 8", matchup(GameResult(1, 2, 1, HowWon.FOUL)).resultMessage())
        assertEquals("Ann won", matchup(GameResult(1, 1, 1)).resultMessage())
    }

    @Test fun aBreakAndRunCountsAsTheWinnersBreakWhenNobodySaidWhoBroke() {
        val stats = matchup(GameResult(1, 1, null, HowWon.BREAK_RUN), GameResult(2, 1, null), GameResult(3, 1, 2, HowWon.RUN_OUT)).breakStats()
        assertEquals(2, stats.games)
        assertEquals(1, stats.breakerWins)
    }

    /** Ann: 2 break and runs, 1 on the break, 1 table run, 1 gift. Bo: 1 table run, and 1 game given away. */
    private val played = matchup(
        GameResult(1, 1, 1, HowWon.BREAK_RUN), GameResult(2, 1, 1, HowWon.BREAK_RUN), GameResult(3, 1, 1, HowWon.ON_BREAK),
        GameResult(4, 1, 2, HowWon.RUN_OUT), GameResult(5, 1, 1, HowWon.FOUL), GameResult(6, 2, 1, HowWon.RUN_OUT), GameResult(7, 2, 2)
    )

    @Test fun historyCountsEachTeamsWins() {
        val (ann, bo) = played.howWonByTeam()
        assertEquals("2 break and runs · 1 win on the break · 1 table run · 1 gift on the 8", howWonLabel(ann))
        assertEquals("1 table run", howWonLabel(bo))
        assertNull(howWonLabel(emptyMap()))
        assertEquals("Noted for 6 of 7 games. Tap a game below to add it.", played.howWonNote())
        assertNull(matchup(GameResult(1, 1, 1, HowWon.FOUL)).howWonNote())
    }

    @Test fun playerCardsShowFinishesAndGamesLostOnTheEight() {
        val ann = playerProfile(listOf(played), "ann")!!
        assertEquals("2 break and runs · 1 win on the break · 1 table run", ann.finishesHighlight()!!.value)
        assertEquals(0, ann.lostOnEight)
        val bo = playerProfile(listOf(played), "Bo")!!
        assertEquals(1, bo.lostOnEight)
        assertNull("once is bad luck", bo.lostOnEightHighlight())
        val often = matchup(GameResult(1, 1, 1, HowWon.FOUL), GameResult(2, 1, 1, HowWon.FOUL), GameResult(3, 1, 1, HowWon.FOUL))
        assertEquals("3 times", playerProfile(listOf(often), "Bo")!!.lostOnEightHighlight()!!.value)
        assertNull(playerProfile(listOf(often), "Ann")!!.finishesHighlight())
    }

    @Test fun theNightNamesWhoClearedTheTable() {
        val night = GameNight(id = "n", startedAt = 0, players = listOf("Ann", "Bo")).session(listOf(played), 10)
        assertEquals("Ann: 2 break and runs, 1 win on the break, 1 table run · Bo: 1 table run", night.finishesLine())
        val plain = GameNight(id = "n", startedAt = 0, players = listOf("Ann", "Bo")).session(listOf(matchup(GameResult(1, 1, 1, HowWon.FOUL))), 10)
        assertNull(plain.finishesLine())
        assertTrue(night.recap().shareText(10, ZoneId.of("UTC")).contains("\nAnn: 2 break and runs, 1 win on the break, 1 table run · Bo: 1 table run\n"))
    }

    @Test fun badgesForABreakAndRunAndAWinOnTheBreak() {
        val book = badgeBook(listOf(played), now = 100 * hour, zone = ZoneId.of("UTC"))
        assertEquals(1L, book.of("Ann").status(Badge.BREAK_RUN).earnedAt)
        assertEquals(3L, book.of("Ann").status(Badge.ON_BREAK).earnedAt)
        assertFalse(book.of("Bo").status(Badge.BREAK_RUN).earned)
        assertFalse(book.of("Bo").status(Badge.ON_BREAK).earned)
    }
}
