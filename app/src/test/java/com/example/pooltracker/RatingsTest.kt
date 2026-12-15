package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests for the skill ratings (Elo) on the leaderboard and player cards. */
class RatingsTest {
    private fun solo(name: String) = Team(players = listOf(name))

    /** A matchup with games at the given times: pairs of (timestamp, winning team). */
    private fun matchup(vararg teams: Team, games: List<Pair<Long, Int>>) =
        Matchup(teams = teams.toList(), history = games.map { (t, w) -> GameResult(t, w) }.toMutableList())

    private fun exact(map: Map<String, RatingTrack>, key: String) = map.getValue(key).points.last().rating

    @Test fun anEvenGameMovesBothPlayersByHalfK() {
        val ratings = playerRatings(listOf(matchup(solo("Ann"), solo("Bo"), games = listOf(1L to 1))))
        assertEquals(1016, ratings.getValue("ann").rating)
        assertEquals(984, ratings.getValue("bo").rating)
        assertEquals(1, ratings.getValue("ann").games)
    }

    @Test fun anUpsetCountsForMoreThanTheExpectedResult() {
        // Ann is ahead after game 1, so Bo beating her in game 2 is worth more than 16.
        val ratings = playerRatings(listOf(matchup(solo("Ann"), solo("Bo"), games = listOf(1L to 1, 2L to 2))))
        val bo = ratings.getValue("bo").points
        val gain = bo[1].rating - bo[0].rating
        assertTrue("upset gain $gain", gain > 16.0)
        assertEquals(17.47, gain, 0.01)
        // And beating the weaker player again would be worth less than 16.
        val again = playerRatings(listOf(matchup(solo("Ann"), solo("Bo"), games = listOf(1L to 1, 2L to 1))))
        val ann = again.getValue("ann").points
        assertTrue(ann[1].rating - ann[0].rating < 16.0)
    }

    @Test fun headToHeadPointsAreZeroSum() {
        val games = (1L..40L).map { it to if (it % 3 == 0L) 2 else 1 }
        val ratings = playerRatings(listOf(matchup(solo("Ann"), solo("Bo"), games = games)))
        assertEquals(2000.0, exact(ratings, "ann") + exact(ratings, "bo"), 1e-6)
        assertTrue(ratings.getValue("ann").rating > ratings.getValue("bo").rating)
    }

    @Test fun doublesPartnersMoveTogether() {
        val doubles = matchup(
            Team(players = listOf("Ann", "Bo")),
            Team(players = listOf("Cy", "Dee")),
            games = listOf(1L to 1)
        )
        val ratings = playerRatings(listOf(doubles))
        assertEquals(listOf(1016, 1016, 984, 984), listOf("ann", "bo", "cy", "dee").map { ratings.getValue(it).rating })
    }

    @Test fun aThreeWayWinnerBeatsEachOtherTeamWithKSplit() {
        val threeWay = matchup(solo("Ann"), solo("Bo"), solo("Cy"), games = listOf(1L to 1))
        val ratings = playerRatings(listOf(threeWay))
        assertEquals(1016, ratings.getValue("ann").rating)
        // The two who lost don't affect each other: 8 each.
        assertEquals(992, ratings.getValue("bo").rating)
        assertEquals(992, ratings.getValue("cy").rating)
    }

    @Test fun gamesAreReplayedInTimeOrderAcrossMatchups() {
        val early = matchup(solo("Ann"), solo("Cy"), games = listOf(1L to 1, 5L to 2))
        val late = matchup(solo("Ann"), solo("Bo"), games = listOf(3L to 2, 7L to 1))
        val one = playerRatings(listOf(early, late))
        val other = playerRatings(listOf(late, early))
        for (key in listOf("ann", "bo", "cy")) {
            assertEquals(one.getValue(key).points, other.getValue(key).points)
        }
        assertEquals(listOf(1L, 3L, 5L, 7L), one.getValue("ann").points.map { it.timestamp })
    }

    @Test fun namesMatchIgnoringCaseAndTeamsWithoutPlayersUseTheTeamName() {
        val a = matchup(solo("Ann"), Team(name = "The Sharks"), games = listOf(1L to 1))
        val b = matchup(solo(" ann "), solo("Bo"), games = listOf(2L to 1))
        val ratings = playerRatings(listOf(a, b))
        assertEquals("Ann", ratings.getValue("ann").name)
        assertEquals(2, ratings.getValue("ann").games)
        assertEquals(984, ratings.getValue("the sharks").rating)
        assertEquals(ratings.getValue("ann"), ratings.trackFor("ANN"))
    }

