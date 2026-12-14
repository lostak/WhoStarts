package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for merging a backup into the matchups already on this phone. */
class MergeTest {
    private fun team(id: String, vararg players: String, name: String? = null) =
        Team(name = name, players = players.toList(), id = id)

    private fun games(vararg g: Pair<Long, Int>) = g.map { GameResult(it.first, it.second) }.toMutableList()

    private val annBo = Matchup(
        id = "m1",
        teams = listOf(team("a", "Ann"), team("b", "Bo")),
        history = games(10L to 1, 20L to 2, 30L to 1)
    )
    private val cyEd = Matchup(
        id = "m2",
        teams = listOf(team("c", "Cy"), team("e", "Ed")),
        history = games(5L to 2)
    )

    @Test fun mergingTheSameBackupTwiceAddsNothing() {
        val plan = mergeBackup(listOf(annBo, cyEd), listOf(annBo, cyEd))
        assertTrue(plan.nothingNew)
        assertEquals(listOf(annBo, cyEd), plan.matchups)
        assertEquals(4, plan.alreadyHere)
        assertEquals("Everything in this backup is already on this phone.", plan.summary())
        assertEquals("Nothing new to merge", plan.mergedMessage())
    }

    @Test fun theSameMatchupGetsOnlyTheGamesItLacksInTimeOrder() {
        // The other phone has games 10 and 20, plus two this phone never saw.
        val other = annBo.copy(history = games(10L to 1, 15L to 2, 20L to 2, 40L to 2))
        val plan = mergeBackup(listOf(annBo), listOf(other))
        val merged = plan.matchups.single()
        assertEquals(listOf(10L, 15L, 20L, 30L, 40L), merged.history.map { it.timestamp })
        assertEquals(listOf(1, 2, 2, 1, 2), merged.history.map { it.winnerTeam })
        assertEquals(listOf(MergeGain("Ann vs Bo", 2, 0)), plan.gains)
        assertEquals(2, plan.alreadyHere)
        assertEquals(2, plan.newGames)
        assertTrue(plan.added.isEmpty())
    }

    @Test fun theSameTeamsSetUpOnBothPhonesAreJoinedEvenInAnotherOrderOrCase() {
        // Set up separately: other ids, teams the other way round, names in other case.
        val other = Matchup(
            id = "x9",
            teams = listOf(team("q", "bo "), team("p", "ANN")),
            history = mutableListOf(GameResult(50, 1, 2), GameResult(60, 2, 1))
        )
        val plan = mergeBackup(listOf(annBo), listOf(other))
        val merged = plan.matchups.single()
        assertEquals("m1", merged.id)
        // Bo is team 2 here, so the other phone's team 1 wins become team 2 wins (and its breaks too).
        assertEquals(GameResult(50, 2, 1), merged.history[3])
        assertEquals(GameResult(60, 1, 2), merged.history[4])
        assertEquals(annBo.teams, merged.teams)
    }

    @Test fun doublesTeamsMatchByTheirPlayersInAnyOrder() {
        val here = Matchup(id = "d1", teams = listOf(team("a", "Ann", "Cy"), team("b", "Bo", "Di")), history = games(1L to 1))
        val there = Matchup(id = "d2", teams = listOf(team("y", "Di", "Bo"), team("x", "Cy", "Ann")), history = games(2L to 1))
        val merged = mergeBackup(listOf(here), listOf(there)).matchups.single()
        assertEquals(listOf(1, 2), merged.history.map { it.winnerTeam })
    }

    @Test fun aRenamedTeamStillMatchesByItsId() {
        val renamed = annBo.copy(
            teams = listOf(annBo.teams[0].copy(name = "The Sharks"), annBo.teams[1]),
            history = games(70L to 1)
        )
        val plan = mergeBackup(listOf(annBo), listOf(renamed))
        assertEquals(1, plan.matchups.size)
        assertEquals("Ann", plan.matchups[0].teams[0].displayName())
        assertEquals(4, plan.matchups[0].history.size)
    }

    @Test fun newMatchupsAreAddedWithEverything() {
        val raced = cyEd.copy(races = listOf(Race(3, 4)), archived = true)
        val plan = mergeBackup(listOf(annBo), listOf(raced))
        assertEquals(listOf(annBo, raced), plan.matchups)
        assertEquals(listOf(raced), plan.added)
        assertEquals("Adds 1 matchup and 1 game", plan.summary())
        assertEquals("Merged 1 matchup · 1 game", plan.mergedMessage())
    }

    @Test fun nothingOnThisPhoneIsChangedOrLost() {
        val here = annBo.copy(
            breakRule = BreakRule.LOSER,
            solidsTeam = 2,
            firstBreakerId = "b",
            archived = true,
            teams = listOf(annBo.teams[0].copy(colorArgb = 0x112233), annBo.teams[1])
        )
        val other = annBo.copy(history = games(99L to 2), breakRule = BreakRule.ALTERNATE, archived = false)
        val merged = mergeBackup(listOf(here), listOf(other)).matchups.single()
        assertEquals(BreakRule.LOSER, merged.breakRule)
        assertEquals(2, merged.solidsTeam)
        assertEquals("b", merged.firstBreakerId)
        assertTrue(merged.archived)
        assertEquals(0x112233, merged.teams[0].colorArgb)
        assertTrue(merged.history.containsAll(here.history))
    }

