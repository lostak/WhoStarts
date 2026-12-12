package com.example.pooltracker

import java.time.Instant
import java.time.ZoneId

/** A break longer than this between two games (in any matchup) ends a session. */
const val SESSION_GAP_MS = 3 * 60 * 60 * 1000L

/** The home-screen summary hides once the last game is older than this. */
const val SESSION_STALE_MS = 6 * 60 * 60 * 1000L

/**
 * The games played in one sitting, across every matchup: from [start] to [end]
 * (timestamps of the first and last game), [games] in total. [matchups] holds
 * only the matchups played in the session, each trimmed to its session games,
 * so the leaderboard and player cards can be built from it directly.
 * [standings] lists only the players who played.
 */
data class Session(
    val start: Long,
    val end: Long,
    val games: Int,
    val matchups: List<Matchup>,
    val standings: List<PlayerStanding>
)

/**
 * The session still going on at [now]: the latest run of games with no break
 * longer than [gapMs] between them, as long as the last one was within [staleMs].
 * Null when nothing's been played, or not recently.
 */
fun currentSession(
    matchups: List<Matchup>,
    now: Long,
    gapMs: Long = SESSION_GAP_MS,
    staleMs: Long = SESSION_STALE_MS
): Session? {
    val times = matchups.flatMap { m -> m.history.map { it.timestamp } }.sortedDescending()
    val end = times.firstOrNull() ?: return null
    if (now - end > staleMs) return null
    var start = end
    for (t in times.drop(1)) {
        if (start - t > gapMs) break
        start = t
    }
    val played = matchups
        .map { m -> m.copy(history = m.history.filter { it.timestamp >= start }.toMutableList()) }
        .filter { it.history.isNotEmpty() }
    return Session(
        start = start,
        end = end,
        games = played.sumOf { it.history.size },
        matchups = played,
        standings = playerStandings(played).filter { it.games > 0 }
    )
}

/** "Tonight" for a session that began in the evening or small hours (5pm to 5am), otherwise "Today". */
fun Session.title(zone: ZoneId): String {
    val hour = Instant.ofEpochMilli(start).atZone(zone).hour
    return if (hour >= 17 || hour < 5) "Tonight" else "Today"
}

/** "Tonight · 7 games" */
fun Session.subtitle(zone: ZoneId): String =
    "${title(zone)} · " + if (games == 1) "1 game" else "$games games"

/**
 * Who's on top this session: "Ann leads with 4 wins", "Ann and Bo lead with
 * 3 wins each" (a doubles pair, or a tie), "4 players share the lead on 2 wins",
 * or "No winner yet" if every game went to a team with no named winner.
 */
fun Session.headline(): String {
    val top = standings.maxOfOrNull { it.wins } ?: 0
    if (top == 0) return "No winner yet"
    val leaders = standings.filter { it.wins == top }.map { it.name }
    val winText = if (top == 1) "1 win" else "$top wins"
    return when (leaders.size) {
        1 -> "${leaders[0]} leads with $winText"
        2, 3 -> leaders.dropLast(1).joinToString(", ") + " and " + leaders.last() + " lead with $winText each"
        else -> "${leaders.size} players share the lead on $winText"
    }
}

/** Compact won–lost chip for one player this session: "Ann 4–2". */
fun PlayerStanding.sessionChip(): String = "$name $wins–$losses"

/**
 * What TalkBack reads for the session card, e.g. "Tonight, 7 games. Ann leads
 * with 4 wins. Ann 4 won, 2 lost. Bo 2 won, 3 lost."
 */
fun Session.spokenSummary(zone: ZoneId): String {
    val count = if (games == 1) "1 game" else "$games games"
    val records = standings.joinToString(" ") { "${it.name} ${it.wins} won, ${it.losses} lost." }
    return "${title(zone)}, $count. ${headline()}. $records".trimEnd()
}
