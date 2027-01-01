package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests for the home-screen widget: what it follows, what it says, and saving from it. */
class WidgetTest {
    private val minute = 60_000L

    /** Games ten minutes apart, the first at 10 minutes, offset by [startAt]. */
    private fun matchup(
        names: List<String> = listOf("Ann", "Bo"),
        winners: List<Int> = emptyList(),
        startAt: Long = 0,
        rule: BreakRule = BreakRule.WINNER,
        first: Int? = null,
        archived: Boolean = false,
        colors: List<Int?> = emptyList()
    ): Matchup {
        val roster = names.mapIndexed { i, n -> Team(players = listOf(n), colorArgb = colors.getOrNull(i)) }
        return Matchup(
            teams = roster,
            history = winners.mapIndexed { i, w -> GameResult(startAt + (i + 1) * 10 * minute, w) }.toMutableList(),
            breakRule = rule,
            firstBreakerId = first?.let { roster[it - 1].id },
            archived = archived
        )
    }

    @Test fun followsTheMatchupPlayedMostRecently() {
        val early = matchup(winners = listOf(1, 2))
        val late = matchup(listOf("Cy", "Di"), winners = listOf(1), startAt = 100 * minute)
        val fresh = matchup(listOf("Ed", "Flo"))
        assertEquals(late.id, widgetMatchup(listOf(early, late, fresh))!!.id)
    }

    @Test fun aRematchOrRaceCountsAsPlaying() {
        val played = matchup(winners = listOf(1, 2), startAt = 100 * minute)
        val rematched = matchup(listOf("Cy", "Di"), winners = listOf(1)).withRematch(200 * minute)
        assertEquals(rematched.id, widgetMatchup(listOf(played, rematched))!!.id)
        val raced = matchup(listOf("Ed", "Flo")).withRaceStarted(5, 300 * minute)
        assertEquals(raced.id, widgetMatchup(listOf(played, rematched, raced))!!.id)
    }

    @Test fun beforeAnyGameItShowsTheNewestMatchupAndSkipsArchived() {
        val a = matchup()
        val b = matchup(listOf("Cy", "Di"))
        val archived = matchup(listOf("Ed", "Flo"), winners = listOf(1), archived = true)
        assertEquals(b.id, widgetMatchup(listOf(a, b, archived))!!.id)
        assertNull(widgetMatchup(listOf(archived)))
        assertNull(widgetMatchup(emptyList()))
    }

    @Test fun withNothingToShowItAsksForAMatchup() {
        val state = widgetState(emptyList(), now = 0)
        assertNull(state.matchupId)
        assertEquals("Add a matchup", state.headline)
        assertTrue(state.buttons.isEmpty())
        assertTrue(state.description.contains("No matchups yet"))
    }

    @Test fun showsWhoBreaksNextTheRecordAndTheRun() {
        val m = matchup(winners = listOf(1, 2, 2, 2), colors = listOf(0x11223344, null))
        val state = widgetState(listOf(m), now = 60 * minute)
        assertEquals("Ann vs Bo", state.title)
        assertEquals("Bo breaks next", state.headline)
        // Bo has no colour of their own, so they get the second fallback colour.
        assertEquals(TeamColorArgbs[1], state.headlineColorArgb)
        assertEquals("Ann 1 · Bo 3 · Bo 3 in a row", state.detail)
        assertEquals(listOf("Ann won", "Bo won"), state.buttons.map { it.label })
        assertEquals(listOf(0x11223344, TeamColorArgbs[1]), state.buttons.map { it.colorArgb })
        assertEquals("Record a win for Ann", state.buttons[0].description)
        assertEquals(m.teams.map { it.id }, state.buttons.map { it.teamId })
        assertEquals("Ann vs Bo. Next break: Bo. House rule: winner breaks. Ann 1 · Bo 3 · Bo 3 in a row", state.description)
    }

    @Test fun followsTheHouseRule() {
        val m = matchup(winners = listOf(1), rule = BreakRule.LOSER)
        assertEquals("Bo breaks next", widgetState(listOf(m), now = 60 * minute).headline)
        // A single win isn't a run.
        assertEquals("Ann 1 · Bo 0", widgetState(listOf(m), now = 60 * minute).detail)
    }

