package com.example.pooltracker

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * What finished tournaments add to the rest of the app: tournaments won (and
 * runner-up) on the leaderboard and player cards, two players' tournament
 * matches in their rivalry, the year in review's tournaments, and the text a
 * finished tournament's Share button sends to the group chat.
 */

/**
 * A finished tournament: its [champion], the [runnerUp] (the final's loser, or
 * second on a round robin's table) and when it ended.
 */
data class TournamentFinish(
    val state: TournamentState,
    val champion: String,
    val runnerUp: String?,
    val finishedAt: Long
) {
    val tournament: Tournament get() = state.tournament
    val name: String get() = state.tournament.name
}

/** The runner-up's seed: who lost the final, or second place on a round robin's table. Null until it's over. */
fun TournamentState.runnerUpSeed(): Int? {
    val champ = champion ?: return null
    return when (tournament.format) {
        TournamentFormat.KNOCKOUT -> finalMatch?.seeds?.firstOrNull { it != champ }
        TournamentFormat.ROUND_ROBIN -> table.getOrNull(1)?.seed
    }
}

/** This tournament as a [TournamentFinish], or null while it's still being played. */
fun TournamentState.finish(): TournamentFinish? {
    val champ = champion ?: return null
    return TournamentFinish(
        state = this,
        champion = playerName(champ),
        runnerUp = runnerUpSeed()?.let { playerName(it) },
        finishedAt = finishedAt ?: tournament.createdAt
    )
}

private fun Long.within(start: Long?, end: Long?) = (start == null || this >= start) && (end == null || this < end)

/**
 * The tournaments that finished from [start] (inclusive) to [end] (exclusive),
 * either open-ended when null, newest first.
 */
fun finishedTournaments(states: List<TournamentState>, start: Long? = null, end: Long? = null): List<TournamentFinish> =
    states.mapNotNull { it.finish() }
        .filter { it.finishedAt.within(start, end) }
        .sortedByDescending { it.finishedAt }

/**
 * How one player has done in finished tournaments: how many they [entered],
 * [won] and were [runnerUp] in, and the latest one they won.
 */
data class TournamentTally(val entered: Int, val won: Int, val runnerUp: Int, val latestWin: String? = null)

/**
 * The tournaments in a leaderboard's period (or a night's): every tournament,
 * for matches played inside the window, and those that finished inside it.
 * [start] and [end] are as for [finishedTournaments].
 */
class TournamentScope(val states: List<TournamentState>, val start: Long? = null, val end: Long? = null) {
    val finishes: List<TournamentFinish> = finishedTournaments(states, start, end)

    /** [player]'s tournaments won and runner-up in this window. Names match the leaderboard's way. */
    fun tally(player: String): TournamentTally {
        val key = playerKey(player)
        val entered = finishes.filter { f -> f.tournament.players.any { playerKey(it) == key } }
        val won = entered.filter { playerKey(it.champion) == key }
        return TournamentTally(
            entered = entered.size,
            won = won.size,
            runnerUp = entered.count { f -> f.runnerUp?.let { playerKey(it) } == key },
            latestWin = won.firstOrNull()?.name
        )
    }

    /** Every match between [a] and [b] decided in this window, newest first (see [tournamentMeetings]). */
    fun meetings(a: String, b: String): List<TournamentMeeting> = tournamentMeetings(states, a, b, start, end)

    companion object {
        val EMPTY = TournamentScope(emptyList())
    }
}

private fun times(n: Int) = when (n) {
    1 -> "once"
    2 -> "twice"
    else -> "$n times"
}

/**
 * The player card's "Tournaments won · 2 of 5 · runner-up twice" tile, once
 * they've played in a finished tournament. Good news when they've won one or
 * reached a final (or come second in a round robin).
 */
fun TournamentTally.highlight(): Highlight? {
    if (entered == 0) return null
    val second = if (runnerUp > 0) " · runner-up ${times(runnerUp)}" else ""
    val ofEntered = if (entered == 1) "1 tournament" else "$entered tournaments"
    val latest = latestWin?.let { ". Latest: $it" } ?: ""
    return Highlight(
        HighlightKind.TOURNAMENTS,
        title = "Tournaments won",
        value = "$won of $entered$second",
        spoken = "Tournaments won: $won of $ofEntered" + (if (runnerUp > 0) ", runner-up ${times(runnerUp)}" else "") + latest,
        good = won > 0 || runnerUp > 0
    )
}

/**
 * [highlights] with the tournaments tile added after Best run and MVP of the
 * night (the headline achievements), before the rest. Unchanged when [tally]
 * has no finished tournaments.
 */
