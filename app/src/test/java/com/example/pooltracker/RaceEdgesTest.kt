package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Races at their edges, worked out by hand: three teams, a handicap for three, games that fall
 * outside every race, a result for a team that isn't there, and the words read out for each.
 */
class RaceEdgesTest {
    private val t0 = 1_800_000_000_000L
    private val ann = Team(players = listOf("Ann"), id = "a")
    private val bo = Team(players = listOf("Bo"), id = "b")
    private val cy = Team(players = listOf("Cy"), id = "c")

    private fun matchup(teams: List<Team>, winners: List<Int>, vararg races: Race, from: Long = t0 + 1) = Matchup(
        id = "m", teams = teams,
        history = winners.mapIndexed { i, w -> GameResult(from + i, w) }.toMutableList(),
        races = races.toList()
    )

    @Test fun threeTeamsTwoOnTheHill() {
        // Race to 3: Ann, Bo, Ann, Bo, Cy -> 2-2-1. Ann and Bo on the hill, Cy isn't.
        val m = matchup(listOf(ann, bo, cy), listOf(1, 2, 1, 2, 3), Race(3, t0))
        val s = m.currentRace()!!
        assertEquals(listOf(2, 2, 1), s.scores)
        assertEquals(listOf(1, 2), s.onTheHill)
        assertEquals("Ann and Bo on the hill", m.raceStatusLabel(s))
        assertEquals(listOf(1, 1, 2), (1..3).map { s.needs(it) })
        // Nobody leads on their own, so the score reads from the side that just won (Cy).
        assertEquals("Ann and Bo on the hill · 1–2–2 in the race to 3", m.latestRaceCallout()!!.text)
        assertFalse("two of three on the hill isn't hill-hill", m.latestRaceIsBig())
        // Cy wins the next two too: hill-hill-hill.
        val all = matchup(listOf(ann, bo, cy), listOf(1, 2, 1, 2, 3, 3), Race(3, t0))
        assertEquals("Hill-hill · next game takes it", all.raceStatusLabel(all.currentRace()!!))
        assertTrue(all.latestRaceIsBig())
    }

    @Test fun threeTeamsResultWords() {
        val m = matchup(listOf(ann, bo, cy), listOf(2, 1, 2, 3, 2), Race(3, t0))
        val s = m.raceStates().single()
        assertEquals(2, s.winner)
        assertEquals(t0 + 5, s.endedAt)
        assertEquals("Bo won the race to 3 · 3–1–1", m.raceResultLabel(s))
        assertEquals("Bo won the race to 3, 3 games to 1 and 1", m.raceResultDescription(s))
        assertEquals("Bo wins the race to 3 · 3–1–1", m.latestRaceCallout()!!.text)
        assertTrue(m.latestRaceCallout()!!.decided)
        assertTrue(m.latestRaceIsBig())
    }

    @Test fun aHandicapForThree() {
        val race = raceOf(listOf(5, 3, 4), t0)
        assertEquals(5, race.target)
        assertTrue(race.isHandicapped)
        val m = matchup(listOf(ann, bo, cy), listOf(1, 2, 3), race)
        val s = m.currentRace()!!
        assertEquals("5/3/4", s.lengthLabel())
        assertEquals("3/5/4", s.lengthFrom(2))
        assertEquals("Ann needs 4 · Bo needs 2 · Cy needs 3", m.raceStatusLabel(s))
        assertEquals("Handicap race, Ann to 5, Bo to 3 and Cy to 4. Ann 1, Bo 1, Cy 1. Ann needs 4 more, Bo needs 2, Cy needs 3",
            m.raceDescription(s))
        assertEquals("Ann to 5 · Bo to 3 · Cy to 4 · Cy breaks", m.raceStartedMessage())   // winner breaks: Cy won last
        val unfinished = "Handicap race, Ann to 5, Bo to 3 and Cy to 4, 1–1–1, not finished"
        assertEquals(unfinished, m.raceResultDescription(s))
        // Bo takes two more: 3 of 3 wins it, though Ann's 1 of 5 "scores" the same as before.
        val won = matchup(listOf(ann, bo, cy), listOf(1, 2, 3, 2, 2), race)
        val w = won.raceStates().single()
        assertEquals(2, w.winner)
        assertEquals("Bo won the handicap race, 3 games to 1 and 1. Ann to 5, Bo to 3, Cy to 4", won.raceResultDescription(w))
        assertEquals("Bo won the race to 3/5/4 · 3–1–1", won.raceResultLabel(w))
    }

