package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.util.Locale

/** Round names, summary lines and result lines for brackets of every shape, checked by hand. */
class TournamentLabelsTest {
    private val t0 = 1_800_000_000_000L
    private val utc = ZoneId.of("UTC")

    private fun cup(players: Int, format: TournamentFormat = TournamentFormat.KNOCKOUT, raceTo: Int = 1, handicap: Boolean = false) = Tournament(
        id = "t", name = "Cup", format = format, players = (1..players).map { "P$it" },
        raceTo = raceTo, handicap = handicap, seeding = Seeding.RATING, createdAt = t0
    )

    @Test fun knockoutRoundsAreNamedFromTheFinalBackwards() {
        fun labels(n: Int) = cup(n).state().let { s -> (1..s.rounds.size).map { s.roundLabel(it) } }
        assertEquals(listOf("Semi-finals", "Final"), labels(3))
        assertEquals(listOf("Semi-finals", "Final"), labels(4))
        assertEquals(listOf("Quarter-finals", "Semi-finals", "Final"), labels(5))
        assertEquals(listOf("Quarter-finals", "Semi-finals", "Final"), labels(8))
        assertEquals(listOf("Round of 16", "Quarter-finals", "Semi-finals", "Final"), labels(9))
        assertEquals(listOf("Round of 16", "Quarter-finals", "Semi-finals", "Final"), labels(16))
        // A round robin just counts.
        val rr = cup(5, TournamentFormat.ROUND_ROBIN).state()
        assertEquals((1..5).map { "Round $it" }, (1..rr.rounds.size).map { rr.roundLabel(it) })
        // An early round of a bigger bracket than the app makes has no special name.
        assertNull(knockoutRoundName(1, 5))
        assertEquals(RoundName.LAST_16, knockoutRoundName(2, 5))
    }

    @Test fun nineSeedsMeansSevenByesAndOneOpeningMatch() {
        val s = cup(9).state()
        val first = s.rounds.first()
        assertEquals(8, first.size)
        assertEquals(7, first.count { it.status == MatchStatus.BYE })
        // Seeds 8 and 9 (0-based 7 and 8) play the only real opening match; the top seed waits for its winner.
        val real = first.single { it.status != MatchStatus.BYE }
        assertEquals(listOf(7, 8), real.seeds)
        assertEquals(MatchStatus.READY, real.status)
        assertEquals(0, first[0].winnerSeed)
        assertEquals(MatchStatus.WAITING, s.rounds[1][0].status)
        assertEquals(8, s.totalMatches)
        assertEquals(listOf(real.id), s.upNext.filter { it.round == 1 }.map { it.id })
    }

    @Test fun summaryLines() {
        assertEquals("Knockout · 3 players · single games", cup(3).summaryLine())
        assertEquals("Knockout · 16 players · race to 7", cup(16, raceTo = 7).summaryLine())
        assertEquals("Round robin · 4 players · race to 5 · handicap by rating",
            cup(4, TournamentFormat.ROUND_ROBIN, raceTo = 5, handicap = true).summaryLine())
    }

    @Test fun resultLinesOnlyForDecidedMatches() {
        var t = cup(3)
        val s0 = t.state()
        val bye = s0.rounds[0].first { it.status == MatchStatus.BYE }
        val semi = s0.rounds[0].first { it.status == MatchStatus.READY }
        assertEquals("P1 · bye", s0.resultLine(bye))
        assertNull(s0.resultLine(semi))
        assertNull(s0.resultLine(s0.finalMatch!!))
        assertNull(s0.championHow())

        t = t.withWalkover(semi.id, 2, t0 + 1)!!
        val s1 = t.state()
        assertEquals("P3 beat P2 (walkover)", s1.resultLine(s1.match(semi.id)!!))
        assertEquals(MatchStatus.READY, s1.finalMatch!!.status)
        assertEquals(listOf(0, 2), s1.finalMatch!!.seeds)

        t = t.withWalkover("k2-1", 2, t0 + 2)!!
        val s2 = t.state()
        assertEquals(2, s2.champion)
        assertEquals("won the final on a walkover", s2.championHow())
        assertEquals(0, s2.runnerUpSeed())
        assertEquals(t0 + 2, s2.finishedAt)
        assertEquals(
            """
            WhoStarts · Cup
            Knockout · 3 players · single games
            Champion: P3 · won the final on a walkover
            Runner-up: P1
            Finished 15 Jan 2027

            Semi-finals
            P1 · bye
            P3 beat P2 (walkover)

            Final
            P3 beat P1 (walkover)
            """.trimIndent(),
            s2.shareText(utc, Locale.ENGLISH)
        )
    }

    @Test fun aBigBracketsOpeningRoundIsSharedWithItsByes() {
        // Nine players: round 1 is seven byes and one match.
        val t = cup(9)
        val played = t.withWalkover("k1-2", 7, t0 + 1)!!.state().shareText(utc, Locale.ENGLISH)
        // Once it is, the round is listed with its byes.
        val lines = played.lines()
        assertEquals("Round of 16", lines[3])
        assertEquals(8, lines.drop(4).size)
        assertEquals("P8 beat P9 (walkover)", lines[5])
    }

    @Test fun matchCountsAndByes() {
        assertEquals(listOf(1, 0, 3, 2, 1, 0, 7, 6), (3..10).map { knockoutByes(it) })
        assertEquals(listOf(2, 3, 4, 5, 6, 7, 8, 9), (3..10).map { tournamentMatchCount(TournamentFormat.KNOCKOUT, it) })
        assertEquals(listOf(3, 6, 10, 15, 21, 28, 36, 45), (3..10).map { tournamentMatchCount(TournamentFormat.ROUND_ROBIN, it) })
        assertEquals(0, tournamentMatchCount(TournamentFormat.KNOCKOUT, 0))
        assertEquals(listOf(1, 1, 2, 4, 4, 8, 8, 8, 8, 16, 16), (0..10).map { bracketSize(it) })
    }
}