fun withTournamentHighlight(highlights: List<Highlight>, tally: TournamentTally?): List<Highlight> {
    val tile = tally?.highlight() ?: return highlights
    val lead = setOf(HighlightKind.RATING, HighlightKind.BEST_RUN, HighlightKind.MVP_NIGHTS)
    val at = highlights.takeWhile { it.kind in lead }.size
    return highlights.toMutableList().apply { add(at, tile) }
}

/**
 * One tournament match between two rivals: who won it ([winner], from the
 * rivalry's side), the score from [PairRivalry.a]'s side ([scores], null for a
 * walkover) and when it ended.
 */
data class TournamentMeeting(
    val state: TournamentState,
    val match: BracketMatch,
    val winner: Meeting,
    val scores: List<Int>?,
    val endedAt: Long
) {
    val walkover: Boolean get() = match.isWalkover
    /** Whether this was the final of a knockout, so its winner took the title. */
    val isFinal: Boolean get() = state.finalMatch?.id == match.id
}

/**
 * Every decided tournament match between players [a] and [b] (in either order
 * in the bracket), ended from [start] to [end] when given, newest first. A
 * walkover is listed but [tournamentRecord] doesn't count it.
 */
fun tournamentMeetings(
    states: List<TournamentState>,
    a: String,
    b: String,
    start: Long? = null,
    end: Long? = null
): List<TournamentMeeting> {
    val ka = playerKey(a)
    val kb = playerKey(b)
    if (ka == kb) return emptyList()
    val out = mutableListOf<TournamentMeeting>()
    for (s in states) {
        for (m in s.matches) {
            if (m.status != MatchStatus.DONE) continue
            val seeds = m.seeds ?: continue
            val keys = seeds.map { playerKey(s.playerName(it)) }
            if (keys.toSet() != setOf(ka, kb)) continue
            val ended = m.record?.endedAt ?: continue
            if (!ended.within(start, end)) continue
            val aSide = keys.indexOf(ka)
            val winnerKey = m.winnerSeed?.let { playerKey(s.playerName(it)) } ?: continue
            val scores = m.scores?.let { listOf(it[aSide], it[1 - aSide]) }
            out += TournamentMeeting(s, m, if (winnerKey == ka) Meeting.A else Meeting.B, scores.takeIf { !m.isWalkover }, ended)
        }
    }
    return out.sortedByDescending { it.endedAt }
}

/** Tournament matches each rival won (walkovers left out): (a's, b's). */
fun tournamentRecord(meetings: List<TournamentMeeting>): Pair<Int, Int> {
    val played = meetings.filterNot { it.walkover }
    return played.count { it.winner == Meeting.A } to played.count { it.winner == Meeting.B }
}

// ---- Plain-English names, for the share text ------------------------------------------------

/** "Final", "Semi-finals", "Quarter-finals", "Round of 16" or "Round 2". */
fun TournamentState.roundLabel(round: Int): String {
    if (tournament.format == TournamentFormat.ROUND_ROBIN) return "Round $round"
    return when (knockoutRoundName(round, rounds.size)) {
        RoundName.FINAL -> "Final"
        RoundName.SEMI_FINALS -> "Semi-finals"
        RoundName.QUARTER_FINALS -> "Quarter-finals"
        RoundName.LAST_16 -> "Round of 16"
        null -> "Round $round"
    }
}

/** "Knockout · 6 players · race to 3 · handicap by rating" */
fun Tournament.summaryLine(): String = listOfNotNull(
    if (format == TournamentFormat.KNOCKOUT) "Knockout" else "Round robin",
    if (players.size == 1) "1 player" else "${players.size} players",
    if (raceTo == 1) "single games" else "race to $raceTo",
    if (handicap) "handicap by rating" else null
).joinToString(" · ")

/** "Ann beat Bo 3–1", "Ann beat Bo (walkover)", "Ann · bye"; null for a match not decided yet. */
fun TournamentState.resultLine(match: BracketMatch): String? {
    val winner = match.winnerSeed ?: return null
    if (match.status == MatchStatus.BYE) return "${playerName(winner)} · bye"
    if (match.status != MatchStatus.DONE) return null
    val seeds = match.seeds ?: return null
    val side = seeds.indexOf(winner)
    val loser = playerName(seeds[1 - side])
    if (match.isWalkover) return "${playerName(winner)} beat $loser (walkover)"
    val score = match.scores?.let { " ${it[side]}–${it[1 - side]}" } ?: ""
    return "${playerName(winner)} beat $loser$score"
}

