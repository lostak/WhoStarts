package com.example.pooltracker

/** A rack started with Rematch stops counting as under way after this long with no result. */
const val RACK_STALE_MS = SESSION_STALE_MS

/** The number the next game will have: one past the games played ("game 9" after 8). */
val Matchup.nextGameNumber: Int get() = history.size + 1

/**
 * Whether a rack started with Rematch is still being played at [now]: it was
 * started at or after the last saved result, and not so long ago that it was
 * clearly abandoned. Saving a result ends it; undoing that result brings it back.
 */
fun Matchup.rackInProgress(now: Long): Boolean {
    val started = rackStartedAt ?: return false
    val last = history.lastOrNull()?.timestamp
    if (last != null && started < last) return false
    return now - started <= RACK_STALE_MS
}

/** A rematch needs someone to break: true once a game's been played or the toss is in. */
val Matchup.canRematch: Boolean get() = nextBreaker() != null

/**
 * A copy of this matchup with the next rack started at [now]: a new rack is an
 * open table, so solids/stripes is cleared, and the card shows the game as under
 * way with the breaker the house rule picks. Unchanged when nobody can break yet.
 */
fun Matchup.withRematch(now: Long): Matchup =
    if (!canRematch) this else copy(solidsTeam = null, rackStartedAt = now)

/**
 * The button or menu text: "Rematch · Bo breaks", "Start game 1 · Ann breaks"
 * before the first game, or "Re-rack game 9 · Bo breaks" while game 9 is already
 * under way. Just "Rematch" when nobody can break yet.
 */
fun Matchup.rematchLabel(now: Long): String {
    val verb = when {
        rackInProgress(now) -> "Re-rack game $nextGameNumber"
        history.isEmpty() -> "Start game 1"
        else -> "Rematch"
    }
    val breaker = nextBreaker() ?: return verb
    return "$verb · ${teamName(breaker)} breaks"
}

/**
 * What TalkBack reads for the rematch action: "Rematch: start game 9, Bo breaks",
 * "Start game 1, Ann breaks" or "Re-rack game 9, Bo breaks".
 */
fun Matchup.rematchDescription(now: Long): String {
    val breaker = nextBreaker()?.let { ", ${teamName(it)} breaks" } ?: ""
    return when {
        rackInProgress(now) -> "Re-rack game $nextGameNumber$breaker"
        history.isEmpty() -> "Start game 1$breaker"
        else -> "Rematch: start game $nextGameNumber$breaker"
    }
}

/**
 * The confirmation after a rematch, worked out from the matchup as it was just
 * before: "Game 9 · Bo breaks", plus "open table" when solids/stripes had been
 * set and has now been cleared.
 */
fun Matchup.rematchStartedMessage(): String {
    val parts = mutableListOf("Game $nextGameNumber")
    nextBreaker()?.let { parts += "${teamName(it)} breaks" }
    if (isHeadToHead && solidsTeam != null) parts += "open table"
    return parts.joinToString(" · ")
}

/**
 * The next-break pill on the card: "Game 9 · Bo's break" while a rematch is
 * under way, otherwise the usual "Bo breaks next" (null when nobody knows yet).
 */
fun Matchup.breakPillLabel(now: Long): String? {
    if (!rackInProgress(now)) return nextBreakLabel()
    val breaker = nextBreaker() ?: return "Game $nextGameNumber"
    return "Game $nextGameNumber · ${teamName(breaker)}'s break"
}

/**
 * What TalkBack reads for the pill: "Game 9 under way, Bo's break. House rule:
 * loser breaks" during a rematch, otherwise [nextBreakDescription].
 */
fun Matchup.breakPillDescription(now: Long): String {
    if (!rackInProgress(now)) return nextBreakDescription()
    val rule = "House rule: ${effectiveBreakRule.label.lowercase()}"
    val breaker = nextBreaker()?.let { ", ${teamName(it)}'s break" } ?: ""
    return "Game $nextGameNumber under way$breaker. $rule"
}
