package com.example.pooltracker

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.max

/*
 * What the screens keep across turning the phone, a large font size, and Android
 * closing the app in the background. Plain Kotlin, so the JVM unit tests cover it.
 */

/**
 * A team being typed into New matchup or Matchup settings, as plain values that can
 * go into the activity's saved state ([TeamDraft] holds the live, editable copy).
 */
data class DraftValues(
    val name: String,
    val players: List<String>,
    val colorArgb: Int,
    val teamId: String
)

/** [drafts] as one string for saved state; [decodeDrafts] reads it back. */
fun encodeDrafts(drafts: List<DraftValues>): String {
    val array = JSONArray()
    drafts.forEach { d ->
        array.put(
            JSONObject()
                .put("name", d.name)
                .put("players", JSONArray().apply { d.players.forEach { put(it) } })
                .put("color", d.colorArgb)
                .put("id", d.teamId)
        )
    }
    return array.toString()
}

/**
 * The drafts saved by [encodeDrafts], in order, blanks and half-typed names kept
 * exactly as they were. Null when [text] isn't a saved list of drafts (the dialog
 * then starts afresh rather than crashing).
 */
fun decodeDrafts(text: String): List<DraftValues>? = try {
    val array = JSONArray(text)
    (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        val players = o.optJSONArray("players") ?: JSONArray()
        DraftValues(
            name = o.optString("name", ""),
            players = (0 until players.length()).map { players.getString(it) },
            colorArgb = o.getInt("color"),
            teamId = o.getString("id")
        )
    }.takeIf { it.isNotEmpty() }
} catch (_: JSONException) {
    null
}

/**
 * The winner tapped on a card but not yet confirmed with "Ann won", or null.
 * [staged] was tapped when the matchup had [stagedAtGames] games; it stays picked
 * through turning the phone, but goes once a result has been saved since (on the
 * card, from the widget, or an Undo) or its team has been removed in settings.
 */
fun stagedWinnerFor(staged: Int?, stagedAtGames: Int, games: Int, teamCount: Int): Int? =
    staged?.takeIf { games == stagedAtGames && it in 1..teamCount }

/** Line height of a team name on the winner tile, in sp (the theme's body text). */
const val WINNER_TILE_LINE_SP = 24f

/**
 * Height of the "who won" tile in dp: 72 (88 for four or more teams), or taller when
 * the phone's font size needs it, so two lines of team name are never cut off, up
 * to Android's largest (200%) font size.
 */
fun winnerTileHeightDp(teamCount: Int, fontScale: Float): Float {
    val base = if (teamCount <= 3) 72f else 88f
    // Two lines of name, the segment's 4dp inset top and bottom, and a little air.
    val twoLines = 2 * WINNER_TILE_LINE_SP * fontScale.coerceAtLeast(1f) + 16f
    return max(base, twoLines)
}

/** What stands between a team name and the edge of its part of the tile: 4dp around the part and 4dp beside the name, and the line between two. */
const val WINNER_NAME_INSET_DP = 18f

/** How much smaller (at least [WORD_FIT_LEAST]) a name has to be for its longest word, [wordPx] wide, to fit in [roomPx]. */
fun wordFit(wordPx: Float, roomPx: Float): Float =
    if (wordPx <= roomPx || wordPx <= 0f) 1f else (roomPx / wordPx * 0.98f).coerceAtLeast(WORD_FIT_LEAST)

const val WORD_FIT_LEAST = 0.5f

/**
 * The tallest a dialog can be, in pixels, on a screen [screenPx] high with bars of [topPx] and [bottomPx]: its window
 * starts under the top bar and is centred in what is left, bottom bar included, so that bar counts on both sides.
 */
fun tallestDialogPx(screenPx: Int, topPx: Int, bottomPx: Int): Int = (screenPx - topPx - 2 * bottomPx).coerceAtLeast(screenPx / 2)

/**
 * How wide (dp) a dialog full of rows is on a phone on its side, or null on any other screen: as
 * wide as its chips and rows want, since height is what is missing there.
 */
