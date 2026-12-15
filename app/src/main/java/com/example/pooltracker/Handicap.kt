package com.example.pooltracker

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The chance (0..1) that a side who wins each game with chance [p] gets to
 * [need] wins before the other side gets to [otherNeeds]. Each game is taken
 * as independent, so it's the negative binomial sum: the side wins its last
 * game having let the other side take k < [otherNeeds] games along the way.
 */
fun raceChance(p: Double, need: Int, otherNeeds: Int): Double {
    if (need <= 0) return 1.0
    if (otherNeeds <= 0) return 0.0
    val q = 1.0 - p
    var total = 0.0
    // ways = C(need - 1 + k, k), built up step by step.
    var ways = 1.0
    for (k in 0 until otherNeeds) {
        if (k > 0) ways = ways * (need - 1 + k) / k
        total += ways * Math.pow(p, need.toDouble()) * Math.pow(q, k.toDouble())
    }
    return total.coerceIn(0.0, 1.0)
}

/**
 * How many games the weaker side should race to so a race is as close to a
 * coin flip as it gets, when the favourite wins each game with chance
 * [favouriteChance] (at least 0.5) and races to [target]. Somewhere from 1 to
 * [target]; when two lengths are equally fair, the longer (the smaller spot).
 */
fun fairSpot(favouriteChance: Double, target: Int): Int {
    if (target <= 1) return target
    var best = target
    var bestGap = abs(raceChance(favouriteChance, target, target) - 0.5)
    for (w in target - 1 downTo RACE_SPOT_RANGE.first) {
        val gap = abs(raceChance(favouriteChance, target, w) - 0.5)
        if (gap < bestGap - 1e-9) {
            best = w
            bestGap = gap
        }
    }
    return best
}

/**
 * A fair race by rating for a head-to-head matchup: each team's games to win
 * ([targets], index 0 = team 1), the [favourite] (1-based, higher rated), each
 * team's [ratings] (the average of its players'), the favourite's chance of
 * winning one game ([gameChance]), an even race to the full length
 * ([evenRaceChance]) and the fair race ([fairChance]).
 */
data class FairRace(
    val targets: List<Int>,
    val favourite: Int,
    val ratings: List<Int>,
    val gameChance: Double,
    val evenRaceChance: Double,
    val fairChance: Double
) {
    /** The ratings are close enough that an even race is already the fairest. */
    val isEven: Boolean get() = targets.distinct().size == 1

    /** The side that gets the spot, 1-based. */
    val underdog: Int get() = 3 - favourite

    /** Whole percentages for the labels, never 0 or 100. */
    val gamePercent: Int get() = percent(gameChance)
    val evenRacePercent: Int get() = percent(evenRaceChance)
    val fairPercent: Int get() = percent(fairChance)

    private fun percent(x: Double) = (x * 100).roundToInt().coerceIn(1, 99)
}

/**
 * Each team's players' rating keys, in team order. A team with no player names
 * is one "player" under its team name, as on the leaderboard.
 */
private fun Matchup.sideKeys(): List<List<String>> {
    val seats = seats()
    return (1..teamCount).map { team -> seats.filterValues { team in it.teams }.keys.toList() }
}

/**
 * The players in this matchup whose ratings haven't settled yet (fewer than
 * [RATING_SETTLED_GAMES] games), with how many games each still needs, in
 * team order. A fair race by rating waits for these.
 */
fun Matchup.unsettledPlayers(ratings: Map<String, RatingTrack>): List<Pair<String, Int>> =
    seats().map { (key, seat) -> seat.name to (RATING_SETTLED_GAMES - (ratings[key]?.games ?: 0)) }
        .filter { it.second > 0 }

/**
 * The fair race by rating when the favourite races to [target], or null when
 * there isn't one to offer: not head-to-head, someone sits on both sides, or a
 * player's rating is still provisional (see [unsettledPlayers]). A team's
 * strength is its players' average rating, as in [playerRatings].
 */
fun Matchup.fairRace(ratings: Map<String, RatingTrack>, target: Int): FairRace? {
    if (!isHeadToHead || target !in RACE_TARGET_RANGE) return null
    val sides = sideKeys()
    if (sides.any { it.isEmpty() } || sides[0].any { it in sides[1] }) return null
    if (unsettledPlayers(ratings).isNotEmpty()) return null
    val strength = sides.map { side -> side.map { key -> ratings[key]?.rating ?: START_RATING }.average() }
    val p1 = winChance(strength[0], strength[1])
    val favourite = if (p1 >= 0.5) 1 else 2
    val p = if (favourite == 1) p1 else 1.0 - p1
    val spot = fairSpot(p, target)
    val targets = if (favourite == 1) listOf(target, spot) else listOf(spot, target)
    return FairRace(
        targets = targets,
        favourite = favourite,
        ratings = strength.map { it.roundToInt() },
        gameChance = p,
        evenRaceChance = raceChance(p, target, target),
        fairChance = raceChance(p, target, spot)
    )
}
