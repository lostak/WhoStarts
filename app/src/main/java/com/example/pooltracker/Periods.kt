package com.example.pooltracker

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** A time window for the leaderboard: everything, or just this calendar month or year. */
enum class Period(val label: String) {
    ALL_TIME("All time"),
    THIS_MONTH("This month"),
    THIS_YEAR("This year");

    /**
     * When this period began, as epoch millis: midnight on the 1st of the month
     * (or 1 January) in [zone], for the month or year containing [now]. Null for
     * [ALL_TIME].
     */
    fun start(now: Long, zone: ZoneId): Long? {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val first: LocalDate = when (this) {
            ALL_TIME -> return null
            THIS_MONTH -> today.withDayOfMonth(1)
            THIS_YEAR -> today.withDayOfYear(1)
        }
        return first.atStartOfDay(zone).toInstant().toEpochMilli()
    }

    /** The period by name, for headings: "December 2026", "2026", or "All time". */
    fun title(now: Long, zone: ZoneId, locale: Locale = Locale.getDefault()): String {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (this) {
            ALL_TIME -> label
            THIS_MONTH -> today.month.getDisplayName(TextStyle.FULL, locale) + " " + today.year
            THIS_YEAR -> today.year.toString()
        }
    }
}

/**
 * These matchups trimmed to games played at or after [start], dropping any with
 * no games left, so the leaderboard and player cards can be built straight from
 * them. A race with games before [start] goes too (as in History's Races
 * section), so one that straddles the start isn't counted from half its games;
 * one set up just before the first game stays. [start] null keeps everything.
 */
fun List<Matchup>.playedSince(start: Long?): List<Matchup> {
    if (start == null) return this
    return mapNotNull { m ->
        val history = m.history.filter { it.timestamp >= start }.toMutableList()
        if (history.isEmpty()) null else m.copy(history = history, races = m.racesPlayedSince(start))
    }
}

/**
 * The leaderboard's records for [period]: all time keeps every player (even those
 * yet to play); a month or year lists only the players who played in it.
 */
fun periodStandings(matchups: List<Matchup>, period: Period, now: Long, zone: ZoneId): List<PlayerStanding> {
    val played = matchups.playedSince(period.start(now, zone))
    val standings = playerStandings(played)
    return if (period == Period.ALL_TIME) standings else standings.filter { it.games > 0 }
}

/**
 * The line under the leaderboard title: "Across all 4 matchups" for all time,
 * otherwise the period and its game count, "December 2026 · 23 games".
 */
fun periodScopeLabel(
    matchups: List<Matchup>,
    period: Period,
    now: Long,
    zone: ZoneId,
    locale: Locale = Locale.getDefault()
): String {
    if (period == Period.ALL_TIME) {
        return when (matchups.size) {
            0 -> "No matchups yet"
            1 -> "Across 1 matchup"
            else -> "Across all ${matchups.size} matchups"
        }
    }
    val games = matchups.playedSince(period.start(now, zone)).sumOf { it.history.size }
    val count = when (games) {
        0 -> "no games yet"
        1 -> "1 game"
        else -> "$games games"
    }
    return "${period.title(now, zone, locale)} · $count"
}

/** Shown instead of the table when nobody played in [period]: "No games in December 2026 yet." */
fun Period.emptyMessage(now: Long, zone: ZoneId, locale: Locale = Locale.getDefault()): String =
    if (this == Period.ALL_TIME) "No games recorded yet. Record a few results and see who's on top."
    else "No games in ${title(now, zone, locale)} yet. Switch to All time to see every result."

/** The period's name for spoken summaries ("December 2026", "2026"), or null for all time. */
fun Period.scopeOrNull(now: Long, zone: ZoneId, locale: Locale = Locale.getDefault()): String? =
    if (this == Period.ALL_TIME) null else title(now, zone, locale)

/**
 * This matchup with only the games played in [period], for its History screen:
 * every stat, chart and list there is built from the copy. All time hands back
 * the matchup itself. The results are the same objects, so a game picked from
 * the trimmed list can still be fixed or deleted in the full history.
 */
fun Matchup.inPeriod(period: Period, now: Long, zone: ZoneId): Matchup {
    val start = period.start(now, zone) ?: return this
    return copy(history = history.filter { it.timestamp >= start }.toMutableList())
}

private fun gameCount(n: Int) = if (n == 1) "1 game" else "$n games"

/**
 * The line under a matchup's History title: "All time · 40 games", or for a
 * month or year "December 2026 · 5 of 40 games" ("· no games yet" when none).
 */
fun Matchup.historyScopeLabel(
    period: Period,
    now: Long,
    zone: ZoneId,
    locale: Locale = Locale.getDefault()
): String {
    val total = history.size
    if (period == Period.ALL_TIME) return "All time · ${gameCount(total)}"
    val shown = inPeriod(period, now, zone).history.size
    val count = when (shown) {
        0 -> "no games yet"
        total -> gameCount(total)
        else -> "$shown of ${gameCount(total)}"
    }
    return "${period.title(now, zone, locale)} · $count"
}

/**
 * What History says when the chosen period has no games: "No games in December
 * 2026 yet. Switch to All time to see all 40 games."
 */
fun Matchup.historyEmptyMessage(
    period: Period,
    now: Long,
    zone: ZoneId,
    locale: Locale = Locale.getDefault()
): String {
    val total = history.size
    if (period == Period.ALL_TIME || total == 0) return "No games recorded yet."
    val rest = if (total == 1) "the 1 earlier game" else "all $total games"
    return "No games in ${period.title(now, zone, locale)} yet. Switch to All time to see $rest."
}