    @Test fun someoneYetToPlayIsOnTheStartingRating() {
        val ratings = playerRatings(listOf(matchup(solo("Ann"), solo("Bo"), games = emptyList())))
        assertEquals(START_RATING, ratings.getValue("ann").rating)
        assertEquals(0, ratings.getValue("ann").games)
        assertEquals(START_RATING, ratings.trackFor("Nobody").rating)
    }

    @Test fun changeCountsOnlyTheGamesInTheWindow() {
        val track = RatingTrack("Ann", listOf(RatingPoint(10, 1010.0), RatingPoint(20, 1030.4), RatingPoint(30, 1020.0)))
        assertEquals(1010, track.ratingBefore(15))
        assertEquals(START_RATING, track.ratingBefore(10))
        assertEquals(10, track.change(from = 15))             // 1010 -> 1020
        assertEquals(20, track.change(from = 15, until = 25))  // 1010 -> 1030
        assertEquals(0, track.change(from = 40))
        assertEquals(1030, track.peak)
        assertEquals(1020, track.rating)
    }

    @Test fun winChanceIsEvenForEqualRatingsAndAddsUpToOne() {
        assertEquals(0.5, winChance(1000.0, 1000.0), 1e-9)
        assertEquals(1.0, winChance(1100.0, 1000.0) + winChance(1000.0, 1100.0), 1e-9)
        assertEquals(0.64, winChance(1100.0, 1000.0), 0.01)
    }

    @Test fun signedPointsUseARealMinusSign() {
        assertEquals("+24", signedPoints(24))
        assertEquals("−8", signedPoints(-8))
        assertEquals("±0", signedPoints(0))
    }

    /** A settled track: [games] games ending on [last], with [peak] reached at time 1. */
    private fun settled(name: String, last: Double, peak: Double = last, games: Int = 12): RatingTrack {
        val points = (1..games).map { i ->
            RatingPoint(i.toLong(), when (i) { 1 -> peak; games -> last; else -> minOf(peak, last) })
        }
        return RatingTrack(name, points)
    }

    @Test fun rowLabelShowsTheChangeOverThePeriod() {
        // Before game 6 Ann was on 1060 (her peak is 1102 at game 1); she ends on 1084.
        val ann = RatingTrack(
            "Ann",
            (1..12).map { i -> RatingPoint(i.toLong(), if (i == 1) 1102.0 else if (i == 12) 1084.0 else 1060.0) }
        )
        val month = RatingBoard(mapOf("ann" to ann), RatingWindow.THIS_MONTH, from = 6)
        assertEquals("Rating 1084 · +24 this month", month.rowLabel("Ann"))
        assertEquals("rating 1084, up 24 this month", month.spokenRow("Ann"))
        val allTime = RatingBoard(mapOf("ann" to ann))
        assertEquals("Rating 1084 · peak 1102", allTime.rowLabel("Ann"))
        assertEquals("rating 1084", allTime.spokenRow("Ann"))
        assertNull(allTime.changeFor("Ann"))
    }

    @Test fun aProvisionalRatingSaysHowManyGamesAreLeft() {
        val ratings = playerRatings(listOf(matchup(solo("Ann"), solo("Bo"), games = (1L..3L).map { it to 1 })))
        val board = RatingBoard(ratings, RatingWindow.TONIGHT, from = 0)
        assertTrue(ratings.getValue("ann").provisional)
        assertTrue(board.rowLabel("Ann").endsWith("provisional, 7 games to go"))
        assertEquals("rating ${ratings.getValue("bo").rating}, provisional", board.spokenRow("Bo"))
        val nine = RatingTrack("Cy", (1..9).map { RatingPoint(it.toLong(), 1000.0) })
        assertEquals("Rating 1000 · provisional, 1 game to go", RatingBoard(mapOf("cy" to nine)).rowLabel("Cy"))
        assertFalse(settled("Dee", 1000.0, games = RATING_SETTLED_GAMES).provisional)
    }

