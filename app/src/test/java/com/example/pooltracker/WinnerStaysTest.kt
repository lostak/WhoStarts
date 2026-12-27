package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WinnerStaysTest {
    /** The table as the app plays it: each win is saved in the two players' own matchup, as recordLineResult does. */
    private class Table(vararg names: String, maxRun: Int? = null, challengerBreaks: Boolean = false, val teamsSwapped: Boolean = false) {
        var stays = WinnerStays(startedAt = 1000, order = names.toList(), maxRun = maxRun, challengerBreaks = challengerBreaks)
        var matchups = listOf<Matchup>()
        var now = 1000L
        val line get() = stays.line(matchups)

        fun game(winner: String, loser: String, logged: Boolean = true): GameResult {
            now += 10
            val pair = if (teamsSwapped) loser to winner else winner to loser
            val m = pairingMatchup(matchups, pair.first, pair.second)!!
            val team = m.teams.indexOfFirst { playerKey(it.players[0]) == playerKey(winner) } + 1
            val (updated, result) = m.withResultRecorded(team, now)!!
            matchups = matchups.filterNot { it.id == m.id } + updated
            if (logged) stays = stays.copy(logged = stays.logged + now)
            return result
        }
        fun wins(winner: String) = line.pair!!.let { (a, b) -> game(winner, if (a == winner) b else a) }
        fun move(kind: LineMoveKind, player: String) { now += 10; stays = stays.with(now, kind, player) }
        fun undo(r: GameResult) { matchups = matchups.map { it.withoutResult(r) } }
        /** "Ann v Bo | Cy Di" */
        fun show() = line.let { l -> "${l.seats[0] ?: "-"} v ${l.seats[1] ?: "-"} | " + l.waiting.joinToString(" ") }.trim()
    }

    @Test fun theLoserGoesToTheBackAndTheWinnerKeepsTheirSide() {
        val t = Table("Ann", "Bo", "Cy", "Di")
        assertEquals("Ann v Bo | Cy Di", t.show())
        assertNull(t.line.holder)
        t.wins("Bo"); assertEquals("Cy v Bo | Di Ann", t.show())
        t.wins("Bo"); assertEquals("Di v Bo | Ann Cy", t.show())
        assertEquals("Bo", t.line.holder); assertEquals(2, t.line.run)
        t.wins("Di"); assertEquals("Di v Ann | Cy Bo", t.show())
        assertEquals("Di", t.line.holder); assertEquals(1, t.line.run)
        assertEquals("Bo · 2 in a row", t.line.longestLine())
        assertEquals("Ann", t.line.challenger())
    }

    @Test fun itWorksWhicheverWayRoundTheMatchupsTeamsAre() {
        val t = Table("Ann", "Bo", "Cy", teamsSwapped = true)
        t.wins("Bo"); t.wins("Cy"); t.wins("Cy")
        // Bo beat Ann (Cy v Bo), Cy beat Bo (Cy v Ann), Cy beat Ann (Cy v Bo).
        assertEquals("Cy v Bo | Ann", t.show())
        assertEquals(2, t.line.run)
    }

    @Test fun withALimitTheWinnerComesOffTooAheadOfWhoTheyBeat() {
        val t = Table("Ann", "Bo", "Cy", "Di", "Ed", maxRun = 3)
        t.wins("Ann"); t.wins("Ann")
        assertEquals("Ann v Di | Ed Bo Cy", t.show())
        t.wins("Ann")
        assertEquals("Ed v Bo | Cy Ann Di", t.show())
        assertNull("a new pair, so nobody holds it", t.line.holder)
        assertNull(t.line.breaker)
        assertEquals("Ann · 3 in a row", t.line.longestLine())
    }

    @Test fun withALimitAndThreePeopleTheOneTheyBeatStays() {
        val t = Table("Ann", "Bo", "Cy", maxRun = 3)
        t.wins("Ann"); t.wins("Ann"); t.wins("Ann")
        // Beat Bo, Cy, Bo: Cy comes on for Ann, against Bo.
        assertEquals("Cy v Bo | Ann", t.show())
    }

    @Test fun twoPeopleJustPlayOn() {
        val t = Table("Ann", "Bo", maxRun = 3)
        repeat(4) { t.wins("Ann") }
        assertEquals("Ann v Bo |", t.show())
        assertEquals(4, t.line.run)
    }

    @Test fun undoPutsTheLineBack() {
        val t = Table("Ann", "Bo", "Cy", "Di")
        t.wins("Ann")
        val before = t.line
        val last = t.wins("Cy")
        assertEquals("Di v Cy | Bo Ann", t.show())
        t.undo(last)
        assertEquals(before, t.line)
    }

    @Test fun joiningLeavingAndLettingOthersGoFirst() {
        val t = Table("Ann", "Bo", "Cy", "Di", "Ed")
        t.move(LineMoveKind.SKIP, "Cy"); assertEquals("Ann v Bo | Di Cy Ed", t.show())
        t.move(LineMoveKind.SKIP, "Ed"); assertEquals("last already", "Ann v Bo | Di Cy Ed", t.show())
        t.move(LineMoveKind.LEAVE, "cy"); assertEquals("Ann v Bo | Di Ed", t.show())
        t.move(LineMoveKind.JOIN, "Flo"); assertEquals("Ann v Bo | Di Ed Flo", t.show())
        t.move(LineMoveKind.JOIN, "ed"); assertEquals("already there", "Ann v Bo | Di Ed Flo", t.show())
        t.wins("Ann"); assertEquals("Ann v Di | Ed Flo Bo", t.show())
        // The one holding the table sits out: whoever comes on hasn't won anything.
        t.move(LineMoveKind.SKIP, "Ann"); assertEquals("Ed v Di | Flo Bo Ann", t.show())
        assertNull(t.line.holder); assertEquals(0, t.line.run)
        t.move(LineMoveKind.LEAVE, "Di"); assertEquals("Ed v Flo | Bo Ann", t.show())
        listOf("Bo", "Ann", "Flo").forEach { t.move(LineMoveKind.LEAVE, it) }
        assertEquals("Ed v - |", t.show()); assertNull(t.line.pair); assertNull(t.line.breaker)
        t.move(LineMoveKind.JOIN, "Gus"); assertEquals("Ed v Gus |", t.show())
    }

    @Test fun whoBreaksFollowsTheHouseRule() {
        val winner = Table("Ann", "Bo", "Cy")
        assertNull("nobody holds the table before the first game", winner.line.breaker)
        assertEquals("", winner.line.seatLabel(0))
        winner.wins("Bo")
        assertEquals(1, winner.line.breaker)
        assertEquals("Stays on · breaks", winner.line.seatLabel(1))
        assertEquals("Challenger", winner.line.seatLabel(0))
        val challenger = Table("Ann", "Bo", "Cy", challengerBreaks = true)
        challenger.wins("Bo"); challenger.wins("Bo")
        assertEquals(0, challenger.line.breaker)
        assertEquals("2 in a row", challenger.line.seatLabel(1))
        assertEquals("Challenger · breaks", challenger.line.seatLabel(0))
    }

    @Test fun gamesOffTheTableLeaveTheLineAlone() {
        val t = Table("Ann", "Bo", "Cy", "Di")
        t.game("Cy", "Di", logged = false)
        t.matchups = t.matchups + Matchup(teams = listOf(Team(players = listOf("Ann", "Cy")), Team(players = listOf("Bo", "Di"))), history = mutableListOf(GameResult(1015, 1)))
        assertEquals("Ann v Bo | Cy Di", t.show())
        // The same two on a home card or the widget do count.
        t.game("Ann", "Bo", logged = false)
        assertEquals("Ann v Cy | Di Bo", t.show())
        // And nothing from before the line began.
        val old = Matchup(teams = listOf(Team(players = listOf("Ann")), Team(players = listOf("Bo"))), history = mutableListOf(GameResult(999, 2)))
        assertEquals("Ann v Bo | Cy", WinnerStays(1000, listOf("Ann", "Bo", "Cy")).line(listOf(old)).let { "${it.seats[0]} v ${it.seats[1]} | ${it.waiting[0]}" })
    }

    @Test fun fixingAnEarlierGameStillEndsWithTheLastWinnerOnTheTable() {
        val t = Table("Ann", "Bo", "Cy", "Di")
        val first = t.wins("Ann")   // Ann v Cy
        t.wins("Cy")                // Di v Cy
        // It was Bo who won the first one. Ann and Cy did play the second, whatever the line would have said.
        t.matchups = t.matchups.map { it.withWinnerChanged(first, if (first.winnerTeam == 1) 2 else 1) }
        assertEquals("Cy", t.line.holder)
        assertEquals(1, t.line.run)
        assertEquals(setOf("Ann", "Bo", "Cy", "Di"), (t.line.seats + t.line.waiting).toSet())
        assertEquals(4, (t.line.seats + t.line.waiting).size)
    }

    /** A plain deque of names played alongside: 300 random nights, moves and all, with nobody ever lost or doubled. */
    @Test fun itAgreesWithAPlainQueueOnRandomNights() {
        val rng = Random(7)
        repeat(300) { round ->
            val names = listOf("Ann", "Bo", "Cy", "Di", "Ed", "Flo", "Gus").take(3 + rng.nextInt(5))
            val limit = STAY_LIMITS[rng.nextInt(3)]
            val t = Table(*names.toTypedArray(), maxRun = limit)
            var a = names[0]; var b = names[1]
            val queue = ArrayDeque(names.drop(2))
            var holder: String? = null; var run = 0
            repeat(25) {
                if (rng.nextInt(5) == 0 && queue.size > 1) {
                    val i = rng.nextInt(queue.size - 1)
                    t.move(LineMoveKind.SKIP, queue[i])
                    queue.add(i + 1, queue.removeAt(i))
                } else {
                    val won = if (rng.nextInt(3) > 0) holder ?: a else if (rng.nextBoolean()) a else b
                    val lost = if (won == a) b else a
                    t.wins(won)
                    run = if (holder == won) run + 1 else 1
                    holder = won
                    if (limit != null && run == limit) {
                        if (queue.size >= 2) { a = queue.removeFirst(); b = queue.removeFirst(); queue.add(won); queue.add(lost) }
                        else { val next = queue.removeFirst(); if (won == a) a = next else b = next; queue.add(won) }
                        holder = null; run = 0
                    } else {
                        val next = queue.removeFirst()
                        if (lost == a) a = next else b = next
                        queue.add(lost)
                    }
                }
                assertEquals("round $round", listOf(a, b) + queue, t.line.seats + t.line.waiting)
                assertEquals(holder, t.line.holder); assertEquals(run, t.line.run)
            }
        }
    }

    @Test fun theNightsListRenamesAndBackupsCarryIt() {
        val stays = WinnerStays(1000, listOf("Ann", "Bo", "Cy"), maxRun = 3, challengerBreaks = true, logged = setOf(1010L, 1020L))
            .withRoster(listOf("Ann", "Bo", "Cy"), listOf("Ann", "Cy", "Di"), 1030)
        assertEquals(listOf(LineMove(1030, LineMoveKind.LEAVE, "Bo"), LineMove(1030, LineMoveKind.JOIN, "Di")), stays.moves)
        val night = GameNight(id = "n", startedAt = 500, players = listOf("Ann", "Cy", "Di"), stays = stays)
        assertEquals(listOf(night), decodeGameNights(encodeGameNights(listOf(night))))
        val renamed = listOf(night).withPlayerRenamed("di", "Dee").single().stays!!
        assertEquals("Dee", renamed.moves[1].player)
        assertEquals(listOf("Ann", "Cy", null), renamed.line(emptyList()).let { it.seats + it.waiting.getOrNull(1) })
        assertEquals("Dee", renamed.line(emptyList()).waiting.single())
        // Without one, or with one that makes no sense, the night is as it always was.
        val plain = night.copy(stays = null)
        assertTrue("winnerStays" !in encodeGameNights(listOf(plain)))
        assertEquals(listOf(plain), decodeGameNights(encodeGameNights(listOf(night)).replace("\"order\"", "\"odour\"")))
    }

    @Test fun theHomeCardAndTheGroupChatSayWhoIsUp() {
        val t = Table("Ann", "Bo", "Cy", "Di")
        t.wins("Ann"); t.wins("Ann")
        assertEquals("Ann vs Di · next up Bo", t.line.summary())
        assertEquals(listOf("On the table: Ann vs Di", "Next: Bo, Cy", "Held the table longest: Ann · 2 in a row"), t.line.shareLines())
        val night = GameNight(id = "n", startedAt = 1000, players = listOf("Ann", "Bo", "Cy", "Di"), stays = t.stays)
        val s = night.session(t.matchups, 2000)
        assertTrue(night.liveShareText(s.recap(), night.standings(s), t.line).contains("\nOn the table: Ann vs Di\nNext: Bo, Cy\n"))
        assertTrue("On the table" !in night.liveShareText(s.recap(), night.standings(s)))
    }

    @Test fun theBarCountsTheRunOnTheTableNotAgainstOnePlayer() {
        val t = Table("Ann", "Bo", "Cy", maxRun = 3)
        fun bar(winner: String): String {
            val r = t.wins(winner)
            return t.matchups.first { r in it.history }.lineMessage(t.line)
        }
        assertEquals("Ann won · Cy is up", bar("Ann"))
        assertEquals("a second win, though the first against Cy", "Ann won · 2 in a row · Bo is up", bar("Ann"))
        assertEquals("Bo won · Cy is up", bar("Bo"))
        assertEquals("Bo won · 2 in a row · Ann is up", bar("Bo"))
        val limit = Table("Ann", "Bo", "Cy", "Di", maxRun = 1)
        val r = limit.wins("Ann")
        assertEquals("nobody holds it after the limit", "Ann won · Cy and Di are up", limit.matchups.first { r in it.history }.lineMessage(limit.line))
    }

    @Test fun theBarSaysHowItWasWonAndTheRace() {
        val t = Table("Ann", "Bo", "Cy")
        val r = t.wins("Ann")
        val m = t.matchups.single()
        assertEquals("Ann won · break and run · Cy is up", m.withHowWon(r, HowWon.BREAK_RUN)!!.first.lineMessage(t.line))
        val racing = m.copy(races = listOf(Race(startedAt = 1000, target = 3)))
        assertEquals("Ann won · ${racing.latestRaceCallout()!!.text} · Cy is up", racing.lineMessage(t.line))
    }
}