    @Test fun gamesOutsideEveryRace() {
        // Two games before the race, the race to 2 (Ann 2-1), then one more game after it was won.
        val m = Matchup(id = "m", teams = listOf(ann, bo), races = listOf(Race(2, t0)), history = mutableListOf(
            GameResult(t0 - 2, 2), GameResult(t0 - 1, 2),
            GameResult(t0 + 1, 1), GameResult(t0 + 2, 2), GameResult(t0 + 3, 1),
            GameResult(t0 + 4, 2)))
        val s = m.raceStates().single()
        assertEquals(listOf(2, 1), s.scores)
        assertEquals(3, s.games)
        assertEquals(1, s.winner)
        assertNull("the race is over and nothing new started", m.currentRace())
        assertNull("a game after the race isn't race news", m.latestRaceCallout())
        assertEquals("Race started", m.raceStartedMessage())
        // Only the race's own games are in it; the bar's message before the race never mentions it.
        val before = m.copy(history = m.history.take(2).toMutableList())
        assertNull(before.latestRaceCallout())
        assertEquals("First to 2", before.raceStatusLabel(before.currentRace()!!))
    }

    @Test fun aResultForATeamThatIsGoneDoesNotCount() {
        val m = Matchup(id = "m", teams = listOf(ann, bo), races = listOf(Race(3, t0)), history = mutableListOf(
            GameResult(t0 + 1, 3), GameResult(t0 + 2, 1), GameResult(t0 + 3, 0)))
        val s = m.raceStates().single()
        assertEquals(listOf(1, 0), s.scores)
        assertEquals(1, s.games)
        assertFalse(s.isOver)
        assertEquals("Ann leads", m.raceStatusLabel(s))
    }

    @Test fun theNextRaceCutsTheLastOneShort() {
        // Race to 3 at t0 (Ann 2-0, unfinished), then a race to 2 at t0+10 that Bo wins 2-1.
        val m = Matchup(id = "m", teams = listOf(ann, bo), races = listOf(Race(2, t0 + 10), Race(3, t0)), history = mutableListOf(
            GameResult(t0 + 1, 1), GameResult(t0 + 2, 1),
            GameResult(t0 + 11, 2), GameResult(t0 + 12, 1), GameResult(t0 + 13, 2)))
        val (first, second) = m.raceStates()
        assertEquals(3, first.target)
        assertEquals(listOf(2, 0), first.scores)
        assertFalse("never finished", first.isOver)
        assertEquals(2, second.winner)
        assertEquals(listOf(0, 1), m.racesWon(listOf(first, second)))
        assertEquals("Races: Ann won 0, Bo won 1. Latest: Bo won the race to 2, 2 games to 1",
            m.racesSummaryDescription(listOf(first, second)))
        assertEquals("Races in December 2026: none yet", m.racesSummaryDescription(emptyList(), "December 2026"))
        assertEquals("Races: Ann won 0, Bo won 0. Race to 3 under way, 2–0", m.racesSummaryDescription(listOf(first)))
    }

    @Test fun anEmptyTargetListIsTheDefaultRace() {
        val r = raceOf(emptyList(), t0)
        assertFalse(r.isHandicapped)
        assertEquals(r, Race(r.target, t0))
        assertTrue(r.target in RACE_TARGET_RANGE)
        assertEquals(Race(4, t0), raceOf(listOf(4, 4, 4), t0))
    }
}