fun sideDialogWidthDp(screenWidthDp: Int, screenHeightDp: Int): Int? =
    if (screenHeightDp >= 480 || screenWidthDp < 480) null else (screenWidthDp - 48).coerceAtMost(640)

/**
 * The size in dp of a round badge with a letter or number in it (a rank, a W or L,
 * a winner's initial), [baseDp] at normal text size and growing with the phone's
 * font size (up to 1.7 times), so the letters inside aren't cut off at 200%.
 */
fun badgeSizeDp(baseDp: Float, fontScale: Float): Float = baseDp * fontScale.coerceIn(1f, 1.7f)

/**
 * Whether a chart [widthPx] wide has room for a dot on each of its [points]: at
 * least [minGapPx] between neighbours. History's Momentum chart dots every game
 * of a short history; a long one gets just the line and its latest game.
 */
fun chartShowsEveryDot(points: Int, widthPx: Float, minGapPx: Float): Boolean =
    points <= 1 || widthPx / (points - 1) >= minGapPx

/** How long the "Ann won" bar (Undo, Rematch) stays up: Material's long snackbar, 10 seconds. */
const val RESULT_BAR_MS = 10_000L

/**
 * The "Ann won" bar showing Undo and Rematch for [result] in matchup [matchupId].
 * It went up at [shownAt] (wall-clock ms) for [lifetimeMs] (longer with TalkBack
 * on, as Android recommends), so turning the phone or Android closing the app in
 * the background brings it back for the rest of that time, not a fresh 10 seconds.
 */
data class ResultBar(
    val matchupId: String,
    val result: GameResult,
    val shownAt: Long,
    val lifetimeMs: Long = RESULT_BAR_MS
)

/** [bar] as one string for saved state; [decodeResultBar] reads it back. */
fun encodeResultBar(bar: ResultBar): String =
    JSONObject()
        .put("matchup", bar.matchupId)
        .put("at", bar.result.timestamp)
        .put("winner", bar.result.winnerTeam)
        .apply { bar.result.breakerTeam?.let { put("breaker", it) } }
        .apply { bar.result.how?.let { put("how", it.storageKey) } }
        .apply { bar.result.points?.let { put("points", JSONArray(it)) } }
        .put("shown", bar.shownAt)
        .put("life", bar.lifetimeMs)
        .toString()

/** The bar saved by [encodeResultBar], or null when [text] isn't one (no bar then). */
fun decodeResultBar(text: String?): ResultBar? {
    if (text.isNullOrEmpty()) return null
    return try {
        val o = JSONObject(text)
        ResultBar(
            matchupId = o.getString("matchup"),
            result = GameResult(
                timestamp = o.getLong("at"),
                winnerTeam = o.getInt("winner"),
                breakerTeam = if (o.has("breaker")) o.getInt("breaker") else null,
                how = HowWon.fromStorage(o.optString("how", "")),
                points = o.optJSONArray("points")?.let { a -> (0 until a.length()).map { a.getInt(it) } }
            ),
            shownAt = o.getLong("shown"),
            lifetimeMs = o.optLong("life", RESULT_BAR_MS)
        )
    } catch (_: JSONException) {
        null
    }
}

/**
 * How much longer [bar] should stay up at [now], in ms, or null when it should
 * go: its time is up, its matchup has gone, or its result is no longer that
 * matchup's latest game (undone, fixed in History, deleted, or another result
 * saved since, from the widget say), so Undo can never take back the wrong game.
 * A clock that has gone backwards counts as no time passed.
 */
fun resultBarRemainingMs(bar: ResultBar, matchups: List<Matchup>, now: Long): Long? {
    val matchup = matchups.firstOrNull { it.id == bar.matchupId } ?: return null
    if (matchup.history.lastOrNull() != bar.result) return null
    val elapsed = (now - bar.shownAt).coerceAtLeast(0L)
    val left = bar.lifetimeMs - elapsed
    return left.takeIf { it > 0 }
}
