package com.example.pooltracker

import org.json.JSONArray
import org.json.JSONObject

/**
 * Winner stays on: one table and a line of people waiting for it. Two play, the
 * loser goes to the back of the line and the next one up takes their place.
 *
 * Only what people decided is saved: the starting order, the house rules and
 * anyone joining, leaving or letting others go first. Who's on the table is worked
 * out from the games themselves ([line]), so Undo, a game fixed in History, or one
 * saved on a card or the widget all put the line right by themselves.
 */
data class WinnerStays(
    val startedAt: Long,
    /** The order they put their names down in; the first two start. */
    val order: List<String>,
    /** Wins in a row before the winner has to give up the table too, or null for no limit. */
    val maxRun: Int? = null,
    /** The house break: the winner's (false) or the challenger's (true). */
    val challengerBreaks: Boolean = false,
    val moves: List<LineMove> = emptyList(),
    /** When each game logged from the line was played, so a game is known to be the line's even after an earlier one is fixed. */
    val logged: Set<Long> = emptySet()
)

enum class LineMoveKind {
    /** Goes to the back of the line. */
    JOIN,

    /** Gone home (or sitting out until they join again). */
    LEAVE,

    /** Waiting: lets the one behind go first. On the table: back of the line, and the next one takes over. */
    SKIP;

    val storageKey: String get() = name.lowercase()

    companion object {
        fun fromStorage(key: String?): LineMoveKind? = entries.firstOrNull { it.storageKey == key }
    }
}

data class LineMove(val at: Long, val kind: LineMoveKind, val player: String)

/** The limits offered when it's set up; null is no limit. */
val STAY_LIMITS: List<Int?> = listOf(null, 3, 5)

/** A line needs somebody waiting, or it's just two people playing. */
const val WINNER_STAYS_MIN_PLAYERS = 3

/**
 * The table now. [seats] are its two sides: whoever stays on keeps their side, so
 * their button never moves. [holder] is who won the last game and stayed ([run]
 * wins in a row), null before the first game or when the table has just changed hands.
 */
data class TableLine(
    val seats: List<String?>,
    val waiting: List<String>,
    val holder: String?,
    val run: Int,
    /** The longest anyone has held the table since the line began, and who got there first; 0 before a win. */
    val longest: Int,
    val longestBy: String?,
    private val challengerBreaks: Boolean = false
) {
    /** Both sides taken, so there's a game to log. */
    val pair: Pair<String, String>? get() = seats[0]?.let { a -> seats[1]?.let { b -> a to b } }

    /** Which side breaks (0 or 1), or null when nobody holds the table yet. */
    val breaker: Int?
        get() {
            if (pair == null || holder == null) return null
            val held = seats.indexOfFirst { it != null && playerKey(it) == playerKey(holder) }
            return if (challengerBreaks) 1 - held else held
        }
}

/** The two players of a plain one-on-one matchup, as [playerKey]s in team order; null for doubles, three-ways and so on. */
internal fun Matchup.oneOnOneKeys(): Pair<String, String>? {
    if (!isHeadToHead) return null
    val sides = teams.map { t -> t.players.map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(t.displayName().trim()) } }
    if (sides.any { it.size != 1 }) return null
    val (a, b) = sides.map { playerKey(it[0]) }
    return if (a == b) null else a to b
}

/**
 * Everything since the line began, played through in order. A one-on-one game between the two
 * on the table moves it on; so does any game logged from the line, even when an earlier
 * fix means the line would have had someone else up (those two did play). Other games
 * (a second table, doubles) leave it alone.
 */
