package com.example.pooltracker

import kotlin.math.roundToInt

/** Games with a known breaker before History says whether the break pays off. */
const val BREAK_VERDICT_MIN_GAMES = 6

/** Percentage points above (or below) an even share before the break counts as an edge. */
const val BREAK_EDGE_POINTS = 10

/** Breaks a player needs before their card shows an "On the break" highlight. */
const val BREAK_HIGHLIGHT_MIN = 5

/**
 * How one team (1-based [team]) does on its own break and on everyone else's,
 * over the games where who broke is known.
 */
data class TeamBreakRecord(
    val team: Int,
    val breaks: Int,
    val wonOnBreak: Int,
    val otherGames: Int,
    val wonOtherwise: Int
) {
    val lostOnBreak: Int get() = breaks - wonOnBreak
    val lostOtherwise: Int get() = otherGames - wonOtherwise
}

/**
 * Whether breaking helps in a matchup. [games] counts only games where who broke
 * is known, out of [totalGames] played; [breakerWins] is how many of those the
 * breaking team won. [teams] has one record per team, in team order.
 */
data class BreakStats(
    val games: Int,
    val breakerWins: Int,
    val totalGames: Int,
    val teamCount: Int,
    val teams: List<TeamBreakRecord>
) {
    /** The breaker's win rate as a whole percentage, 0 with no known games. */
    val breakerPercent: Int get() = if (games == 0) 0 else (breakerWins * 100.0 / games).roundToInt()

    /** The breaker's share if breaking made no difference: 50% head-to-head, 33% three ways. */
    val evenPercent: Int get() = if (teamCount == 0) 0 else (100.0 / teamCount).roundToInt()
}

/** The break stats for this matchup's games (filter the matchup first for one period). */
fun Matchup.breakStats(): BreakStats {
    val known = history.filter { it.breakerTeam != null && it.breakerTeam in 1..teamCount }
    val teams = (1..teamCount).map { t ->
        val mine = known.filter { it.breakerTeam == t }
        val others = known.filter { it.breakerTeam != t }
        TeamBreakRecord(
            team = t,
            breaks = mine.size,
            wonOnBreak = mine.count { it.winnerTeam == t },
            otherGames = others.size,
            wonOtherwise = others.count { it.winnerTeam == t }
        )
    }
    return BreakStats(
        games = known.size,
        breakerWins = known.count { it.winnerTeam == it.breakerTeam },
        totalGames = history.size,
        teamCount = teamCount,
        teams = teams
    )
}

private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

/** "Breaker won 14 of 22 · 64%", or null before any game with a known breaker. */
fun BreakStats.headline(): String? =
    if (games == 0) null else "Breaker won $breakerWins of $games · $breakerPercent%"

/**
 * Whether the break is worth having, once there are [BREAK_VERDICT_MIN_GAMES]
 * known games: "Breaking pays off" when the breaker wins [BREAK_EDGE_POINTS] or
 * more points above an even share, "Breaking doesn't help here" that far below,
 * otherwise "No real edge from the break". Null with too few games.
 */
fun BreakStats.verdict(): String? {
    if (games < BREAK_VERDICT_MIN_GAMES) return null
    val edge = breakerPercent - evenPercent
    return when {
        edge >= BREAK_EDGE_POINTS -> "Breaking pays off"
        edge <= -BREAK_EDGE_POINTS -> "Breaking doesn't help here"
        else -> "No real edge from the break"
    }
}

/**
 * One team's line: "Own break 8–3 · Bo's break 3–8" head-to-head, or
 * "Own break 3–2 · others' 2–7" with three or more teams. A side with no games
 * yet is left out; null when the team has neither.
 */
fun Matchup.breakRecordLabel(record: TeamBreakRecord): String? {
    val parts = mutableListOf<String>()
    if (record.breaks > 0) parts += "Own break ${record.wonOnBreak}–${record.lostOnBreak}"
    if (record.otherGames > 0) {
        val whose = if (isHeadToHead) "${teamName(3 - record.team)}'s break" else "others' breaks"
        parts += "$whose ${record.wonOtherwise}–${record.lostOtherwise}"
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/**
 * The note under the break stats: how many games it's built from when some
 * don't say who broke ("Who broke is known for 21 of 22 games. Tap a game below
 * to add it."), or, with none known yet, that it starts from the next game.
 * Null when every game is covered.
 */
fun BreakStats.coverageNote(): String? = when {
    totalGames == 0 || games == totalGames -> null
    games == 0 -> "Who broke is saved with each new result, so break stats start from your next game."
    else -> "Who broke is known for $games of ${count(totalGames, "game", "games")}. Tap a game below to add it."
}

/**
 * What TalkBack reads for the whole section, e.g. "Break advantage: the breaker
 * won 14 of 22 games, 64 percent. Breaking pays off. Ann: on their own break
 * 8 wins, 3 losses; on Bo's break 3 wins, 8 losses." With a [scope] it names the
 * period ("Break advantage in December 2026: ...").
 */
fun Matchup.breakStatsDescription(stats: BreakStats, scope: String? = null): String {
    val heading = if (scope == null) "Break advantage" else "Break advantage in $scope"
    if (stats.games == 0) return "$heading: who broke isn't known for any of these games yet"
    val parts = mutableListOf(
        "$heading: the breaker won ${stats.breakerWins} of ${count(stats.games, "game", "games")}, ${stats.breakerPercent} percent"
    )
    stats.verdict()?.let { parts += it }
    for (r in stats.teams) {
        val sides = mutableListOf<String>()
        if (r.breaks > 0) sides += "on their own break ${count(r.wonOnBreak, "win", "wins")}, ${count(r.lostOnBreak, "loss", "losses")}"
        if (r.otherGames > 0) {
            val whose = if (isHeadToHead) "on ${teamName(3 - r.team)}'s break" else "on others' breaks"
            sides += "$whose ${count(r.wonOtherwise, "win", "wins")}, ${count(r.lostOtherwise, "loss", "losses")}"
        }
        if (sides.isNotEmpty()) parts += "${teamName(r.team)}: ${sides.joinToString("; ")}"
    }
    return parts.joinToString(". ") + "."
}

/**
 * The player card's "On the break" highlight: how they do when their team
 * breaks, across every matchup ("7–3 · 70%"), once they've broken
 * [BREAK_HIGHLIGHT_MIN] times. Not good news when they lose more than they win.
 */
fun PlayerProfile.breakHighlight(): Highlight? {
    if (breaks < BREAK_HIGHLIGHT_MIN) return null
    val lost = breaks - breakWins
    val pct = (breakWins * 100.0 / breaks).roundToInt()
    return Highlight(
        HighlightKind.ON_THE_BREAK,
        title = "On the break",
        value = "$breakWins–$lost · $pct%",
        spoken = "On their own break: ${count(breakWins, "win", "wins")}, ${count(lost, "loss", "losses")}, $pct percent",
        good = breakWins >= lost
    )
}
