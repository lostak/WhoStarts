package com.example.pooltracker

/**
 * The home-screen widget, as plain data: which matchup it follows (the latest,
 * or one it's pinned to in its settings) and what it says. [WhoStartsWidget]
 * turns this into RemoteViews; everything here is unit-tested on the JVM.
 */

/** Fallback team colours (ARGB), in the order teams get them; the app's colour picker offers the same. */
val TeamColorArgbs: List<Int> = listOf(
    0xFF1C5A3D.toInt(), // felt green
    0xFFC9A24B.toInt(), // brass
    0xFF4E7C8C.toInt(), // chalk blue
    0xFFB3452F.toInt(), // clay red
    0xFF6C4E9C.toInt(), // purple
    0xFFCF7A2E.toInt(), // orange
    0xFF2F7FB3.toInt(), // bright blue
    0xFFAE3B62.toInt(), // magenta
    0xFF3F8F55.toInt(), // leaf green
    0xFF8C8C8C.toInt()  // grey
)

/** The colour of the team at 1-based [team]: its own pick, or the fallback for its position. */
fun Matchup.teamColorArgb(team: Int): Int =
    teams.getOrNull(team - 1)?.colorArgb ?: TeamColorArgbs[(team - 1).coerceAtLeast(0) % TeamColorArgbs.size]

/** Undo stays on the widget this long after a result saved from it. */
const val WIDGET_UNDO_MS = 15 * 60 * 1000L

/** The widget has a "won" button for each team up to this many; bigger matchups record in the app. */
const val WIDGET_MAX_BUTTONS = 3

/**
 * When this matchup was last touched: its latest game, a rematch started, or a
 * race set up. Null for a matchup nobody has played or set anything up on.
 */
fun Matchup.lastActivity(): Long? =
    listOfNotNull(history.maxOfOrNull { it.timestamp }, rackStartedAt, races.maxOfOrNull { it.startedAt }).maxOrNull()

/**
 * The matchup the widget follows: whichever (not archived) was played or set up
 * most recently, so it's always the game on the table. Before anything's been
 * played, the newest matchup added. Null when there are none on the home screen.
 */
fun widgetMatchup(matchups: List<Matchup>): Matchup? {
    val live = matchups.filterNot { it.archived }
    return live.filter { it.lastActivity() != null }.maxByOrNull { it.lastActivity()!! }
        ?: live.lastOrNull()
}

/** Why a pinned widget is showing the latest matchup instead of its own. */
enum class PinFallback(val notice: String) {
    ARCHIVED("Pinned matchup archived · showing latest"),
    DELETED("Pinned matchup deleted · showing latest")
}

/** The matchup a widget shows, and why it isn't the pinned one when it can't be. */
data class WidgetPick(val matchup: Matchup?, val fallback: PinFallback? = null)

/**
 * The matchup a widget instance shows. [pinnedId] null means "follow the latest"
 * ([widgetMatchup]). A widget pinned to a matchup shows that one; if it's been
 * archived or deleted, it falls back to the latest and says why (the pin is kept,
 * so unarchiving brings it back).
 */
fun widgetPick(matchups: List<Matchup>, pinnedId: String?): WidgetPick {
    if (pinnedId == null) return WidgetPick(widgetMatchup(matchups))
    val pinned = matchups.firstOrNull { it.id == pinnedId }
    if (pinned != null && !pinned.archived) return WidgetPick(pinned)
    return WidgetPick(widgetMatchup(matchups), if (pinned == null) PinFallback.DELETED else PinFallback.ARCHIVED)
}

/** One row of the widget's settings: follow the latest (null id), or one matchup. */
data class WidgetChoice(val matchupId: String?, val label: String, val detail: String)

/**
 * What a widget can be set to show: "Latest matchup (follow)" first, then every
 * matchup on the home screen (archived ones are left out), most recently played first.
 */
fun widgetChoices(matchups: List<Matchup>): List<WidgetChoice> {
    val live = matchups.filterNot { it.archived }
    val follow = WidgetChoice(
        null,
        "Latest matchup (follow)",
        widgetMatchup(matchups)?.let { "Switches to whatever you play · now ${it.title()}" }
            ?: "Switches to whatever you play"
    )
    // Newest-added first among the unplayed, like the widget's own fallback.
    val ordered = live.withIndex().sortedWith(
        compareByDescending<IndexedValue<Matchup>> { it.value.lastActivity() ?: Long.MIN_VALUE }.thenByDescending { it.index }
    ).map { it.value }
    return listOf(follow) + ordered.map { m ->
        val games = m.history.size
        WidgetChoice(m.id, m.title(), if (games == 0) "No games yet" else if (games == 1) "1 game" else "$games games")
    }
}

/** One "won" button on the widget: "Ann won" in Ann's colour, for the team with [teamId]. */
data class WidgetButton(
    val teamId: String,
    val label: String,
    val colorArgb: Int,
    /** What TalkBack reads: "Record a win for Ann". */
    val description: String
)