fun WinnerStays.line(matchups: List<Matchup>, until: Long = Long.MAX_VALUE): TableLine {
    class Step(val at: Long, val move: LineMove?, val won: String = "", val lost: String = "")

    val steps = moves.filter { it.at in startedAt..until }.map { Step(it.at, it) }.toMutableList()
    for (m in matchups) {
        val (a, b) = m.oneOnOneKeys() ?: continue
        for (r in m.history) if (r.timestamp in startedAt..until) {
            steps += if (r.winnerTeam == 1) Step(r.timestamp, null, a, b) else Step(r.timestamp, null, b, a)
        }
    }
    steps.sortBy { it.at }

    val names = HashMap<String, String>()
    val seats = arrayOfNulls<String>(2)
    val waiting = ArrayList<String>()
    var holder: String? = null
    var run = 0
    var longest = 0
    var longestBy: String? = null

    fun fill() {
        for (i in seats.indices) if (seats[i] == null && waiting.isNotEmpty()) seats[i] = waiting.removeAt(0)
    }
    fun clearHolder() { holder = null; run = 0 }
    for (p in nightRoster(order)) {
        names[playerKey(p)] = p
        waiting += playerKey(p)
    }
    fill()

    for (s in steps) {
        val move = s.move
        if (move != null) {
            val key = playerKey(move.player)
            val seat = seats.indexOf(key)
            val spot = waiting.indexOf(key)
            when (move.kind) {
                LineMoveKind.JOIN -> if (seat == -1 && spot == -1) {
                    names.getOrPut(key) { cleanPlayerName(move.player) }
                    waiting += key
                }
                LineMoveKind.LEAVE -> {
                    waiting.remove(key)
                    if (seat != -1) { seats[seat] = null; if (holder == key) clearHolder() }
                }
                LineMoveKind.SKIP -> when {
                    seat != -1 && waiting.isNotEmpty() -> {
                        seats[seat] = waiting.removeAt(0)
                        waiting += key
                        if (holder == key) clearHolder()
                    }
                    spot != -1 && spot < waiting.lastIndex -> {
                        waiting[spot] = waiting[spot + 1]
                        waiting[spot + 1] = key
                    }
                }
            }
            fill()
            continue
        }

        if (setOf(seats[0], seats[1]) != setOf<String?>(s.won, s.lost)) {
            val here = { k: String -> k in seats || k in waiting }
            if (s.at !in logged || !here(s.won) || !here(s.lost)) continue
            // These two played: they take the table, and whoever was up goes back to the front of the line.
            val bumped = seats.filterNotNull().filter { it != s.won && it != s.lost }
            waiting.removeAll(setOf(s.won, s.lost))
            waiting.addAll(0, bumped)
            if (seats[0] != s.won && seats[1] != s.lost) { seats[0] = s.lost; seats[1] = s.won } else { seats[0] = s.won; seats[1] = s.lost }
            if (holder != s.won && holder != s.lost) clearHolder()
        }

        run = if (holder == s.won) run + 1 else 1
        holder = s.won
        if (run > longest) { longest = run; longestBy = s.won }
        val lostSeat = seats.indexOf(s.lost)
        if (maxRun != null && run >= maxRun && waiting.isNotEmpty()) {
            // Won enough: they give up the table too, waiting ahead of whoever they just beat.
            // With only one other player there, the one they beat has to stay for a game.
            if (waiting.size >= 2) {
                seats[0] = null
                seats[1] = null
                fill()
                waiting += s.won
                waiting += s.lost
            } else {
                seats[1 - lostSeat] = waiting.removeAt(0)
                waiting += s.won
            }
            clearHolder()
        } else if (waiting.isNotEmpty()) {
            seats[lostSeat] = waiting.removeAt(0)
            waiting += s.lost
        }
    }

    fun name(key: String?) = key?.let { names[it] ?: it }
    return TableLine(seats.map { name(it) }, waiting.map { name(it)!! }, name(holder), run, longest, name(longestBy), challengerBreaks)
}

/** Who's up against whoever holds the table; null when nobody holds it (two new players are up). */
fun TableLine.challenger(): String? =
    if (holder == null || pair == null) null else seats.firstOrNull { it != null && playerKey(it) != playerKey(holder) }

/**
 * What the bar says after a game on the line: "Ann won · break and run · 3 in a row · Cy is up".
 * The run is the one on this table ([line], after the game), the same as on Ann's button;
 * her run against Bo alone would be another number.
 */
fun Matchup.lineMessage(line: TableLine): String {
    val winner = lastWinner ?: return resultMessage()
    val race = latestRaceCallout()
    val up = line.challenger()?.let { "$it is up" } ?: line.pair?.let { (a, b) -> "$a and $b are up" }
    return listOfNotNull(
        if (race?.decided == true) race.text else "${teamName(winner)} won",
        latestHowLine(),
        race?.takeIf { !it.decided }?.text,
        "${line.run} in a row".takeIf { line.holder != null && line.run >= 2 },
        up
    ).joinToString(" · ")
}

