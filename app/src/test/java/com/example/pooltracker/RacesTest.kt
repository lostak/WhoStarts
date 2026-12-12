package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests for races (first to N): scores, the "X won" bar, History and saving. */
class RacesTest {
    private val minute = 60_000L

    /** Games ten minutes apart starting at game 1 = 10 minutes. */
    private fun matchup(teams: Int = 2, winners: List<Int> = emptyList(), races: List<Race> = emptyList()): Matchup {
        val roster = listOf("Ann", "Bo", "Cy").take(teams).map { Team(players = listOf(it)) }
        return Matchup(
            teams = roster,
            history = winners.mapIndexed { i, w -> GameResult((i + 1) * 10 * minute, w) }.toMutableList(),
            races = races
        )
    }

    private fun Matchup.play(vararg winners: Int): Matchup {
        val start = (history.lastOrNull()?.timestamp ?: 0L)
        val added = winners.mapIndexed { i, w -> GameResult(start + (i + 1) * 10 * minute, w) }
        return copy(history = (history + added).toMutableList())
    }

    @Test fun onlyGamesAfterTheStartCount() {
        // Two games before the race (at 10 and 20 minutes), then the race starts at 25.
        val m = matchup(winners = listOf(1, 1)).withRaceStarted(5, 25 * minute).play(2, 1, 2)
        val race = m.currentRace()!!
        assertEquals(listOf(1, 2), race.scores)
        assertEquals(3, race.games)
        assertFalse(race.isOver)
        assertEquals(4, race.needs(1))
        assertEquals(3, race.needs(2))
    }

    @Test fun reachingTheTargetEndsTheRaceAndLaterGamesDoNotCount() {
        val m = matchup().withRaceStarted(3, 0).play(1, 2, 1, 1, 2, 2)
        val state = m.raceStates().single()
        assertEquals(1, state.winner)
        assertEquals(listOf(3, 1), state.scores)
        assertEquals(4, state.games)
        assertEquals(40 * minute, state.endedAt)
        assertNull(m.currentRace())
    }

    @Test fun undoingTheDecidingGameReopensTheRace() {
        val m = matchup().withRaceStarted(3, 0).play(1, 1, 1)
        assertNull(m.currentRace())
        val undone = m.withoutResult(m.history.last())
        assertEquals(listOf(2, 0), undone.currentRace()!!.scores)
    }

    @Test fun fixingAPastWinnerChangesTheScore() {
        val m = matchup().withRaceStarted(5, 0).play(1, 1, 2)
        val fixed = m.withResultFixed(m.history.first(), 2, null)
        assertEquals(listOf(1, 2), fixed.currentRace()!!.scores)
    }

    @Test fun startingANewRaceReplacesOneStillGoingButKeepsFinishedOnes() {
        val won = matchup().withRaceStarted(2, 0).play(1, 1)
        val second = won.withRaceStarted(7, 30 * minute).play(2)
        assertEquals(2, second.races.size)
        val replaced = second.withRaceStarted(3, 50 * minute)
        assertEquals(listOf(2, 3), replaced.races.map { it.target })
        assertEquals(listOf(0, 0), replaced.currentRace()!!.scores)
        assertSame(won, won.withRaceStarted(1, 99 * minute))
        assertSame(won, won.withRaceStarted(26, 99 * minute))
    }

    @Test fun stoppingARaceKeepsItsGames() {
        val m = matchup().withRaceStarted(5, 0).play(1, 2)
        val stopped = m.withRaceStopped()
        assertNull(stopped.currentRace())
        assertTrue(stopped.races.isEmpty())
        assertEquals(2, stopped.history.size)
        assertSame(stopped, stopped.withRaceStopped())
    }

    @Test fun cardStatusSaysWhoIsOnTheHill() {
        val race = matchup().withRaceStarted(5, 0)
        assertEquals("First to 5", race.raceStatusLabel(race.currentRace()!!))
        val leading = race.play(2, 2, 1)
        assertEquals("Bo leads", leading.raceStatusLabel(leading.currentRace()!!))
        val level = leading.play(1)
        assertEquals("All square", level.raceStatusLabel(level.currentRace()!!))
        val hill = race.play(1, 1, 1, 1, 2)
        assertEquals("Ann on the hill", hill.raceStatusLabel(hill.currentRace()!!))
        val hillHill = hill.play(2, 2, 2)
        assertEquals("Hill-hill · next game takes it", hillHill.raceStatusLabel(hillHill.currentRace()!!))
        assertEquals("4–4", hillHill.currentRace()!!.scoreLabel())
    }

