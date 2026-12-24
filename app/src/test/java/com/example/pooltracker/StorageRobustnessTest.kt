package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The saved JSON when it isn't what this version writes: older saves, a hand-edited backup, a
 * field of the wrong kind. Each odd piece is dropped or read as its default, and everything
 * around it still loads. (Synthetic names only.)
 */
class StorageRobustnessTest {
    private fun one(json: String) = Storage.decode(json).single()

    @Test fun teamsOfEveryShapeLoad() {
        val m = one("""[{"id":"m1","teams":[
            {"id":"a","name":"Stripes","players":["Ann","Bo"],"colorArgb":-16776961},
            {"id":"","players":["Cy"]},
            {"id":null,"name":null,"players":["Di"],"colorArgb":null},
            ["Ed","Flo"],
            "not a team"]}]""")
        assertEquals(listOf("a", "m1/team2", "m1/team3", "m1/team4", "m1/team5"), m.teams.map { it.id })
        assertEquals(listOf("Stripes", "Cy", "Di", "Ed & Flo", "Unnamed"), m.teams.map { it.displayName() })
        assertEquals(-16776961, m.teams[0].colorArgb)
        assertNull(m.teams[2].colorArgb)
        assertEquals(emptyList<String>(), m.teams[4].players)
    }

    @Test fun aMatchupWithFewerThanTwoTeamsIsSkippedTheRestLoad() {
        val got = Storage.decode("""[
            {"id":"solo","teams":[["Ann"]]},
            {"id":"half","teamA":["Ann"]},
            {"id":"ok","teamA":["Ann"],"teamB":["Bo"]}]""")
        assertEquals(listOf("ok"), got.map { it.id })
    }

    @Test fun resultsAndSettingsThatPointNowhereAreDropped() {
        val m = one("""[{"id":"m1","teams":[["Ann"],["Bo"]],
            "history":[{"timestamp":1,"winnerTeam":1,"breakerTeam":2},
                       {"timestamp":2,"winnerTeam":3},
                       {"timestamp":3,"winnerTeam":0},
                       {"timestamp":4,"winnerTeam":2,"breakerTeam":7},
                       {"timestamp":5,"winnerTeam":2,"breakerTeam":null}],
            "solidsTeam":5,"breakRule":"no-such-rule","rackStartedAt":null}]""")
        assertEquals(listOf(1L, 4L, 5L), m.history.map { it.timestamp })
        assertEquals(listOf(2, null, null), m.history.map { it.breakerTeam })
        assertNull(m.solidsTeam)
        assertEquals(BreakRule.fromStorage(""), m.breakRule)
        assertNull(m.rackStartedAt)
        assertFalse(m.archived)
        assertTrue(m.races.isEmpty())
    }

    @Test fun racesThatDoNotFitAreSkippedOrReadAsEven() {
        val m = one("""[{"id":"m1","teams":[["Ann"],["Bo"]],"races":[
            {"target":1,"startedAt":10},
            {"target":0,"startedAt":11},
            {"target":26,"startedAt":12},
            {"target":5},
            "nope",
            {"target":5,"startedAt":13,"targets":[5,3]},
            {"target":5,"startedAt":14,"targets":[4,3]},
            {"target":5,"startedAt":15,"targets":[5,26]},
            {"target":4,"startedAt":16,"targets":[4,4]},
            {"target":25,"startedAt":17}]}]""")
        // 0, 26 and a race with no start are skipped; a tournament's race to 1 stays
        assertEquals(listOf(10L, 13L, 14L, 15L, 16L, 17L), m.races.map { it.startedAt })
        assertEquals(listOf(1, 5, 5, 5, 4, 25), m.races.map { it.target })
        assertEquals(listOf(5, 3), m.races[1].targets)                 // a handicap that fits
        assertFalse("longest isn't the target: even", m.races[2].isHandicapped)
        assertFalse("a spot past 25: even", m.races[3].isHandicapped)
        assertFalse("everyone on 4 is just an even race", m.races[4].isHandicapped)
        assertEquals(3, m.races[1].targetFor(2))
        assertEquals(5, m.races[2].targetFor(2))
    }

    @Test fun whatIsWrittenIsWhatIsRead() {
        val m = one("""[{"id":"m1","teams":[{"id":"a","players":["Ann"]},{"id":"b","name":"B team","players":["Bo","Cy"],"colorArgb":5}],
            "history":[{"timestamp":7,"winnerTeam":2,"breakerTeam":1}],"solidsTeam":2,"breakRule":"loser",
            "firstBreakerTeamId":"b","rackStartedAt":9,"archived":true,
            "races":[{"target":5,"startedAt":6,"targets":[5,3]},{"target":3,"startedAt":8}]}]""")
        assertEquals(m, one(Storage.encode(listOf(m))))
        assertEquals(m, one(Storage.encode(listOf(one(Storage.encode(listOf(m)))))))
        assertTrue(m.archived)
        assertEquals(9L, m.rackStartedAt)
        assertEquals("b", m.firstBreakerId)
    }

