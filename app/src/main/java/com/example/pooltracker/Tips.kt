package com.example.pooltracker

/**
 * Getting-started tips: one small card at a time at the top of the home screen,
 * each teaching something a new player wouldn't find on their own. A tip goes
 * away by itself once you've done what it suggests, or when you tap "Got it";
 * "Hide tips" puts them all away for good.
 */
enum class Tip(
    /** How a dismissed tip is saved; stable even if the enum is renamed. */
    val key: String,
    val title: String,
    val body: String
) {
    RECORD(
        "record",
        "Tap who won",
        "When a game ends, tap the winner's side of the card, then confirm. Slipped? Undo is on the bar that pops up."
    ),
    BREAK(
        "break",
        "Who breaks next",
        "The pill on each card says who breaks. Tap the house rule beside it to switch between winner breaks, loser breaks and take turns."
    ),
    LONG_PRESS(
        "long_press",
        "Long-press a card",
        "For a rematch with the right person breaking, a full-screen scoreboard, a race to 5, History or the archive."
    ),
    WIDGET(
        "widget",
        "Score from your home screen",
        "Add the WhoStarts widget to see who breaks next and tap the winner without opening the app."
    );

    companion object {
        /** The saved key for "Hide tips": every tip, now and any added later. */
        const val ALL_KEY = "all"

        fun fromKey(key: String): Tip? = values().firstOrNull { it.key == key }
    }
}

/** Games played across every matchup before the break tip counts as seen. */
const val BREAK_TIP_GAMES = 5

/**
 * Whether the player has already done what [this] tip suggests, so it needn't
 * show: recorded a game; changed a house rule or played [BREAK_TIP_GAMES] games
 * (by then they've watched the pill); used the long-press menu (a rematch, a
 * race or the archive); or put the widget on the home screen.
 */
fun Tip.isDone(matchups: List<Matchup>, widgetPlaced: Boolean): Boolean = when (this) {
    Tip.RECORD -> matchups.any { it.history.isNotEmpty() }
    Tip.BREAK -> matchups.any { it.breakRule != BreakRule.WINNER } || matchups.sumOf { it.history.size } >= BREAK_TIP_GAMES
    Tip.LONG_PRESS -> matchups.any { it.rackStartedAt != null || it.races.isNotEmpty() || it.archived }
    Tip.WIDGET -> widgetPlaced
}

/**
 * The tip to show now, or null. Tips wait until there's a matchup on the home
 * screen to try them on, then come one at a time in order.
 */
fun nextTip(matchups: List<Matchup>, widgetPlaced: Boolean, dismissed: Set<String>): Tip? {
    if (Tip.ALL_KEY in dismissed || matchups.none { !it.archived }) return null
    return Tip.values().firstOrNull { tip -> tip.key !in dismissed && !tip.isDone(matchups, widgetPlaced) }
}

/**
 * The tip's text. For the widget tip on a launcher that can't add a widget from
 * inside an app ([canPinWidget] false), it says how to add one by hand.
 */
fun Tip.text(canPinWidget: Boolean): String =
    if (this == Tip.WIDGET && !canPinWidget) "$body Long-press an empty spot on your home screen, tap Widgets and find WhoStarts."
    else body

/** "Tip 2 of 4": where [tip] sits, for the card's eyebrow and TalkBack. */
fun Tip.position(): String = "Tip ${ordinal + 1} of ${Tip.values().size}"

/** The saved form of the dismissed tips: their keys, comma-separated. */
fun encodeDismissedTips(keys: Set<String>): String = keys.sorted().joinToString(",")

/** Dismissed tips back from [encodeDismissedTips]; blank or missing is none. */
fun decodeDismissedTips(raw: String?): Set<String> =
    raw.orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
