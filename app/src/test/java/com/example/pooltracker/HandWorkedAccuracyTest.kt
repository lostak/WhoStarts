package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Accuracy checks against numbers worked out by hand (not by calling the code under test):
 * Elo ratings over a short series, the K split in a four-way game, race odds from the negative
 * binomial, the fair handicap spot, break stats and leaderboard percentages.
 */
class HandWorkedAccuracyTest {
    private fun solo(name: String) = Team(players = listOf(name), id = "id-$name")
    private fun h2h(a: String, b: String, vararg winners: Int, start: Long = 1_000L) =
        Matchup(id = "$a-$b", teams = listOf(solo(a), solo(b)), history = winners.mapIndexed { i, w -> GameResult(start + i, w) }.toMutableList())

    @Test fun eloOverThreeGamesMatchesTheHandWorkedSeries() {
        // Game 1, even: Ann +16 → 1016 / 984.
        // Game 2, Bo wins: E(Bo) = 1/(1 + 10^(32/400)) = 0.454067 → Bo + 32·0.545933 = +17.4699 → 998.5305 / 1001.4695.
        // Game 3, Ann wins: E(Ann) = 1/(1 + 10^(2.939/400)) = 0.495771 → Ann + 16.1353 → 1014.6658 / 985.3342.
        val ratings = playerRatings(listOf(h2h("Ann", "Bo", 1, 2, 1)))
        val ann = ratings.getValue("ann").points.map { it.rating }
        val bo = ratings.getValue("bo").points.map { it.rating }
        assertEquals(1016.0, ann[0], 1e-9); assertEquals(984.0, bo[0], 1e-9)
        assertEquals(998.5305, ann[1], 1e-4); assertEquals(1001.4695, bo[1], 1e-4)
        assertEquals(1014.6658, ann[2], 1e-4); assertEquals(985.3342, bo[2], 1e-4)
        assertEquals(1015, ratings.getValue("ann").rating)
        assertEquals(985, ratings.getValue("bo").rating)
        assertEquals(1016, ratings.getValue("ann").peak)
        assertEquals(1001, ratings.getValue("bo").peak)     // 1001.47 rounds down
    }

    @Test fun aFourWayWinnerTakesAThirdOfKFromEachLoser() {
        // K/3 = 10.667 per pairing at even odds: winner 3 · 5.333 = +16, each loser −5.333 → 994.67 → 995
        val m = Matchup(id = "four", teams = listOf(solo("A"), solo("B"), solo("C"), solo("D")), history = mutableListOf(GameResult(1L, 1)))
        val r = playerRatings(listOf(m))
        assertEquals(1016.0, r.getValue("a").points.last().rating, 1e-9)
        for (k in listOf("b", "c", "d")) assertEquals(1000 - 16.0 / 3, r.getValue(k).points.last().rating, 1e-9)
        assertEquals(listOf(1016, 995, 995, 995), listOf("a", "b", "c", "d").map { r.getValue(it).rating })
        // points are conserved: 4000 in, 4000 out
        assertEquals(4000.0, listOf("a", "b", "c", "d").sumOf { r.getValue(it).points.last().rating }, 1e-9)
    }

    @Test fun winChanceIsTheEloLogistic() {
        assertEquals(0.759747, winChance(1200.0, 1000.0), 1e-6)          // 1/(1 + 10^−0.5)
        assertEquals(1.0 / 11.0, winChance(1000.0, 1400.0), 1e-12)        // 1/(1 + 10^1)
        assertEquals(0.5, winChance(1234.0, 1234.0), 0.0)
    }

    @Test fun raceOddsAreTheNegativeBinomialSum() {
        assertEquals(0.648, raceChance(0.6, 2, 2), 1e-12)                 // p²(1 + 2q)
        assertEquals(0.68256, raceChance(0.6, 3, 3), 1e-12)               // p³(1 + 3q + 6q²)
        assertEquals(0.75 * 0.75 * 0.75 * 0.75 * 0.75 * 2.25, raceChance(0.75, 5, 2), 1e-12)   // p⁵(1 + 5q)
        assertEquals(0.75 * 0.75 * 0.75 * 0.75 * 0.75, raceChance(0.75, 5, 1), 1e-12)
        assertEquals(1.0, raceChance(0.3, 0, 4), 0.0)
        assertEquals(0.0, raceChance(0.3, 4, 0), 0.0)
        // a race to 1 is one game
        assertEquals(0.37, raceChance(0.37, 1, 1), 1e-12)
    }

