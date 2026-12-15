package com.example.pooltracker

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** Everyone's rating before their first game. */
const val START_RATING = 1000

/** How far one game can move a rating: an even game moves it by half of this. */
const val RATING_K = 32.0

/** Games before a rating settles; until then it's "provisional" and ranked after the settled ones. */
const val RATING_SETTLED_GAMES = 10

/** One step on a player's rating: what it was after the game played at [timestamp]. */
data class RatingPoint(val timestamp: Long, val rating: Double)

/**
 * One player's rating over time, oldest game first. [name] is the first spelling
 * seen, as on the leaderboard.
 */
data class RatingTrack(val name: String, val points: List<RatingPoint>) {
    val games: Int get() = points.size

    /** The rating now, as a whole number. */
    val rating: Int get() = (points.lastOrNull()?.rating ?: START_RATING.toDouble()).roundToInt()

    /** The highest rating they've reached, as a whole number (at least [START_RATING]). */
    val peak: Int get() = maxOf(START_RATING, points.maxOfOrNull { it.rating.roundToInt() } ?: START_RATING)

    /** Fewer than [RATING_SETTLED_GAMES] games so far. */
    val provisional: Boolean get() = games < RATING_SETTLED_GAMES

    /** Their rating just before [time]: after every game played earlier, as a whole number. */
    fun ratingBefore(time: Long): Int =
        (points.lastOrNull { it.timestamp < time }?.rating ?: START_RATING.toDouble()).roundToInt()

    /**
     * How much the rating moved over games played from [from] up to (not including)
     * [until]; null [until] means up to now. 0 when they didn't play in that window.
     */
    fun change(from: Long, until: Long? = null): Int {
        val end = if (until == null) rating else ratingBefore(until)
        return end - ratingBefore(from)
    }
}

/** The chance (0..1) that a side rated [rating] beats one rated [opponent]. */
fun winChance(rating: Double, opponent: Double): Double = 1.0 / (1.0 + 10.0.pow((opponent - rating) / 400.0))

/**
 * Everyone's skill rating from every game in [matchups] (archived ones too),
 * keyed by [playerKey]. It's an Elo rating: everyone starts on [START_RATING],
 * and each game moves the winners up and the losers down by the same amount,
 * more for an upset and less for the expected result, so beating a strong
 * player counts for more than beating a beginner.
 *
 * Games are replayed in time order across every matchup. A team's strength is
 * the average of its players' ratings (a team with no player names is one
 * "player" under its team name, as on the leaderboard), and doubles partners
 * move together. In a three- or four-way game the winner beats each other team
 * with [RATING_K] split between them; the teams that lost don't affect each other.
 */
fun playerRatings(matchups: List<Matchup>): Map<String, RatingTrack> {
    class Game(val time: Long, val order: Int, val sides: List<List<String>>, val winner: Int)

    val names = LinkedHashMap<String, String>()
    val games = mutableListOf<Game>()
    for (m in matchups) {
        val seats = m.seats()
        for ((key, seat) in seats) names.getOrPut(key) { seat.name }
        val sides = (1..m.teamCount).map { team -> seats.filterValues { team in it.teams }.keys.toList() }
        for (r in m.history) {
            if (r.winnerTeam !in 1..m.teamCount) continue
            games += Game(r.timestamp, games.size, sides, r.winnerTeam)
        }
    }
    games.sortWith(compareBy<Game> { it.time }.thenBy { it.order })

    val current = HashMap<String, Double>()
    val points = HashMap<String, MutableList<RatingPoint>>()
    fun ratingOf(key: String) = current[key] ?: START_RATING.toDouble()
    fun strength(side: List<String>) = side.map(::ratingOf).average()

    for (g in games) {
        val winners = g.sides[g.winner - 1]
        val losingSides = g.sides.filterIndexed { i, side -> i != g.winner - 1 && side.isNotEmpty() }
        if (winners.isEmpty() || losingSides.isEmpty()) continue
        val k = RATING_K / losingSides.size
        val winnerStrength = strength(winners)
        val delta = HashMap<String, Double>()
        for (side in losingSides) {
            val gain = k * (1.0 - winChance(winnerStrength, strength(side)))
            for (p in winners) delta[p] = (delta[p] ?: 0.0) + gain
            for (p in side) delta[p] = (delta[p] ?: 0.0) - gain
        }
        // Everyone in the game gets a point, so their game count is right even
        // if (oddly) they sat on two sides and the moves cancelled out.
        for ((p, d) in delta) {
            val next = ratingOf(p) + d
            current[p] = next
            points.getOrPut(p) { mutableListOf() }.add(RatingPoint(g.time, next))
        }
    }

    return names.mapValues { (key, name) -> RatingTrack(name, points[key].orEmpty()) }
}

/** The rating track for [name] (any case or spacing), or a fresh one if they haven't played. */
fun Map<String, RatingTrack>.trackFor(name: String): RatingTrack =
    this[playerKey(name)] ?: RatingTrack(name.trim(), emptyList())

/**
 * The window a leaderboard shows rating changes over: none for all time, or
 * since the start of the month, year or session. [phrase] finishes "+24 ...".
 */
enum class RatingWindow(val phrase: String?) {
    ALL_TIME(null),
    THIS_MONTH("this month"),
    THIS_YEAR("this year"),
    TONIGHT("tonight"),
    THAT_NIGHT("that night");

    companion object {
        fun of(period: Period): RatingWindow = when (period) {
            Period.ALL_TIME -> ALL_TIME
            Period.THIS_MONTH -> THIS_MONTH
            Period.THIS_YEAR -> THIS_YEAR
        }
    }
}

