package com.example.pooltracker

import android.media.AudioManager
import android.media.ToneGenerator
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The beeps of the shot clock. Android's sound service can be slow to answer, or hang; asked from the screen's own thread it takes
 * the whole app with it ("WhoStarts isn't responding", in the middle of a rack). So they are asked for on a thread of their own, one
 * at a time: while one waits for an answer the next ones are left out, and the clock goes on, buzzing. Same file as My Life's.
 */
class Beeper(private val open: () -> Sound = ::PhoneSound) {
    interface Sound {
        fun play(tone: Int, ms: Int)
        fun close()
    }

    private val line = Executors.newSingleThreadExecutor { r -> Thread(r, "beeps").apply { isDaemon = true } }
    private val busy = AtomicBoolean(false)
    private var sound: Sound? = null   // only touched on the beeps' own thread

    /** Never waits, and a phone without a tone to give stays silent. */
    fun play(tone: Int, ms: Int) {
        if (!busy.compareAndSet(false, true)) return
        try {
            line.execute {
                try {
                    (sound ?: open().also { sound = it }).play(tone, ms)
                } catch (_: Throwable) {
                } finally {
                    busy.set(false)
                }
            }
        } catch (_: RejectedExecutionException) {
        }
    }

    /** Gives the sound back. Never waits. */
    fun close() {
        runCatching { line.execute { runCatching { sound?.close() } } }
        line.shutdown()
    }
}

private class PhoneSound : Beeper.Sound {
    private val tones = ToneGenerator(AudioManager.STREAM_MUSIC, 90)
    override fun play(tone: Int, ms: Int) { tones.startTone(tone, ms) }
    override fun close() = tones.release()
}
