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
    val solidsTeam: Int? = null,
    /** House rule for who breaks the next game; see [nextBreaker]. */
    val breakRule: BreakRule = BreakRule.WINNER,
    /** Who broke the first game (1-based), from the coin toss or wheel. Null if nobody tossed. */
    val firstBreaker: Int? = null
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

/**
 * A copy of this matchup with an earlier [result] re-credited to [team] (1-based),
 * keeping its original time. Used to fix a game recorded for the wrong side long
 * after the Undo bar has gone. Comes back unchanged (the same instance) when the
 * result isn't in the history, [team] doesn't exist, or it already names [team].
 */
fun Matchup.withWinnerChanged(result: GameResult, team: Int): Matchup {
    val idx = history.lastIndexOf(result)
    if (idx == -1 || team !in 1..teamCount || result.winnerTeam == team) return this
    val newHistory = history.toMutableList().apply { this[idx] = result.copy(winnerTeam = team) }
    return copy(history = newHistory)
}

/** "Game 7 of 12": where [result] sits in the history, 1-based and oldest first. Null if absent. */
fun Matchup.gameNumberOf(result: GameResult): Int? =
    history.lastIndexOf(result).takeIf { it >= 0 }?.plus(1)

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

/**
 * Running win count per team after each game, for the "Cumulative wins" chart.
 * One list per team (index 0 = team 1), each starting at 0 before the first game,
 * so every list has `history.size + 1` points.
 */
fun Matchup.cumulativeWins(): List<List<Int>> {
    val running = IntArray(teamCount)
    val out = List(teamCount) { mutableListOf(0) }
    for (r in history) {
        if (r.winnerTeam in 1..teamCount) running[r.winnerTeam - 1]++
        for (t in 0 until teamCount) out[t].add(running[t])
    }
    return out
}

/**
 * Head-to-head momentum: the running win differential (team 1 minus team 2)
 * after each game. Positive means team 1 is ahead, negative team 2.
 */
fun Matchup.momentum(): List<Int> {
    var running = 0
    return history.map { r -> running += if (r.winnerTeam == 1) 1 else -1; running }
}

private fun gamesLabel(n: Int) = if (n == 1) "1 game" else "$n games"

/**
 * Spoken summary of the head-to-head momentum chart for screen readers, e.g.
 * "Momentum chart, 8 games: Ann ahead by 2. Biggest leads: Ann by 3 at game 5, Bo by 1 at game 2".
 */
fun Matchup.momentumDescription(): String {
    val diffs = momentum()
    if (diffs.isEmpty()) return "No games recorded yet"
    val now = diffs.last()
    val standing = when {
        now > 0 -> "${teamName(1)} ahead by $now"
        now < 0 -> "${teamName(2)} ahead by ${-now}"
        else -> "level"
    }
    // Each side's biggest lead, and the first game it reached it.
    val leads = listOf(1, 2).mapNotNull { team ->
        val signed = diffs.map { if (team == 1) it else -it }
        val best = signed.maxOrNull() ?: 0
        if (best <= 0) null else "${teamName(team)} by $best at game ${signed.indexOf(best) + 1}"
    }
    val leadText = when (leads.size) {
        0 -> ""
        1 -> ". Biggest lead: ${leads[0]}"
        else -> ". Biggest leads: ${leads.joinToString(", ")}"
    }
    return "Momentum chart, ${gamesLabel(diffs.size)}: $standing$leadText"
}

/**
 * Spoken summary of the cumulative wins chart for screen readers: every team's
 * total, most wins first, and how long the current leader has been in front, e.g.
 * "Cumulative wins chart, 9 games: Ann 4, Bo 3, Cy 2. Ann has led since game 6".
 */
fun Matchup.cumulativeWinsDescription(): String {
    if (history.isEmpty()) return "No games recorded yet"
    val series = cumulativeWins()
    val totals = series.map { it.last() }
    val ranked = totals.indices.sortedWith(compareByDescending<Int> { totals[it] }.thenBy { it })
    val tally = ranked.joinToString(", ") { "${teamName(it + 1)} ${totals[it]}" }

    // Who is alone at the top after game g (1-based), or null when tied.
    fun soleLeader(g: Int): Int? {
        val counts = series.map { it[g] }
        val top = counts.maxOrNull() ?: return null
        return if (counts.count { it == top } == 1) counts.indexOf(top) else null
    }
    val leader = soleLeader(history.size)
    val leadText = if (leader == null) {
        val tied = totals.indices.filter { totals[it] == totals.max() }.map { teamName(it + 1) }
        ". " + if (tied.size == totals.size) "All level" else "${joinNames(tied)} tied for the lead"
    } else {
        var since = history.size
        while (since > 1 && soleLeader(since - 1) == leader) since--
        if (since == 1) ". ${teamName(leader + 1)} has led from the start"
        else ". ${teamName(leader + 1)} has led since game $since"
    }
    return "Cumulative wins chart, ${gamesLabel(history.size)}: $tally$leadText"
}

/** "Ann", "Ann and Bo", "Ann, Bo and Cy". */
private fun joinNames(names: List<String>): String = when (names.size) {
    0 -> ""
    1 -> names[0]
    else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
}

/**
 * Screen-reader state for one segment of the "who won" tile ([team] is 1-based):
 * whether it's staged and waiting for confirmation, and whether that team won
 * the last game (with their streak once it's two or more). Null when neither.
 */
fun Matchup.winnerSegmentState(team: Int, pendingTeam: Int?): String? {
    val parts = mutableListOf<String>()
    if (pendingTeam == team) parts += "Picked, confirm below to save"
    val streak = currentStreak()
    if (streak != null && streak.team == team) {
        parts += if (streak.length >= 2) "Won the last ${streak.length} games" else "Won the last game"
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(". ")
}