/** How the champion won it: "beat Bo 3–1 in the final", "won the final on a walkover", "won 3 of 3 matches". */
fun TournamentState.championHow(): String? {
    val champ = champion ?: return null
    val final = finalMatch
    if (final != null) {
        if (final.isWalkover) return "won the final on a walkover"
        val seeds = final.seeds ?: return null
        val side = seeds.indexOf(champ)
        val other = playerName(seeds[1 - side])
        val score = final.scores?.let { " ${it[side]}–${it[1 - side]}" } ?: ""
        return "beat $other$score in the final"
    }
    val row = table.firstOrNull { it.seed == champ } ?: return null
    return "won ${row.won} of ${if (row.played == 1) "1 match" else "${row.played} matches"}"
}

/** A round-robin table row: "1. Ann · won 3, lost 0 · games 9–3". */
private fun TournamentState.tableLine(place: Int, row: RoundRobinRow): String =
    "$place. ${playerName(row.seed)} · won ${row.won}, lost ${row.lost} · games ${row.gamesFor}–${row.gamesAgainst}"

/**
 * A finished tournament for the group chat: the champion and runner-up up top,
 * then (for a round robin) the table, then every round's results:
 *
 * ```
 * WhoStarts · Friday Cup
 * Knockout · 6 players · race to 3
 * Champion: Ann · beat Bo 3–1 in the final
 * Runner-up: Bo
 * Finished 12 Dec 2026
 *
 * Quarter-finals
 * Ann · bye
 * Cy beat Di 3–2
 * ...
 *
 * Final
 * Ann beat Bo 3–1
 * ```
 *
 * A tournament still being played lists just its results so far.
 */
fun TournamentState.shareText(zone: ZoneId, locale: Locale = Locale.getDefault()): String {
    val lines = mutableListOf("WhoStarts · ${tournament.name}", tournament.summaryLine())
    champion?.let { champ ->
        lines += "Champion: ${playerName(champ)}" + (championHow()?.let { " · $it" } ?: "")
        runnerUpSeed()?.let { lines += "Runner-up: ${playerName(it)}" }
        finishedAt?.let {
            val day = Instant.ofEpochMilli(it).atZone(zone).toLocalDate()
            lines += "Finished " + day.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
        }
    }
    if (tournament.format == TournamentFormat.ROUND_ROBIN && table.any { it.played > 0 }) {
        lines += ""
        lines += "Table"
        table.forEachIndexed { i, row -> lines += tableLine(i + 1, row) }
    }
    rounds.forEachIndexed { r, round ->
        val results = round.mapNotNull { resultLine(it) }
        // A round of nothing but byes says nothing worth sending.
        if (results.isEmpty() || round.all { it.status == MatchStatus.BYE }) return@forEachIndexed
        lines += ""
        lines += roundLabel(r + 1)
        lines += results
    }
    return lines.joinToString("\n")
}

// ---- The year in review ----------------------------------------------------------------------

/**
 * The year in review's Tournaments line: "Friday Cup · won by Ann" for one,
 * "3 tournaments · Ann won 2" (or "Ann and Bo won 1 each") for more, with how
 * TalkBack reads it. Null with none.
 */
fun yearTournamentLine(finishes: List<TournamentFinish>): Pair<String, String>? {
    if (finishes.isEmpty()) return null
    if (finishes.size == 1) {
        val f = finishes[0]
        val value = "${f.name} · won by ${f.champion}"
        return value to "${f.name}, won by ${f.champion}" + (f.runnerUp?.let { ", runner-up $it" } ?: "")
    }
    // Titles per champion, under the spelling of their latest win.
    val byChampion = LinkedHashMap<String, Pair<String, Int>>()
    for (f in finishes.sortedBy { it.finishedAt }) {
        val key = playerKey(f.champion)
        byChampion[key] = f.champion to (byChampion[key]?.second ?: 0) + 1
    }
    val most = byChampion.values.maxOf { it.second }
    val leaders = byChampion.values.filter { it.second == most }.map { it.first }.sortedBy { it.lowercase() }
    val names = when {
        leaders.size == 1 -> leaders[0]
        leaders.size <= 3 -> leaders.dropLast(1).joinToString(", ") + " and " + leaders.last()
        else -> "${leaders.size} players"
    }
    val won = if (leaders.size == 1) "$names won $most" else "$names won $most each"
    val count = "${finishes.size} tournaments"
    return "$count · $won" to "$count, $won"
}
