package com.example.pooltracker

import kotlin.math.roundToInt

/** Which highlight a [Highlight] is, so the card can colour and order them. */
enum class HighlightKind { RATING, BEST_RUN, MVP_NIGHTS, TOURNAMENTS, RACES, HEATING_UP, COOLING_OFF, FAVOURITE_OPPONENT, TOUGHEST_OPPONENT, BEST_PARTNER, ON_THE_BREAK, FINISHES, LOST_ON_EIGHT }

/**
 * One tile in the "Highlights" section of a player card: a short [title]
 * ("Best run"), a [value] ("6 in a row"), and the sentence TalkBack reads.
 * [good] is false for the ones that aren't good news (cooling off, toughest
 * opponent), so the card doesn't paint them in the celebratory colour.
 */
data class Highlight(
    val kind: HighlightKind,
    val title: String,
    val value: String,
    val spoken: String,
    val good: Boolean = true
)

/** Games against an opponent (or with a partner) before they count for a highlight. */
const val HIGHLIGHT_MIN_GAMES = 3

/** How many of the latest games the hot/cold trend looks at. */
const val TREND_WINDOW = 10

/** Games needed before the trend window, so there's a fair "before" to compare with. */
const val TREND_MIN_EARLIER = 10

/** Percentage points the latest games must differ by to count as heating up or cooling off. */
const val TREND_MIN_SWING = 15

/** The longest run of wins in [form] (oldest first), 0 if they never won. */
fun longestWinRun(form: List<Boolean>): Int {
    var best = 0
    var run = 0
    for (won in form) {
        run = if (won) run + 1 else 0
        if (run > best) best = run
    }
    return best
}

private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

private val Rivalry.decided: Int get() = wins + losses
private val Rivalry.rate: Double get() = if (decided == 0) 0.0 else wins.toDouble() / decided
private val Partnership.rate: Double get() = if (games == 0) 0.0 else wins.toDouble() / games

/**
 * The few things worth knowing about a player at a glance, in card order:
 *
 * - **Best run**: their longest winning streak across every matchup (2 or more),
 *   with "still going" when they're on it now.
 * - **Races won**: how many of their finished races (first to N) they took,
 *   once they've finished one (see [raceHighlight]).
 * - **Heating up / Cooling off**: their last [TREND_WINDOW] games against the
 *   games before, once there are [TREND_MIN_EARLIER] of those, when the win
 *   rate has moved by [TREND_MIN_SWING] points or more.
 * - **On the break**: their record when their team breaks, once they've broken
 *   [BREAK_HIGHLIGHT_MIN] times (see [breakHighlight]).
 * - **Finishes / Lost on the 8**: how they've won, for games that say so, and
 *   games given away on the 8 (see [finishesHighlight]).
 * - **Favourite / Toughest opponent**: the best winning and worst losing record
 *   against one person, over at least [HIGHLIGHT_MIN_GAMES] decided games.
 *   Only shown when two or more opponents qualify; with one, the head-to-head
 *   list already says it. Games a third team won don't count either way.
 * - **Best partner**: the best winning record with a doubles partner, under the
 *   same rules.
 *
 * Ties go to the bigger sample (more wins, or more losses for the toughest),
 * then alphabetical order. Empty for a player with no games.
 */
