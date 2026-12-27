package com.example.pooltracker

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Killer: everyone starts with a few lives and takes one shot in turn. Pot a ball
 * and you're safe, miss (or foul) and a life goes, pot the black and you gain one
 * (a house rule, [blackGives]). The last one with a life left wins.
 *
 * Only the shots are saved. Whose turn it is, the lives and the winner are worked
 * out from them ([board]), so Undo is just the last shot taken off.
 */
data class KillerGame(
    /** The order they shoot in. */
    val players: List<String>,
    val lives: Int = KILLER_LIVES_DEFAULT,
    val blackGives: Boolean = true,
    val shots: List<KillerShot> = emptyList(),
    /** Once it's won: the game saved in [matchupId]'s history at [savedAt], so Undo can take it back out. */
    val matchupId: String? = null,
    val savedAt: Long? = null,
    /** Whether that matchup was made for this game, so Undo takes it away again too. */
    val madeMatchup: Boolean = false
)

/** [code] is how a shot is saved. */
enum class KillerShot(val code: Char) {
    POTTED('p'), MISSED('m'), BLACK('b');

    companion object {
        fun fromCode(code: Char): KillerShot? = entries.firstOrNull { it.code == code }
    }
}

const val KILLER_LIVES_DEFAULT = 3
val KILLER_LIVES = listOf(1, 3, 5)
const val KILLER_MIN_PLAYERS = 3

/** Where a game of Killer stands: everyone's lives in shooting order, and who's at the table (an index). */
data class KillerBoard(
    val players: List<String>,
    val lives: List<Int>,
    /** Whose shot it is, or who won once [isOver]. */
    val turn: Int,
    /** Out first to out last. */
    val out: List<Int>,
    /** Who took the last shot and what it was, or null before the first. */
    val last: Pair<Int, KillerShot>?
) {
    val left: Int get() = lives.count { it > 0 }
    val isOver: Boolean get() = left == 1
    val winner: String? get() = if (isOver) players[turn] else null

    /** Who shoots after this one, if nobody goes out; null once it's over. */
    val next: Int? get() = if (isOver) null else nextAlive(lives, turn)
}

/** The next player round the table after [from] with a life left. */
private fun nextAlive(lives: List<Int>, from: Int): Int =
    (1..lives.size).map { (from + it) % lives.size }.first { lives[it] > 0 }

/** The game as it stands after its shots. Anything after the winning shot is ignored. */
fun KillerGame.board(): KillerBoard {
    val left = MutableList(players.size) { lives }
    val out = mutableListOf<Int>()
    var turn = 0
    var last: Pair<Int, KillerShot>? = null
    for (shot in shots) {
        if (left.count { it > 0 } == 1) break
        when (shot) {
            KillerShot.POTTED -> Unit
            KillerShot.BLACK -> if (blackGives) left[turn]++
            KillerShot.MISSED -> if (--left[turn] == 0) out += turn
        }
        last = turn to shot
        turn = nextAlive(left, turn)
    }
    return KillerBoard(players, left.toList(), turn, out.toList(), last)
}

/** The game with one more [shot], unchanged once it's won. */
fun KillerGame.after(shot: KillerShot): KillerGame = if (board().isOver) this else copy(shots = shots + shot)

/** The same players again: the one after last game's first shooter goes first, so everyone gets a turn at breaking. */
fun KillerGame.again(): KillerGame = copy(players = players.drop(1) + players.take(1), shots = emptyList(), matchupId = null, savedAt = null, madeMatchup = false)

/** A second tap this soon after a shot is a bounce, not the next player's shot. */
const val KILLER_TAP_GUARD_MS = 700L

fun killerTakesTap(lastAt: Long?, now: Long): Boolean = lastAt == null || now - lastAt >= KILLER_TAP_GUARD_MS || now < lastAt

/** What the last shot did: "Ann missed · 2 lives left", "Bo is out · 3 left in", "Cy potted the black · 4 lives". */
fun KillerBoard.lastLine(): String? {
    val (who, shot) = last ?: return null
    val name = players[who]
    val n = lives[who]
    val livesNow = if (n == 1) "1 life" else "$n lives"
    return when (shot) {
        KillerShot.POTTED -> "$name potted · still $livesNow"
        KillerShot.BLACK -> "$name potted the black · $livesNow"
        KillerShot.MISSED -> when {
            n > 0 -> "$name missed · $livesNow left"
            isOver -> "$name is out"
            else -> "$name is out · $left left in"
        }
    }
}

/** Everyone from the winner down, as they finished: 1st, then the last one out, and so on. */
fun KillerBoard.finishOrder(): List<String> = (listOf(turn) + out.asReversed()).map { players[it] }

