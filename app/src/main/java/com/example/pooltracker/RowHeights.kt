package com.example.pooltracker

/**
 * One height per kind of list row, whatever the text in it: a long name or a
 * row with an extra line no longer makes one row taller than its neighbours.
 * Each row is a fixed amount of padding, bars and spacing in dp plus a fixed set
 * of single-line text slots (their line heights in sp), and every text slot is
 * one line with an ellipsis, so the text never pushes the row taller. The sp
 * part grows with the phone's font size (up to 200%), so big text still fits;
 * it's the same for every row of the list either way. Only on a [Tight] screen the
 * words wrap instead, and each row is as tall as its own.
 *
 * The views ([RowSpec.height] in KeyboardViews.kt) turn sp into dp with the screen's
 * own density, and set each slot's text to the same line height as listed here.
 */
data class RowSpec(
    /** Padding, spacers and bars, in dp. */
    val fixedDp: Float,
    /** One entry per text line, its line height in sp. */
    val linesSp: List<Float>,
    /** Never shorter than this (48dp for a tappable row). */
    val minDp: Float = 0f
) {
    /** The row's height in dp, given how the screen turns sp into dp. */
    fun heightDp(spToDp: (Float) -> Float): Float =
        maxOf(minDp, fixedDp + linesSp.sumOf { spToDp(it).toDouble() }.toFloat())

    /** The row's height in dp at a linear font scale (1.0 = default text size, 2.0 = 200%). */
    fun heightDp(fontScale: Float): Float = heightDp { it * fontScale }
}

/** Line heights (sp) for the text sizes the rows use. */
object LineSp {
    const val NAME = 20f      // 14-15sp names and titles
    const val BODY = 18f      // 13sp lines
    const val DETAIL = 16f    // 11-12sp detail lines
    const val TITLE = 24f     // 16sp titleMedium
    const val BUTTON = 20f    // a TextButton's label
}

/** A screen with little room for words: a small phone, bigger letters, or a bigger display size (Android's settings). */
object Tight {
    /**
     * Under this many dp for letters of normal size, names and details in a row wrap and the row is as tall as they
     * need: one line of it only held "Off the …" and "1 matc…".
     */
    const val DP = 370f
    fun isTight(widthDp: Float, fontScale: Float): Boolean = widthDp / maxOf(fontScale, 0.5f) < DP
    /** How many lines a text may take that has [normal] on a roomy screen. */
    fun lines(normal: Int, tight: Boolean): Int = if (tight) Int.MAX_VALUE else normal
}

/** A little room so a font's own padding never clips a fixed row. */
private const val SLACK_DP = 4f

/** The fixed row of each list in the app. */
object RowSpecs {
    /**
     * A leaderboard row: the name and win rate, the record, [detailLines] lines
     * for rating, races and tournaments, and the win-rate bar. [detailLines] is
     * the most any row in the list has ([leaderboardDetailLines]), so a player
     * with fewer gets blank space rather than a shorter row.
     */
    fun leaderboard(detailLines: Int): RowSpec = RowSpec(
        fixedDp = 12f + 8f + SLACK_DP, // 6dp padding top and bottom, the bar and its spacer
        linesSp = listOf(LineSp.NAME, LineSp.DETAIL) + List(detailLines.coerceAtLeast(0)) { LineSp.DETAIL },
        minDp = 48f
    )

    /** History's "Full history": one game a row ("12 Dec, 21:04 · Ann won · Bo broke"). */
    val FULL_HISTORY = RowSpec(fixedDp = 8f + SLACK_DP, linesSp = listOf(LineSp.BODY), minDp = 48f)

    /** An archived matchup: its title, "40 games · last played 3 Mar 2026", then History and Restore. */
    val ARCHIVE = RowSpec(
        fixedDp = 12f + 16f + 4f + SLACK_DP, // card padding, the buttons' padding and 40dp minimum
        linesSp = listOf(LineSp.NAME, LineSp.DETAIL, LineSp.BUTTON),
        minDp = 48f + 40f
    )

    /** A tournament in the list: its name, where it stands, and its format. */
    val TOURNAMENT_LIST = RowSpec(
        fixedDp = 16f + SLACK_DP,
        linesSp = listOf(LineSp.NAME, LineSp.BODY, LineSp.DETAIL),
        minDp = 48f
    )

