package com.example.pooltracker

import org.json.JSONArray
import org.json.JSONObject

/**
 * A game played for points rather than one 8 or 9 ball: straight pool to 100, one-pocket
 * to 8. Every ball is a point, a foul takes one away (so a score can go below 0), and the
 * first side to its own number wins one ordinary game in the matchup.
 *
 * Only what was tapped is saved. The score, the runs and the winner are worked out from it
 * ([board]), so Undo is just the last tap taken off. Head-to-head matchups only.
 */
data class PointsGame(
    val matchupId: String,
    /** The two sides by [Team.id], so swapping or replacing a team can't hand its points to someone else. */
    val teamIds: List<String>,
    /** What each side needs, in the same order: 100 each, or 100 and 75 for a handicap. */
    val targets: List<Int>,
    val taps: List<PointsTap> = emptyList(),
    /** Once it's won: when the game was saved in the matchup's history, so Undo can take it back out. */
    val savedAt: Long? = null
)

/** [code] is how a tap is saved; [side] is 0 or 1, or null for the end of a turn. */
enum class PointsTap(val code: Char, val side: Int?, val points: Int) {
    BALL_1('a', 0, 1), BALL_2('b', 1, 1), FOUL_1('A', 0, -1), FOUL_2('B', 1, -1), MISS('m', null, 0);

    companion object {
        fun fromCode(code: Char): PointsTap? = entries.firstOrNull { it.code == code }
        fun ball(side: Int): PointsTap = if (side == 0) BALL_1 else BALL_2
        fun foul(side: Int): PointsTap = if (side == 0) FOUL_1 else FOUL_2
    }
}

val POINTS_TARGET_RANGE = 1..500
const val POINTS_TARGET_DEFAULT = 100

/** One-pocket's 8, then the usual lengths of straight pool. */
val POINTS_PICKS = listOf(8, 25, 50, 100, 125, 150)

/** Where a game for points stands, side by side. */
data class PointsBoard(
    val points: List<Int>,
    val targets: List<Int>,
    /** The best run (balls in a row in one turn) of each side. */
    val bestRuns: List<Int>,
    /** Who's on a run now (0 or 1) and how long it is; null once the turn has ended. */
    val runSide: Int?,
    val run: Int,
    /** 0 or 1 once somebody has reached their number. */
    val winner: Int?
) {
    val isOver: Boolean get() = winner != null
    fun needs(side: Int): Int = (targets[side] - points[side]).coerceAtLeast(0)
}

/** The game as it stands after its taps. Anything after the winning ball is ignored. */
fun PointsGame.board(): PointsBoard {
    val points = MutableList(2) { 0 }
    val best = MutableList(2) { 0 }
    var runSide: Int? = null
    var run = 0
    var winner: Int? = null
    for (tap in taps) {
        val side = tap.side
        if (side != null) points[side] += tap.points
        if (side != null && tap.points > 0) {
            // A ball for the other side means the turn changed, tapped or not.
            run = if (runSide == side) run + 1 else 1
            runSide = side
            best[side] = maxOf(best[side], run)
            if (points[side] >= targets[side]) { winner = side; break }
        } else {
            // A miss or a foul ends the turn, whoever it was marked for.
            runSide = null
            run = 0
        }
    }
    return PointsBoard(points.toList(), targets, best.toList(), runSide, run, winner)
}

/** The game with one more [tap]; unchanged once it's won, and a miss with no run on is nothing to note. */
fun PointsGame.after(tap: PointsTap): PointsGame {
    val now = board()
    return if (now.isOver || (tap == PointsTap.MISS && now.runSide == null)) this else copy(taps = taps + tap)
}

/** The same two to the same numbers again. */
fun PointsGame.again(): PointsGame = copy(taps = emptyList(), savedAt = null)

/** A new game in [matchup], or null when it isn't head-to-head or a number is out of range. */
fun newPointsGame(matchup: Matchup, targets: List<Int>): PointsGame? =
    if (!matchup.isHeadToHead || targets.size != 2 || targets.any { it !in POINTS_TARGET_RANGE }) null
    else PointsGame(matchup.id, matchup.teams.map { it.id }, targets)

/** The game being counted (or just won) in [matchup], if its two sides are still the ones who started it. */
fun List<PointsGame>.forMatchup(matchup: Matchup): PointsGame? =
    firstOrNull { it.matchupId == matchup.id && it.teamIds == matchup.teams.map { t -> t.id } }

/** Games kept at once: one a matchup, the latest played last. */
const val POINTS_GAMES_KEPT = 20

/** This list with [game] in place of its matchup's last one. */
fun List<PointsGame>.with(game: PointsGame): List<PointsGame> =
    (filterNot { it.matchupId == game.matchupId } + game).takeLast(POINTS_GAMES_KEPT)

/**
 * The finished game saved in [matchup] as a win at [now], points and all. Null while it's
 * still going, or when it's already saved.
 */