    @Test fun beforeTheFirstGameItAsksForTheTossOrNamesItsWinner() {
        val untossed = widgetState(listOf(matchup()), now = 0)
        assertEquals("Flip for the first break", untossed.headline)
        assertNull(untossed.headlineColorArgb)
        assertEquals("No games yet", untossed.detail)
        assertEquals("Spin for the first break", widgetState(listOf(matchup(listOf("Ann", "Bo", "Cy"))), now = 0).headline)
        assertEquals("Bo breaks first", widgetState(listOf(matchup(first = 2)), now = 0).headline)
    }

    @Test fun aRackUnderWayShowsTheGameNumber() {
        val m = matchup(winners = listOf(1, 2)).withRematch(30 * minute)
        val state = widgetState(listOf(m), now = 31 * minute)
        assertEquals("Game 3 · Bo's break", state.headline)
        assertTrue(state.description.contains("Game 3 under way, Bo's break"))
    }

    @Test fun aRaceShowsItsScoreInsteadOfTheRecord() {
        val m = matchup(winners = listOf(2)).withRaceStarted(5, 15 * minute)
            .let { it.copy(history = (it.history + listOf(GameResult(20 * minute, 1), GameResult(30 * minute, 1))).toMutableList()) }
        val state = widgetState(listOf(m), now = 31 * minute)
        assertEquals("Race to 5 · 2–0 · Ann leads", state.detail)
        assertTrue(state.description.contains("Race to 5. Ann 2, Bo 0"))
    }

    @Test fun threeTeamsGetThreeButtonsAndBiggerMatchupsOpenTheApp() {
        val three = matchup(listOf("Ann", "Bo", "Cy"), winners = listOf(3))
        assertEquals(listOf("Ann won", "Bo won", "Cy won"), widgetState(listOf(three), 0).buttons.map { it.label })
        val four = matchup(listOf("Ann", "Bo", "Cy", "Di"), winners = listOf(3))
        val state = widgetState(listOf(four), 0)
        assertTrue(state.buttons.isEmpty())
        assertTrue(state.description.endsWith("Open the app to record a result"))
    }

    @Test fun recordingFromTheWidgetSavesTheWinAndWhoBroke() {
        val m = matchup(winners = listOf(1, 2), rule = BreakRule.LOSER)
        val other = matchup(listOf("Cy", "Di"))
        val (all, record) = recordFromWidget(listOf(other, m), m.id, m.teams[1].id, now = 99 * minute)!!
        val saved = all[1]
        assertEquals(other, all[0])
        assertEquals(3, saved.history.size)
        // Loser breaks: Ann lost game 2, so Ann broke the game Bo just won.
        assertEquals(GameResult(99 * minute, 2, 1), saved.history.last())
        assertEquals(WidgetRecord(m.id, saved.history.last()), record)
    }

    @Test fun recordingForAGoneMatchupOrTeamDoesNothing() {
        val m = matchup(winners = listOf(1))
        assertNull(recordFromWidget(listOf(m), "gone", m.teams[0].id, 0))
        assertNull(recordFromWidget(listOf(m), m.id, "gone", 0))
        assertNull(recordFromWidget(listOf(m.copy(archived = true)), m.id, m.teams[0].id, 0))
    }

    @Test fun undoShowsForAFewMinutesAndTakesTheGameBack() {
        val m = matchup(winners = listOf(1))
        val (all, record) = recordFromWidget(listOf(m), m.id, m.teams[1].id, now = 50 * minute)!!
        assertEquals("Bo won", widgetState(all, 51 * minute, record).undoLabel)
        assertNull(widgetState(all, 50 * minute + WIDGET_UNDO_MS + 1, record).undoLabel)
        assertNull(widgetState(all, 51 * minute, null).undoLabel)

        val undone = undoFromWidget(all, record)!!
        assertEquals(m.history, undone.single().history)
        // Nothing left to undo now, so there's no Undo on the widget either.
        assertNull(undoFromWidget(undone, record))
        assertNull(widgetState(undone, 51 * minute, record).undoLabel)
    }

