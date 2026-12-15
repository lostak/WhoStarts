package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Plain JVM tests for handicap races (Ann to 5, Bo to 3) and the fair race by rating. */
class HandicapTest {
    private val minute = 60_000L

    private fun matchup(vararg names: String, races: List<Race> = emptyList()): Matchup =
        Matchup(teams = names.map { Team(players = listOf(it), id = it.lowercase()) }, races = races)

    private fun Matchup.play(vararg winners: Int): Matchup {
        val start = history.lastOrNull()?.timestamp ?: 0L
        val added = winners.mapIndexed { i, w -> GameResult(start + (i + 1) * 10 * minute, w) }
        return copy(history = (history + added).toMutableList())
    }

    /** A settled rating track: [games] games ending on [rating]. */
    private fun track(name: String, rating: Int, games: Int = 20) =
        RatingTrack(name, (1..games).map { RatingPoint(it.toLong(), rating.toDouble()) })

    // --- The odds of a race ---

    @Test fun anEvenRaceBetweenEvenPlayersIsACoinFlip() {
        for (n in 1..9) assertEquals(0.5, raceChance(0.5, n, n), 1e-9)
    }

    @Test fun raceChanceMatchesTheWorkedExample() {
        // Race to 2 at 60% a game: win 2–0 (0.36) or 2–1 (2 × 0.6² × 0.4 = 0.288).
        assertEquals(0.648, raceChance(0.6, 2, 2), 1e-9)
        // Race to 1 is just one game.
        assertEquals(0.6, raceChance(0.6, 1, 1), 1e-9)
        assertEquals(1.0, raceChance(0.3, 0, 4), 1e-9)
        assertEquals(0.0, raceChance(0.9, 3, 0), 1e-9)
    }

    @Test fun bothSidesChancesAddUpToOne() {
        for (p in listOf(0.2, 0.5, 0.64, 0.8)) for (a in 1..7) for (b in 1..7) {
            assertEquals(1.0, raceChance(p, a, b) + raceChance(1 - p, b, a), 1e-9)
        }
    }

    @Test fun aLongerRaceFavoursTheStrongerPlayerMore() {
        assertTrue(raceChance(0.6, 9, 9) > raceChance(0.6, 5, 5))
        assertTrue(raceChance(0.6, 5, 5) > raceChance(0.6, 3, 3))
    }

    @Test fun theFairSpotIsTheClosestTo5050() {
        for (p in listOf(0.5, 0.55, 0.64, 0.75, 0.9)) for (target in 2..11) {
            val spot = fairSpot(p, target)
            assertTrue(spot in 1..target)
            val gap = abs(raceChance(p, target, spot) - 0.5)
            for (w in 1..target) assertTrue("p=$p target=$target spot=$spot w=$w", gap <= abs(raceChance(p, target, w) - 0.5) + 1e-9)
        }
        // Even players: no spot. A 75% favourite racing to 5 gives a race to 2.
        assertEquals(5, fairSpot(0.5, 5))
        assertEquals(2, fairSpot(0.75, 5))
        assertEquals(3, fairSpot(0.64, 5))
    }

    // --- Playing a handicap race ---

    @Test fun eachTeamRacesToItsOwnNumber() {
        val m = matchup("Ann", "Bo").withRaceStarted(listOf(5, 3), 0).play(1, 2, 1, 2)
        val race = m.currentRace()!!
        assertTrue(race.isHandicapped)
        assertEquals(5, race.target)
        assertEquals(3, race.needs(1))
        assertEquals(1, race.needs(2))
        assertEquals(listOf(2), race.onTheHill)
        assertEquals("Race to 5/3 · 2–2", m.raceResultLabel(race))
        assertEquals("Bo on the hill", m.raceStatusLabel(race))

        // Bo's third win takes it, though Ann has as many games as Bo had to win.
        val won = m.play(2)
        val state = won.raceStates().single()
        assertEquals(2, state.winner)
        assertEquals(listOf(2, 3), state.scores)
        assertEquals("Bo won the race to 3/5 · 3–2", won.raceResultLabel(state))
        assertEquals("Bo won the handicap race, 3 games to 2. Ann to 5, Bo to 3", won.raceResultDescription(state))
        assertEquals(RaceCallout("Bo wins the race to 3/5 · 3–2", true), won.latestRaceCallout())
    }

    @Test fun beforeAGameTheCardSaysWhoRacesToWhat() {
        val m = matchup("Ann", "Bo").withRaceStarted(listOf(3, 6), 0)
        val race = m.currentRace()!!
        assertEquals("Ann to 3 · Bo to 6", m.raceStatusLabel(race))
        assertEquals("Ann to 3 · Bo to 6", m.raceStartedMessage().substringBefore(" · Ann breaks").substringBefore(" · Bo breaks"))
        assertEquals("3/6", race.lengthLabel())
        assertEquals("6/3", race.lengthFrom(2))
    }

