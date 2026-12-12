package com.example.pooltracker

/**
 * One player's record across every matchup they appear in. A team without any
 * player names (just "The Sharks") counts as a single entry under its team name.
 * [races] counts the finished races (first to N) they played and [racesWon] how
 * many of those their team took; doubles races count for both partners, like wins.
 */
data class PlayerStanding(
    val name: String,
    val games: Int,
    val wins: Int,
    val matchups: Int,
    val races: Int = 0,
    val racesWon: Int = 0
) {
    val losses: Int get() = games - wins

    /** Whole-number win rate, 0 when no games have been played. */
    val winPercent: Int get() = if (games == 0) 0 else Math.round(wins * 100.0 / games).toInt()
}

/** The names a team contributes to the leaderboard: its players, or its team name if it has none. */
private fun Team.leaderboardNames(): List<String> {
    val named = players.map { it.trim() }.filter { it.isNotEmpty() }
    return named.ifEmpty { listOf(displayName().trim()) }
}

/** How players are matched across matchups: case and surrounding spaces don't matter. */
internal fun playerKey(name: String): String = name.trim().lowercase()

/** One player's seat in a matchup: their name as spelled there, and the 1-based teams they're on. */
internal data class Seat(val name: String, val teams: Set<Int>)

/**
 * Who sits where in this matchup, keyed by [playerKey], in team order. Normally
 * each player is on one team; the set allows for someone entered on two.
 */
internal fun Matchup.seats(): Map<String, Seat> {
    val out = LinkedHashMap<String, Seat>()
    teams.forEachIndexed { i, team ->
        for (name in team.leaderboardNames()) {
            val key = playerKey(name)
            val seat = out[key]
            out[key] = seat?.copy(teams = seat.teams + (i + 1)) ?: Seat(name, setOf(i + 1))
        }
    }
    return out
}

/**
 * Player leaderboard across all [matchups]. Names are matched ignoring case and
 * surrounding spaces ("ann" and "Ann " are the same person), keeping the first
 * spelling seen. A game counts once per player even if they somehow sit on two
 * teams of the same matchup, and is a win if any of their teams won it.
 *
 * Sorted by most wins, then best win rate, then fewest games (the same wins in
 * fewer games is the stronger record), then name.
 */
fun playerStandings(matchups: List<Matchup>): List<PlayerStanding> {
    class Tally(val name: String) { var games = 0; var wins = 0; var matchups = 0; var races = 0; var racesWon = 0 }
    val tallies = LinkedHashMap<String, Tally>()

    for (m in matchups) {
        val finished = m.raceStates().filter { it.isOver }
        for ((key, seat) in m.seats()) {
            val t = tallies.getOrPut(key) { Tally(seat.name) }
            t.matchups++
            t.games += m.history.size
            t.wins += m.history.count { it.winnerTeam in seat.teams }
            t.races += finished.size
            t.racesWon += finished.count { it.winner in seat.teams }
        }
    }

    return tallies.values
        .map { PlayerStanding(it.name, it.games, it.wins, it.matchups, it.races, it.racesWon) }
        .sortedWith(
            compareByDescending<PlayerStanding> { it.wins }
                .thenByDescending { if (it.games == 0) -1.0 else it.wins.toDouble() / it.games }
                .thenBy { it.games }
                .thenBy { it.name.lowercase() }
        )
}

/**
 * Competition ranks for already-sorted [standings]: players with identical wins
 * and games share a place ("1, 2, 2, 4"). Players with no games get no rank (null).
 */
fun leaderboardRanks(standings: List<PlayerStanding>): List<Int?> {
    val ranks = mutableListOf<Int?>()
    standings.forEachIndexed { i, s ->
        ranks += when {
            s.games == 0 -> null
            i > 0 && standings[i - 1].let { it.wins == s.wins && it.games == s.games } -> ranks[i - 1]
            else -> i + 1
        }
    }
    return ranks
}

/** Short record line, e.g. "12–8 · 60% · 3 matchups", or "No games yet". */
fun PlayerStanding.recordLabel(): String {
    if (games == 0) return "No games yet"
    val m = if (matchups == 1) "1 matchup" else "$matchups matchups"
    return "$wins–$losses · $winPercent% · $m"
}

/** The leaderboard row's race line, "Races won 2 of 3", or null for a player who hasn't finished a race. */
fun PlayerStanding.raceLabel(): String? = if (races == 0) null else "Races won $racesWon of $races"

/**
 * What TalkBack reads for one leaderboard row, e.g.
 * "1st, Ann: 12 wins, 8 losses, 60 percent, across 3 matchups", plus
 * ", 2 of 3 races won" once they've finished a race.
 */
fun PlayerStanding.spokenSummary(rank: Int?): String {
    if (games == 0) return "$name: no games yet"
    val winText = if (wins == 1) "1 win" else "$wins wins"
    val lossText = if (losses == 1) "1 loss" else "$losses losses"
    val place = rank?.let { "${ordinal(it)}, " } ?: ""
    val across = if (matchups == 1) "in 1 matchup" else "across $matchups matchups"
    val raceText = if (races == 0) "" else ", $racesWon of " + if (races == 1) "1 race won" else "$races races won"
    return "$place$name: $winText, $lossText, $winPercent percent, $across$raceText"
}

/** 1st, 2nd, 3rd, 4th, 11th, 12th, 13th, 21st, 22nd... */
fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) {
        1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th"
    }
    return "$n$suffix"
}