    @Test fun theFairSpotForA75PercentFavouriteRacingTo5Is2() {
        // the underdog racing to 1..5 gives the favourite 0.2373, 0.5339, 0.7564, 0.8862, 0.9511: 2 is nearest 50%
        assertEquals(2, fairSpot(0.75, 5))
        assertEquals("even players need no spot", 5, fairSpot(0.5, 5))
        assertEquals(1, fairSpot(0.9, 1))
    }

    @Test fun aFairRaceByRatingFor1200Against1000() {
        val m = Matchup(id = "fr", teams = listOf(solo("Ann"), solo("Bo")))
        fun track(name: String, rating: Int) = RatingTrack(name, List(12) { RatingPoint(it.toLong(), rating.toDouble()) })
        val fair = m.fairRace(mapOf("ann" to track("Ann", 1000), "bo" to track("Bo", 1200)), 5)!!
        // Bo wins a game 75.97% of the time; even race to 5: 95.83%; Bo to 5 vs Ann to 2: 55.72%
        assertEquals(2, fair.favourite)
        assertEquals(listOf(2, 5), fair.targets)
        assertEquals(listOf(1000, 1200), fair.ratings)
        assertEquals(76, fair.gamePercent)
        assertEquals(96, fair.evenRacePercent)
        assertEquals(56, fair.fairPercent)
        assertEquals(1, fair.underdog)
        // an unsettled player (9 games) gets no fair race yet
        val nine = RatingTrack("Ann", List(9) { RatingPoint(it.toLong(), 1000.0) })
        assertNull(m.fairRace(mapOf("ann" to nine, "bo" to track("Bo", 1200)), 5))
    }

    @Test fun breakStatsCountedByHand() {
        // (winner, breaker): team 1 broke 4 times and won 3 of them; team 2 broke 4 and won 1; 2 unknown
        val games = listOf(1 to 1, 1 to 1, 2 to 1, 1 to 1, 2 to 2, 1 to 2, 1 to 2, 1 to 2, 2 to null, 1 to null)
        val m = Matchup(id = "b", teams = listOf(solo("Ann"), solo("Bo")),
            history = games.mapIndexed { i, (w, b) -> GameResult(i.toLong(), w, b) }.toMutableList())
        val s = m.breakStats()
        assertEquals(8, s.games); assertEquals(10, s.totalGames); assertEquals(4, s.breakerWins)
        assertEquals(50, s.breakerPercent); assertEquals(50, s.evenPercent)
        assertEquals(TeamBreakRecord(team = 1, breaks = 4, wonOnBreak = 3, otherGames = 4, wonOtherwise = 3), s.teams[0])
        assertEquals(TeamBreakRecord(team = 2, breaks = 4, wonOnBreak = 1, otherGames = 4, wonOtherwise = 1), s.teams[1])
        assertEquals("Breaker won 4 of 8 · 50%", s.headline())
        // three ways: an even share is 33%
        assertEquals(33, Matchup(id = "3", teams = listOf(solo("A"), solo("B"), solo("C"))).breakStats().evenPercent)
    }

    @Test fun leaderboardPercentagesRoundHalfUp() {
        val ms = listOf(h2h("Ann", "Bo", 1, 1, 2), h2h("Cy", "Dee", 1, 2, 2, 2, 2, 2, 2, 2))
        val rows = playerStandings(ms).associateBy { it.name }
        assertEquals(67, rows.getValue("Ann").winPercent)   // 2/3 = 66.7
        assertEquals(33, rows.getValue("Bo").winPercent)
        assertEquals(13, rows.getValue("Cy").winPercent)    // 1/8 = 12.5 → 13
        assertEquals(88, rows.getValue("Dee").winPercent)   // 7/8 = 87.5 → 88
        assertEquals(listOf("Dee", "Ann", "Bo", "Cy"), playerStandings(ms).map { it.name })
    }

    @Test fun aHandicapRaceIsScoredAgainstEachSidesOwnTarget() {
        // Bo races to 5, Ann to 2 (index 0 = team 1 = Ann): Ann wins at 2–3
        val m = h2h("Ann", "Bo", 2, 1, 2, 2, 1, start = 100L).copy(races = listOf(raceOf(listOf(2, 5), 100L)))
        val st = m.raceStates().single()
        assertEquals(listOf(2, 3), st.scores)
        assertEquals(1, st.winner)
        assertEquals("2/5", st.lengthLabel())
        assertEquals(0, st.needs(1)); assertEquals(2, st.needs(2))
    }
}
