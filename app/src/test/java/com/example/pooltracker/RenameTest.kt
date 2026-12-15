package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for renaming a player everywhere, or merging two spellings of one person. */
class RenameTest {
    private fun team(id: String, vararg players: String, name: String? = null) =
        Team(name = name, players = players.toList(), id = id, colorArgb = 0x112233)

    private fun games(vararg winners: Int) =
        winners.mapIndexed { i, w -> GameResult(i * 10L, w, breakerTeam = if (i == 0) null else 1) }.toMutableList()

    private val annBo = Matchup(
        id = "m1",
        teams = listOf(team("a", "Ann"), team("b", "Bo")),
        history = games(1, 2, 1),
        firstBreakerId = "b",
        races = listOf(Race(startedAt = 0L, target = 3))
    )
    private val doubles = Matchup(
        id = "m2",
        teams = listOf(team("ac", "ann ", "Cy"), team("de", "Dee", "Ed")),
        history = games(2, 2),
        archived = true
    )
    private val cyDave = Matchup(
        id = "m3",
        teams = listOf(team("c", "Cy"), team("d", "Dave")),
        history = games(1)
    )
    private val david = Matchup(
        id = "m4",
        teams = listOf(team("d2", "David"), team("e", "Ed")),
        history = games(1, 1, 2, 1)
    )
    private val all = listOf(annBo, doubles, cyDave, david)

    @Test fun renamingReachesEveryMatchupAndEverySpellingArchivedOnesToo() {
        val plan = planPlayerRename(all, "Ann", "Anne")
        assertTrue(plan.canApply)
        assertFalse(plan.isMerge)
        assertEquals("Anne", plan.to)
        assertEquals(2, plan.changedMatchups)
        assertEquals(5, plan.changedGames)
        assertEquals(listOf("Anne"), plan.matchups[0].teams[0].players)
        // "ann " was the same person to the leaderboard, so it's renamed too, partner kept.
        assertEquals(listOf("Anne", "Cy"), plan.matchups[1].teams[0].players)
        assertTrue(plan.matchups[1].archived)
        // Matchups without Ann are left exactly as they were.
        assertSame(cyDave, plan.matchups[2])
        assertSame(david, plan.matchups[3])
    }

    @Test fun onlyNamesChangeNotResultsTossRacesColoursOrIds() {
        val renamed = planPlayerRename(all, "Ann", "Anne").matchups[0]
        assertEquals(annBo.history, renamed.history)
        assertEquals("b", renamed.firstBreakerId)
        assertEquals(annBo.races, renamed.races)
        assertEquals(annBo.teams.map { it.id }, renamed.teams.map { it.id })
        assertEquals(annBo.teams.map { it.colorArgb }, renamed.teams.map { it.colorArgb })
        assertEquals(annBo.id, renamed.id)
    }

    @Test fun theLeaderboardFollowsTheNewName() {
        val after = playerStandings(planPlayerRename(all, "Ann", "Anne").matchups)
        assertNull(after.find { playerKey(it.name) == "ann" })
        val anne = after.single { it.name == "Anne" }
        assertEquals(5, anne.games)
        assertEquals(2, anne.wins)
        assertEquals(2, anne.matchups)
    }

    @Test fun typedNamesAreTidied() {
        val plan = planPlayerRename(all, "Ann", "  Ann   Lee ")
        assertEquals("Ann Lee", plan.to)
        assertEquals(listOf("Ann Lee"), plan.matchups[0].teams[0].players)
        assertEquals("Ann Lee", cleanPlayerName("Ann\tLee"))
    }

    @Test fun blankOrUnchangedNamesCantBeSaved() {
        val blank = planPlayerRename(all, "Bo", "   ")
        assertEquals(RenameProblem.BLANK, blank.problem)
        assertFalse(blank.canApply)
        assertSame(all, blank.matchups)

        val same = planPlayerRename(all, "Bo", " Bo ")
        assertEquals(RenameProblem.UNCHANGED, same.problem)
        assertFalse(same.canApply)
        assertEquals(0, same.changedMatchups)
    }

    @Test fun fixingCapitalisationOnlyTouchesTheOddSpellings() {
        // "Ann" and "ann " are one player; typing "Ann" tidies the second only.
        val plan = planPlayerRename(all, "Ann", "Ann")
        assertTrue(plan.canApply)
        assertFalse(plan.isMerge)
        assertEquals(1, plan.changedMatchups)
        assertSame(annBo, plan.matchups[0])
        assertEquals(listOf("Ann", "Cy"), plan.matchups[1].teams[0].players)
    }

    @Test fun typingSomeoneElsesNameMergesUnderTheirSpelling() {
        val plan = planPlayerRename(all, "Dave", "david")
        assertTrue(plan.canApply)
        assertTrue(plan.isMerge)
        assertEquals("David", plan.mergeInto)
        assertEquals("David", plan.to)
        assertEquals(1, plan.mergeMatchups)
        assertEquals(4, plan.mergeGames)
        assertEquals(1, plan.changedMatchups)
        assertEquals(1, plan.changedGames)

        val david = playerStandings(plan.matchups).single { it.name == "David" }
        assertEquals(5, david.games)
        assertEquals(2, david.matchups)
        assertNull(playerStandings(plan.matchups).find { it.name == "Dave" })
    }

    @Test fun playersAtTheSameTableCantBeMerged() {
        // Ann plays against Bo, and with Cy: neither can be her.
        val vsBo = planPlayerRename(all, "Ann", "Bo")
        assertEquals(RenameProblem.SAME_TABLE, vsBo.problem)
        assertFalse(vsBo.canApply)
        assertEquals(listOf(annBo), vsBo.clashes)
        assertSame(all, vsBo.matchups)

        val partner = planPlayerRename(all, "Ann", "cy")
        assertEquals(RenameProblem.SAME_TABLE, partner.problem)
        assertEquals(listOf(doubles), partner.clashes)
        assertEquals("Cy", partner.to)
    }

    @Test fun aTeamWithoutPlayerNamesIsRenamedByItsTeamName() {
        val sharks = Matchup(
            id = "m5",
            teams = listOf(team("s", name = "The Sharks"), team("j", "Jo", name = "Jets")),
            history = games(1, 2)
        )
        val plan = planPlayerRename(listOf(sharks), "the sharks", "Sharks")
        assertTrue(plan.canApply)
        assertEquals("Sharks", plan.matchups[0].teams[0].name)
        assertEquals(emptyList<String>(), plan.matchups[0].teams[0].players)
        // A team name over named players isn't a player, so it's never renamed.
        assertEquals(RenameProblem.UNCHANGED, planPlayerRename(listOf(sharks), "Jets", "Planes").problem)
        assertEquals("Jets", plan.matchups[0].teams[1].name)
    }

    @Test fun aNameThatWouldAppearTwiceInOneTeamIsKeptOnce() {
        val twice = Matchup(id = "m6", teams = listOf(team("x", "Al", "AL "), team("y", "Bea")), history = games(1))
        val plan = planPlayerRename(listOf(twice), "Al", "Alan")
        assertEquals(listOf("Alan"), plan.matchups[0].teams[0].players)
    }

    @Test fun renamingBackPutsEverythingAsItWas() {
        val there = planPlayerRename(all, "Ann", "Anne").matchups
        val back = planPlayerRename(there, "Anne", "Ann").matchups
        assertEquals(annBo, back[0])
        // The odd spelling "ann " comes back as "Ann", which the leaderboard counts the same.
        assertEquals(playerStandings(all).map { it.games to it.wins }, playerStandings(back).map { it.games to it.wins })
    }
}
