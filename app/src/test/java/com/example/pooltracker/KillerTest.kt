package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class KillerTest {
    private val abc = listOf("Ann", "Bo", "Cy")
    private fun game(shots: String, players: List<String> = abc, lives: Int = 3, black: Boolean = true) =
        KillerGame(players, lives, black, shots.map { KillerShot.fromCode(it)!! })

    @Test fun everyoneTakesOneShotInTurnAndOnlyAMissCostsALife() {
        val b = game("pmp").board()
        assertEquals(listOf(3, 2, 3), b.lives)
        assertEquals("back to the first", 0, b.turn)
        assertEquals(1, b.next)
        assertEquals(3, b.left)
        assertFalse(b.isOver)
        assertNull(b.winner)
    }

    @Test fun theBlackGivesALifeUnlessTheHouseSaysNot() {
        assertEquals(listOf(4, 3, 3), game("b").board().lives)
        assertEquals(listOf(3, 3, 3), game("b", black = false).board().lives)
    }

    @Test fun whoeverIsOutIsSkipped() {
        val b = game("pmp", lives = 1).board()
        assertEquals(listOf(1, 0, 1), b.lives)
        assertEquals(listOf(1), b.out)
        assertEquals("Ann again", 0, b.turn)
        assertEquals("then Cy, not Bo", 2, b.next)
    }

    @Test fun theLastOneLeftWinsAndNothingCountsAfterThat() {
        val b = game("mpm", lives = 1).board()
        assertTrue(b.isOver)
        assertEquals("Bo", b.winner)
        assertNull(b.next)
        assertEquals(listOf("Bo", "Cy", "Ann"), b.finishOrder())
        assertEquals("shots after the win change nothing", b, game("mpmmmb", lives = 1).board())
        val won = game("mpm", lives = 1)
        assertSame(won, won.after(KillerShot.MISSED))
    }

    @Test fun theLineSaysWhatTheLastShotDid() {
        assertNull(game("").board().lastLine())
        assertEquals("Ann potted · still 3 lives", game("p").board().lastLine())
        assertEquals("Ann missed · 2 lives left", game("m").board().lastLine())
        assertEquals("Ann missed · 1 life left", game("mppm").board().lastLine())
        assertEquals("Ann potted the black · 4 lives", game("b").board().lastLine())
        assertEquals("Ann is out · 2 left in", game("m", lives = 1).board().lastLine())
        assertEquals("Cy is out", game("mpm", lives = 1).board().lastLine())
    }

    /** 400 random games against a table played the plain way, with people standing up as they go out. */
    @Test fun randomGamesMatchATablePlayedByHand() {
        val rnd = Random(8)
        repeat(400) {
            val n = rnd.nextInt(3, 9)
            val lives = KILLER_LIVES.random(rnd)
            val black = rnd.nextBoolean()
            val names = (1..n).map { "P$it" }
            val table = ArrayDeque(names.map { it to lives })
            var g = KillerGame(names, lives, black)
            var taken = 0
            while (table.size > 1) {
                assertEquals(table.first().first, names[g.board().turn])
                assertEquals(table.toMap(), names.zip(g.board().lives).filter { it.second > 0 }.toMap())
                // Misses often enough that every game ends.
                val shot = listOf(KillerShot.POTTED, KillerShot.MISSED, KillerShot.MISSED, KillerShot.BLACK).random(rnd)
                val (who, had) = table.removeFirst()
                val has = when (shot) { KillerShot.MISSED -> had - 1; KillerShot.BLACK -> had + (if (black) 1 else 0); else -> had }
                if (has > 0) table.addLast(who to has)
                val before = g
                g = g.after(shot)
                taken++
                assertEquals("Undo is the shot before", before, g.undone(emptyList()).first)
            }
            assertEquals(table.single().first, g.board().winner)
            assertEquals(taken, g.shots.size)
            assertEquals("everyone finishes once", names.toSet(), g.board().finishOrder().toSet())
            assertEquals(n, g.board().finishOrder().size)
            assertEquals(g, decodeKiller(g.encode()))
        }
    }

    @Test fun aWinIsSavedOnceInTheirOwnMatchupAndCountsForThem() {
        val won = game("mpm", lives = 1)
        assertNull("not while it's going", game("mp", lives = 1).saved(emptyList(), 1000))
        val (saved, m) = won.saved(emptyList(), 1000) { "new" }!!
        assertEquals("new", m.id)
        assertTrue("a new one stays off the home screen", m.archived)
        assertEquals(abc, (1..3).map { m.teamName(it) })
        assertEquals(listOf(GameResult(1000, 2, 1)), m.history)
        assertEquals(m.history.single(), saved.savedResult(listOf(m)))
        assertNull("only once", saved.saved(listOf(m), 2000))
        val bo = playerStandings(listOf(m)).first { it.name == "Bo" }
        assertEquals(1, bo.wins)
    }

    @Test fun theNextGameGoesIntoTheSameMatchupWhateverTheOrder() {
        val (first, m) = game("mpm", lives = 1).saved(emptyList(), 1000) { "new" }!!
        val second = first.again()
        assertEquals("the next one round shoots first", listOf("Bo", "Cy", "Ann"), second.players)
        assertTrue(second.shots.isEmpty())
        assertNull(second.savedAt)
        // Bo misses, Cy misses: Ann wins, and Bo broke.
        val pair = Matchup(id = "pair", teams = listOf(Team(players = listOf("Ann", "Bo")), Team(players = listOf("Cy")), Team(players = listOf("Di"))))
        val (again, updated) = second.after(KillerShot.MISSED).after(KillerShot.MISSED).saved(listOf(pair, m), 2000) { error("has one") }!!
        assertEquals("new", updated.id)
        assertEquals(listOf(GameResult(1000, 2, 1), GameResult(2000, 1, 2)), updated.history)
        assertFalse(again.madeMatchup)
    }

    @Test fun undoingTheWinningShotTakesTheGameBackOut() {
        val other = Matchup(id = "other", teams = listOf(Team(players = listOf("Ann")), Team(players = listOf("Bo"))))
        val (first, m) = game("mpm", lives = 1).saved(listOf(other), 1000) { "new" }!!
        val (before, left) = first.undone(listOf(other, m))
        assertEquals(game("mp", lives = 1), before)
        assertEquals("the matchup made for it goes too", listOf(other), left)
        // The second game in it: only that game goes.
        val (second, two) = first.again().after(KillerShot.MISSED).after(KillerShot.MISSED).saved(listOf(m), 2000)!!
        assertEquals(m.history, second.undone(listOf(two)).second!!.single().history)
        assertNull("a shot that didn't win changes no matchup", game("pm").undone(listOf(other)).second)
        assertNull("nor does a game already deleted in History", first.undone(listOf(other)).second)
    }

    @Test fun aSavedGameComesBackWholeOrNotAtAll() {
        val g = KillerGame(abc, 5, false, listOf(KillerShot.POTTED, KillerShot.BLACK, KillerShot.MISSED), "id", 99, true)
        assertEquals(g, decodeKiller(g.encode()))
        assertNull(decodeKiller(null))
        assertNull(decodeKiller("nonsense"))
        assertNull("two players", decodeKiller(KillerGame(listOf("Ann", "Bo")).encode()))
        assertNull("the same name twice", decodeKiller(KillerGame(listOf("Ann", "Bo", "ann")).encode()))
        assertNull("a shot it doesn't know", decodeKiller(g.encode().replace("pbm", "pxm")))
    }

    @Test fun aRenameFollowsIntoTheGame() {
        assertEquals(listOf("Ann", "Bob", "Cy"), game("p").renamed("bo", "Bob").players)
        assertEquals("not onto someone who's playing", abc, game("p").renamed("bo", "Cy").players)
    }

    @Test fun aBounceIsNotTheNextPlayersShot() {
        assertTrue(killerTakesTap(null, 5))
        assertFalse(killerTakesTap(1000, 1000 + KILLER_TAP_GUARD_MS - 1))
        assertTrue(killerTakesTap(1000, 1000 + KILLER_TAP_GUARD_MS))
    }
}
