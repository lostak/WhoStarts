package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/** JVM tests for backing up to a file and restoring from one. */
class BackupTest {
    private val utc: ZoneId = ZoneOffset.UTC

    private fun at(day: Int, h: Int = 20) =
        LocalDateTime.of(2026, 12, day, h, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private val annBo = Matchup(
        id = "m1",
        teams = listOf(Team(players = listOf("Ann"), colorArgb = 0xFF112233.toInt(), id = "a"), Team(name = "Bo's team", players = listOf("Bo", "Di"), id = "b")),
        history = mutableListOf(GameResult(at(10), 1, 2), GameResult(at(12), 2, null)),
        solidsTeam = 2,
        breakRule = BreakRule.LOSER,
        firstBreakerId = "b",
        races = listOf(Race(5, at(10) - 1))
    )
    private val archivedCy = Matchup(
        id = "m2",
        teams = listOf(Team(players = listOf("Cy"), id = "c"), Team(players = listOf("Ed"), id = "e")),
        history = mutableListOf(GameResult(at(3), 2)),
        archived = true
    )

    private fun assertRefused(text: String, message: String) {
        try {
            decodeBackup(text)
            fail("Expected the backup to be refused")
        } catch (e: BackupException) {
            assertEquals(message, e.message)
        }
    }

    @Test fun everythingSurvivesTheRoundTrip() {
        val text = encodeBackup(listOf(annBo, archivedCy), savedAt = at(14))
        val back = decodeBackup(text)
        assertEquals(listOf(annBo, archivedCy), back.matchups)
        assertEquals(at(14), back.savedAt)
    }

    @Test fun theFileSaysWhatItIs() {
        val text = encodeBackup(listOf(annBo), savedAt = at(14))
        assertTrue(text.contains("\"app\": \"WhoStarts\""))
        assertTrue(text.contains("\"format\": 1"))
    }

    @Test fun theBareListTheAppSavesAlsoRestores() {
        val back = decodeBackup(Storage.encode(listOf(annBo)))
        assertEquals(listOf(annBo), back.matchups)
        assertNull(back.savedAt)
    }

    @Test fun olderSavesInsideABackupAreFixedUpLikeOnThePhone() {
        val text = """{"app":"WhoStarts","format":1,"matchups":[{"id":"m5","teamA":["Ann"],"teamB":["Bo"],"history":[{"timestamp":9,"winnerTeam":2}],"firstBreaker":2}]}"""
        val m = decodeBackup(text).matchups.single()
        assertEquals("m5/team2", m.firstBreakerId)
        assertEquals(listOf(2), m.history.map { it.winnerTeam })
    }

    @Test fun aByteOrderMarkAndSpacesAreIgnored() {
        val text = "\uFEFF  " + encodeBackup(listOf(annBo), savedAt = 1) + "\n"
        assertEquals(1, decodeBackup(text).matchups.size)
    }

    @Test fun aRepeatedMatchupIsOnlyRestoredOnce() {
        val text = Storage.encode(listOf(annBo, annBo.copy(history = mutableListOf())))
        assertEquals(listOf(annBo), decodeBackup(text).matchups)
    }

    @Test fun filesThatArentBackupsAreRefusedPlainly() {
        val notABackup = "That file isn't a WhoStarts backup."
        assertRefused("", "That file is empty.")
        assertRefused("   \n", "That file is empty.")
        assertRefused("hello there", notABackup)
        assertRefused("{\"name\":\"something else\"}", notABackup)
        assertRefused("{\"app\":\"WhoStarts\"}", notABackup)
        assertRefused("{\"app\":\"WhoStarts\",\"matchups\":\"no\"}", notABackup)
        assertRefused("[{\"teams\":[]", notABackup)
        // A matchup with no id is broken, not quietly skipped.
        assertRefused("[{\"teams\":[[\"Ann\"],[\"Bo\"]]}]", notABackup)
    }

    @Test fun aBackupWithNothingInItWouldWipeThePhoneSoIsRefused() {
        assertRefused(encodeBackup(emptyList(), savedAt = 1), "That backup has no matchups in it.")
        // One-team "matchups" are dropped on load, so this has nothing either.
        assertRefused("[{\"id\":\"x\",\"teams\":[[\"Ann\"]]}]", "That backup has no matchups in it.")
    }

    @Test fun aBackupFromANewerVersionIsNotHalfRead() {
        assertRefused(
            "{\"app\":\"WhoStarts\",\"format\":2,\"matchups\":[]}",
            "This backup is from a newer version of WhoStarts. Update the app, then try again."
        )
    }

    @Test fun readingStopsAtTheSizeLimit() {
        assertEquals("[1,2]", readBackupText(ByteArrayInputStream("[1,2]".toByteArray())))
        assertEquals("Ann · 4–2", readBackupText(ByteArrayInputStream("Ann · 4–2".toByteArray())))
        try {
            readBackupText(ByteArrayInputStream(ByteArray(20_000)), maxBytes = 10_000)
            fail("Expected an oversized file to be refused")
        } catch (e: BackupException) {
            assertEquals("That file is too big to be a WhoStarts backup.", e.message)
        }
    }

    @Test fun theFileNameIsDated() {
        assertEquals("WhoStarts backup 2026-12-14.json", backupFileName(at(14), utc))
    }

    @Test fun messagesCountMatchupsAndGames() {
        assertEquals("Backed up 2 matchups · 3 games", backedUpMessage(listOf(annBo, archivedCy)))
        assertEquals("1 matchup · 1 game", contentsLabel(listOf(archivedCy)))
        assertEquals("Restored 1 matchup · 2 games", Backup(listOf(annBo), null).restoredMessage())
    }

    @Test fun theRestoreDialogSaysWhenTheBackupIsFrom() {
        val uk = Locale.UK
        assertEquals("Backed up 14 Dec 2026 · last game 12 Dec 2026", Backup(listOf(annBo, archivedCy), at(14)).dateLine(utc, uk))
        assertEquals("Last game 12 Dec 2026", Backup(listOf(annBo), null).dateLine(utc, uk))
        assertNull(Backup(listOf(annBo.copy(history = mutableListOf())), null).dateLine(utc, uk))
    }

    @Test fun theRestoreDialogSaysWhatWillBeReplaced() {
        assertEquals("There's nothing on this phone yet, so nothing will be replaced.", restoreWarning(emptyList()))
        assertEquals(
            "This replaces the 2 matchups and 3 games on this phone. You can undo straight after.",
            restoreWarning(listOf(annBo, archivedCy))
        )
    }

    @Test fun theRestoreDialogNamesTheMostRecentMatchupsFirst() {
        val fresh = Matchup(id = "m3", teams = listOf(Team(players = listOf("Fay")), Team(players = listOf("Gil"))))
        val backup = Backup(listOf(archivedCy, fresh, annBo), null)
        assertEquals(listOf("Ann vs Bo's team", "Cy vs Ed", "Fay vs Gil"), backup.previewLines())
        assertEquals(listOf("Ann vs Bo's team", "and 2 more"), backup.previewLines(max = 1))
    }

    @Test fun theVibrateSettingTravelsWithTheBackup() {
        assertEquals(false, decodeBackup(encodeBackup(listOf(annBo), savedAt = 1, hapticsOn = false)).hapticsOn)
        assertEquals(true, decodeBackup(encodeBackup(listOf(annBo), savedAt = 1, hapticsOn = true)).hapticsOn)
        // Backups from before settings were kept, bare saves and garbled values leave the phone's setting alone.
        assertNull(decodeBackup(encodeBackup(listOf(annBo), savedAt = 1)).hapticsOn)
        assertNull(decodeBackup(Storage.encode(listOf(annBo))).hapticsOn)
        val garbled = """{"app":"WhoStarts","format":1,"settings":{"vibrateOnResults":"no"},"matchups":${Storage.encode(listOf(annBo))}}"""
        assertNull(decodeBackup(garbled).hapticsOn)
        // Still format 1, so the app before this version reads it (and ignores the setting).
        assertTrue(encodeBackup(listOf(annBo), savedAt = 1, hapticsOn = false).contains("\"format\": 1"))
    }
}
