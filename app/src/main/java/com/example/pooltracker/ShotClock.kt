package com.example.pooltracker

/** The shot clock's lengths, in seconds. 0 is off. */
val SHOT_CLOCK_CHOICES = listOf(0, 30, 35, 45, 60)

/** One extension per shot, this long. */
const val SHOT_EXTENSION_MS = 30_000L

/** The clock warns once with this long left. */
const val SHOT_WARNING_MS = 10_000L

/** Then it ticks once a second from here down. */
const val SHOT_TICKS_FROM_S = 5

/** A saved length, or off when it isn't one that's offered any more. */
fun shotClockLength(saved: Int): Int = saved.takeIf { it in SHOT_CLOCK_CHOICES } ?: 0

/** What the clock does at a moment worth hearing or feeling. */
enum class ShotCue { WARNING, TICK, TIME }

/**
 * A shot clock. Times are milliseconds on a clock that never jumps (the phone's
 * uptime), so changing the time of day can't cut a shot short. It holds only when it
 * runs out ([endsAt]) or what was left when it stopped, so it stays right however
 * rarely the screen redraws, and through turning the phone.
 */
data class ShotClock(
    val lengthMs: Long,
    /** When it runs out; null while it's stopped. */
    val endsAt: Long? = null,
    /** What was left when it was stopped (all of it, for a new shot). */
    val leftMs: Long = lengthMs,
    /** This shot's extension has been used. */
    val extended: Boolean = false
) {
    /** The most this shot can have, with its extension. */
    val totalMs: Long get() = lengthMs + if (extended) SHOT_EXTENSION_MS else 0L

    val isRunning: Boolean get() = endsAt != null

    /** Not started: a new shot, waiting for the first tap. */
    val isReady: Boolean get() = endsAt == null && leftMs == lengthMs && !extended

    fun leftAt(now: Long): Long = (endsAt?.let { it - now } ?: leftMs).coerceIn(0L, totalMs)

    fun isTimeUp(now: Long): Boolean = leftAt(now) == 0L

    /** The number on the clock: whole seconds, rounded up, so it only reads 0 when time is up. */
    fun secondsAt(now: Long): Int = ((leftAt(now) + 999) / 1000).toInt()

    /** How much of the ring is left, 0 to 1. */
    fun fractionAt(now: Long): Float = if (totalMs <= 0) 0f else leftAt(now).toFloat() / totalMs

    /** Waiting for the next shot: full, stopped, its extension back. */
    fun reset(): ShotClock = ShotClock(lengthMs)

    /** The next shot, running from [now]. */
    fun nextShot(now: Long): ShotClock = ShotClock(lengthMs, endsAt = now + lengthMs)

    fun paused(now: Long): ShotClock =
        if (endsAt == null || isTimeUp(now)) this else copy(endsAt = null, leftMs = leftAt(now))

    fun resumed(now: Long): ShotClock =
        if (endsAt != null || leftMs <= 0) this else copy(endsAt = now + leftMs)

    /**
     * What tapping the clock does: start it, carry on after a pause, or (while it's
     * running or has run out) start the next shot, which is what most taps are for.
     */
    fun tapped(now: Long): ShotClock =
        if (isReady || isRunning || isTimeUp(now)) nextShot(now) else resumed(now)

    /** An extension can be called once a shot, once it's begun and before time is up. */
    fun canExtend(now: Long): Boolean = !extended && !isReady && !isTimeUp(now)

    fun extendedBy(now: Long): ShotClock = when {
        !canExtend(now) -> this
        endsAt != null -> copy(endsAt = endsAt + SHOT_EXTENSION_MS, extended = true)
        else -> copy(leftMs = leftMs + SHOT_EXTENSION_MS, extended = true)
    }

    /**
     * The cue due since the clock was last looked at ([before]), at [now]: time up, a
     * tick on each of the last seconds, or the one warning. The most urgent only, so a
     * screen that fell behind doesn't fire a burst of old ones. None while stopped.
     */
    fun cueBetween(before: Long, now: Long): ShotCue? {
        val end = endsAt ?: return null
        if (now <= before) return null
        val was = end - before
        val left = end - now
        fun crossed(mark: Long) = was > mark && left <= mark
        return when {
            crossed(0L) -> ShotCue.TIME
            left <= 0L -> null
            (1..SHOT_TICKS_FROM_S).any { crossed(it * 1000L) } -> ShotCue.TICK
            lengthMs > SHOT_WARNING_MS && crossed(SHOT_WARNING_MS) -> ShotCue.WARNING
            else -> null
        }
    }

    /** For the screen's saved state; [decodeShotClock] reads it back. */
    fun encode(): String = "$lengthMs,${endsAt ?: "-"},$leftMs,$extended"
}

/**
 * A clock saved by [ShotClock.encode], or null when [text] isn't one. One that says it
 * runs out later than it possibly could (saved before the phone was restarted, when
 * uptime began again) comes back as a new shot.
 */
fun decodeShotClock(text: String?, now: Long): ShotClock? {
    val parts = text?.split(",")?.takeIf { it.size == 4 } ?: return null
    val length = parts[0].toLongOrNull()?.takeIf { it > 0 } ?: return null
    val left = parts[2].toLongOrNull()?.takeIf { it >= 0 } ?: return null
    val ends = if (parts[1] == "-") null else parts[1].toLongOrNull() ?: return null
    val clock = ShotClock(length, ends, left, parts[3] == "true")
    return if (ends != null && ends - now > clock.totalMs) clock.reset() else clock
}

/** What TalkBack reads for the clock: "Shot clock, 24 seconds left, running". */
fun ShotClock.description(now: Long): String {
    val s = secondsAt(now)
    val left = if (s == 1) "1 second left" else "$s seconds left"
    return when {
        isTimeUp(now) -> "Shot clock, time is up"
        isReady -> "Shot clock, ${lengthMs / 1000} seconds, ready"
        isRunning -> "Shot clock, $left, running"
        else -> "Shot clock, $left, paused"
    }
}