/**
 * Where a game of Killer between [players] is kept: the matchup with exactly them, each
 * a side of their own, or a new one. A new one goes straight in the archive, so the home
 * screen doesn't fill up; its games count for everything all the same.
 */
fun killerMatchup(matchups: List<Matchup>, players: List<String>, newId: () -> String = { UUID.randomUUID().toString() }): Matchup {
    val keys = players.map { playerKey(it) }.toSet()
    return matchups.filter { m -> m.teamCount == players.size && m.soloKeys()?.toSet() == keys }
        .maxByOrNull { m -> m.history.maxOfOrNull { it.timestamp } ?: Long.MIN_VALUE }
        ?: Matchup(id = newId(), teams = players.map { Team(players = listOf(cleanPlayerName(it))) }, archived = true)
}

/** The one player on each side, or null when a side is a pair. */
private fun Matchup.soloKeys(): List<String>? = teams.map { t ->
    val names = t.players.map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(t.displayName().trim()) }
    playerKey(names.singleOrNull() ?: return null)
}

/**
 * The finished game saved as a win at [now] for whoever's left, and the matchup it went
 * into. Null while it's still going, or when it's already saved. Whoever shot first broke.
 */
fun KillerGame.saved(matchups: List<Matchup>, now: Long, newId: () -> String = { UUID.randomUUID().toString() }): Pair<KillerGame, Matchup>? {
    val winner = board().winner ?: return null
    if (savedAt != null) return null
    val m = killerMatchup(matchups, players, newId)
    fun side(player: String) = m.soloKeys()!!.indexOf(playerKey(player)) + 1
    val (updated, result) = m.withResultRecorded(side(winner), now, side(players[0])) ?: return null
    return copy(matchupId = m.id, savedAt = result.timestamp, madeMatchup = matchups.none { it.id == m.id }) to updated
}

/**
 * The last shot taken back, and [matchups] without the win if it had been saved
 * (null when they don't change).
 */
fun KillerGame.undone(matchups: List<Matchup>): Pair<KillerGame, List<Matchup>?> {
    val before = copy(shots = shots.dropLast(1), matchupId = null, savedAt = null, madeMatchup = false)
    val result = savedResult(matchups) ?: return before to null
    return before to matchups.mapNotNull { m ->
        if (m.id != matchupId) m
        else m.withoutResult(result).takeUnless { madeMatchup && it.history.isEmpty() }
    }
}

/** The same game after a player was renamed (kept as it was if that name is already playing). */
fun KillerGame.renamed(fromKey: String, to: String): KillerGame {
    if (players.none { playerKey(it) == fromKey }) return this
    val names = players.map { if (playerKey(it) == fromKey) to else it }
    return if (names.distinctBy { playerKey(it) }.size == names.size) copy(players = names) else this
}

/** The saved win in [matchups] this game stands for, if it's still there. */
fun KillerGame.savedResult(matchups: List<Matchup>): GameResult? =
    matchups.firstOrNull { it.id == matchupId }?.history?.lastOrNull { it.timestamp == savedAt }

fun KillerGame.encode(): String = JSONObject()
    .put("players", JSONArray(players))
    .put("lives", lives)
    .put("blackGives", blackGives)
    .put("shots", shots.map { it.code }.joinToString(""))
    .apply {
        if (matchupId != null) put("matchupId", matchupId)
        if (savedAt != null) put("savedAt", savedAt)
        if (madeMatchup) put("madeMatchup", true)
    }
    .toString()

/** A saved game, or null when it doesn't make sense: it's one game in progress, not worth guessing at. */
fun decodeKiller(json: String?): KillerGame? = runCatching {
    val obj = JSONObject(json ?: return null)
    val names = obj.getJSONArray("players").let { a -> (0 until a.length()).map { cleanPlayerName(a.getString(it)) } }
    val lives = obj.getInt("lives")
    if (names.any { it.isEmpty() } || names.distinctBy { playerKey(it) }.size != names.size) return null
    if (names.size !in KILLER_MIN_PLAYERS..MAX_TEAMS || lives !in KILLER_LIVES) return null
    KillerGame(
        players = names,
        lives = lives,
        blackGives = obj.optBoolean("blackGives", true),
        shots = obj.optString("shots", "").map { KillerShot.fromCode(it) ?: return null },
        matchupId = obj.optString("matchupId", "").ifEmpty { null },
        savedAt = if (obj.has("savedAt")) obj.getLong("savedAt") else null,
        madeMatchup = obj.optBoolean("madeMatchup", false)
    )
}.getOrNull()