/** Everything the widget shows. */
data class WidgetState(
    /** The matchup on show, or null for the "add a matchup" prompt. */
    val matchupId: String?,
    /** "Ann vs Bo". */
    val title: String,
    /** The big line: "Bo breaks next", "Game 9 · Bo's break", "Flip for the first break". */
    val headline: String,
    /** The colour of whoever [headline] names, or null to use the widget's own. */
    val headlineColorArgb: Int?,
    /** "Ann 12 · Bo 8 · Bo 3 in a row", or the race: "Race to 5 · 3–2 · Ann on the hill". */
    val detail: String?,
    val buttons: List<WidgetButton>,
    /** "Ann won · Undo", while the latest game was the one just saved from the widget. */
    val undoLabel: String?,
    /** What TalkBack reads for the whole widget. */
    val description: String,
    /** Set when the widget's pinned matchup was archived or deleted; tapping opens its settings. */
    val pinFallback: PinFallback? = null
)

/** A result saved from the widget, remembered so the widget can offer Undo for it. */
data class WidgetRecord(val matchupId: String, val result: GameResult) {
    /** How it's kept in preferences: "id|timestamp|winner|breaker". */
    fun encode(): String = listOf(matchupId, result.timestamp, result.winnerTeam, result.breakerTeam ?: "").joinToString("|")

    companion object {
        /** A saved record, or null for anything unreadable. Matchup ids are UUIDs, so never contain "|". */
        fun decode(raw: String?): WidgetRecord? {
            val parts = raw?.split("|") ?: return null
            if (parts.size != 4 || parts[0].isBlank()) return null
            val ts = parts[1].toLongOrNull() ?: return null
            val winner = parts[2].toIntOrNull() ?: return null
            val breaker = parts[3].takeIf { it.isNotEmpty() }?.let { it.toIntOrNull() ?: return null }
            return WidgetRecord(parts[0], GameResult(ts, winner, breaker))
        }
    }
}

/** The headline: who's breaking, in the house rule's terms. */
private fun Matchup.widgetHeadline(now: Long): String =
    breakPillLabel(now) ?: if (isHeadToHead) "Flip for the first break" else "Spin for the first break"

/** The line under it: the race being played, or the all-time record and any run going. */
private fun Matchup.widgetDetail(): String? {
    currentRace()?.let { race ->
        return "Race to ${race.lengthLabel()} · ${race.scoreLabel()} · ${raceStatusLabel(race)}"
    }
    if (history.isEmpty()) return "No games yet"
    val record = (1..teamCount).joinToString(" · ") { "${teamName(it)} ${winsFor(it)}" }
    val streak = currentStreak()?.takeIf { it.length >= 2 }
    return if (streak == null) record else "$record · ${teamName(streak.team)} ${streak.length} in a row"
}

/**
 * What the widget shows at [now]. [lastRecord] is the result last saved from the
 * widget: while it's still that matchup's latest game, the widget offers Undo.
 */
fun widgetState(matchups: List<Matchup>, now: Long, lastRecord: WidgetRecord? = null, pinnedId: String? = null): WidgetState {
    val pick = widgetPick(matchups, pinnedId)
    val fallback = pick.fallback
    val m = pick.matchup
        ?: return WidgetState(
            matchupId = null,
            title = "WhoStarts",
            headline = "Add a matchup",
            headlineColorArgb = null,
            detail = "Tap to open the app and add who's playing",
            buttons = emptyList(),
            undoLabel = null,
            description = "WhoStarts. No matchups yet. Double-tap to open the app and add one",
            // Nothing left to fall back to: adding a matchup is the next step, not the settings.
            pinFallback = null
        )
    val headline = m.widgetHeadline(now)
    val breaker = m.nextBreaker()
    // A pin that fell back says so in place of the score, until it's repicked or unarchived.
    val detail = fallback?.let { "${it.notice} · tap to change" } ?: m.widgetDetail()
    val buttons = if (m.teamCount > WIDGET_MAX_BUTTONS) emptyList() else m.teams.mapIndexed { i, team ->
        val name = m.teamName(i + 1)
        WidgetButton(team.id, "$name won", m.teamColorArgb(i + 1), "Record a win for $name")
    }
    val undo = lastRecord?.takeIf {
        it.matchupId == m.id && m.history.lastOrNull() == it.result && now - it.result.timestamp in 0..WIDGET_UNDO_MS
    }
        ?.let { "${m.teamName(it.result.winnerTeam)} won" }
    val spoken = listOfNotNull(
        fallback?.let { "${it.notice}. Double-tap to choose what this widget shows" },
        m.title(),
        if (m.rackInProgress(now)) m.breakPillDescription(now) else breaker?.let { m.nextBreakDescription() } ?: headline,
        m.currentRace()?.let { m.raceDescription(it) } ?: m.widgetDetail(),
        if (buttons.isEmpty()) "Open the app to record a result" else null
    ).joinToString(". ")
    return WidgetState(
        matchupId = m.id,
        title = m.title(),
        headline = headline,
        headlineColorArgb = breaker?.let { m.teamColorArgb(it) },
        detail = detail,
        buttons = buttons,
        undoLabel = undo,
        description = spoken,
        pinFallback = fallback
    )
}