    @Test fun undoNeverRemovesAGameSavedAfterIt() {
        val m = matchup(winners = listOf(1))
        val (all, record) = recordFromWidget(listOf(m), m.id, m.teams[1].id, now = 50 * minute)!!
        val (later, _) = all.single().withResultRecorded(1, 52 * minute)!!
        assertNull(widgetState(listOf(later), 53 * minute, record).undoLabel)
        assertNull(undoFromWidget(listOf(later), record))
    }

    @Test fun theUndoRecordSurvivesSavingAndRejectsJunk() {
        val record = WidgetRecord("m-1", GameResult(123L, 2, 1))
        assertEquals(record, WidgetRecord.decode(record.encode()))
        val noBreaker = WidgetRecord("m-1", GameResult(123L, 2, null))
        assertEquals(noBreaker, WidgetRecord.decode(noBreaker.encode()))
        assertNull(WidgetRecord.decode(null))
        assertNull(WidgetRecord.decode(""))
        assertNull(WidgetRecord.decode("m-1|x|2|"))
        assertNull(WidgetRecord.decode("m-1|1|2|z"))
        assertNull(WidgetRecord.decode("|1|2|"))
    }

    @Test fun recordingInTheAppAndOnTheWidgetAgree() {
        val m = matchup(winners = listOf(1), rule = BreakRule.ALTERNATE, first = 2)
        val (updated, result) = m.withResultRecorded(1, 40 * minute)!!
        // Take turns from Bo: Bo broke game 1, Ann breaks game 2.
        assertEquals(GameResult(40 * minute, 1, 1), result)
        assertEquals(listOf(1, 1), updated.history.map { it.winnerTeam })
        assertNotNull(m.withResultRecorded(2, 0))
        assertNull(m.withResultRecorded(3, 0))
    }

    // Pinning a widget to one matchup.

    @Test fun aPinnedWidgetShowsItsMatchupEvenWhenAnotherWasPlayedLater() {
        val pinned = matchup(winners = listOf(1, 2))
        val later = matchup(listOf("Cy", "Di"), winners = listOf(1), startAt = 100 * minute)
        val all = listOf(pinned, later)
        assertEquals(WidgetPick(pinned), widgetPick(all, pinned.id))
        assertEquals(WidgetPick(later), widgetPick(all, null))
        val state = widgetState(all, now = 200 * minute, pinnedId = pinned.id)
        assertEquals(pinned.id, state.matchupId)
        assertEquals("Ann vs Bo", state.title)
        assertNull(state.pinFallback)
        assertEquals("Ann 1 · Bo 1", state.detail)
    }

    @Test fun anArchivedPinFallsBackToTheLatestAndSaysSo() {
        val pinned = matchup(winners = listOf(1), archived = true)
        val other = matchup(listOf("Cy", "Di"), winners = listOf(2))
        val pick = widgetPick(listOf(pinned, other), pinned.id)
        assertEquals(other.id, pick.matchup!!.id)
        assertEquals(PinFallback.ARCHIVED, pick.fallback)
        val state = widgetState(listOf(pinned, other), now = 60 * minute, pinnedId = pinned.id)
        assertEquals(other.id, state.matchupId)
        assertEquals(PinFallback.ARCHIVED, state.pinFallback)
        assertEquals("Pinned matchup archived · showing latest · tap to change", state.detail)
        assertTrue(state.description.startsWith("Pinned matchup archived · showing latest. Double-tap to choose"))
        // Buttons still record for the matchup on show.
        assertEquals(other.teams.map { it.id }, state.buttons.map { it.teamId })
        // Unarchived, the pin takes over again.
        val back = widgetPick(listOf(pinned.copy(archived = false), other), pinned.id)
        assertEquals(WidgetPick(pinned.copy(archived = false)), back)
    }

    @Test fun aDeletedPinFallsBackToTheLatestAndSaysSo() {
        val other = matchup(listOf("Cy", "Di"))
        val pick = widgetPick(listOf(other), "gone")
        assertEquals(WidgetPick(other, PinFallback.DELETED), pick)
        val state = widgetState(listOf(other), now = 0, pinnedId = "gone")
        assertEquals("Pinned matchup deleted · showing latest · tap to change", state.detail)
        assertEquals(PinFallback.DELETED, state.pinFallback)
    }

