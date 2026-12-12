package com.example.pooltracker

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "Ann vs Bo", or "Ann vs Bo vs Cy" for a three-way game. */
fun Matchup.title(): String = teams.joinToString(" vs ") { it.displayName() }

/**
 * The archived matchups, most recently played first; any that were never
 * played go last, in saved order.
 */
fun archivedOrder(matchups: List<Matchup>): List<Matchup> {
    val (played, fresh) = matchups.filter { it.archived }.partition { it.history.isNotEmpty() }
    return played.sortedByDescending { m -> m.history.maxOf { it.timestamp } } + fresh
}

/** A row in the archive: "40 games · last played 3 Mar 2026", or "No games played". */
fun Matchup.archiveSummary(zone: ZoneId, locale: Locale = Locale.getDefault()): String {
    val last = history.maxOfOrNull { it.timestamp } ?: return "No games played"
    val date = Instant.ofEpochMilli(last).atZone(zone).toLocalDate()
        .format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
    val games = if (history.size == 1) "1 game" else "${history.size} games"
    return "$games · last played $date"
}

/** The link under the home list: "Archived (3)". */
fun archiveLinkLabel(count: Int): String = "Archived ($count)"

/** What TalkBack reads for that link: "Show 3 archived matchups" / "Show 1 archived matchup". */
fun archiveLinkDescription(count: Int): String =
    if (count == 1) "Show 1 archived matchup" else "Show $count archived matchups"

/** The confirmation after archiving: "Archived Ann vs Bo". */
fun Matchup.archivedMessage(): String = "Archived ${title()}"

/** The confirmation after bringing one back: "Ann vs Bo is back on the home screen". */
fun Matchup.restoredMessage(): String = "${title()} is back on the home screen"
