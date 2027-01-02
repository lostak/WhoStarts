package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The beeps never hold up the screen: not when the phone's sound service hangs, and not when it fails. */
class BeeperTest {
    private class Fake(val log: MutableList<String>, val hold: CountDownLatch? = null, val fail: Boolean = false) : Beeper.Sound {
        override fun play(tone: Int, ms: Int) { hold?.await(5, TimeUnit.SECONDS); if (fail) error("no sound"); log += "$tone/$ms on ${Thread.currentThread().name}" }
        override fun close() { log += "closed" }
    }
    private fun until(what: () -> Boolean) { val end = System.nanoTime() + 5_000_000_000L; while (!what() && System.nanoTime() < end) Thread.sleep(5); assertTrue(what()) }
    private fun log(): MutableList<String> = Collections.synchronizedList(mutableListOf())

    @Test fun aHungSoundServiceHoldsNothingUp() {
        val log = log(); val hold = CountDownLatch(1); val b = Beeper { Fake(log, hold) }; val t0 = System.nanoTime()
        repeat(50) { b.play(1, 80) }; b.close(); b.play(2, 80)   // fifty beeps and the way out, while the first still waits
        assertTrue("held up the screen", System.nanoTime() - t0 < 1_000_000_000L); assertEquals(emptyList<String>(), log.toList())
        hold.countDown(); until { log.size == 2 }; assertEquals(listOf("1/80 on beeps", "closed"), log.toList())   // the others were left out
    }
    @Test fun eachBeepInItsTurn() {
        val log = log(); val b = Beeper { Fake(log) }
        for (i in 1..3) { b.play(i, 100); until { log.size == i } }
        b.close(); until { log.size == 4 }; assertEquals(listOf("1/100 on beeps", "2/100 on beeps", "3/100 on beeps", "closed"), log.toList())
    }
    @Test fun aSoundThatFailsIsTriedAgainNextTime() {
        val log = log(); var n = 0; val b = Beeper { if (++n == 1) error("none free") else Fake(log) }
        b.play(1, 80); until { n == 1 }; Thread.sleep(30); b.play(2, 80); until { log.size == 1 }; b.close()
        val c = Beeper { Fake(log, fail = true) }; c.play(3, 80); c.close(); until { log.count { it == "closed" } == 2 }
    }
    /** Only Beeper.kt talks to the sound service. */
    @Test fun nobodyGoesAroundIt() {
        val dir = generateSequence(File("").absoluteFile) { it.parentFile }.flatMap { sequenceOf(File(it, "src/main/java/com/example/pooltracker"), File(it, "app/src/main/java/com/example/pooltracker")) }.first { it.exists() }
        val src = dir.listFiles()!!.filter { it.extension == "kt" }.associate { it.name to it.readText() }
        assertEquals(listOf("Beeper.kt"), src.filter { Regex("\\b(ToneGenerator|SoundPool|MediaPlayer)\\(").containsMatchIn(it.value) }.keys.toList())
        assertTrue("beeper.play(" in src.getValue("ScoreboardViews.kt"))
    }
}