fun PointsGame.saved(matchup: Matchup, now: Long): Pair<PointsGame, Matchup>? {
    val board = board()
    val winner = board.winner ?: return null
    if (savedAt != null || listOf(this).forMatchup(matchup) == null) return null
    val (updated, result) = matchup.withResultRecorded(winner + 1, now) ?: return null
    val withPoints = result.copy(points = board.points)
    return copy(savedAt = now) to updated.copy(history = updated.history.map { if (it === result) withPoints else it }.toMutableList())
}

/** The last tap taken back, and [matchup] without the win if it had been saved (null when it doesn't change). */
fun PointsGame.undone(matchup: Matchup): Pair<PointsGame, Matchup?> {
    val before = copy(taps = taps.dropLast(1), savedAt = null)
    val result = savedAt?.let { at -> matchup.history.lastOrNull { it.timestamp == at && it.points != null } } ?: return before to null
    return before to matchup.withoutResult(result)
}

/** "to 100", or "to 100/75" with a handicap. */
fun PointsGame.lengthLabel(): String = if (targets[0] == targets[1]) "${targets[0]}" else targets.joinToString("/")

/** "Ann on a run of 7", "Ann won 100–64", "Ann needs 1 more", or how to start. */
fun Matchup.pointsStatus(game: PointsGame, board: PointsBoard = game.board()): String {
    val winner = board.winner
    val runSide = board.runSide
    return when {
        winner != null -> "${teamName(winner + 1)} won ${pointsLabel(winner + 1, board.points)}"
        game.taps.isEmpty() -> "Tap a side for every ball they pot"
        runSide != null && board.run >= 2 -> "${teamName(runSide + 1)} on a run of ${board.run}"
        runSide != null -> "${teamName(runSide + 1)} at the table"
        else -> "End of the turn"
    }
}

/** What TalkBack reads for a side: "Ann, 64 points of 100, on a run of 7, best run 14". */
fun Matchup.pointsDescription(side: Int, board: PointsBoard): String = listOfNotNull(
    teamName(side + 1),
    (if (board.points[side] == 1) "1 point" else "${board.points[side]} points") + " of ${board.targets[side]}",
    "won".takeIf { board.winner == side },
    "on a run of ${board.run}".takeIf { board.runSide == side && board.run >= 2 },
    "best run ${board.bestRuns[side]}".takeIf { board.bestRuns[side] >= 2 }
).joinToString(", ")

/** The winner's points first: "100–64" (a score below 0 reads "8–(−2)"). */
fun pointsLabel(winnerTeam: Int, points: List<Int>): String =
    (listOf(points[winnerTeam - 1]) + points.filterIndexed { i, _ -> i != winnerTeam - 1 })
        .joinToString("–") { if (it < 0) "(−${-it})" else "$it" }

/** "100–64" for a game that was played for points, or null. */
fun GameResult.pointsLine(): String? = points?.takeIf { winnerTeam in 1..it.size }?.let { pointsLabel(winnerTeam, it) }

/** Points after the teams moved: [remap] gives a team's new place (1-based), or null when it's gone. Null unless everyone's still there. */
fun remappedPoints(points: List<Int>?, newCount: Int, remap: (Int) -> Int?): List<Int>? {
    if (points == null || points.size != newCount) return null
    val moved = arrayOfNulls<Int>(newCount)
    points.forEachIndexed { i, p -> (remap(i + 1) ?: return null).let { if (it in 1..newCount) moved[it - 1] = p } }
    return if (moved.any { it == null }) null else moved.map { it!! }
}

fun encodePoints(games: List<PointsGame>): String = JSONArray().apply {
    games.forEach { g ->
        put(
            JSONObject()
                .put("matchupId", g.matchupId)
                .put("teams", JSONArray(g.teamIds))
                .put("targets", JSONArray(g.targets))
                .put("taps", g.taps.map { it.code }.joinToString(""))
                .apply { if (g.savedAt != null) put("savedAt", g.savedAt) }
        )
    }
}.toString()

/** The saved games; one that doesn't make sense is left out, the rest are kept. */
fun decodePoints(json: String?): List<PointsGame> {
    if (json.isNullOrEmpty()) return emptyList()
    val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        runCatching {
            val o = arr.getJSONObject(i)
            val ids = o.getJSONArray("teams").let { a -> (0 until a.length()).map { a.getString(it) } }
            val targets = o.getJSONArray("targets").let { a -> (0 until a.length()).map { a.getInt(it) } }
            require(ids.size == 2 && ids[0] != ids[1] && targets.size == 2 && targets.all { it in POINTS_TARGET_RANGE })
            PointsGame(
                matchupId = o.getString("matchupId"),
                teamIds = ids,
                targets = targets,
                taps = o.optString("taps", "").map { requireNotNull(PointsTap.fromCode(it)) },
                savedAt = if (o.has("savedAt")) o.getLong("savedAt") else null
            )
        }.getOrNull()
    }
}