/** Under a player's name on the table: "3 in a row · breaks", "Stays on", "Challenger · breaks". Empty before the first game. */
fun TableLine.seatLabel(seat: Int): String {
    val who = seats[seat] ?: return ""
    val held = holder?.let { playerKey(it) == playerKey(who) }
    return listOfNotNull(
        when {
            held == null -> null
            !held -> "Challenger"
            run >= 2 -> "$run in a row"
            else -> "Stays on"
        },
        "breaks".takeIf { breaker == seat }
    ).joinToString(" · ")
}

/** "Ann vs Bo · next up Cy", for the home screen's card. Null while the table is short of players. */
fun TableLine.summary(): String? = pair?.let { (a, b) -> "$a vs $b" + (waiting.firstOrNull()?.let { " · next up $it" } ?: "") }

/** The line, for the group chat. */
fun TableLine.shareLines(): List<String> = listOfNotNull(
    pair?.let { (a, b) -> "On the table: $a vs $b" },
    waiting.takeIf { it.isNotEmpty() }?.let { "Next: " + it.joinToString(", ") },
    longestLine()?.let { "Held the table longest: $it" }
)

/** "Ann · 4 in a row", once someone has held the table for two games. */
fun TableLine.longestLine(): String? = longestBy?.takeIf { longest >= 2 }?.let { "$it · $longest in a row" }

/** The night's line with a move added. */
internal fun WinnerStays.with(at: Long, kind: LineMoveKind, player: String): WinnerStays =
    copy(moves = moves + LineMove(maxOf(at, startedAt), kind, player))

/** The line after the night's list changes from [before] to [after]: new names join the back, dropped ones leave. */
internal fun WinnerStays.withRoster(before: List<String>, after: List<String>, at: Long): WinnerStays {
    val was = before.map { playerKey(it) }.toSet()
    val now = after.map { playerKey(it) }.toSet()
    var out = this
    for (p in before) if (playerKey(p) !in now) out = out.with(at, LineMoveKind.LEAVE, p)
    for (p in after) if (playerKey(p) !in was) out = out.with(at, LineMoveKind.JOIN, p)
    return out
}

/** [key]'s name changed to [clean] everywhere in the line. */
internal fun WinnerStays.renamed(key: String, clean: String): WinnerStays = copy(
    order = nightRoster(order.map { if (playerKey(it) == key) clean else it }),
    moves = moves.map { if (playerKey(it.player) == key) it.copy(player = clean) else it }
)

internal fun WinnerStays.toJson(): JSONObject = JSONObject()
    .put("startedAt", startedAt)
    .put("order", JSONArray(order))
    .put("challengerBreaks", challengerBreaks)
    .put("moves", JSONArray().apply { moves.forEach { put(JSONObject().put("at", it.at).put("kind", it.kind.storageKey).put("player", it.player)) } })
    .put("logged", JSONArray(logged.toList()))
    .apply { if (maxRun != null) put("maxRun", maxRun) }

/** A saved line, or null when it doesn't make sense (the night goes on without it). */
internal fun winnerStaysFrom(obj: JSONObject?): WinnerStays? {
    if (obj == null || !obj.has("startedAt")) return null
    val order = obj.optJSONArray("order")?.let { a -> nightRoster((0 until a.length()).map { a.optString(it, "") }) } ?: return null
    if (order.size < GAME_NIGHT_MIN_PLAYERS) return null
    val moves = obj.optJSONArray("moves") ?: JSONArray()
    val logged = obj.optJSONArray("logged") ?: JSONArray()
    return WinnerStays(
        startedAt = obj.optLong("startedAt", -1L).takeIf { it >= 0 } ?: return null,
        order = order,
        maxRun = obj.optInt("maxRun", 0).takeIf { it >= 2 },
        challengerBreaks = obj.optBoolean("challengerBreaks", false),
        moves = (0 until moves.length()).mapNotNull { i ->
            val o = moves.optJSONObject(i) ?: return@mapNotNull null
            val kind = LineMoveKind.fromStorage(o.optString("kind", "")) ?: return@mapNotNull null
            LineMove(o.optLong("at", 0L), kind, o.optString("player", "").ifBlank { return@mapNotNull null })
        },
        logged = (0 until logged.length()).map { logged.optLong(it) }.toSet()
    )
}
