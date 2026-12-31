package com.example.pooltracker

import androidx.compose.ui.graphics.Color
import java.util.UUID

/**
 * A single recorded game result: which team won (1-based index) and when, and
 * which team broke (1-based), or null when that isn't known: games saved before
 * the app kept it, or a first game played without a coin toss. [how] is how it
 * was won, for the few games somebody noted it (see [HowWon]).
 */
data class GameResult(
    val timestamp: Long,
    val winnerTeam: Int, // 1-based index into Matchup.teams
    val breakerTeam: Int? = null,
    val how: HowWon? = null,
    /** What each team scored (index 0 = team 1) when the game was played for points (see Points.kt). */
    val points: List<Int>? = null
)

/**
 * A team competing in a matchup. Either (or both) of these can be provided:
 * an optional custom team name (e.g. "The Sharks"), and/or a list of player
 * names. If no custom name is set, the display name falls back to the
 * player names joined together. An optional custom color tints that team's
 * segment of the win indicator.
 *
 * [id] stays the same when the team is renamed or another team is added or
 * removed, so anything that has to follow this team (like who won the coin
 * toss) can point at it rather than at its position in the list.
 */
data class Team(
    val name: String? = null,
    val players: List<String> = emptyList(),
    val colorArgb: Int? = null,
    val id: String = UUID.randomUUID().toString()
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
    /**
     * The [Team.id] of whoever broke the first game, from the coin toss or wheel.
     * Null if nobody tossed. Kept by id, not position, so removing another team
     * can't hand the toss to the wrong side.
     */
    val firstBreakerId: String? = null,
    /**
     * When the current rack was started with Rematch, or null. The rack counts as
     * under way only until the next result is saved; see [rackInProgress].
     */
    val rackStartedAt: Long? = null,
    /** Put away from the home screen; its games still count on the leaderboard. */
    val archived: Boolean = false,
    /**
     * Races (sets: first to N games) played here, by when each began. Scores
     * aren't stored: they're worked out from the history; see [raceStates].
     */
    val races: List<Race> = emptyList()
) {
    val teamCount: Int get() = teams.size

    /** Who broke the first game (1-based), or null if nobody tossed or that team has gone. */
    val firstBreaker: Int?
        get() = firstBreakerId?.let { id -> teams.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }?.plus(1)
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

/** How many games History's "Full history" lists at first, and adds with each "Show more". */
const val FULL_HISTORY_PAGE = 50

/**
 * The newest [shown] games, newest first, for History's "Full history", and how
 * many older ones aren't listed yet. Listing every game of a table with years of
 * history made History slow to open; the rest come a page at a time.
 */
fun Matchup.fullHistoryPage(shown: Int): Pair<List<GameResult>, Int> {
    val count = shown.coerceIn(0, history.size)
    return history.takeLast(count).asReversed() to history.size - count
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
    // A break and run by the wrong side was nobody's.
    val how = result.how?.takeIf { it in HowWon.choices(team, result.breakerTeam) }
    val newHistory = history.toMutableList().apply { this[idx] = result.copy(winnerTeam = team, how = how, points = null) }
    return copy(history = newHistory)
}

/**
 * A copy of this matchup with an earlier [result] corrected: [winner] (1-based)
 * won it, [breaker] broke (1-based, or null for "not known") and it was won by
 * [how] (dropped if that no longer fits who broke), keeping its original time. Comes back unchanged (the same instance) when the result isn't
 * in the history, a team doesn't exist, or nothing actually changed.
 */
fun Matchup.withResultFixed(result: GameResult, winner: Int, breaker: Int?, how: HowWon? = result.how): Matchup {
    val idx = history.lastIndexOf(result)
    if (idx == -1 || winner !in 1..teamCount) return this
    if (breaker != null && breaker !in 1..teamCount) return this
    val fixed = result.copy(winnerTeam = winner, breakerTeam = breaker, how = how?.takeIf { it in HowWon.choices(winner, breaker) },
        // Points belong to who won with them.
        points = result.points.takeIf { winner == result.winnerTeam })
    if (fixed == result) return this
    val newHistory = history.toMutableList().apply { this[idx] = fixed }
    return copy(history = newHistory)
}

/**
 * A copy of this matchup that remembers [team] (1-based) won the toss for the
 * first break. Comes back unchanged when [team] doesn't exist or already holds it.
 */
fun Matchup.withFirstBreaker(team: Int): Matchup {
    val chosen = teams.getOrNull(team - 1) ?: return this
    if (chosen.id == firstBreakerId) return this
    return copy(firstBreakerId = chosen.id)
}

/**
 * A copy of this matchup with its teams replaced by [newTeams] (from the
 * settings screen: renamed, recoloured, added or removed). Everything that names
 * a team follows it by [Team.id], not by position:
 *
 * - each result is re-pointed at its winner's (and breaker's) new position, and a removed
 *   team's results are dropped (so removing team 2 of 3 no longer hands
 *   team 2's wins to team 3);
 * - solids stays with the same team while the matchup is still head-to-head;
 * - the coin-toss winner is kept, or cleared if that team was removed;
 * - each team in a handicapped race keeps its number of games (a new team races
 *   to the full length).
 *
 * If none of [newTeams] shares an id with the current teams (a caller that
 * didn't carry the ids over), teams are matched by position as before rather
 * than throwing the whole history away.
 */
fun Matchup.withTeams(newTeams: List<Team>): Matchup {
    val newPosition = newTeams.mapIndexed { i, t -> t.id to i + 1 }.toMap()
    val byId = teams.any { it.id in newPosition }
    fun remap(oldPosition: Int?): Int? {
        if (oldPosition == null) return null
        return if (byId) teams.getOrNull(oldPosition - 1)?.let { newPosition[it.id] }
        else oldPosition.takeIf { it in 1..newTeams.size }
    }
    // Who broke follows its team too; it becomes "not known" if that team was removed.
    val newHistory = history.mapNotNull { r ->
        remap(r.winnerTeam)?.let { winner ->
            val breaker = remap(r.breakerTeam)
            val points = remappedPoints(r.points, newTeams.size) { remap(it) }
            if (winner == r.winnerTeam && breaker == r.breakerTeam && points == r.points) r
            else r.copy(winnerTeam = winner, breakerTeam = breaker, points = points)
        }
    }
    val newSolids = if (newTeams.size == 2) remap(solidsTeam) else null
    val newFirstBreaker = if (byId) firstBreakerId?.takeIf { it in newPosition }
        else remap(firstBreaker)?.let { newTeams[it - 1].id }
    return copy(
        teams = newTeams,
        history = newHistory.toMutableList(),
        solidsTeam = newSolids,
        firstBreakerId = newFirstBreaker,
        races = races.map { race -> race.remapped(newTeams.size) { remap(it) } }
    )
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
 * With a [scope] it says which period: "Last 5 games in December 2026, oldest first: ...".
 */
fun Matchup.recentFormDescription(count: Int = 12, scope: String? = null): String {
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
    val within = if (scope == null) "" else " in $scope"
    val games = if (recent.size == 1) "Last game$within" else "Last ${recent.size} games$within, oldest first"
    return "$games: $parts"
}

/**
 * Spoken description of the win-share bar: "Win share: Ann 67%, Bo 33%", or
 * "Win share in December 2026: ..." when History is showing one [scope].
 */
fun Matchup.winShareDescription(scope: String? = null): String {
    val percents = winPercentages()
    val heading = if (scope == null) "Win share: " else "Win share in $scope: "
    return heading + percents.indices.joinToString(", ") { i -> "${teamName(i + 1)} ${percents[i]}%" }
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

/** "Momentum chart, 8 games" or, for one period, "Momentum chart, December 2026, 8 games". */
private fun chartHeading(chart: String, scope: String?, games: Int) =
    if (scope == null) "$chart, ${gamesLabel(games)}" else "$chart, $scope, ${gamesLabel(games)}"

/**
 * Spoken summary of the head-to-head momentum chart for screen readers, e.g.
 * "Momentum chart, 8 games: Ann ahead by 2. Biggest leads: Ann by 3 at game 5, Bo by 1 at game 2".
 * With a [scope] ("December 2026") it names the period, and game numbers count from its first game.
 */
fun Matchup.momentumDescription(scope: String? = null): String {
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
    return "${chartHeading("Momentum chart", scope, diffs.size)}: $standing$leadText"
}

/**
 * Spoken summary of the cumulative wins chart for screen readers: every team's
 * total, most wins first, and how long the current leader has been in front, e.g.
 * "Cumulative wins chart, 9 games: Ann 4, Bo 3, Cy 2. Ann has led since game 6".
 * With a [scope] it names the period, like [momentumDescription].
 */
fun Matchup.cumulativeWinsDescription(scope: String? = null): String {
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
    return "${chartHeading("Cumulative wins chart", scope, history.size)}: $tally$leadText"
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