    @Test fun tournamentsWithMissingOrBadFieldsAreSkippedOneByOne() {
        val good = """"format":"knockout","players":["Ann","Bo","Cy"]"""
        val tooMany = (1..17).joinToString(",") { "\"P$it\"" }
        val got = Storage.decodeTournaments("""[
            42,
            {"id":"","name":"No id",$good},
            {"name":"No id at all",$good},
            {"id":"np","format":"knockout"},
            {"id":"blank","format":"knockout","players":["Ann"," ","Cy"]},
            {"id":"big","format":"roundRobin","players":[$tooMany]},
            {"id":"ok","name":"  ",$good,"raceTo":26,"handicap":true,"createdAt":"soon"},
            {"id":"hc","name":"Handicap night",$good,"raceTo":1,"handicap":true}]""")
        assertEquals(listOf("ok", "hc"), got.map { it.id })
        val ok = got[0]
        assertEquals("Tournament", ok.name)
        assertEquals(DEFAULT_TOURNAMENT_RACE, ok.raceTo)              // 26 is past the longest race
        assertTrue(ok.handicap)                                       // a handicap on the default race of 3
        assertEquals(0L, ok.createdAt)
        assertFalse("no handicap on single games", got[1].handicap)
        assertEquals(1, got[1].raceTo)
    }

    @Test fun matchRecordsWithBadFieldsKeepWhatTheyCan() {
        val t = Storage.decodeTournaments("""[{"id":"t","format":"roundRobin","players":["Ann","Bo","Cy"],"raceTo":3,"matches":[
            {"players":["Ann","Bo"]},
            {"match":"rr0-1","players":["Ann","Bo"],"scores":[2,-1],"targets":[3,26],"winner":null,
             "matchupId":null,"raceStartedAt":null,"endedAt":null},
            {"match":"rr0-2","players":["Ann","Cy"],"scores":[3,1,0],"targets":[3,2],"winner":0,"matchupId":"m9",
             "raceStartedAt":100,"endedAt":200},
            {"match":"rr1-2","players":["Bo",""]},
            {"match":"rr1-2","players":["Bo","Cy"],"walkover":true,"winner":1,"endedAt":300}]}]""").single()
        assertEquals(listOf("rr0-1", "rr0-2", "rr1-2"), t.records.map { it.matchId })
        val (a, b, c) = t.records
        assertEquals(listOf(0, 0), a.scores)                          // a negative score: back to 0-0
        assertEquals(emptyList<Int>(), a.targets)                     // a target past 25: none
        assertNull(a.winner); assertNull(a.matchupId); assertNull(a.raceStartedAt); assertNull(a.endedAt)
        assertEquals(listOf(0, 0), b.scores)                          // three scores for two players
        assertEquals(listOf(3, 2), b.targets)
        assertEquals(0, b.winner)
        assertEquals("m9", b.matchupId)
        assertEquals(100L, b.raceStartedAt)
        assertEquals(200L, b.endedAt)
        assertTrue(c.walkover)
        assertEquals(1, c.winner)
        assertEquals(t, Storage.decodeTournaments(Storage.encodeTournaments(listOf(t))).single())
    }

    private val ann = """{"id":"m1","teams":[["Ann"],["Bo"]],"history":[{"timestamp":5,"winnerTeam":1}]}"""
    private val cy = """{"id":"m2","teams":[["Cy"],["Di"]],"history":[{"timestamp":6,"winnerTeam":2},{"timestamp":7,"winnerTeam":1}]}"""

    @Test fun oneDamagedMatchupDoesNotTakeTheOthersWithIt() {
        val broken = """{"id":"m2","teams":[["Cy"],["Di"]],"history":[{"timestamp":"soon"}]}"""
        assertTrue(runCatching { Storage.decode("[$ann,$broken]") }.isFailure)
        assertEquals(listOf("m1"), Storage.rescue("[$ann,$broken]", null).map { it.id })
        val got = Storage.rescue("[$ann,$broken]", "[$cy]")
        assertEquals("the day's copy fills in the one that can't be read", listOf("m1", "m2"), got.map { it.id })
        assertEquals(listOf(6L, 7L), got[1].history.map { it.timestamp })
    }

    @Test fun aSaveCutOffHalfwayComesBackFromTheCopy() {
        val saved = "[$ann,$cy]"
        assertEquals(Storage.decode(saved), Storage.rescue(saved.dropLast(20), saved))
        assertTrue(Storage.rescue("not json", null).isEmpty())
        assertTrue(Storage.rescue("not json", "nor this").isEmpty())
    }

    @Test fun whatTheSaveStillHasWinsOverTheOlderCopy() {
        val newer = ann.replace("\"timestamp\":5", "\"timestamp\":9")
        val got = Storage.rescue("[$newer,{}]", "[$ann]")
        assertEquals(listOf(9L), got.single().history.map { it.timestamp })
    }
}