/**
 * Ratings for one leaderboard: everyone's [tracks] (always from every game ever
 * played, so a rating means the same thing in every period), and the window
 * [from] .. [until] (null: up to now) whose change each row shows.
 */
data class RatingBoard(
    val tracks: Map<String, RatingTrack>,
    val window: RatingWindow = RatingWindow.ALL_TIME,
    val from: Long? = null,
    val until: Long? = null
) {
    fun trackFor(name: String): RatingTrack = tracks.trackFor(name)

    /** [name]'s rating change over the window, or null for all time. */
    fun changeFor(name: String): Int? = from?.let { trackFor(name).change(it, until) }
}

/** A signed whole number with a real minus sign: "+24", "−8", "±0". */
fun signedPoints(n: Int): String = when {
    n > 0 -> "+$n"
    n < 0 -> "−${abs(n)}"
    else -> "±0"
}

/**
 * The leaderboard row's rating line: "Rating 1084 · +24 this month", or for all
 * time "Rating 1084 · peak 1102" (just "Rating 1084" at their peak). A
 * provisional rating says so: "Rating 1032 · provisional, 7 games to go".
 */
fun RatingBoard.rowLabel(name: String): String {
    val track = trackFor(name)
    val parts = mutableListOf("Rating ${track.rating}")
    val change = changeFor(name)
    when {
        track.provisional -> {
            val left = RATING_SETTLED_GAMES - track.games
            parts += "provisional, " + if (left == 1) "1 game to go" else "$left games to go"
        }
        change != null && window.phrase != null -> parts += "${signedPoints(change)} ${window.phrase}"
        track.peak > track.rating -> parts += "peak ${track.peak}"
    }
    return parts.joinToString(" · ")
}

/** What TalkBack adds to a leaderboard row: "rating 1084, up 24 this month". */
fun RatingBoard.spokenRow(name: String): String {
    val track = trackFor(name)
    val change = changeFor(name)
    val base = "rating ${track.rating}"
    return when {
        track.provisional -> "$base, provisional"
        change != null && window.phrase != null -> "$base, ${spokenChange(change)} ${window.phrase}"
        else -> base
    }
}

private fun spokenChange(n: Int): String = when {
    n > 0 -> "up $n"
    n < 0 -> "down ${abs(n)}"
    else -> "no change"
}

/**
 * The players in [standings] by rating, best first: settled ratings first, then
 * provisional ones (who haven't played [RATING_SETTLED_GAMES] games yet), each
 * by rating, then name. Players without a game in [standings] go last.
 */
fun RatingBoard.sortByRating(standings: List<PlayerStanding>): List<PlayerStanding> =
    standings.sortedWith(
        compareBy<PlayerStanding> { it.games == 0 }
            .thenBy { trackFor(it.name).provisional }
            .thenByDescending { trackFor(it.name).rating }
            .thenBy { it.name.lowercase() }
    )

/**
 * Ranks for [sorted] (from [sortByRating]): settled players share a place when
 * their ratings are equal ("1, 2, 2, 4"); provisional players and anyone with
 * no games in this period get none (null).
 */
fun RatingBoard.ratingRanks(sorted: List<PlayerStanding>): List<Int?> {
    val ranks = mutableListOf<Int?>()
    sorted.forEachIndexed { i, s ->
        val track = trackFor(s.name)
        ranks += when {
            s.games == 0 || track.provisional -> null
            i > 0 && ranks[i - 1] != null && trackFor(sorted[i - 1].name).rating == track.rating -> ranks[i - 1]
            else -> i + 1
        }
    }
    return ranks
}

/**
 * The player card's Rating tile: "1084 · +24 this month" (or "· peak 1102" for
 * all time), "1032 · provisional" before they've settled. Null before their
 * first game.
 */
fun RatingBoard.highlight(name: String): Highlight? {
    val track = trackFor(name)
    if (track.games == 0) return null
    val change = changeFor(name)
    val value: String
    val spoken: String
    when {
        track.provisional -> {
            value = "${track.rating} · provisional"
            val left = RATING_SETTLED_GAMES - track.games
            spoken = "Rating: ${track.rating}, provisional until " +
                (if (left == 1) "1 more game" else "$left more games")
        }
        change != null && window.phrase != null -> {
            value = "${track.rating} · ${signedPoints(change)} ${window.phrase}"
            spoken = "Rating: ${track.rating}, ${spokenChange(change)} ${window.phrase}. Peak ${track.peak}"
        }
        track.peak > track.rating -> {
            value = "${track.rating} · peak ${track.peak}"
            spoken = "Rating: ${track.rating}. Peak ${track.peak}"
        }
        else -> {
            value = "${track.rating} · at their peak"
            spoken = "Rating: ${track.rating}, their highest yet"
        }
    }
    return Highlight(HighlightKind.RATING, "Rating", value, spoken, good = change == null || change >= 0)
}

/**
 * The odds for the next game between [player] and [opponent] one on one, from
 * their ratings: "Ann 64% · Bo 36%". Whole percentages that add up to 100.
 */
fun Map<String, RatingTrack>.oddsLine(player: String, opponent: String): String {
    val a = trackFor(player)
    val b = trackFor(opponent)
    val pct = (winChance(a.rating.toDouble(), b.rating.toDouble()) * 100).roundToInt().coerceIn(1, 99)
    return "${a.name} $pct% · ${b.name} ${100 - pct}%"
}