    /** A player card's opponent or partner: "vs Bo" and "4–2", then the split bar. */
    val PLAYER_RECORD = RowSpec(fixedDp = 10f + 4f + 5f + SLACK_DP, linesSp = listOf(LineSp.NAME), minDp = 48f)

    /** A rivalry's record line ("One on one", "9–5") and its split bar. */
    val RIVALRY_RECORD = RowSpec(fixedDp = 10f + 4f + 5f + SLACK_DP, linesSp = listOf(LineSp.NAME))

    /** A player to tick on New tournament: the checkbox, the name and their rating. */
    val TOURNAMENT_PICK = RowSpec(fixedDp = 8f + SLACK_DP, linesSp = listOf(LineSp.NAME), minDp = 48f)

    /**
     * A badge in a player's achievements: its medal beside the name, what it takes
     * and when it was earned (or how far along), then a progress bar.
     */
    val BADGE = RowSpec(
        fixedDp = 16f + 4f + 4f + SLACK_DP, // 8dp padding top and bottom, the bar and its spacer
        linesSp = listOf(LineSp.NAME, LineSp.DETAIL),
        minDp = 56f // the 40dp medal and its padding
    )

    /** A player in the trophy room: their name and badge count, their latest badge, and a progress bar. */
    val BADGE_PLAYER = RowSpec(
        fixedDp = 16f + 4f + 4f + SLACK_DP,
        linesSp = listOf(LineSp.NAME, LineSp.DETAIL),
        minDp = 56f
    )

    /** One of the trophy room's latest unlocks: "Ann · Hat trick" and the date. */
    val BADGE_UNLOCK = RowSpec(
        fixedDp = 12f + SLACK_DP,
        linesSp = listOf(LineSp.NAME, LineSp.DETAIL),
        minDp = 48f
    )

    /** A player on the game night's standings: place, name and record, what they're on, and the win bar. */
    val NIGHT_STANDING = RowSpec(
        fixedDp = 12f + 8f + SLACK_DP, // 6dp padding top and bottom, the bar and its spacer
        linesSp = listOf(LineSp.NAME, LineSp.DETAIL),
        minDp = 48f
    )

    /**
     * A table on the game night's screen: "Ann vs Bo" and tonight's score, who
     * breaks next, with a 48dp button to its scoreboard beside them, then a 48dp
     * "Ann won" button for each team. The heading never gets lower than its button.
     */
    val NIGHT_TABLE = RowSpec(
        fixedDp = 24f + 8f + 48f + SLACK_DP, // 12dp padding top and bottom, the spacer, the buttons
        linesSp = listOf(LineSp.NAME, LineSp.DETAIL),
        minDp = 24f + 48f + 48f
    )

    /** A player to tick when starting a game night (or changing who's playing). */
    val NIGHT_PICK = RowSpec(fixedDp = 8f + SLACK_DP, linesSp = listOf(LineSp.NAME), minDp = 48f)

    /** A past game night: when it was, and its games and MVP. */
    val NIGHT_PAST = RowSpec(fixedDp = 16f + SLACK_DP, linesSp = listOf(LineSp.NAME, LineSp.DETAIL), minDp = 48f)

    /** A matchup to pin on the widget's "Widget shows" screen: its title and its record. */
    val WIDGET_CHOICE = RowSpec(
        fixedDp = 16f + 2f + SLACK_DP,
        linesSp = listOf(LineSp.TITLE, LineSp.DETAIL),
        minDp = 64f
    )
}

/**
 * How many detail lines a leaderboard's rows get: the most any one row needs,
 * from each row's count of rating, races and tournaments lines. Every row of
 * the list is then the same height.
 */
fun leaderboardDetailLines(perRow: List<Int>): Int = perRow.maxOrNull()?.coerceAtLeast(0) ?: 0

/** The detail lines one leaderboard row would show: rating, races, tournaments. */
fun PlayerStanding.leaderboardDetailCount(hasRating: Boolean, tournamentsEntered: Int): Int =
    listOf(hasRating && games > 0, raceLabel() != null, tournamentsEntered > 0).count { it }
