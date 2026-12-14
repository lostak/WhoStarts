package com.example.pooltracker

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Who took one game between two rivals: the first player, the second, or a third team. */
enum class Meeting { A, B, OTHER }

/** A won–lost record between the two rivals, from [PairRivalry.a]'s side; [othersWon] went to a third team. */
data class RivalryRecord(val games: Int, val aWins: Int, val bWins: Int) {
    val othersWon: Int get() = games - aWins - bWins

    /** "9–5", plus "· 1 won by others" when a third team took some. */
    fun label(): String = "$aWins–$bWins" + if (othersWon > 0) " · $othersWon won by others" else ""
}

/** How the two rivals have done against each other in one matchup ("Ann & Cy vs Bo & Di · 3–1"). */
data class RivalryMatchup(val title: String, val record: RivalryRecord)

/**
 * Two players' rivalry across every matchup where they've been on opposite
 * sides: one-on-one, in doubles, and in three-ways (where someone else can
 * take the game). Built by [pairRivalry].
 *
 * [meetings] is every game between them, oldest first. [aBreaks] and [bBreaks]
 * are the games where [a]'s (or [b]'s) side broke, where that's known, each
 * from [a]'s side like every record here. [matchups] lists where they've met,
 * most games first.
 */
data class PairRivalry(
    val a: String,
    val b: String,
    val meetings: List<Meeting>,
    val firstPlayed: Long?,
    val lastPlayed: Long?,
    val oneOnOne: RivalryRecord,
    val teamGames: RivalryRecord,
    val aBreaks: RivalryRecord,
    val bBreaks: RivalryRecord,
    val matchups: List<RivalryMatchup>
) {
    val games: Int get() = meetings.size
    val aWins: Int get() = meetings.count { it == Meeting.A }
    val bWins: Int get() = meetings.count { it == Meeting.B }
    val othersWon: Int get() = games - aWins - bWins
    val record: RivalryRecord get() = RivalryRecord(games, aWins, bWins)

    /** The games one of the two actually won, in order: a third team's win doesn't break a run. */
    private val decided: List<Meeting> get() = meetings.filter { it != Meeting.OTHER }

    /** Who's on a run against the other right now, and how long; null before either has won. */
    val currentRun: Pair<Meeting, Int>?
        get() {
            val last = decided.lastOrNull() ?: return null
            return last to decided.asReversed().takeWhile { it == last }.size
        }

    /** The longest run of wins [side] has had over the other. */
    fun bestRun(side: Meeting): Int {
        var best = 0
        var run = 0
        for (m in decided) {
            run = if (m == side) run + 1 else 0
            if (run > best) best = run
        }
        return best
    }

    fun nameOf(side: Meeting): String = when (side) {
        Meeting.A -> a
        Meeting.B -> b
        Meeting.OTHER -> "someone else"
    }
}

/**
 * The rivalry between players [first] and [second] in [matchups]. Names match
 * the leaderboard's way (case and surrounding spaces don't matter), shown with
 * the first spelling seen. A game counts when the two sit on different teams;
 * its totals match the "vs Bo" row on the player card. Null if they're the same
 * person or have never been on opposite sides.
 */
