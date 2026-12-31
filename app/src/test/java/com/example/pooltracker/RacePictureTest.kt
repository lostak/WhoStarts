package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId
import java.util.Locale
import kotlin.math.floor

class RacePictureTest {
    private val t0 = 1_766_000_000_000L // 17 Dec 2025, 19:33 UTC
    private val utc = ZoneId.of("UTC")
    private fun matchup(names: List<String>, winners: List<Int>, races: List<Race>) = Matchup(
        id = "m",
        teams = names.map { Team(players = listOf(it), id = it) },
        history = winners.mapIndexed { i, w -> GameResult(t0 + i * 60_000, w) }.toMutableList(),
        races = races
    )
    private fun Matchup.picture(i: Int = 0) = racePicture(raceStates()[i], utc, Locale.UK)

    @Test fun thePictureSaysWhoWonAndByHowMuchWithTheirScoreFirst() {
        // One game before the race, five in it, one after it.
        val m = matchup(listOf("Ann", "Bo"), listOf(1, 2, 1, 2, 1, 2, 1), listOf(Race(3, t0 + 60_000)))
        val p = m.picture()!!
        assertEquals("RACE TO 3", p.title)
        assertEquals("Bo", p.winner)
        assertEquals("3–2", p.score)
        assertEquals("17 December 2025", p.date)
        assertEquals("only the race's own games, in order", listOf(1, 0, 1, 0, 1), p.games)
        assertEquals(listOf(2, 3), p.sides.map { it.games })
        assertEquals(listOf(false, true), p.sides.map { it.won })
        assertEquals("the balls add up to the score", p.sides.map { it.games }, p.sides.indices.map { s -> p.games.count { it == s } })
    }

    @Test fun aHandicapShowsEachSidesNumberTheWinnersFirst() {
        val p = matchup(listOf("Ann", "Bo"), listOf(1, 2, 1, 2), listOf(raceOf(listOf(5, 2), t0))).picture()!!
        assertEquals("RACE TO 2/5", p.title)
        assertEquals("2–2", p.score)
        assertEquals(listOf(5, 2), p.sides.map { it.target })
    }

    @Test fun threeSidesAndAnOlderRace() {
        val m = matchup(listOf("Ann", "Al", "Cy"), listOf(3, 1, 3, 1, 1), listOf(Race(2, t0), Race(2, t0 + 180_000)))
        assertEquals("2–1–0", m.picture(0)!!.score)
        assertEquals("Cy", m.picture(0)!!.winner)
        assertEquals("Ann", m.picture(1)!!.winner)
        assertEquals("letters nobody shares", 3, m.picture(0)!!.sides.map { it.badge }.distinct().size)
    }

    @Test fun aRaceStillGoingHasNoPicture() = assertNull(matchup(listOf("Ann", "Bo"), listOf(1, 1), listOf(Race(3, t0))).picture())

    @Test fun everyGameHasABallInTheRoomThereIs() {
        for (n in 1..200) {
            val (inRow, cell) = ballGrid(n, 936f, 188f)
            val rows = (n + inRow - 1) / inRow
            assertTrue("$n games: $inRow in a row of $cell", inRow * cell <= 936f + 0.01f && rows * cell <= 188f + 0.01f)
            assertTrue("$n games: big enough to see", cell >= 25f)
        }
        assertEquals("a short race has big balls in one row", 8 to 96f, ballGrid(8, 936f, 188f))
        assertEquals(floor(936f / 96f).toInt(), ballGrid(9, 936f, 188f).first)
    }

    /** The share sheet can only be handed the pictures, never the app's other files. */
    @Test fun onlyThePicturesFolderIsShared() {
        val main = listOf(File("src/main"), File("app/src/main")).firstOrNull { it.exists() } ?: return
        val paths = File(main, "res/xml/shared_pictures.xml").readText()
        assertEquals(listOf("<cache-path name=\"pictures\" path=\"pictures/\" />"), Regex("<[a-z-]+-path[^>]*>").findAll(paths).map { it.value }.toList())
        val provider = File(main, "AndroidManifest.xml").readText().substringAfter("<provider").substringBefore("</provider>")
        assertTrue("android:exported=\"false\"" in provider && "\${applicationId}.pictures" in provider)
        assertTrue("\"\$packageName.pictures\"" in File(main, "java/com/example/pooltracker/RacePicture.kt").readText())
    }
}
