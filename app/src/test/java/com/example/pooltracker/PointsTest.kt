package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PointsTest {
    private val t0 = 1_766_000_000_000L
    private val ab = Matchup(id = "m", teams = listOf(Team(players = listOf("Ann"), id = "a"), Team(players = listOf("Bo"), id = "b")))
    private fun game(taps: String, one: Int = 100, two: Int = one) =
        newPointsGame(ab, listOf(one, two))!!.copy(taps = taps.map { PointsTap.fromCode(it)!! })

    @Test fun everyBallIsAPointAndAFoulTakesOneAway() {
        val b = game("aaabbA").board()
        assertEquals(listOf(2, 2), b.points)
        assertEquals(98, b.needs(0))
        assertEquals("a score can go below 0", listOf(0, -2), game("BB").board().points)
        assertEquals(102, game("BB").board().needs(1))
    }

    @Test fun aRunEndsWithTheTurnAFoulOrTheOtherSidesBall() {
        assertEquals(3 to 0, game("aaa").board().let { it.run to it.runSide })
        assertNull("End turn", game("aaam").board().runSide)
        assertNull("a foul", game("aaaA").board().runSide)
        val b = game("aaamaabbbb").board()
        assertEquals(listOf(3, 4), b.bestRuns)
        assertEquals(4 to 1, b.run to b.runSide)
        assertEquals("a new turn starts at 1", 1, game("aama").board().run)
        assertEquals("the foul's point is still in the run they had", listOf(2, 0), game("aaA").board().bestRuns)
    }

    @Test fun firstToTheirOwnNumberWinsAndNothingCountsAfterThat() {
        val b = game("aabbb", one = 3, two = 3).board()
        assertEquals(1, b.winner)
        assertEquals(listOf(2, 3), b.points)
        assertEquals("a handicap: Bo only needs 2", 1, game("aabb", one = 3, two = 2).board().winner)
        assertEquals(b, game("aabbbaaa", one = 3).board())
        val won = game("aabbb", one = 3)
        assertSame(won, won.after(PointsTap.BALL_1))
        val fresh = game("")
        assertSame("no turn to end yet", fresh, fresh.after(PointsTap.MISS))
        assertEquals(1, fresh.after(PointsTap.BALL_1).taps.size)
    }

    /** 500 random games to random numbers against a score kept the plain way. */
    @Test fun randomGamesMatchAScoreKeptByHand() {
        val r = Random(14)
        repeat(500) {
            val targets = listOf(r.nextInt(1, 30), r.nextInt(1, 30))
            var g = newPointsGame(ab, targets)!!
            val score = intArrayOf(0, 0)
            val best = intArrayOf(0, 0)
            val turn = mutableListOf<Int>()
            var won: Int? = null
            repeat(120) {
                val tap = PointsTap.entries[listOf(0, 0, 0, 1, 1, 1, 2, 3, 4)[r.nextInt(9)]]
                g = g.after(tap)
                if (won == null) when (tap) {
                    PointsTap.BALL_1, PointsTap.BALL_2 -> {
                        val s = if (tap == PointsTap.BALL_1) 0 else 1
                        if (turn.any { it != s }) turn.clear()
                        turn += s
                        score[s]++
                        if (turn.size > best[s]) best[s] = turn.size
                        if (score[s] == targets[s]) won = s
                    }
                    PointsTap.FOUL_1 -> { score[0]--; turn.clear() }
                    PointsTap.FOUL_2 -> { score[1]--; turn.clear() }
                    PointsTap.MISS -> turn.clear()
                }
            }
            val b = g.board()
            assertEquals(score.toList(), b.points)
            assertEquals(best.toList(), b.bestRuns)
            assertEquals(won, b.winner)
            assertEquals("saved and read back", listOf(g), decodePoints(encodePoints(listOf(g))))
        }
    }

    @Test fun theWinIsAnOrdinaryGameWithItsPointsAndUndoTakesItOut() {
        val before = ab.copy(history = mutableListOf(GameResult(t0, 2, 1)))
        assertNull("still going", game("aab", one = 3).saved(before, t0 + 5))
        val won = game("aaba", one = 3)
        val (saved, m) = won.saved(before, t0 + 5)!!
        assertEquals(2, m.history.size)
        assertEquals(1, m.history.last().winnerTeam)
        assertEquals(listOf(3, 1), m.history.last().points)
        assertEquals("whoever the card said would break", before.nextBreaker(), m.history.last().breakerTeam)
        assertNull("never saved twice", saved.saved(m, t0 + 6))
        assertEquals("3–1", m.history.last().pointsLine())
        val (back, without) = saved.undone(m)
        assertEquals(before.history, without!!.history)
        assertEquals("aab", back.taps.map { it.code }.joinToString(""))
        assertNull(back.savedAt)
        assertNotNull("and it can be won again", back.after(PointsTap.BALL_1).saved(without, t0 + 9))
        assertNull("deleted from History meanwhile: only the tap comes back", saved.undone(before).second)
        assertTrue(saved.again().let { it.taps.isEmpty() && it.savedAt == null && it.targets == won.targets })
    }

    @Test fun aPointsWinCountsInARace() {
        val racing = ab.copy(races = listOf(Race(target = 1, startedAt = t0)))
        val m = game("a", one = 1).saved(racing, t0 + 5)!!.second
        assertEquals(1, m.justFinishedRace(t0 + 6)?.winner)
    }

    @Test fun theGameStaysWithItsTwoSides() {
        val g = game("aab")
        assertEquals(g, listOf(g).forMatchup(ab))
        assertEquals("renamed", g, listOf(g).forMatchup(ab.copy(teams = ab.teams.map { it.copy(name = "New") })))
        assertNull("another side", listOf(g).forMatchup(ab.copy(teams = listOf(ab.teams[0], Team(id = "c")))))
        assertNull("never saved for the wrong pair", game("a", one = 1).saved(ab.copy(teams = ab.teams.reversed()), t0))
        assertNull("three sides", newPointsGame(ab.copy(teams = ab.teams + Team(id = "c")), listOf(8, 8)))
        assertNull(newPointsGame(ab, listOf(0, 8)))
        assertNull(newPointsGame(ab, listOf(8, 501)))
        val many = (1..30).fold(emptyList<PointsGame>()) { l, i -> l.with(g.copy(matchupId = "m$i")) }
        assertEquals((11..30).map { "m$it" }, many.map { it.matchupId })
        assertEquals("one a matchup", 1, listOf(g).with(g.again()).size)
    }

    @Test fun pointsFollowTheirTeamsAndGoWhenTheWinnerIsChanged() {
        val r = GameResult(t0, 1, 2, null, listOf(100, 64))
        val m = ab.copy(history = mutableListOf(r))
        val swapped = m.withTeams(ab.teams.reversed()).history.single()
        assertEquals(2, swapped.winnerTeam)
        assertEquals(listOf(64, 100), swapped.points)
        assertEquals("100–64", swapped.pointsLine())
        assertEquals("fixing who broke keeps them", listOf(100, 64), m.withResultFixed(r, 1, 1).history.single().points)
        assertNull("the other side won: not by those points", m.withResultFixed(r, 2, 2).history.single().points)
        assertNull(m.withWinnerChanged(r, 2).history.single().points)
        assertNull("a third team has none", m.withTeams(ab.teams + Team(id = "c")).history.single().points)
    }

    @Test fun mergingABackupTurnsThePointsRound() {
        val here = ab.copy(history = mutableListOf(GameResult(t0, 1)))
        val there = Matchup(id = "x", teams = ab.teams.reversed(), history = mutableListOf(GameResult(t0 + 9, 1, null, null, listOf(50, 31))))
        val got = mergeBackup(listOf(here), listOf(there)).matchups.single().history.last()
        assertEquals(2, got.winnerTeam)
        assertEquals(listOf(31, 50), got.points)
    }

    @Test fun oddSavedPointsAreLeftOut() {
        val good = game("aab")
        val text = encodePoints(listOf(good, good.copy(matchupId = "bad", targets = listOf(0, 5))))
        assertEquals(listOf(good), decodePoints(text))
        assertEquals(emptyList<PointsGame>(), decodePoints("not json"))
        assertEquals(emptyList<PointsGame>(), decodePoints(null))
        val history = Storage.encode(listOf(ab.copy(history = mutableListOf(GameResult(t0, 1, null, null, listOf(3, 1))))))
        assertNull("one number for two teams", Storage.decode(history.replace("[3,1]", "[3]")).single().history.single().points)
    }

    @Test fun theWordsSayHowItStands() {
        fun said(taps: String, one: Int = 100, two: Int = one) = game(taps, one, two).let { ab.pointsStatus(it) }
        assertEquals("Tap a side for every ball they pot", said(""))
        assertEquals("Ann at the table", said("a"))
        assertEquals("Ann on a run of 3", said("aaa"))
        assertEquals("End of the turn", said("aaam"))
        assertEquals("Bo won 2–1", said("abb", 2))
        assertEquals("Ann won 1–(−2)", said("BBa", 1))
        assertEquals("100/75", game("", 100, 75).lengthLabel())
        assertEquals("Ann, 3 points of 100, on a run of 3, best run 3", ab.pointsDescription(0, game("aaa").board()))
        assertEquals("Bo, 1 point of 75", ab.pointsDescription(1, game("aab", 100, 75).board()))
    }
}
