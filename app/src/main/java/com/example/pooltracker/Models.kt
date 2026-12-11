package com.example.pooltracker

import androidx.compose.ui.graphics.Color
import java.util.UUID

/** A single recorded game result: which team won (1-based index) and when. */
data class GameResult(
    val timestamp: Long,
    val winnerTeam: Int // 1-based index into Matchup.teams
)

/**
 * A team competing in a matchup. Either (or both) of these can be provided:
 * an optional custom team name (e.g. "The Sharks"), and/or a list of player
 * names. If no custom name is set, the display name falls back to the
 * player names joined together. An optional custom color tints that team's
 * segment of the win indicator.
 */
data class Team(
    val name: String? = null,
    val players: List<String> = emptyList(),
    val colorArgb: Int? = null
) {
    fun displayName(): String {
        if (!name.isNullOrBlank()) return name
        if (players.isNotEmpty()) return players.joinToString(" & ")
        return "Unnamed"
    }

    fun color(default: Color): Color = colorArgb?.let { Color(it) } ?: default
}

/**
 * A matchup between two or more teams. [teams] is ordered, and results refer to
 * teams by 1-based index so existing saved history stays valid.
 */
data class Matchup(
    val id: String = UUID.randomUUID().toString(),
    val teams: List<Team>,
    val history: MutableList<GameResult> = mutableListOf(),
    /**
     * Which team is playing solids, 1-based. Only meaningful in a two-team
     * matchup; ignored when [teams] has more than two entries.
     */
    val solidsTeam: Int? = null
) {
    val teamCount: Int get() = teams.size
    val isHeadToHead: Boolean get() = teams.size == 2

    val lastWinner: Int? get() = history.lastOrNull()?.winnerTeam

    /** Display name for a 1-based team index. */
    fun teamName(index: Int): String = teams.getOrNull(index - 1)?.displayName() ?: "Team $index"

    fun winsFor(team: Int): Int = history.count { it.winnerTeam == team }

    /** Which team is playing stripes, derived from [solidsTeam]. Two-team only. */
    val stripesTeam: Int? get() = when {
        !isHeadToHead || solidsTeam == null -> null
        solidsTeam == 1 -> 2
        else -> 1
    }
}

/** A run of consecutive wins by one team (1-based [team]). */
data class Streak(val team: Int, val length: Int)

/**
 * The run the most recent winner is currently on, e.g. team 2 has won the last
 * three games. Null when nothing has been played yet.
 */
fun Matchup.currentStreak(): Streak? {
    val last = history.lastOrNull() ?: return null
    val length = history.asReversed().takeWhile { it.winnerTeam == last.winnerTeam }.size
    return Streak(last.winnerTeam, length)
}

/** The longest run of consecutive wins [team] (1-based) has ever had in this matchup. */
fun Matchup.longestStreakFor(team: Int): Int {
    var best = 0
    var run = 0
    for (r in history) {
        run = if (r.winnerTeam == team) run + 1 else 0
        if (run > best) best = run
    }
    return best
}

/**
 * Each team's share of wins as whole percentages that always add up to exactly
 * 100 (largest-remainder rounding), so a 1-1-1 split reads 34/33/33 rather than
 * 33/33/33. All zeros when no games have been played.
 */
fun Matchup.winPercentages(): List<Int> {
    val wins = (1..teamCount).map { winsFor(it) }
    val total = wins.sum()
    if (total == 0) return List(teamCount) { 0 }
    val floors = wins.map { it * 100 / total }
    var leftover = 100 - floors.sum()
    val result = floors.toMutableList()
    // Hand the leftover points to the largest remainders; ties go to the earlier team.
    wins.indices
        .sortedWith(compareByDescending<Int> { wins[it] * 100 % total }.thenBy { it })
        .forEach { i -> if (leftover > 0) { result[i]++; leftover-- } }
    return result
}

/**
 * A copy of this matchup with [result] taken back out of its history: the most
 * recent entry equal to it is removed. Used to undo a mis-tapped result. If the
 * result isn't in the history (already undone, or the matchup was edited), the
 * matchup comes back unchanged.
 */
fun Matchup.withoutResult(result: GameResult): Matchup {
    val idx = history.lastIndexOf(result)
    if (idx == -1) return this
    val newHistory = history.toMutableList().apply { removeAt(idx) }
    return copy(history = newHistory)
}

/** Status line for a matchup card: "Last winner: X", plus their run once it's two games or more. */
fun Matchup.lastWinnerLabel(): String {
    val streak = currentStreak() ?: return "No games recorded yet"
    val name = teamName(streak.team)
    return if (streak.length >= 2) "Last winner: $name · ${streak.length} in a row"
    else "Last winner: $name"
}

/**
 * Short labels for the "Recent form" circles, one per team (index 0 = team 1).
 * Normally the first letter of the team name ("A"), but when two teams start
 * with the same letter they get two letters ("Al" / "Ad") so the circles aren't
 * told apart by colour alone. If even that clashes, the team number is appended.
 */
fun Matchup.formBadges(): List<String> {
    val names = teams.map { it.displayName().trim() }
    fun prefix(name: String, len: Int): String {
        val letters = name.filter { it.isLetterOrDigit() }.ifEmpty { "?" }
        val p = letters.take(len)
        return p.take(1).uppercase() + p.drop(1).lowercase()
    }
    val single = names.map { prefix(it, 1) }
    val double = names.map { prefix(it, 2) }
    return names.indices.map { i ->
        when {
            single.count { it == single[i] } == 1 -> single[i]
            double.count { it == double[i] } == 1 -> double[i]
            else -> single[i] + (i + 1)
        }
    }
}

/**
 * Spoken description of the last [count] results for screen readers, with
 * back-to-back wins grouped: "Last 5 games, oldest first: Ann, Bo 3 times, Ann".
 */
fun Matchup.recentFormDescription(count: Int = 12): String {
    val recent = history.takeLast(count)
    if (recent.isEmpty()) return "No games recorded yet"
    val runs = mutableListOf<Streak>()
    for (r in recent) {
        val last = runs.lastOrNull()
        if (last != null && last.team == r.winnerTeam) runs[runs.lastIndex] = last.copy(length = last.length + 1)
        else runs.add(Streak(r.winnerTeam, 1))
    }
    val parts = runs.joinToString(", ") { s ->
        if (s.length == 1) teamName(s.team) else "${teamName(s.team)} ${s.length} times"
    }
    val games = if (recent.size == 1) "Last game" else "Last ${recent.size} games, oldest first"
    return "$games: $parts"
}

/** Spoken description of the win-share bar: "Win share: Ann 67%, Bo 33%". */
fun Matchup.winShareDescription(): String {
    val percents = winPercentages()
    return "Win share: " + percents.indices.joinToString(", ") { i -> "${teamName(i + 1)} ${percents[i]}%" }
}
