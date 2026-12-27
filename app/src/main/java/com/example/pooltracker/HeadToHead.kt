package com.example.pooltracker

/**
 * One player's record against one opponent: every game where they were on
 * opposite sides. [wins] are games the player's team won, [losses] games the
 * opponent's team won; in a three-way game someone else can win, which counts
 * towards [games] but neither column.
 */
data class Rivalry(val opponent: String, val games: Int, val wins: Int, val losses: Int) {
    val othersWon: Int get() = games - wins - losses
}

/** Games a player has played on the same team as [partner], and how many they won together. */
data class Partnership(val partner: String, val games: Int, val wins: Int) {
    val losses: Int get() = games - wins
}

/**
 * A player's card for the leaderboard: their head-to-head record against each
 * opponent, their doubles partners, and their form across every matchup.
 *
 * [recentForm] is their latest games in time order, oldest first (true = won).
 * [currentRun] is how many games in a row they've won (positive) or lost
 * (negative) up to now, 0 before their first game. [timeline] is every game
 * they've played, oldest first, for the card's highlights. [breaks] is how many
 * games their team broke (where who broke is known) and [breakWins] how many of
 * those they won; doubles breaks count for both partners, like wins.
 * [raceResults] is every finished race they played, oldest first (true = their
 * team took it), counted the same way. [howWon] counts how they won, for the
 * games that say so, and [lostOnEight] the two-sided games they gave away on the 8.
 */
data class PlayerProfile(
    val name: String,
    val games: Int,
    val wins: Int,
    val rivals: List<Rivalry>,
    val partners: List<Partnership>,
    val recentForm: List<Boolean>,
    val currentRun: Int,
    val timeline: List<Boolean> = recentForm,
    val breaks: Int = 0,
    val breakWins: Int = 0,
    val raceResults: List<Boolean> = emptyList(),
    val howWon: Map<HowWon, Int> = emptyMap(),
    val lostOnEight: Int = 0
) {
    val losses: Int get() = games - wins
    val races: Int get() = raceResults.size
    val racesWon: Int get() = raceResults.count { it }
}

/**
 * Build [player]'s profile from [matchups]. Names match the leaderboard's way
 * (ignoring case and surrounding spaces), and each other person is shown with
 * the first spelling seen. Rivals and partners are ordered by most games
 * together, then name. Null if [player] isn't in any matchup.
 */
fun playerProfile(matchups: List<Matchup>, player: String, formLength: Int = 10): PlayerProfile? {
    val me = playerKey(player)
    var name: String? = null
    var games = 0
    var wins = 0
    var breaks = 0
    var breakWins = 0
    var lostOnEight = 0
    val finishes = mutableMapOf<HowWon, Int>()
    class Tally(val name: String) { var games = 0; var wins = 0; var losses = 0 }
    val rivals = LinkedHashMap<String, Tally>()
    val partners = LinkedHashMap<String, Tally>()
    val played = mutableListOf<Pair<Long, Boolean>>()
    val raced = mutableListOf<Pair<Long, Boolean>>()

    for (m in matchups) {
        val seats = m.seats()
        val mine = seats[me] ?: continue
        if (name == null) name = mine.name
        games += m.history.size
        for (r in m.history) {
            val won = r.winnerTeam in mine.teams
            if (won) wins++
            r.how?.let { how -> if (won) finishes[how] = (finishes[how] ?: 0) + 1 else if (how == HowWon.FOUL && m.isHeadToHead) lostOnEight++ }
            if (r.brokenBy != null && r.brokenBy in mine.teams) {
                breaks++
                if (won) breakWins++
            }
            played += r.timestamp to won
        }
        for (race in m.raceStates()) {
            val ended = race.endedAt ?: continue
            raced += ended to (race.winner in mine.teams)
        }
        for ((key, seat) in seats) {
            if (key == me) continue
            val shared = mine.teams intersect seat.teams
            if (shared.isNotEmpty()) {
                val t = partners.getOrPut(key) { Tally(seat.name) }
                t.games += m.history.size
                t.wins += m.history.count { it.winnerTeam in shared }
            } else {
                val t = rivals.getOrPut(key) { Tally(seat.name) }
                t.games += m.history.size
                t.wins += m.history.count { it.winnerTeam in mine.teams }
                t.losses += m.history.count { it.winnerTeam in seat.teams }
            }
        }
    }
    if (name == null) return null

    // Stable sort, so games with equal timestamps keep matchup order.
    val timeline = played.sortedBy { it.first }.map { it.second }
    val last = timeline.lastOrNull()
    val runLength = if (last == null) 0 else timeline.asReversed().takeWhile { it == last }.size

    val byGamesThenName = compareByDescending<Tally> { it.games }.thenBy { it.name.lowercase() }
    return PlayerProfile(
        name = name,
        games = games,
        wins = wins,
        rivals = rivals.values.sortedWith(byGamesThenName).map { Rivalry(it.name, it.games, it.wins, it.losses) },
        partners = partners.values.sortedWith(byGamesThenName).map { Partnership(it.name, it.games, it.wins) },
        recentForm = timeline.takeLast(formLength),
        currentRun = if (last == true) runLength else -runLength,
        timeline = timeline,
        breaks = breaks,
        breakWins = breakWins,
        raceResults = raced.sortedBy { it.first }.map { it.second },
        howWon = finishes,
        lostOnEight = lostOnEight
    )
}

private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

/** "Won the last 3 games" / "Lost the last 2 games", or null for a run shorter than two. */
fun PlayerProfile.runLabel(): String? = when {
    currentRun >= 2 -> "Won the last $currentRun games"
    currentRun <= -2 -> "Lost the last ${-currentRun} games"
    else -> null
}

/**
 * Spoken version of the W/L form circles, with runs grouped:
 * "Last 5 games, oldest first: won 2, lost 1, won 2".
 */
fun PlayerProfile.recentFormDescription(): String {
    if (recentForm.isEmpty()) return "No games recorded yet"
    val runs = mutableListOf<Pair<Boolean, Int>>()
    for (won in recentForm) {
        val last = runs.lastOrNull()
        if (last != null && last.first == won) runs[runs.lastIndex] = won to last.second + 1
        else runs += won to 1
    }
    val parts = runs.joinToString(", ") { (won, n) -> (if (won) "won " else "lost ") + n }
    val games = if (recentForm.size == 1) "Last game" else "Last ${recentForm.size} games, oldest first"
    return "$games: $parts"
}

/** "4–2", plus "· 1 won by others" when a third team took some of their games. */
fun Rivalry.recordLabel(): String =
    "$wins–$losses" + if (othersWon > 0) " · $othersWon won by others" else ""

/** "Against Bo: 4 wins, 2 losses" (and ", 1 game won by someone else" in three-ways). */
fun Rivalry.spokenSummary(): String {
    val base = "Against $opponent: ${count(wins, "win", "wins")}, ${count(losses, "loss", "losses")}"
    return if (othersWon > 0) "$base, ${count(othersWon, "game", "games")} won by someone else" else base
}

/** "3–1" won–lost together. */
fun Partnership.recordLabel(): String = "$wins–$losses"

/** "With Bo: 3 wins, 1 loss". */
fun Partnership.spokenSummary(): String =
    "With $partner: ${count(wins, "win", "wins")}, ${count(losses, "loss", "losses")}"