fun pairRivalry(matchups: List<Matchup>, first: String, second: String): PairRivalry? {
    val keyA = playerKey(first)
    val keyB = playerKey(second)
    if (keyA == keyB) return null
    var nameA: String? = null
    var nameB: String? = null
    val played = mutableListOf<Pair<Long, Meeting>>()
    class Tally { var games = 0; var a = 0; var b = 0 }
    val oneOnOne = Tally()
    val teamGames = Tally()
    val aBreaks = Tally()
    val bBreaks = Tally()
    val perMatchup = mutableListOf<Pair<String, Tally>>()
    fun Tally.add(m: Meeting) {
        games++
        if (m == Meeting.A) a++
        if (m == Meeting.B) b++
    }

    for (m in matchups) {
        val seats = m.seats()
        val sa = seats[keyA] ?: continue
        val sb = seats[keyB] ?: continue
        if ((sa.teams intersect sb.teams).isNotEmpty()) continue // partners here, not rivals
        if (nameA == null) nameA = sa.name
        if (nameB == null) nameB = sb.name
        if (m.history.isEmpty()) continue
        // Just the two of them at the table: a two-team matchup with one player a side.
        val alone = m.isHeadToHead && seats.size == 2
        val here = Tally()
        for (r in m.history) {
            val outcome = when (r.winnerTeam) {
                in sa.teams -> Meeting.A
                in sb.teams -> Meeting.B
                else -> Meeting.OTHER
            }
            played += r.timestamp to outcome
            here.add(outcome)
            (if (alone) oneOnOne else teamGames).add(outcome)
            when (r.breakerTeam) {
                null -> {}
                in sa.teams -> aBreaks.add(outcome)
                in sb.teams -> bBreaks.add(outcome)
            }
        }
        perMatchup += m.title() to here
    }
    if (nameA == null || nameB == null || played.isEmpty()) return null

    fun Tally.record() = RivalryRecord(games, a, b)
    // Stable sort, so games with equal timestamps keep matchup order.
    val sorted = played.sortedBy { it.first }
    return PairRivalry(
        a = nameA,
        b = nameB,
        meetings = sorted.map { it.second },
        firstPlayed = sorted.first().first,
        lastPlayed = sorted.last().first,
        oneOnOne = oneOnOne.record(),
        teamGames = teamGames.record(),
        aBreaks = aBreaks.record(),
        bBreaks = bBreaks.record(),
        matchups = perMatchup
            .sortedWith(compareByDescending<Pair<String, Tally>> { it.second.games }.thenBy { it.first.lowercase() })
            .map { (title, t) -> RivalryMatchup(title, t.record()) }
    )
}

private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

/** "Ann leads 12–8", "All square at 6–6". */
fun PairRivalry.headline(): String = when {
    aWins > bWins -> "$a leads $aWins–$bWins"
    bWins > aWins -> "$b leads $bWins–$aWins"
    else -> "All square at $aWins–$bWins"
}

/**
 * The line under the names: "20 games · 3 Mar – 12 Dec 2026" (one date when
 * they've only played on one day; years on both ends when they differ), plus
 * "· 2 won by others" when a third team took some.
 */
fun PairRivalry.subtitle(zone: ZoneId, locale: Locale = Locale.getDefault()): String {
    val from = firstPlayed?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    val to = lastPlayed?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    val full = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    val span = when {
        from == null || to == null -> null
        from == to -> to.format(full)
        from.year == to.year -> from.format(DateTimeFormatter.ofPattern("d MMM", locale)) + " – " + to.format(full)
        else -> from.format(full) + " – " + to.format(full)
    }
    val others = if (othersWon > 0) " · $othersWon won by others" else ""
    return listOfNotNull(count(games, "game", "games"), span).joinToString(" · ") + others
}

/** Each player's share of the games one of them won, as whole percentages adding to 100. */
fun PairRivalry.shares(): Pair<Int, Int> {
    val decided = aWins + bWins
    if (decided == 0) return 50 to 50
    val aPct = Math.round(aWins * 100.0 / decided).toInt()
    return aPct to 100 - aPct
}

/** "Ann has won the last 3", or null for a run shorter than two. */
fun PairRivalry.runLabel(): String? {
    val (side, length) = currentRun ?: return null
    return if (length >= 2) "${nameOf(side)} has won the last $length" else null
}

/** "Best run · Ann 5 · Bo 3". */
fun PairRivalry.bestRunsLabel(): String = "Best run · $a ${bestRun(Meeting.A)} · $b ${bestRun(Meeting.B)}"