    @Test fun sortingByRatingPutsSettledPlayersFirstAndProvisionalOnesUnranked() {
        val tracks = mapOf(
            "ann" to settled("Ann", 1040.0),
            "bo" to settled("Bo", 1060.0),
            "cy" to settled("Cy", 1040.0),
            "dee" to RatingTrack("Dee", listOf(RatingPoint(1, 1200.0))) // one lucky game
        )
        val standings = listOf("Ann", "Bo", "Cy", "Dee").map { PlayerStanding(it, games = 12, wins = 6, matchups = 1) } +
            PlayerStanding("Ed", games = 0, wins = 0, matchups = 1)
        val board = RatingBoard(tracks)
        val sorted = board.sortByRating(standings)
        assertEquals(listOf("Bo", "Ann", "Cy", "Dee", "Ed"), sorted.map { it.name })
        assertEquals(listOf(1, 2, 2, null, null), board.ratingRanks(sorted))
    }

    @Test fun thePlayerCardTileLeadsWithTheRating() {
        val ann = RatingTrack(
            "Ann",
            (1..12).map { i -> RatingPoint(i.toLong(), if (i == 1) 1102.0 else if (i == 12) 1084.0 else 1060.0) }
        )
        val month = RatingBoard(mapOf("ann" to ann), RatingWindow.THIS_MONTH, from = 6).highlight("Ann")!!
        assertEquals(HighlightKind.RATING, month.kind)
        assertEquals("Rating", month.title)
        assertEquals("1084 · +24 this month", month.value)
        assertEquals("Rating: 1084, up 24 this month. Peak 1102", month.spoken)
        assertTrue(month.good)

        val level = RatingBoard(mapOf("ann" to ann), RatingWindow.TONIGHT, from = 3, until = 12).highlight("Ann")!!
        assertEquals("1084 · ±0 tonight", level.value) // 1060 before game 3 and before game 12

        val fromTheStart = RatingBoard(mapOf("ann" to ann), RatingWindow.THAT_NIGHT, from = 1).highlight("Ann")!!
        assertEquals("1084 · +84 that night", fromTheStart.value)

        val atPeak = RatingBoard(mapOf("bo" to settled("Bo", 1050.0))).highlight("Bo")!!
        assertEquals("1050 · at their peak", atPeak.value)

        val fresh = RatingBoard(mapOf("cy" to RatingTrack("Cy", listOf(RatingPoint(1, 1016.0))))).highlight("Cy")!!
        assertEquals("1016 · provisional", fresh.value)
        assertEquals("Rating: 1016, provisional until 9 more games", fresh.spoken)

        assertNull(RatingBoard(emptyMap()).highlight("Nobody"))
    }

    @Test fun aFallingRatingIsntPaintedAsGoodNews() {
        val track = RatingTrack("Bo", (1..12).map { RatingPoint(it.toLong(), 1000.0 - it * 5) })
        val tile = RatingBoard(mapOf("bo" to track), RatingWindow.THIS_YEAR, from = 6).highlight("Bo")!!
        assertEquals("940 · −35 this year", tile.value) // 975 before game 6
        assertEquals("Rating: 940, down 35 this year. Peak 1000", tile.spoken)
        assertFalse(tile.good)
    }

    @Test fun theRivalryShowsOddsThatAddUpTo100() {
        val tracks = mapOf(
            "ann" to RatingTrack("Ann", listOf(RatingPoint(1, 1100.0))),
            "bo" to RatingTrack("Bo", listOf(RatingPoint(1, 1000.0)))
        )
        assertEquals("Ann 64% · Bo 36%", tracks.oddsLine("Ann", "bo"))
        assertEquals("Bo 36% · Ann 64%", tracks.oddsLine("Bo", "Ann"))
        assertEquals("Cy 50% · Dee 50%", emptyMap<String, RatingTrack>().oddsLine("Cy", "Dee"))
    }

    @Test fun ratingWindowsFollowTheLeaderboardPeriods() {
        assertNull(RatingWindow.of(Period.ALL_TIME).phrase)
        assertEquals("this month", RatingWindow.of(Period.THIS_MONTH).phrase)
        assertEquals("this year", RatingWindow.of(Period.THIS_YEAR).phrase)
    }

    @Test fun theRatingTileComesFirstOnThePlayerCard() {
        assertEquals(HighlightKind.RATING, HighlightKind.values().first())
    }
}
