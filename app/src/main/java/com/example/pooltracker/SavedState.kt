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