fun PlayerProfile.highlights(): List<Highlight> {
    if (games == 0) return emptyList()
    val out = mutableListOf<Highlight>()

    val best = longestWinRun(timeline)
    if (best >= 2) {
        val ongoing = currentRun == best
        out += Highlight(
            HighlightKind.BEST_RUN,
            title = "Best run",
            value = if (ongoing) "$best in a row · still going" else "$best in a row",
            spoken = "Best run: $best wins in a row" + if (ongoing) ", and it's still going" else ""
        )
    }

    raceHighlight()?.let { out += it }
    trendHighlight()?.let { out += it }
    breakHighlight()?.let { out += it }
    finishesHighlight()?.let { out += it }
    lostOnEightHighlight()?.let { out += it }

    val rivalsWithGames = rivals.filter { it.decided >= HIGHLIGHT_MIN_GAMES }
    if (rivalsWithGames.size >= 2) {
        rivalsWithGames
            .filter { it.wins > it.losses }
            .sortedWith(
                compareByDescending<Rivalry> { it.rate }
                    .thenByDescending { it.wins }
                    .thenBy { it.opponent.lowercase() }
            )
            .firstOrNull()
            ?.let { r ->
                out += Highlight(
                    HighlightKind.FAVOURITE_OPPONENT,
                    title = "Favourite opponent",
                    value = "${r.opponent} · ${r.wins}–${r.losses}",
                    spoken = "Favourite opponent: ${r.opponent}, ${count(r.wins, "win", "wins")}, ${count(r.losses, "loss", "losses")}"
                )
            }
        rivalsWithGames
            .filter { it.losses > it.wins }
            .sortedWith(
                compareBy<Rivalry> { it.rate }
                    .thenByDescending { it.losses }
                    .thenBy { it.opponent.lowercase() }
            )
            .firstOrNull()
            ?.let { r ->
                out += Highlight(
                    HighlightKind.TOUGHEST_OPPONENT,
                    title = "Toughest opponent",
                    value = "${r.opponent} · ${r.wins}–${r.losses}",
                    spoken = "Toughest opponent: ${r.opponent}, ${count(r.wins, "win", "wins")}, ${count(r.losses, "loss", "losses")}",
                    good = false
                )
            }
    }

    val partnersWithGames = partners.filter { it.games >= HIGHLIGHT_MIN_GAMES }
    if (partnersWithGames.size >= 2) {
        partnersWithGames
            .filter { it.wins > it.losses }
            .sortedWith(
                compareByDescending<Partnership> { it.rate }
                    .thenByDescending { it.wins }
                    .thenBy { it.partner.lowercase() }
            )
            .firstOrNull()
            ?.let { p ->
                out += Highlight(
                    HighlightKind.BEST_PARTNER,
                    title = "Best partner",
                    value = "${p.partner} · ${p.wins}–${p.losses}",
                    spoken = "Best partner: ${p.partner}, ${count(p.wins, "win", "wins")} together, ${count(p.losses, "loss", "losses")}"
                )
            }
    }
    return out
}

/**
 * "Races won · 3 of 4", plus "· last 2 straight" while they've won their latest
 * two or more in a row. Null before their first finished race. Not good news
 * when they've lost more races than they've won.
 */
fun PlayerProfile.raceHighlight(): Highlight? {
    if (races == 0) return null
    val streak = if (raceResults.last()) raceResults.asReversed().takeWhile { it }.size else 0
    val ofRaces = if (races == 1) "1 race" else "$races races"
    return Highlight(
        HighlightKind.RACES,
        title = "Races won",
        value = "$racesWon of $races" + if (streak >= 2) " · last $streak straight" else "",
        spoken = "Races won: $racesWon of $ofRaces" + if (streak >= 2) ", including the last $streak in a row" else "",
        good = racesWon >= races - racesWon
    )
}

/** "Heating up · 8 of last 10, 50% before", or null when form is steady or there's too little to go on. */
private fun PlayerProfile.trendHighlight(): Highlight? {
    if (timeline.size < TREND_WINDOW + TREND_MIN_EARLIER) return null
    val recent = timeline.takeLast(TREND_WINDOW)
    val earlier = timeline.dropLast(TREND_WINDOW)
    val recentWins = recent.count { it }
    val recentPct = (recentWins * 100.0 / recent.size).roundToInt()
    val earlierPct = (earlier.count { it } * 100.0 / earlier.size).roundToInt()
    val swing = recentPct - earlierPct
    val value = "$recentWins of last $TREND_WINDOW · $earlierPct% before"
    return when {
        swing >= TREND_MIN_SWING -> Highlight(
            HighlightKind.HEATING_UP,
            title = "Heating up",
            value = value,
            spoken = "Heating up: won $recentWins of the last $TREND_WINDOW games, up from $earlierPct percent before that"
        )
        swing <= -TREND_MIN_SWING -> Highlight(
            HighlightKind.COOLING_OFF,
            title = "Cooling off",
            value = value,
            spoken = "Cooling off: won $recentWins of the last $TREND_WINDOW games, down from $earlierPct percent before that",
            good = false
        )
        else -> null
    }
}