    @Test fun talkBackReadsTheScoreAndWhatEachSideNeeds() {
        val m = matchup().withRaceStarted(5, 0).play(1, 1, 1, 1, 2)
        assertEquals(
            "Race to 5. Ann 4, Bo 1. Ann needs 1 more, Bo needs 4. Ann on the hill",
            m.raceDescription(m.currentRace()!!)
        )
        val won = m.play(1)
        val state = won.raceStates().last()
        assertEquals("Ann won the race to 5, 5 games to 1", won.raceDescription(state))
        assertEquals("Ann won the race to 5 · 5–1", won.raceResultLabel(state))
    }

    @Test fun resultBarGivesTheRaceScoreFromTheLeadersSide() {
        val m = matchup().withRaceStarted(5, 0).play(2, 2, 1)
        assertEquals("Ann won · Bo leads 2–1 in the race to 5", m.resultMessage())
        assertEquals("Bo won · Bo on the hill · 4–1 in the race to 5", m.play(2, 2).resultMessage())
        assertEquals("Ann won · all square · 2–2 in the race to 5", m.play(1).resultMessage())
    }

    @Test fun hillHillAndTheDecidingGameAreBig() {
        val hillHill = matchup().withRaceStarted(3, 0).play(1, 1, 2, 2)
        assertEquals("Bo won · hill-hill · 2–2 in the race to 3", hillHill.resultMessage())
        assertEquals(ResultFeel.BIG, hillHill.resultFeel())
        val decided = hillHill.play(2)
        assertEquals("Bo wins the race to 3 · 3–2 · 3 in a row", decided.resultMessage())
        assertEquals(ResultFeel.BIG, decided.resultFeel())
        assertEquals(ResultFeel.ORDINARY, matchup().withRaceStarted(5, 0).play(1, 2).resultFeel())
    }

    @Test fun gamesAfterARaceIsWonGoBackToTheUsualBar() {
        val m = matchup().withRaceStarted(2, 0).play(1, 1, 2)
        assertEquals("Bo won", m.resultMessage())
        assertNull(m.latestRaceCallout())
    }

    @Test fun theFinishedRaceShowsUntilTheNextGameOrTheNightEnds() {
        val m = matchup().withRaceStarted(2, 0).play(1, 1)
        val ended = m.history.last().timestamp
        assertEquals(1, m.justFinishedRace(ended + minute)!!.winner)
        assertNull(m.justFinishedRace(ended + SESSION_STALE_MS + 1))
        assertNull(m.play(2).justFinishedRace(ended + 20 * minute))
        assertEquals(2, m.suggestedRaceTarget)
        assertEquals(DEFAULT_RACE_TARGET, matchup().suggestedRaceTarget)
    }

    @Test fun threeWayRacesCountEveryTeam() {
        val m = matchup(teams = 3).withRaceStarted(3, 0).play(1, 2, 3, 1, 2)
        assertEquals("2–2–1", m.currentRace()!!.scoreLabel())
        assertEquals("Ann and Bo on the hill", m.raceStatusLabel(m.currentRace()!!))
        val won = m.play(3, 3)
        val state = won.raceStates().last()
        assertEquals(3, state.winner)
        assertEquals("Cy won the race to 3, 3 games to 2 and 2", won.raceResultDescription(state))
    }

    @Test fun historySummaryCountsRacesWonInThePeriod() {
        val m = matchup()
            .withRaceStarted(2, 0).play(1, 1)
            .let { it.withRaceStarted(2, it.history.last().timestamp + 1) }.play(2, 1, 2)
            .let { it.withRaceStarted(3, it.history.last().timestamp + 1) }.play(1)
        val all = m.racesSince(null)
        assertEquals(listOf(1, 1), m.racesWon(all))
        assertEquals(
            "Races: Ann won 1, Bo won 1. Race to 3 under way, 1–0",
            m.racesSummaryDescription(all)
        )
        val later = m.racesSince(m.races[1].startedAt)
        assertEquals(
            "Races in December 2026: Ann won 0, Bo won 1. Race to 3 under way, 1–0",
            m.racesSummaryDescription(later, "December 2026")
        )
        // A race nobody has played a game in yet isn't listed.
        assertEquals(2, m.withRaceStarted(5, 999 * minute).racesSince(null).size)
    }

    @Test fun racesSurviveSavingAndOldSavesHaveNone() {
        val m = matchup().withRaceStarted(5, 5 * minute).play(1)
        val back = Storage.decode(Storage.encode(listOf(m))).single()
        assertEquals(m.races, back.races)
        assertEquals(listOf(1, 0), back.currentRace()!!.scores)
        val old = Storage.decode(Storage.encode(listOf(matchup(winners = listOf(1))))).single()
        assertTrue(old.races.isEmpty())
    }

    @Test fun removingATeamKeepsTheRaceWithTheRightPeople() {
        val m = matchup(teams = 3).withRaceStarted(5, 0).play(1, 3, 3)
        val withoutBo = m.withTeams(listOf(m.teams[0], m.teams[2]))
        assertEquals(listOf(1, 2), withoutBo.currentRace()!!.scores)
    }
}