    @Test fun midRaceTheCardSaysWhatEachStillNeeds() {
        // Ann (to 7) leads 3–1 on the score, but Bo (to 3) is as close.
        val m = matchup("Ann", "Bo").withRaceStarted(listOf(7, 3), 0).play(1, 1, 2, 1)
        val race = m.currentRace()!!
        assertEquals("Ann needs 4 · Bo needs 2", m.raceStatusLabel(race))
        assertEquals(
            "Handicap race, Ann to 7 and Bo to 3. Ann 3, Bo 1. Ann needs 4 more, Bo needs 2",
            m.raceDescription(race)
        )
        // The bar reads from whoever needs fewer: Bo.
        assertEquals(RaceCallout("Ann needs 4, Bo needs 2 · 1–3 in the race to 3/7", false), m.latestRaceCallout())
    }

    @Test fun hillHillCountsEachSidesOwnTarget() {
        val m = matchup("Ann", "Bo").withRaceStarted(listOf(5, 2), 0).play(1, 1, 1, 1, 2)
        val race = m.currentRace()!!
        assertEquals(listOf(1, 2), race.onTheHill)
        assertEquals("Hill-hill · next game takes it", m.raceStatusLabel(race))
        assertTrue(m.latestRaceIsBig())
    }

    @Test fun anEvenRaceReadsAsBefore() {
        val m = matchup("Ann", "Bo").withRaceStarted(5, 0).play(1, 1, 2)
        val race = m.currentRace()!!
        assertFalse(race.isHandicapped)
        assertEquals("5", race.lengthLabel())
        assertEquals("Ann leads", m.raceStatusLabel(race))
        assertEquals("Race to 5. Ann 2, Bo 1. Ann needs 3 more, Bo needs 4", m.raceDescription(race))
    }

    @Test fun startingAHandicapRaceChecksItsNumbers() {
        val m = matchup("Ann", "Bo")
        assertSame(m, m.withRaceStarted(listOf(5), 0))
        assertSame(m, m.withRaceStarted(listOf(5, 0), 0))
        assertSame(m, m.withRaceStarted(listOf(30, 3), 0))
        // A race to 1 each is too short to be a race.
        assertSame(m, m.withRaceStarted(listOf(1, 1), 0))
        // The same number for everyone is just an even race.
        assertEquals(listOf(Race(4, 0)), m.withRaceStarted(listOf(4, 4), 0).races)
        // A spot down to a race to 1 is fine.
        assertEquals(listOf(Race(3, 0, listOf(3, 1))), m.withRaceStarted(listOf(3, 1), 0).races)
    }

    @Test fun raceAgainOffersTheSameSpot() {
        val m = matchup("Ann", "Bo").withRaceStarted(listOf(5, 3), 0)
        assertEquals(5, m.suggestedRaceTarget)
        assertEquals(2 to 3, m.lastRaceSpot)
        assertNull(matchup("Ann", "Bo").withRaceStarted(5, 0).lastRaceSpot)
        assertNull(matchup("Ann", "Bo").lastRaceSpot)
    }

    // --- The spot follows its team ---

    @Test fun reorderingTeamsKeepsEachTeamsNumber() {
        val m = matchup("Ann", "Bo").withRaceStarted(listOf(5, 3), 0)
        val swapped = m.withTeams(m.teams.reversed())
        assertEquals(listOf(3, 5), swapped.races.single().targets)
        assertEquals("Bo to 3 · Ann to 5", swapped.raceStatusLabel(swapped.currentRace()!!))
    }

    @Test fun removingATeamWithTheSpotLeavesAnEvenRace() {
        val m = matchup("Ann", "Bo", "Cy").withRaceStarted(listOf(5, 5, 3), 0)
        val withoutCy = m.withTeams(m.teams.take(2))
        assertEquals(listOf(Race(5, 0)), withoutCy.races)
        // A new team races to the full length.
        val withDi = m.withTeams(m.teams + Team(players = listOf("Di"), id = "di"))
        assertEquals(listOf(5, 5, 3, 5), withDi.races.single().targets)
    }

    @Test fun mergingABackupWithTheTeamsTheOtherWayRoundKeepsTheSpot() {
        val here = Matchup(id = "m1", teams = listOf(Team(players = listOf("Ann"), id = "a1"), Team(players = listOf("Bo"), id = "b1")))
        // The other phone set it up as Bo vs Ann, and gave Bo (its team 1) the spot.
        val other = Matchup(
            id = "m9",
            teams = listOf(Team(players = listOf("Bo"), id = "b9"), Team(players = listOf("Ann"), id = "a9")),
            history = mutableListOf(GameResult(10, 1)),
            races = listOf(Race(5, 5, listOf(3, 5)))
        )
        val merged = mergeBackup(listOf(here), listOf(other)).matchups.single()
        assertEquals(listOf(Race(5, 5, listOf(5, 3))), merged.races)
        assertEquals(listOf(GameResult(10, 2)), merged.history)
    }

