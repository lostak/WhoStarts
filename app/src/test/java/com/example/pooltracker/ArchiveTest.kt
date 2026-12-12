package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Plain JVM tests for archiving matchups off the home screen. */
class ArchiveTest {
    private val zone = ZoneId.of("UTC")

    private fun at(date: String): Long = LocalDate.parse(date).atTime(20, 0).atZone(zone).toInstant().toEpochMilli()

    private fun m(id: String, names: List<String>, played: List<Long> = emptyList(), archived: Boolean = false) = Matchup(
        id = id,
        teams = names.map { Team(players = listOf(it)) },
        history = played.map { GameResult(it, 1) }.toMutableList(),
        archived = archived
    )

    @Test fun archivedMatchupsLeaveTheHomeList() {
        val list = listOf(
            m("live", listOf("Ann", "Bo"), listOf(at("2026-12-10"))),
            m("old", listOf("Ann", "Cy"), listOf(at("2026-12-11")), archived = true),
            m("fresh", listOf("Bo", "Cy"))
        )
        assertEquals(listOf("fresh", "live"), homeOrder(list))
    }

    @Test fun theArchiveListsMostRecentlyPlayedFirst() {
        val list = listOf(
            m("never", listOf("Di", "Ed"), archived = true),
            m("spring", listOf("Ann", "Bo"), listOf(at("2026-03-03")), archived = true),
            m("summer", listOf("Ann", "Cy"), listOf(at("2026-07-01"), at("2026-07-02")), archived = true),
            m("home", listOf("Bo", "Cy"), listOf(at("2026-12-01")))
        )
        assertEquals(listOf("summer", "spring", "never"), archivedOrder(list).map { it.id })
    }

    @Test fun eachArchivedRowSaysHowMuchWasPlayedAndWhen() {
        val many = m("a", listOf("Ann", "Bo"), listOf(at("2026-02-01"), at("2026-03-03")), archived = true)
        assertEquals("2 games · last played 3 Mar 2026", many.archiveSummary(zone, Locale.US))
        val one = m("b", listOf("Ann", "Bo"), listOf(at("2026-03-03")), archived = true)
        assertEquals("1 game · last played 3 Mar 2026", one.archiveSummary(zone, Locale.US))
        assertEquals("No games played", m("c", listOf("Ann", "Bo"), archived = true).archiveSummary(zone, Locale.US))
    }

    @Test fun labelsAndMessages() {
        val three = m("x", listOf("Ann", "Bo", "Cy"))
        assertEquals("Ann vs Bo vs Cy", three.title())
        assertEquals("Archived Ann vs Bo vs Cy", three.archivedMessage())
        assertEquals("Ann vs Bo vs Cy is back on the home screen", three.restoredMessage())
        assertEquals("Archived (3)", archiveLinkLabel(3))
        assertEquals("Show 3 archived matchups", archiveLinkDescription(3))
        assertEquals("Show 1 archived matchup", archiveLinkDescription(1))
    }

    @Test fun archivedGamesStillCountOnTheLeaderboard() {
        val list = listOf(
            m("live", listOf("Ann", "Bo"), listOf(at("2026-12-10"))),
            m("old", listOf("Ann", "Cy"), listOf(at("2026-03-03"), at("2026-03-04")), archived = true)
        )
        val ann = playerStandings(list).first { it.name == "Ann" }
        assertEquals(3, ann.wins)
    }

    @Test fun archivingSurvivesASaveAndReload() {
        val list = listOf(m("old", listOf("Ann", "Bo"), archived = true), m("live", listOf("Ann", "Cy")))
        val reloaded = Storage.decode(Storage.encode(list))
        assertTrue(reloaded.first { it.id == "old" }.archived)
        assertFalse(reloaded.first { it.id == "live" }.archived)
        // A save from before archiving loads as not archived.
        val old = """[{"id":"m1","teams":[{"players":["Ann"]},{"players":["Bo"]}],"history":[]}]"""
        assertFalse(Storage.decode(old).single().archived)
    }
}
