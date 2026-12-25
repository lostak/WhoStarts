package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shot clock's time, extension, pauses and cues, on a made-up clock that starts at 1,000,000 ms. */
class ShotClockTest {

    private val t0 = 1_000_000L
    private val thirty = ShotClock(30_000)

    @Test fun aNewShotWaitsForTheFirstTap() {
        assertTrue(thirty.isReady)
        assertFalse(thirty.isRunning)
        assertEquals(30, thirty.secondsAt(t0))
        assertEquals(1f, thirty.fractionAt(t0), 0f)
        assertEquals("a stopped clock doesn't run down", 30, thirty.secondsAt(t0 + 99_000))
        assertEquals("Shot clock, 30 seconds, ready", thirty.description(t0))
    }

    @Test fun itCountsDownInWholeSecondsAndReadsZeroOnlyWhenTimeIsUp() {
        val c = thirty.tapped(t0)
        assertEquals(30, c.secondsAt(t0))
        assertEquals(30, c.secondsAt(t0 + 999))
        assertEquals(29, c.secondsAt(t0 + 1_000))
        assertEquals(1, c.secondsAt(t0 + 29_999))
        assertFalse(c.isTimeUp(t0 + 29_999))
        assertEquals(0, c.secondsAt(t0 + 30_000))
        assertTrue(c.isTimeUp(t0 + 30_000))
        assertEquals(0, c.secondsAt(t0 + 90_000))
        assertEquals(0.5f, c.fractionAt(t0 + 15_000), 0.0001f)
        assertEquals("Shot clock, 1 second left, running", c.description(t0 + 29_500))
        assertEquals("Shot clock, time is up", c.description(t0 + 30_000))
    }

    @Test fun tappingARunningOrFinishedClockStartsTheNextShot() {
        val c = thirty.tapped(t0)
        assertEquals(30, c.tapped(t0 + 12_000).secondsAt(t0 + 12_000))
        assertEquals(30, c.tapped(t0 + 45_000).secondsAt(t0 + 45_000))
    }

    @Test fun aPauseKeepsWhatWasLeft() {
        val p = thirty.tapped(t0).paused(t0 + 12_300)
        assertFalse(p.isRunning)
        assertEquals(17_700, p.leftAt(t0 + 500_000))
        assertEquals("Shot clock, 18 seconds left, paused", p.description(t0 + 500_000))
        val r = p.tapped(t0 + 600_000)
        assertTrue(r.isRunning)
        assertEquals(7_700, r.leftAt(t0 + 610_000))
        assertEquals(r, p.resumed(t0 + 600_000))
    }

    @Test fun oneExtensionAShot() {
        assertFalse("not before the shot has begun", thirty.canExtend(t0))
        val c = thirty.tapped(t0)
        assertTrue(c.canExtend(t0 + 20_000))
        val e = c.extendedBy(t0 + 20_000)
        assertEquals(40, e.secondsAt(t0 + 20_000))
        assertEquals("the ring is measured against the longer shot", 40f / 60f, e.fractionAt(t0 + 20_000), 0.0001f)
        assertFalse(e.canExtend(t0 + 21_000))
        assertSame(e, e.extendedBy(t0 + 21_000))
        assertFalse("not once time is up", c.canExtend(t0 + 30_000))
        assertTrue("back for the next shot", e.tapped(t0 + 25_000).canExtend(t0 + 26_000))
        // While paused, too.
        val p = c.paused(t0 + 20_000).extendedBy(t0 + 25_000)
        assertEquals(40_000, p.leftAt(t0 + 99_000))
        assertTrue(p.reset().isReady)
    }

    /** Every cue heard over a shot, with the seconds left when it came, looking every [step] ms. */
    private fun cues(c: ShotClock, from: Long, step: Long): List<Pair<ShotCue, Int>> {
        val out = mutableListOf<Pair<ShotCue, Int>>()
        var seen = from
        while (seen < from + 70_000) {
            val now = seen + step
            c.cueBetween(seen, now)?.let { out += it to c.secondsAt(now) }
            seen = now
        }
        return out
    }

    @Test fun oneWarningFiveTicksThenTime() {
        val expected = listOf(
            ShotCue.WARNING to 10, ShotCue.TICK to 5, ShotCue.TICK to 4, ShotCue.TICK to 3,
            ShotCue.TICK to 2, ShotCue.TICK to 1, ShotCue.TIME to 0
        )
        for (step in listOf(1L, 16L, 50L, 137L, 400L)) assertEquals("looking every $step ms", expected, cues(thirty.tapped(t0), t0, step))
        // With the extension it's still one of each, 30 seconds later.
        assertEquals(expected, cues(thirty.tapped(t0).extendedBy(t0 + 1), t0 + 1, 50))
    }

    @Test fun aScreenThatFellBehindGetsOnlyTheMostUrgentCue() {
        val c = thirty.tapped(t0)
        assertEquals(ShotCue.TIME, c.cueBetween(t0 + 1_000, t0 + 40_000))
        assertEquals(ShotCue.TICK, c.cueBetween(t0 + 19_000, t0 + 27_500))
        assertNull("said once", c.cueBetween(t0 + 40_000, t0 + 41_000))
        assertNull("nothing while it's stopped", c.paused(t0 + 5_000).cueBetween(t0 + 5_000, t0 + 60_000))
    }

    @Test fun itSurvivesTurningThePhone() {
        for (c in listOf(thirty, thirty.tapped(t0), thirty.tapped(t0).extendedBy(t0 + 5_000), thirty.tapped(t0).paused(t0 + 7_000))) {
            assertEquals(c, decodeShotClock(c.encode(), t0 + 8_000))
        }
        for (bad in listOf(null, "", "30000", "x,-,1,false", "0,-,0,false", "30000,y,1,false", "30000,-,-5,false")) assertNull(decodeShotClock(bad, t0))
    }

    @Test fun aClockSavedBeforeThePhoneRestartedIsANewShot() {
        val saved = thirty.tapped(t0).encode()
        assertEquals(thirty, decodeShotClock(saved, 20_000))
    }

    @Test fun onlyLengthsOnOfferAreKept() {
        assertEquals(listOf(0, 30, 35, 45, 60), SHOT_CLOCK_CHOICES)
        for (s in SHOT_CLOCK_CHOICES) assertEquals(s, shotClockLength(s))
        for (s in listOf(-1, 7, 31, 600)) assertEquals(0, shotClockLength(s))
    }
}
