package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the app shows Google Play's "Update available" sheet. */
class AppUpdatesTest {

    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun offer(
        available: Boolean = true,
        flexibleAllowed: Boolean = true,
        version: Int = 42,
        lastAsk: UpdateAsk? = null,
        lastGameAt: Long? = null,
        at: Long = now
    ) = shouldOfferUpdate(available, flexibleAllowed, version, lastAsk, lastGameAt, at)

    @Test fun asksWhenPlayHasAnUpdateItHasNeverAskedAbout() {
        assertTrue(offer())
    }

    @Test fun neverAsksWithoutAnUpdateTheAppCanDownloadInTheBackground() {
        assertFalse(offer(available = false))
        assertFalse(offer(flexibleAllowed = false))
    }

    @Test fun asksAboutTheSameVersionAtMostEveryThreeDays() {
        val asked = UpdateAsk(versionCode = 42, at = now - day)
        assertFalse(offer(lastAsk = asked))
        assertFalse(offer(lastAsk = asked.copy(at = now - UPDATE_ASK_AGAIN_MS + 1)))
        assertTrue(offer(lastAsk = asked.copy(at = now - UPDATE_ASK_AGAIN_MS)))
    }

    @Test fun aNewerVersionIsOfferedStraightAway() {
        assertTrue(offer(version = 43, lastAsk = UpdateAsk(versionCode = 42, at = now - 60_000L)))
    }

    @Test fun neverInterruptsAGameInProgress() {
        // A result saved 10 minutes ago: they're mid-game.
        assertFalse(offer(lastGameAt = now - 10 * 60_000L))
        assertFalse(offer(lastGameAt = now))
        // Half an hour or more since the last game: fine.
        assertTrue(offer(lastGameAt = now - UPDATE_QUIET_AFTER_GAME_MS))
        assertTrue(offer(lastGameAt = now - 5 * day))
        // A game "in the future" (the clock was changed) doesn't block updates for ever.
        assertTrue(offer(lastGameAt = now + day))
    }

    @Test fun aClockThatWentBackwardsDoesntBlockUpdatesForEver() {
        assertTrue(offer(lastAsk = UpdateAsk(versionCode = 42, at = now + day)))
    }

    @Test fun theLastAskRoundTrips() {
        val ask = UpdateAsk(versionCode = 1234, at = now)
        assertEquals(ask, UpdateAsk.decode(ask.encode()))
        assertNull(UpdateAsk.decode(null))
        assertNull(UpdateAsk.decode(""))
        assertNull(UpdateAsk.decode("12"))
        assertNull(UpdateAsk.decode("x@y"))
        assertNull(UpdateAsk.decode("1@2@3"))
    }

    @Test fun lastGameIsTheLatestAcrossEveryMatchup() {
        val teams = listOf(Team(players = listOf("Ann")), Team(players = listOf("Bo")))
        val a = Matchup(id = "a", teams = teams, history = mutableListOf(GameResult(5L, 1), GameResult(9L, 2)))
        val b = Matchup(id = "b", teams = teams, history = mutableListOf(GameResult(7L, 1)))
        val empty = Matchup(id = "c", teams = teams)
        assertEquals(9L, lastGameAt(listOf(b, a, empty)))
        assertNull(lastGameAt(listOf(empty)))
        assertNull(lastGameAt(emptyList()))
    }
}
