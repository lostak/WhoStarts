package com.example.pooltracker

/*
 * Keeping the app up to date from inside it: when Google Play has a newer version,
 * the app asks once (Play's own "Update available" sheet), the update downloads in
 * the background, and an "Update ready" card offers to restart into it. Plain Kotlin
 * for when to ask, so the JVM unit tests cover it; UpdateViews.kt talks to Play.
 */

/** After asking about an update (whatever the answer), wait this long before asking again. */
const val UPDATE_ASK_AGAIN_MS = 3L * 24 * 60 * 60 * 1000

/** Don't pop Play's update sheet up within this long of a game being saved: they're mid-game. */
const val UPDATE_QUIET_AFTER_GAME_MS = 30L * 60 * 1000

/** When the app last asked about an update: Play's version [versionCode], at [at] (wall-clock ms). */
data class UpdateAsk(val versionCode: Int, val at: Long) {
    fun encode(): String = "$versionCode@$at"

    companion object {
        /** The ask saved by [encode], or null when [text] isn't one (as if never asked). */
        fun decode(text: String?): UpdateAsk? {
            val parts = text?.split('@')?.takeIf { it.size == 2 } ?: return null
            val version = parts[0].toIntOrNull() ?: return null
            val at = parts[1].toLongOrNull() ?: return null
            return UpdateAsk(version, at)
        }
    }
}

/**
 * Whether to show Google Play's "Update available" sheet now. Only when Play has
 * an update the app may download in the background ([available], [flexibleAllowed])
 * and no game was saved in the last half hour ([lastGameAt], so nobody is asked in
 * the middle of a rack); then once per version every [UPDATE_ASK_AGAIN_MS], or
 * straight away for a newer version than the one last asked about. A clock that
 * has gone backwards since the last ask counts as time to ask again.
 */
fun shouldOfferUpdate(
    available: Boolean,
    flexibleAllowed: Boolean,
    availableVersion: Int,
    lastAsk: UpdateAsk?,
    lastGameAt: Long?,
    now: Long
): Boolean {
    if (!available || !flexibleAllowed) return false
    if (lastGameAt != null && now - lastGameAt in 0 until UPDATE_QUIET_AFTER_GAME_MS) return false
    if (lastAsk == null || availableVersion > lastAsk.versionCode) return true
    return now < lastAsk.at || now - lastAsk.at >= UPDATE_ASK_AGAIN_MS
}

/** When the most recent game in any matchup was saved, or null before the first game. */
fun lastGameAt(matchups: List<Matchup>): Long? =
    matchups.mapNotNull { m -> m.history.maxOfOrNull { it.timestamp } }.maxOrNull()
