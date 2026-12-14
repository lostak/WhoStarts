package com.example.pooltracker

import java.time.ZoneId

/**
 * Plain-text standings to send to the group chat from the leaderboard's Share
 * button. Only players with games are listed, with the leaderboard's shared
 * places ("1. Ann", "2. Bo", "2. Cy", "4. Di").
 */

/** One player's line: "1. Ann · 12–8 · 60%", plus " · races 2 of 3" once they've finished a race. */
fun PlayerStanding.shareLine(rank: Int?): String {
    val place = rank?.let { "$it. " } ?: ""
    val races = if (races == 0) "" else " · races $racesWon of $races"
    return "$place$name · $wins–$losses · $winPercent%$races"
}

internal fun rankedShareLines(standings: List<PlayerStanding>): List<String> {
    val ranks = leaderboardRanks(standings)
    return standings.mapIndexedNotNull { i, s -> if (s.games == 0) null else s.shareLine(ranks[i]) }
}

/**
 * The leaderboard for a period:
 *
 * ```
 * WhoStarts · Player leaderboard
 * December 2026 · 23 games
 *
 * 1. Ann · 12–8 · 60%
 * 2. Bo · 8–12 · 40%
 * ```
 */
fun leaderboardShareText(scopeLabel: String, standings: List<PlayerStanding>): String =
    (listOf("WhoStarts · Player leaderboard", scopeLabel, "") + rankedShareLines(standings)).joinToString("\n")

/**
 * Tonight's session, as the Tonight card tells it:
 *
 * ```
 * WhoStarts · Tonight · 7 games
 * Ann leads with 4 wins
 * Ann won the race to 5 · 5–3
 *
 * 1. Ann · 4–2 · 67%
 * 2. Bo · 2–3 · 40%
 * ```
 */
fun Session.shareText(zone: ZoneId): String =
    (listOfNotNull("WhoStarts · " + subtitle(zone), headline(), raceLine(), "") + rankedShareLines(standings))
        .joinToString("\n")
