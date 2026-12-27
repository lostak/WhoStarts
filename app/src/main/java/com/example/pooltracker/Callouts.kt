package com.example.pooltracker

/** Lead changes are only called out once a matchup has this many games, so game 2 isn't "a comeback". */
const val LEAD_CALLOUT_MIN_GAMES = 6

/** Retaking the lead is only news after this many games without it. */
const val LEAD_CALLOUT_GAP = 5

/** Pulling level is only news after trailing by at least this much (two teams). */
const val COMEBACK_CALLOUT_MIN = 3

/** A run of at least this many wins is worth mentioning, whether it grows or gets broken. */
const val RUN_CALLOUT_MIN = 3

/** Round numbers worth a mention: 10, 25, 50, then every 50 (100, 150, 200...). */
fun isMilestone(n: Int): Boolean = n == 10 || n == 25 || n == 50 || (n >= 100 && n % 50 == 0)

/**
 * What's notable about the game just recorded (the last entry in [Matchup.history]),
 * as short phrases that read after "Ann won": e.g. "ends Bo's 4-game run",
 * "takes the lead", "draws level from 3 down", "5 in a row", "50th win",
 * "100 games played". Most notable first, at most [max] of them; empty for an
 * ordinary game.
 */
fun Matchup.latestResultCallouts(max: Int = 2): List<String> {
    val last = history.lastOrNull() ?: return emptyList()
    val winner = last.winnerTeam
    val before = copy(history = history.dropLast(1).toMutableList())
    val out = mutableListOf<String>()

    val games = history.size
    if (isMilestone(games)) out += "$games games played"

    val wins = winsFor(winner)
    if (isMilestone(wins)) out += "${ordinal(wins)} win"

    val broken = before.currentStreak()
    if (broken != null && broken.team != winner && broken.length >= RUN_CALLOUT_MIN) {
        out += "ends ${teamName(broken.team)}'s ${broken.length}-game run"
    }

    if (games >= LEAD_CALLOUT_MIN_GAMES) leadChange(winner)?.let { out += it }

    val run = currentStreak()
    if (run != null && run.length >= RUN_CALLOUT_MIN) out += "${run.length} in a row"

    return out.take(max)
}

/**
 * A change at the top worth mentioning, or null:
 * - "takes the lead": [winner] is now alone in front for the first time;
 * - "back in front": alone in front again, having not led for [LEAD_CALLOUT_GAP] games;
 * - "draws level from 3 down" (two teams only): level again after trailing by 3 or more.
 * Swapping the lead every other game stays quiet.
 */
private fun Matchup.leadChange(winner: Int): String? {
    val series = cumulativeWins()
    val g = history.size
    // Who is alone at the top after game i (1-based team), or null when tied. i = 0 is before game 1.
    fun soleLeader(i: Int): Int? {
        val counts = series.map { it[i] }
        val top = counts.max()
        return if (counts.count { it == top } == 1) counts.indexOf(top) + 1 else null
    }
    if (soleLeader(g) == winner) {
        if ((maxOf(1, g - LEAD_CALLOUT_GAP) until g).any { soleLeader(it) == winner }) return null
        return if ((1 until g).any { soleLeader(it) == winner }) "back in front" else "takes the lead"
    }
    if (!isHeadToHead) return null
    fun diff(i: Int) = series[0][i] - series[1][i]
    if (diff(g) != 0) return null
    val lastLevel = (g - 1 downTo 0).first { diff(it) == 0 }
    val deficit = (lastLevel + 1 until g).maxOfOrNull { kotlin.math.abs(diff(it)) } ?: 0
    return if (deficit >= COMEBACK_CALLOUT_MIN) "draws level from $deficit down" else null
}

/**
 * The confirmation shown (and read by TalkBack) after a result is saved:
 * "Ann won", or with what made it notable, "Ann won · ends Bo's 4-game run · takes the lead".
 * During a race it gives the score (see [latestRaceCallout]).
 */
fun Matchup.resultMessage(): String {
    val winner = history.lastOrNull()?.winnerTeam ?: return "No games recorded yet"
    // In a race the score comes first, leaving room for one other callout:
    // "Ann won · Ann on the hill · 4–2 in the race to 5 · ends Bo's 3-game run",
    // or for the deciding game, "Ann wins the race to 5 · 5–3 · 3 in a row".
    val race = latestRaceCallout()
    val how = listOfNotNull(latestHowLine())
    val parts = when {
        race == null -> listOf("${teamName(winner)} won") + how + latestResultCallouts()
        race.decided -> listOf(race.text) + how + latestResultCallouts(max = 1)
        else -> listOf("${teamName(winner)} won") + how + race.text + latestResultCallouts(max = 1)
    }
    return parts.joinToString(" · ")
}

/**
 * Order for the home list, as matchup ids: any matchup with no games yet first
 * (newest added first, so a matchup you just created is right there), then the
 * rest by most recent game. Ties keep their saved order. Archived matchups are
 * left out (see [archivedOrder]).
 */
fun homeOrder(matchups: List<Matchup>): List<String> {
    val (fresh, played) = matchups.filterNot { it.archived }.partition { it.history.isEmpty() }
    return fresh.asReversed().map { it.id } +
        played.sortedByDescending { m -> m.history.maxOf { it.timestamp } }.map { it.id }
}

/**
 * How a saved result should feel in the hand: a single click for an ordinary
 * game, a double pulse when the "X won" bar has something to call out (a run
 * ended, the lead changed, a round number). [pulses] is how many buzzes to play.
 */
enum class ResultFeel(val pulses: Int) { ORDINARY(1), BIG(2) }

/**
 * The feel for the game just recorded; ordinary when there's nothing to call out.
 * Winning a race, or making it hill-hill, is always a big one.
 */
fun Matchup.resultFeel(): ResultFeel =
    if (latestResultCallouts().isNotEmpty() || latestRaceIsBig()) ResultFeel.BIG else ResultFeel.ORDINARY