    @Test fun aHandicapRaceIsSavedAndLoaded() {
        val m = matchup("Ann", "Bo", races = listOf(Race(7, 1), Race(5, 9, listOf(5, 2))))
        val back = Storage.decode(Storage.encode(listOf(m))).single()
        assertEquals(m.races, back.races)
    }

    @Test fun aSaveWithTargetsThatDontFitLoadsAsAnEvenRace() {
        val json = """[{"id":"m","teams":[["Ann"],["Bo"]],"races":[
            {"target":5,"startedAt":1,"targets":[5]},
            {"target":5,"startedAt":2,"targets":[4,3]},
            {"target":5,"startedAt":3,"targets":[5,0]},
            {"target":5,"startedAt":4,"targets":[5,3]}]}]"""
        val races = Storage.decode(json).single().races
        assertEquals(listOf(Race(5, 1), Race(5, 2), Race(5, 3), Race(5, 4, listOf(5, 3))), races)
    }

    // --- Fair by rating ---

    @Test fun theStrongerPlayerRacesToTheFullLength() {
        val ratings = mapOf("ann" to track("Ann", 1200), "bo" to track("Bo", 1000))
        val fair = matchup("Ann", "Bo").fairRace(ratings, 5)!!
        assertEquals(1, fair.favourite)
        assertEquals(2, fair.underdog)
        assertEquals(listOf(1200, 1000), fair.ratings)
        assertEquals(76, fair.gamePercent)
        assertEquals(listOf(5, 2), fair.targets)
        assertFalse(fair.isEven)
        assertTrue(fair.evenRacePercent > 90)
        assertTrue(abs(fair.fairChance - 0.5) < abs(fair.evenRaceChance - 0.5))

        // The other way round, the spot goes to team 1.
        val flipped = matchup("Bo", "Ann").fairRace(ratings, 5)!!
        assertEquals(2, flipped.favourite)
        assertEquals(listOf(2, 5), flipped.targets)
    }

    @Test fun closeRatingsNeedNoSpot() {
        val ratings = mapOf("ann" to track("Ann", 1010), "bo" to track("Bo", 1000))
        val fair = matchup("Ann", "Bo").fairRace(ratings, 5)!!
        assertTrue(fair.isEven)
        assertEquals(listOf(5, 5), fair.targets)
    }

    @Test fun doublesUseEachTeamsAverageRating() {
        val m = Matchup(teams = listOf(Team(players = listOf("Ann", "Cy")), Team(players = listOf("Bo", "Di"))))
        val ratings = mapOf(
            "ann" to track("Ann", 1300), "cy" to track("Cy", 1100),
            "bo" to track("Bo", 1000), "di" to track("Di", 1000)
        )
        val fair = m.fairRace(ratings, 7)!!
        assertEquals(listOf(1200, 1000), fair.ratings)
        assertEquals(1, fair.favourite)
        assertEquals(7, fair.targets[0])
        assertTrue(fair.targets[1] < 7)
    }

    @Test fun provisionalRatingsWaitForMoreGames() {
        val ratings = mapOf("ann" to track("Ann", 1200), "bo" to track("Bo", 990, games = 3))
        val m = matchup("Ann", "Bo")
        assertNull(m.fairRace(ratings, 5))
        assertEquals(listOf("Bo" to 7), m.unsettledPlayers(ratings))
        // Someone who's never played needs all ten.
        assertEquals(listOf("Ann" to 10, "Bo" to 10), m.unsettledPlayers(emptyMap()))
    }

    @Test fun noFairRaceForThreeWaysOrBadLengths() {
        val ratings = mapOf("ann" to track("Ann", 1200), "bo" to track("Bo", 1000), "cy" to track("Cy", 1000))
        assertNull(matchup("Ann", "Bo", "Cy").fairRace(ratings, 5))
        assertNull(matchup("Ann", "Bo").fairRace(ratings, 1))
        assertNull(matchup("Ann", "Bo").fairRace(ratings, 30))
    }

    @Test fun aFairRaceByRatingCanBeStarted() {
        val ratings = mapOf("ann" to track("Ann", 1000), "bo" to track("Bo", 1250))
        val m = matchup("Ann", "Bo")
        val fair = m.fairRace(ratings, 9)!!
        val started = m.withRaceStarted(fair.targets, 0)
        val race = started.currentRace()!!
        assertEquals(9, race.targetFor(2))
        assertEquals(fair.targets[0], race.targetFor(1))
        assertTrue(race.targetFor(1) < 9)
    }
}
