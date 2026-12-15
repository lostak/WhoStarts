package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What survives turning the phone: half-typed teams, a tapped winner, the "Ann won" bar, and the winner tile's size. */
class SavedStateTest {

    private val drafts = listOf(
        DraftValues(name = "The Sharks", players = listOf("Ann", "Bo"), colorArgb = 0xFF1C5A3D.toInt(), teamId = "t1"),
        // Half-typed: a blank team name, an empty player field and a trailing space are kept as they are.
        DraftValues(name = "", players = listOf("Zoë ", ""), colorArgb = 0xFFC9A24B.toInt(), teamId = "t2"),
        DraftValues(name = "Cy \"the cue\" O'Neil", players = emptyList(), colorArgb = 0xFF8C8C8C.toInt(), teamId = "t3")
    )

    @Test fun draftsRoundTripExactly() {
        assertEquals(drafts, decodeDrafts(encodeDrafts(drafts)))
    }

    @Test fun draftsKeepTheirOrderAndTeamIds() {
        val back = decodeDrafts(encodeDrafts(drafts))!!
        // The id is what keeps a team's results and coin toss with it in Matchup settings.
        assertEquals(listOf("t1", "t2", "t3"), back.map { it.teamId })
    }

    @Test fun somethingThatIsntSavedDraftsStartsAfresh() {
        assertNull(decodeDrafts(""))
        assertNull(decodeDrafts("not json"))
        assertNull(decodeDrafts("{}"))
        assertNull(decodeDrafts("[]"))
        assertNull(decodeDrafts("""[{"name":"Ann"}]"""))
    }

    @Test fun aTappedWinnerSurvivesTurningThePhone() {
        // Same number of games as when it was tapped: still picked.
        assertEquals(2, stagedWinnerFor(staged = 2, stagedAtGames = 7, games = 7, teamCount = 2))
    }

    @Test fun aResultSavedSinceClearsTheTappedWinner() {
        // From the widget, the card, or an Undo.
        assertNull(stagedWinnerFor(staged = 1, stagedAtGames = 7, games = 8, teamCount = 2))
        assertNull(stagedWinnerFor(staged = 1, stagedAtGames = 7, games = 6, teamCount = 2))
    }

    @Test fun aRemovedTeamCantStayPicked() {
        assertNull(stagedWinnerFor(staged = 3, stagedAtGames = 4, games = 4, teamCount = 2))
        assertNull(stagedWinnerFor(staged = 0, stagedAtGames = 4, games = 4, teamCount = 2))
        assertNull(stagedWinnerFor(staged = null, stagedAtGames = 4, games = 4, teamCount = 2))
    }

    @Test fun winnerTileKeepsItsSizeAtNormalFontSizes() {
        assertEquals(72f, winnerTileHeightDp(teamCount = 2, fontScale = 1f), 0.01f)
        assertEquals(72f, winnerTileHeightDp(teamCount = 3, fontScale = 1f), 0.01f)
        assertEquals(88f, winnerTileHeightDp(teamCount = 4, fontScale = 1f), 0.01f)
        // Android's "small" font never shrinks it.
        assertEquals(72f, winnerTileHeightDp(teamCount = 2, fontScale = 0.85f), 0.01f)
    }

    @Test fun winnerTileFitsTwoLinesOfNameAtTheLargestFontSize() {
        for (teams in 2..MAX_TEAMS) {
            val height = winnerTileHeightDp(teams, fontScale = 2f)
            // Two lines of name at 200%, plus the segment's 4dp inset top and bottom.
            assertTrue("$teams teams: $height", height >= 2 * WINNER_TILE_LINE_SP * 2f + 8f)
        }
    }

    @Test fun winnerTileNeverShrinksAsTheFontGrows() {
        var last = 0f
        for (step in 0..12) {
            val h = winnerTileHeightDp(2, 0.85f + step * 0.1f)
            assertTrue(h >= last)
            last = h
        }
    }

