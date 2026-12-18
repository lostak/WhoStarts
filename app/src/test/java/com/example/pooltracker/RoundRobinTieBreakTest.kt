package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The round-robin table's tie-breaks, each worked out by hand: most wins, then head to head
 * (only when exactly two are level), then game difference, then games won, then the higher
 * seed. Also the table part-way through, when two level players haven't met yet.
 */
class RoundRobinTieBreakTest {
    private val t0 = 1_800_000_000_000L
    private var clock = t0
    private var ids = 0
    private fun newId() = "m${++ids}"

    private fun roundRobin(vararg names: String, raceTo: Int) = Tournament(
        id = "rr", name = "League night", format = TournamentFormat.ROUND_ROBIN, players = names.toList(),
        raceTo = raceTo, handicap = false, seeding = Seeding.RANDOM, createdAt = t0
    )

    /** Plays seeds [a] v [b] out through real matchups: [winner] takes the race, the loser gets [loserGames]. */
    private fun Tournament.play(ms: List<Matchup>, a: Int, b: Int, winner: Int, loserGames: Int): Pair<Tournament, List<Matchup>> {
        val start = startMatch(roundRobinId(a, b), ms, emptyMap(), ++clock, ::newId)
        assertNotNull("rr$a-$b should be ready", start)
        val m = start!!.matchups.first { it.id == start.matchupId }
        val winTeam = m.teams.indexOfFirst { t -> t.players.any { playerKey(it) == playerKey(players[winner]) } } + 1
        var cur = m
        repeat(loserGames) { cur = cur.withResultRecorded(3 - winTeam, ++clock)!!.first }
        repeat(m.currentRace()!!.targetFor(winTeam)) { cur = cur.withResultRecorded(winTeam, ++clock)!!.first }
        val next = start.matchups.map { if (it.id == cur.id) cur else it }
        return start.tournament.synced(next) to next
    }

    private class Run(var t: Tournament, var ms: List<Matchup> = emptyList())

    private fun Run.game(a: Int, b: Int, winner: Int, loserGames: Int) {
        t.play(ms, a, b, winner, loserGames).let { (nt, nm) -> t = nt; ms = nm }
    }

    @Test fun threeLevelOnWinsGoByGameDifferenceNotHeadToHead() {
        // A cycle, race to 2: Ann beats Bo 2-0, Bo beats Cy 2-1, Cy beats Ann 2-1. Everyone won 1.
        // Ann: for 2+1 = 3, against 0+2 = 2, +1. Bo: 0+2 = 2 v 2+1 = 3, -1. Cy: 1+2 = 3 v 2+1 = 3, 0.
        val r = Run(roundRobin("Ann", "Bo", "Cy", raceTo = 2))
        r.game(0, 1, winner = 0, loserGames = 0)
        r.game(1, 2, winner = 1, loserGames = 1)
        r.game(0, 2, winner = 2, loserGames = 1)
        val s = r.t.state()
        assertEquals(listOf(0, 2, 1), s.table.map { it.seed })
        assertEquals(listOf(1, 1, 1), s.table.map { it.won })
        assertEquals(listOf(3 to 2, 3 to 3, 2 to 3), s.table.map { it.gamesFor to it.gamesAgainst })
        assertEquals(listOf(1, 0, -1), s.table.map { it.gameDifference })
        assertEquals("all three played, so it's over", 0, s.champion)
    }

    @Test fun gamesWonSplitsALevelGameDifference() {
        // Race to 3, four players, part-way: Bo beats Cy 3-0, Di beats Bo 3-2, Ann beats Cy 3-1.
        // Ann, Bo and Di have 1 win each (three level: no head to head).
        // Ann +2 with 3 games; Bo +3 then -1 = +2 with 3+2 = 5 games; Di +1. Bo is above Ann on games won.
        val r = Run(roundRobin("Ann", "Bo", "Cy", "Di", raceTo = 3))
        r.game(1, 2, winner = 1, loserGames = 0)
        r.game(1, 3, winner = 3, loserGames = 2)
        r.game(0, 2, winner = 0, loserGames = 1)
        val s = r.t.state()
        assertEquals(listOf(1, 0, 3, 2), s.table.map { it.seed })
        assertEquals(listOf(2, 2, 1, -5), s.table.map { it.gameDifference })
        assertEquals(listOf(5, 3, 3, 1), s.table.map { it.gamesFor })
        assertEquals(listOf(2, 1, 1, 2), s.table.map { it.played })
        assertNull("three of six matches left", s.champion)
    }

    @Test fun twoLevelPlayersWhoHaveNotMetGoByGameDifference() {
        // Ann beats Cy 3-1, Bo beats Di 3-0: Ann and Bo level on one win and haven't met.
        val r = Run(roundRobin("Ann", "Bo", "Cy", "Di", raceTo = 3))
        r.game(0, 2, winner = 0, loserGames = 1)
        r.game(1, 3, winner = 1, loserGames = 0)
        assertEquals(listOf(1, 0, 2, 3), r.t.state().table.map { it.seed })
        // Cy (-2) above Di (-3) the same way, at the bottom.
    }

    @Test fun headToHeadBeatsGameDifferenceForExactlyTwo() {
        // Race to 3. Ann thrashes Cy and Di but loses to Bo 2-3; Bo beats Di 3-2 and loses to Cy 2-3; Di beats Cy 3-0.
        // Ann and Bo level on 2 wins: Ann's +5 against Bo's +1, but Bo beat Ann, so Bo is first.
        // Cy and Di level on 1 win: Cy -5, Di -1, and Di beat Cy too.
        val r = Run(roundRobin("Ann", "Bo", "Cy", "Di", raceTo = 3))
        r.game(0, 2, winner = 0, loserGames = 0)
        r.game(0, 3, winner = 0, loserGames = 0)
        r.game(0, 1, winner = 1, loserGames = 2)
        r.game(1, 3, winner = 1, loserGames = 2)
        r.game(1, 2, winner = 2, loserGames = 2)
        r.game(2, 3, winner = 3, loserGames = 0)
        val s = r.t.state()
        assertEquals(listOf(1, 0, 3, 2), s.table.map { it.seed })
        assertEquals(listOf(2, 2, 1, 1), s.table.map { it.won })
        assertEquals(listOf(1, 5, -1, -5), s.table.map { it.gameDifference })
        assertEquals("the league's winner is the top of the table", 1, s.champion)
    }

    @Test fun nothingPlayedIsSeedOrder() {
        val s = roundRobin("Ann", "Bo", "Cy", "Di", "Ed", raceTo = 2).state()
        assertEquals(listOf(0, 1, 2, 3, 4), s.table.map { it.seed })
        assertEquals(List(5) { 0 }, s.table.map { it.played })
        // Five players: someone sits out each of the five rounds, each player exactly once.
        assertEquals(5, s.rounds.size)
        assertEquals(listOf(0, 1, 2, 3, 4), s.sittingOut.filterNotNull().sorted())
        assertEquals(10, s.totalMatches)
    }
}
