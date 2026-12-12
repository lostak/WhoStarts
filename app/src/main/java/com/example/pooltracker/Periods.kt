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
 * them. [start] null keeps everything as it is.
 */
fun List<Matchup>.playedSince(start: Long?): List<Matchup> {
    if (start == null) return this
    return map { m -> m.copy(history = m.history.filter { it.timestamp >= start }.toMutableList()) }
        .filter { it.history.isNotEmpty() }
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
        return if (matchups.size == 1) "Across 1 matchup" else "Across all ${matchups.size} matchups"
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