    // The "Ann won" bar (Undo, Rematch) after a result.

    private val won = GameResult(timestamp = 1_000_000L, winnerTeam = 2, breakerTeam = 1)
    private fun matchup(vararg results: GameResult) = Matchup(
        id = "m1",
        teams = listOf(Team(players = listOf("Ann")), Team(players = listOf("Bo"))),
        history = results.toMutableList()
    )
    private val bar = ResultBar(matchupId = "m1", result = won, shownAt = 2_000_000L)

    @Test fun resultBarRoundTripsExactly() {
        assertEquals(bar, decodeResultBar(encodeResultBar(bar)))
        // A game from before break tracking (nobody knows who broke) and TalkBack's longer time.
        val older = ResultBar("m 2 \"x\"", GameResult(5L, 1, null), shownAt = 9L, lifetimeMs = 45_000L)
        assertEquals(older, decodeResultBar(encodeResultBar(older)))
    }

    @Test fun somethingThatIsntASavedBarShowsNoBar() {
        assertNull(decodeResultBar(null))
        assertNull(decodeResultBar(""))
        assertNull(decodeResultBar("not json"))
        assertNull(decodeResultBar("[]"))
        assertNull(decodeResultBar("""{"matchup":"m1"}"""))
    }

    @Test fun theBarComesBackForOnlyTheTimeItHadLeft() {
        val m = listOf(matchup(GameResult(1L, 1), won))
        // Turned the phone 3 seconds in: 7 seconds to go, not a fresh 10.
        assertEquals(RESULT_BAR_MS - 3_000L, resultBarRemainingMs(bar, m, bar.shownAt + 3_000L))
        assertEquals(RESULT_BAR_MS, resultBarRemainingMs(bar, m, bar.shownAt))
        // TalkBack's longer time counts down the same way.
        assertEquals(40_000L, resultBarRemainingMs(bar.copy(lifetimeMs = 45_000L), m, bar.shownAt + 5_000L))
    }

    @Test fun theBarGoesOnceItsTimeIsUp() {
        val m = listOf(matchup(won))
        assertNull(resultBarRemainingMs(bar, m, bar.shownAt + RESULT_BAR_MS))
        // Android closed the app in the background and it was reopened an hour later.
        assertNull(resultBarRemainingMs(bar, m, bar.shownAt + 3_600_000L))
    }

    @Test fun aClockThatWentBackwardsCountsAsNoTimePassed() {
        assertEquals(RESULT_BAR_MS, resultBarRemainingMs(bar, listOf(matchup(won)), bar.shownAt - 60_000L))
    }

    @Test fun undoCanNeverTakeBackTheWrongGame() {
        val now = bar.shownAt + 1_000L
        // Another result saved since (from the widget, say): the bar goes.
        assertNull(resultBarRemainingMs(bar, listOf(matchup(won, GameResult(1_500_000L, 1, 2))), now))
        // Undone, or deleted in History.
        assertNull(resultBarRemainingMs(bar, listOf(matchup()), now))
        // Fixed in History to the other winner, or a different breaker.
        assertNull(resultBarRemainingMs(bar, listOf(matchup(won.copy(winnerTeam = 1))), now))
        assertNull(resultBarRemainingMs(bar, listOf(matchup(won.copy(breakerTeam = null))), now))
        // The matchup itself was removed.
        assertNull(resultBarRemainingMs(bar, listOf(matchup(won).copy(id = "other")), now))
    }

    @Test fun theRestoredBarStillUndoesItsResult() {
        // After process death the result is read back from saved state, not the same
        // object: it must still match the stored game so Undo removes it.
        val restored = decodeResultBar(encodeResultBar(bar))!!
        val before = matchup(GameResult(1L, 1), won)
        assertEquals(listOf(GameResult(1L, 1)), before.withoutResult(restored.result).history)
    }
}
