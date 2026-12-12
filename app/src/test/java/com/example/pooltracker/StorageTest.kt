package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** JVM tests for the saved JSON, including saves from before teams had ids. */
class StorageTest {
    // A save from before team ids: the coin toss stored by position (Cy, team 3).
    private val oldSave = """
        [{"id":"m1",
          "teams":[{"players":["Ann"]},{"players":["Bo"]},{"name":"Cy","players":[]}],
          "history":[{"timestamp":1,"winnerTeam":1},{"timestamp":2,"winnerTeam":3}],
          "breakRule":"alternate",
          "firstBreaker":3}]
    """.trimIndent()

    @Test fun anOldSaveGetsStableTeamIdsAndKeepsItsToss() {
        val m = Storage.decode(oldSave).single()
        assertEquals(listOf("m1/team1", "m1/team2", "m1/team3"), m.teams.map { it.id })
        assertEquals("m1/team3", m.firstBreakerId)
        assertEquals(3, m.firstBreaker)
        assertEquals(BreakRule.ALTERNATE, m.breakRule)
        // Loading the same old save again gives the same ids.
        assertEquals(m.teams.map { it.id }, Storage.decode(oldSave).single().teams.map { it.id })
    }

    @Test fun afterMigrationRemovingATeamNoLongerMovesTheToss() {
        val migrated = Storage.decode(oldSave).single()
        val withoutAnn = migrated.withTeams(migrated.teams.drop(1))
        val reloaded = Storage.decode(Storage.encode(listOf(withoutAnn))).single()
        assertEquals("Cy", reloaded.teamName(reloaded.firstBreaker!!))
        assertEquals(listOf(2), reloaded.history.map { it.winnerTeam })
    }

    @Test fun teamIdsAndTheTossRoundTrip() {
        val ann = Team(players = listOf("Ann"), colorArgb = 0xFF112233.toInt())
        val bo = Team(name = "Bo's team", players = listOf("Bo", "Di"))
        val m = Matchup(
            id = "m2",
            teams = listOf(ann, bo),
            history = mutableListOf(GameResult(5, 2)),
            solidsTeam = 1,
            breakRule = BreakRule.LOSER
        ).withFirstBreaker(2)
        val back = Storage.decode(Storage.encode(listOf(m))).single()
        assertEquals(m, back)
        assertEquals(bo.id, back.firstBreakerId)
    }

    @Test fun aTossForATeamThatIsGoneIsDropped() {
        val json = """[{"id":"m3","teams":[{"id":"a","players":["Ann"]},{"id":"b","players":["Bo"]}],
            "history":[],"firstBreakerTeamId":"zzz","firstBreaker":1}]"""
        // A saved id wins over the old position, even when it no longer matches.
        assertNull(Storage.decode(json).single().firstBreakerId)
        assertNull(Storage.decode("""[{"id":"m4","teams":[["Ann"],["Bo"]],"firstBreaker":5}]""").single().firstBreaker)
    }

    @Test fun theOldestTwoTeamFormatStillLoads() {
        val m = Storage.decode("""[{"id":"m5","teamA":["Ann"],"teamB":["Bo"],"history":[{"timestamp":9,"winnerTeam":2}],"firstBreaker":2}]""").single()
        assertEquals(listOf("m5/team1", "m5/team2"), m.teams.map { it.id })
        assertEquals(2, m.firstBreaker)
        assertEquals("Bo", m.teamName(m.lastWinner!!))
    }
}