    @Test fun aGameSavedWithAnotherWinnerKeepsThisPhonesResult() {
        val other = annBo.copy(history = games(20L to 1))
        val plan = mergeBackup(listOf(annBo), listOf(other))
        assertTrue(plan.nothingNew)
        assertEquals(1, plan.conflicts)
        assertEquals(annBo.history, plan.matchups.single().history)
        assertTrue(plan.footnote().contains("1 game was saved with a different winner on each phone; this phone's result is kept."))
    }

    @Test fun racesAreJoinedWithoutRepeats() {
        val here = annBo.copy(races = listOf(Race(5, 9)))
        val other = annBo.copy(races = listOf(Race(5, 9), Race(3, 35)))
        val plan = mergeBackup(listOf(here), listOf(other))
        assertEquals(listOf(Race(5, 9), Race(3, 35)), plan.matchups.single().races)
        assertEquals(listOf(MergeGain("Ann vs Bo", 0, 1)), plan.gains)
        assertEquals("Adds 1 race", plan.summary())
        assertEquals(listOf("Ann vs Bo · +1 race"), plan.detailLines())
    }

    @Test fun aDifferentLineUpIsNeverForcedTogether() {
        // A three-way game isn't the head-to-head, even with the same people in it.
        val threeWay = Matchup(id = "t", teams = listOf(team("1", "Ann"), team("2", "Bo"), team("3", "Cy")), history = games(1L to 3))
        val annCy = Matchup(id = "ac", teams = listOf(team("4", "Ann"), team("5", "Cy")), history = games(2L to 1))
        val plan = mergeBackup(listOf(annBo), listOf(threeWay, annCy))
        assertEquals(3, plan.matchups.size)
        assertEquals(annBo, plan.matchups[0])
        assertEquals(2, plan.added.size)
    }

    @Test fun aClashingIdGetsANewOneSoBothAreKept() {
        // Same id, but the backup's teams changed beyond recognition: keep both.
        val other = Matchup(id = "m1", teams = listOf(team("f", "Fay"), team("g", "Gil")), history = games(3L to 1))
        val plan = mergeBackup(listOf(annBo), listOf(other), newId = { "fresh" })
        assertEquals(listOf("m1", "fresh"), plan.matchups.map { it.id })
        assertEquals(annBo, plan.matchups[0])
        assertEquals(other.history, plan.matchups[1].history)
    }

    @Test fun eachMatchupHereIsJoinedOnlyOnce() {
        // Two separately set up "Ann vs Bo" in the backup; only one can join this phone's.
        val one = Matchup(id = "o1", teams = listOf(team("p", "Ann"), team("q", "Bo")), history = games(10L to 1, 11L to 2))
        val two = Matchup(id = "o2", teams = listOf(team("r", "Ann"), team("s", "Bo")), history = games(12L to 1))
        val plan = mergeBackup(listOf(annBo), listOf(two, one))
        // "one" shares game 10 with this phone's matchup, so it's the one joined.
        assertEquals(listOf("m1", "o2"), plan.matchups.map { it.id })
        assertEquals(listOf(10L, 11L, 20L, 30L), plan.matchups[0].history.map { it.timestamp })
    }

    @Test fun teamsWithNoNamesOnlyMatchByTheirId() {
        val blank = Matchup(id = "n1", teams = listOf(team("u"), team("v")), history = games(1L to 1))
        val otherBlank = Matchup(id = "n2", teams = listOf(team("w"), team("z")), history = games(2L to 1))
        assertNull(teamMapping(otherBlank, blank))
        assertEquals(2, mergeBackup(listOf(blank), listOf(otherBlank)).matchups.size)
    }

    @Test fun thePreviewListsNewMatchupsThenGains() {
        val other = annBo.copy(history = games(40L to 2, 41L to 2))
        val fay = Matchup(id = "f", teams = listOf(team("f", "Fay"), team("g", "Gil")), history = games(1L to 1))
        val plan = mergeBackup(listOf(annBo, cyEd), listOf(other, cyEd, fay))
        assertEquals("Adds 1 matchup and 3 games", plan.summary())
        assertEquals(listOf("Fay vs Gil · new · 1 game", "Ann vs Bo · +2 games"), plan.detailLines())
        assertEquals(listOf("Fay vs Gil · new · 1 game", "and 1 more"), plan.detailLines(max = 1))
        assertEquals(
            "1 game is already here, so skipped. Nothing on this phone is changed or removed. You can undo straight after.",
            plan.footnote()
        )
        assertEquals("Merged 1 matchup · 3 games", plan.mergedMessage())
        assertFalse(plan.nothingNew)
    }

    @Test fun mergingIntoAnEmptyPhoneIsTheBackup() {
        val plan = mergeBackup(emptyList(), listOf(annBo, cyEd))
        assertEquals(listOf(annBo, cyEd), plan.matchups)
        assertEquals("Adds 2 matchups and 4 games", plan.summary())
    }
}