/**
 * A copy of this matchup with a win for [team] (1-based) saved at [now], and the
 * result itself (so it can be undone). The breaker is whoever the card said
 * would break, unless [breaker] says otherwise (winner stays on has its own
 * break). Null when [team] doesn't exist.
 */
fun Matchup.withResultRecorded(team: Int, now: Long, breaker: Int? = nextBreaker()): Pair<Matchup, GameResult>? {
    if (team !in 1..teamCount) return null
    val result = GameResult(now, team, breaker)
    // A brand-new list, so Compose sees a different matchup and redraws.
    return copy(history = (history + result).toMutableList()) to result
}

/**
 * Every matchup after a win was recorded from the widget for the team with
 * [teamId] in matchup [matchupId], plus what was saved; null when the matchup or
 * team has gone (the widget was showing something older than the app's data)
 * or the matchup is archived.
 */
fun recordFromWidget(matchups: List<Matchup>, matchupId: String, teamId: String, now: Long): Pair<List<Matchup>, WidgetRecord>? {
    val idx = matchups.indexOfFirst { it.id == matchupId && !it.archived }
    if (idx == -1) return null
    val m = matchups[idx]
    val team = m.teams.indexOfFirst { it.id == teamId } + 1
    val (updated, result) = m.withResultRecorded(team, now) ?: return null
    return matchups.toMutableList().also { it[idx] = updated } to WidgetRecord(matchupId, result)
}

/**
 * Every matchup with the widget's [record] taken back out, or null when there's
 * nothing to undo: the matchup has gone, or the record isn't its latest game any
 * more (it was undone in the app, or another game came after it).
 */
fun undoFromWidget(matchups: List<Matchup>, record: WidgetRecord): List<Matchup>? {
    val idx = matchups.indexOfFirst { it.id == record.matchupId }
    if (idx == -1 || matchups[idx].history.lastOrNull() != record.result) return null
    val updated = matchups[idx].withoutResult(record.result)
    if (updated === matchups[idx]) return null
    return matchups.toMutableList().also { it[idx] = updated }
}

/**
 * A widget the app just asked the launcher to add (More options > Add
 * home-screen widget, or the tip's Add widget button). Launchers don't open a
 * widget's settings when an app adds it, so the launcher's callback leaves this
 * behind and the app opens the "Widget shows" picker itself as soon as it's in
 * front. [at] is when the callback came, so a stale one is ignored.
 */
data class PendingWidgetSetup(val widgetId: Int, val at: Long) {
    /** How it's kept in preferences: "widgetId|at". */
    fun encode(): String = "$widgetId|$at"

    /** Whether the callback came within [WINDOW_MS]; an older note is dropped unanswered. */
    fun isFresh(now: Long): Boolean = now - at in 0..WINDOW_MS

    /**
     * Whether to open the picker now: the note [isFresh], and there's a real
     * choice (two or more matchups on the home screen; with one, "follow" and
     * pinning it show the same thing).
     */
    fun shouldOpenPicker(now: Long, matchups: List<Matchup>): Boolean =
        isFresh(now) && widgetChoices(matchups).size > 2

    companion object {
        /** Two minutes: long enough for the launcher's confirmation to close and the app to resume. */
        const val WINDOW_MS = 2 * 60_000L

        fun decode(raw: String?): PendingWidgetSetup? {
            val parts = raw?.split("|") ?: return null
            if (parts.size != 2) return null
            val id = parts[0].toIntOrNull()?.takeIf { it > 0 } ?: return null
            val at = parts[1].toLongOrNull() ?: return null
            return PendingWidgetSetup(id, at)
        }
    }
}

/**
 * Asking the launcher for the widget. Its own "Add to home screen?" sheet can
 * take seconds on a busy phone, and some launchers never show one, so the app
 * says at once that it asked and, if nothing has happened [PATIENCE_MS] later,
 * how to add the widget by hand. The sheet covers the app, so a pause counts
 * as the launcher's answer.
 */
class WidgetAsk {
    private var asks = 0
    private var open = false

    /** The launcher has just been asked; returns this ask's number for [unanswered]. */
    fun asked(): Int {
        open = true
        return ++asks
    }

    /** The launcher's sheet came up, or the widget is there. */
    fun answered() {
        open = false
    }

    /** Whether ask number [ask] is the latest one and nothing has come of it. */
    fun unanswered(ask: Int): Boolean = open && ask == asks

    companion object {
        const val PATIENCE_MS = 8_000L
    }
}