/** "Longest run of wins: Ann 5 in a row, Bo 3 in a row." */
fun PairRivalry.bestRunsSpoken(): String =
    "Longest run of wins: $a ${bestRun(Meeting.A)} in a row, $b ${bestRun(Meeting.B)} in a row"

/**
 * Short labels for the two rivals' circles in the recent strip: first letters,
 * or two when they start the same ("Al" / "Ad"), so the strip never relies on
 * colour alone. A third team's win is shown as "·".
 */
fun PairRivalry.badges(): Pair<String, String> {
    fun prefix(name: String, len: Int): String {
        val letters = name.filter { it.isLetterOrDigit() }.ifEmpty { "?" }.take(len)
        return letters.take(1).uppercase() + letters.drop(1).lowercase()
    }
    val one = prefix(a, 1) to prefix(b, 1)
    if (one.first != one.second) return one
    val two = prefix(a, 2) to prefix(b, 2)
    return if (two.first != two.second) two else (one.first + "1") to (one.second + "2")
}

/** The last [count] games between them, oldest first. */
fun PairRivalry.recent(count: Int = 10): List<Meeting> = meetings.takeLast(count)

/** Spoken strip, runs grouped: "Last 6 games, oldest first: Ann 3 times, Bo, someone else, Ann". */
fun PairRivalry.recentSpoken(count: Int = 10): String {
    val recent = recent(count)
    if (recent.isEmpty()) return "No games yet"
    val runs = mutableListOf<Pair<Meeting, Int>>()
    for (m in recent) {
        val last = runs.lastOrNull()
        if (last != null && last.first == m) runs[runs.lastIndex] = m to last.second + 1 else runs += m to 1
    }
    val parts = runs.joinToString(", ") { (m, n) -> nameOf(m) + if (n > 1) " $n times" else "" }
    val head = if (recent.size == 1) "Last game" else "Last ${recent.size} games, oldest first"
    return "$head: $parts"
}

/** "Ann 12 wins, Bo 8 wins, 2 won by someone else. Ann leads 12–8." */
fun PairRivalry.spokenSummary(): String {
    val others = if (othersWon > 0) ", ${count(othersWon, "game", "games")} won by someone else" else ""
    return "$a ${count(aWins, "win", "wins")}, $b ${count(bWins, "win", "wins")}$others. ${headline()}"
}

/**
 * Where they've met, when it's been both one-on-one and in team games:
 * "One-on-one" and "Doubles & three-ways" with each record. Empty if they've
 * only played one way, since the headline already says it.
 */
fun PairRivalry.formatLines(): List<Pair<String, RivalryRecord>> =
    if (oneOnOne.games == 0 || teamGames.games == 0) emptyList()
    else listOf("One-on-one" to oneOnOne, "Doubles & three-ways" to teamGames)

/**
 * How each does on their own side's break, once at least [minGames] games
 * between them have a known breaker: "Ann's break · Ann won 5 of 7".
 */
fun PairRivalry.breakLines(minGames: Int = 4): List<String> {
    if (aBreaks.games + bBreaks.games < minGames) return emptyList()
    return listOfNotNull(
        aBreaks.takeIf { it.games > 0 }?.let { "$a's break · $a won ${it.aWins} of ${it.games}" },
        bBreaks.takeIf { it.games > 0 }?.let { "$b's break · $b won ${it.bWins} of ${it.games}" }
    )
}

/**
 * The rivalry for the group chat:
 *
 * ```
 * WhoStarts · Ann vs Bo
 * Ann leads 12–8
 * 20 games · 3 Mar – 12 Dec 2026
 * Ann has won the last 3
 * Best run · Ann 5 · Bo 3
 * ```
 */
fun PairRivalry.shareText(zone: ZoneId, locale: Locale = Locale.getDefault()): String =
    listOfNotNull("WhoStarts · $a vs $b", headline(), subtitle(zone, locale), runLabel(), bestRunsLabel())
        .joinToString("\n")