    @Test fun aPinWithNothingLeftAsksForAMatchup() {
        val archived = matchup(archived = true)
        assertEquals(WidgetPick(null, PinFallback.ARCHIVED), widgetPick(listOf(archived), archived.id))
        val state = widgetState(listOf(archived), now = 0, pinnedId = archived.id)
        assertNull(state.matchupId)
        assertEquals("Add a matchup", state.headline)
        assertNull(state.pinFallback)
    }

    @Test fun choicesStartWithFollowThenLiveMatchupsMostRecentFirst() {
        val old = matchup(winners = listOf(1))
        val recent = matchup(listOf("Cy", "Di"), winners = listOf(1, 2, 1), startAt = 100 * minute)
        val fresh1 = matchup(listOf("Ed", "Flo"))
        val fresh2 = matchup(listOf("Gus", "Hal"))
        val archived = matchup(listOf("Ivy", "Jo"), winners = listOf(1), startAt = 500 * minute, archived = true)
        val choices = widgetChoices(listOf(old, recent, fresh1, archived, fresh2))
        assertEquals(listOf(null, recent.id, old.id, fresh2.id, fresh1.id), choices.map { it.matchupId })
        assertEquals("Latest matchup (follow)", choices[0].label)
        assertEquals("Switches to whatever you play · now Cy vs Di", choices[0].detail)
        assertEquals(listOf("3 games", "1 game", "No games yet"), choices.drop(1).take(3).map { it.detail })
        assertEquals("Cy vs Di", choices[1].label)
    }

    @Test fun withNoMatchupsTheOnlyChoiceIsFollow() {
        val choices = widgetChoices(listOf(matchup(archived = true)))
        assertEquals(1, choices.size)
        assertNull(choices[0].matchupId)
        assertEquals("Switches to whatever you play", choices[0].detail)
    }

    @Test fun aWidgetAddedFromTheAppIsRememberedForItsPicker() {
        val setup = PendingWidgetSetup(widgetId = 42, at = 1_000L)
        assertEquals("42|1000", setup.encode())
        assertEquals(setup, PendingWidgetSetup.decode(setup.encode()))
        assertNull(PendingWidgetSetup.decode(null))
        assertNull(PendingWidgetSetup.decode("garbage"))
        assertNull(PendingWidgetSetup.decode("0|1000")) // AppWidgetManager.INVALID_APPWIDGET_ID
        assertNull(PendingWidgetSetup.decode("42|soon"))
        assertNull(PendingWidgetSetup.decode("42|1000|x"))
    }

    @Test fun thePickerOpensOnlyWhenFreshAndThereIsAChoice() {
        val two = listOf(matchup(winners = listOf(1)), matchup(listOf("Cy", "Di")))
        val setup = PendingWidgetSetup(7, at = 10 * minute)
        assertTrue(setup.isFresh(10 * minute))
        assertTrue(setup.shouldOpenPicker(11 * minute, two))
        // Too late: the note is stale (the app wasn't opened again for a while).
        assertTrue(!setup.isFresh(10 * minute + PendingWidgetSetup.WINDOW_MS + 1))
        assertTrue(!setup.shouldOpenPicker(10 * minute + PendingWidgetSetup.WINDOW_MS + 1, two))
        // A clock that went backwards isn't trusted either.
        assertTrue(!setup.isFresh(9 * minute))
        // One matchup on the home screen (the other archived): following and pinning are the same.
        val oneLive = listOf(matchup(winners = listOf(1)), matchup(listOf("Cy", "Di"), archived = true))
        assertTrue(setup.isFresh(11 * minute))
        assertTrue(!setup.shouldOpenPicker(11 * minute, oneLive))
        assertTrue(!setup.shouldOpenPicker(11 * minute, emptyList()))
    }

    @Test
    fun aLauncherThatSaysNothingLeadsToTheWayByHand() {
        val ask = WidgetAsk()
        val first = ask.asked()
        assertTrue(ask.unanswered(first))
        ask.answered()                       // its sheet came up
        assertFalse(ask.unanswered(first))
    }

    @Test
    fun onlyTheLatestWidgetAskIsFollowedUp() {
        val ask = WidgetAsk()
        val first = ask.asked()
        val second = ask.asked()
        assertFalse(ask.unanswered(first))
        assertTrue(ask.unanswered(second))
        ask.answered()
        assertFalse(ask.unanswered(second))
        assertTrue(ask.unanswered(ask.asked()))
    }
}
