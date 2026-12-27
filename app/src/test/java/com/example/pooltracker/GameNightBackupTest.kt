package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.Modifier

/** Game nights in backup files: written, read back exactly, and left alone by older backups. Synthetic names only. */
class GameNightBackupTest {
    private val t0 = 1_766_000_000_000L
    private val hour = 3_600_000L
    private val matchups = listOf(
        Matchup(
            id = "m1",
            teams = listOf(Team(players = listOf("Ann"), id = "a"), Team(players = listOf("Bo"), id = "b")),
            history = mutableListOf(GameResult(t0, 1, null))
        )
    )
    private val nights = listOf(
        GameNight("n1", t0 - hour, listOf("Ann", "Bo", "Cy"), t0 + hour),
        GameNight(
            "n2", t0 + 5 * hour, listOf("Ann", "Bo"), null,
            WinnerStays(t0 + 5 * hour, listOf("Bo", "Ann"), 3, true, listOf(LineMove(t0 + 6 * hour, LineMoveKind.JOIN, "Cy")), setOf(t0 + 5 * hour + 9))
        )
    )

    @Test fun theSavedNightHasExactlyTheFieldsTheBackupKeeps() {
        val fields = GameNight::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }.map { it.name }.sorted()
        assertEquals("a saved type changed: make encodeGameNights/decodeGameNights keep the new field", listOf("endedAt", "id", "players", "startedAt", "stays"), fields)
        val line = WinnerStays::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }.map { it.name }.sorted()
        assertEquals("make toJson/winnerStaysFrom keep the new field", listOf("challengerBreaks", "logged", "maxRun", "moves", "order", "startedAt"), line)
    }

    @Test fun nightsSurviveABackupFileExactly() {
        val text = encodeBackup(matchups, t0 + 6 * hour, hapticsOn = true, tournaments = emptyList(), gameNights = nights)
        val back = decodeBackup(text)
        assertEquals(nights, back.gameNights)
        assertEquals(listOf("m1"), back.matchups.map { it.id })
        assertEquals(1, back.matchups[0].history.size)
    }

    @Test fun anOlderBackupLeavesThisPhonesNightsAlone() {
        val text = encodeBackup(matchups, t0, hapticsOn = true, tournaments = emptyList())
        assertNull(decodeBackup(text).gameNights)
    }

    @Test fun garbledNightsAreDroppedButTheGamesStillRestore() {
        val text = encodeBackup(matchups, t0).replace("\"matchups\"", "\"gameNights\": [{\"id\": 5}, \"junk\"],\n  \"matchups\"")
        val back = decodeBackup(text)
        assertEquals(emptyList<GameNight>(), back.gameNights)
        assertEquals(1, back.matchups.size)
    }
}
