package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests for who broke each game and the break stats built from it. */
class BreakStatsTest {
    private fun solo(name: String) = Team(players = listOf(name))

    /** Games as (winner, breaker) pairs, one millisecond apart; breaker null = not known. */
    private fun matchup(vararg teams: Team, games: List<Pair<Int, Int?>>) = Matchup(
        teams = teams.toList(),
        history = games.mapIndexed { i, (w, b) -> GameResult(100L + i, w, b) }.toMutableList()
    )

    private val ann = solo("Ann")
    private val bo = solo("Bo")
    private val cy = solo("Cy")

    // Ann breaks 4 (wins 3), Bo breaks 3 (wins 2), one game nobody recorded.
    private val singles = matchup(
        ann, bo,
        games = listOf(1 to 1, 1 to 1, 2 to 1, 1 to 1, 2 to 2, 2 to 2, 1 to 2, 1 to null)
    )

    @Test fun countsHowOftenTheBreakerWins() {
        val stats = singles.breakStats()
        assertEquals(7, stats.games)
        assertEquals(8, stats.totalGames)
        assertEquals(5, stats.breakerWins)
        assertEquals(71, stats.breakerPercent)
        assertEquals(50, stats.evenPercent)
        assertEquals("Breaker won 5 of 7 · 71%", stats.headline())
    }

    @Test fun splitsEachTeamsRecordByWhoBroke() {
        val (a, b) = singles.breakStats().teams
        assertEquals(TeamBreakRecord(team = 1, breaks = 4, wonOnBreak = 3, otherGames = 3, wonOtherwise = 1), a)
        assertEquals(TeamBreakRecord(team = 2, breaks = 3, wonOnBreak = 2, otherGames = 4, wonOtherwise = 1), b)
        assertEquals("Own break 3–1 · Bo's break 1–2", singles.breakRecordLabel(a))
        assertEquals("Own break 2–1 · Ann's break 1–3", singles.breakRecordLabel(b))
    }

    @Test fun threeWayGamesTalkAboutOthersBreaks() {
        val m = matchup(ann, bo, cy, games = listOf(1 to 1, 2 to 1, 3 to 2))
        val stats = m.breakStats()
        assertEquals(33, stats.evenPercent)
        assertEquals("Own break 1–1 · others' breaks 0–1", m.breakRecordLabel(stats.teams[0]))
        // Cy never broke, so only the other side shows.
        assertEquals("others' breaks 1–2", m.breakRecordLabel(stats.teams[2]))
    }

    @Test fun aTeamWithNoKnownGamesHasNoLine() {
        val m = matchup(ann, bo, games = listOf(1 to null))
        assertNull(m.breakRecordLabel(m.breakStats().teams[0]))
    }

    @Test fun verdictWaitsForEnoughGamesThenComparesWithAnEvenShare() {
        val few = matchup(ann, bo, games = List(BREAK_VERDICT_MIN_GAMES - 1) { 1 to 1 })
        assertNull(few.breakStats().verdict())

        fun verdictFor(breakerWins: Int, games: Int, teams: List<Team> = listOf(ann, bo)) =
            matchup(*teams.toTypedArray(), games = List(games) { i -> (if (i < breakerWins) 1 else 2) to 1 })
                .breakStats().verdict()
        assertEquals("Breaking pays off", verdictFor(6, 10))                 // 60%
        assertEquals("No real edge from the break", verdictFor(5, 10))       // 50%
        assertEquals("No real edge from the break", verdictFor(6, 11))       // 55%
        assertEquals("Breaking doesn't help here", verdictFor(4, 10))        // 40%
        // Three ways, an even share is 33%, so winning 5 of 10 breaks is an edge.
        assertEquals("Breaking pays off", verdictFor(5, 10, listOf(ann, bo, cy)))
    }

    @Test fun noKnownGamesMeansNoHeadlineAndANoteAboutTheNextGame() {
        val old = matchup(ann, bo, games = listOf(1 to null, 2 to null))
        val stats = old.breakStats()
        assertNull(stats.headline())
        assertNull(stats.verdict())
        assertEquals("Who broke is saved with each new result, so break stats start from your next game.", stats.coverageNote())
        assertEquals("Break advantage: who broke isn't known for any of these games yet", old.breakStatsDescription(stats))
    }

    @Test fun coverageNoteOnlyWhenSomeGamesAreMissing() {
        assertEquals("Who broke is known for 7 of 8 games. Tap a game below to add it.", singles.breakStats().coverageNote())
        val all = matchup(ann, bo, games = listOf(1 to 1))
        assertNull(all.breakStats().coverageNote())
        assertNull(matchup(ann, bo, games = emptyList()).breakStats().coverageNote())
    }

    @Test fun spokenSummaryReadsEverything() {
        val m = matchup(ann, bo, games = List(6) { 1 to 1 } + listOf(2 to 1))
        assertEquals(
            "Break advantage in December 2026: the breaker won 6 of 7 games, 86 percent. Breaking pays off. " +
                "Ann: on their own break 6 wins, 1 loss. " +
                "Bo: on Ann's break 1 win, 6 losses.",
            m.breakStatsDescription(m.breakStats(), "December 2026")
        )
    }

    @Test fun fixingAResultCanSetOrClearWhoBroke() {
        val m = matchup(ann, bo, games = listOf(1 to null, 2 to 1))
        val first = m.history[0]
        val fixed = m.withResultFixed(first, winner = 1, breaker = 2)
        assertEquals(GameResult(100L, 1, 2), fixed.history[0])
        assertEquals(m.history[1], fixed.history[1])

        val both = m.withResultFixed(m.history[1], winner = 1, breaker = null)
        assertEquals(GameResult(101L, 1, null), both.history[1])

        assertSame(m, m.withResultFixed(first, winner = 1, breaker = null))     // nothing changed
        assertSame(m, m.withResultFixed(first, winner = 3, breaker = null))     // no team 3
        assertSame(m, m.withResultFixed(first, winner = 1, breaker = 3))
        assertSame(m, m.withResultFixed(GameResult(999L, 1), winner = 2, breaker = null))
    }

    @Test fun changingTheWinnerKeepsWhoBroke() {
        val m = matchup(ann, bo, games = listOf(1 to 2))
        assertEquals(GameResult(100L, 2, 2), m.withWinnerChanged(m.history[0], 2).history[0])
    }

    @Test fun whoBrokeFollowsItsTeamWhenTeamsChange() {
        val m = matchup(ann, bo, cy, games = listOf(3 to 2, 1 to 3, 2 to 1))
        // Remove Ann: Bo and Cy move up, Ann's win goes, and Ann's break becomes unknown.
        val without = m.withTeams(listOf(bo, cy))
        assertEquals(listOf(GameResult(100L, 2, 1), GameResult(102L, 1, null)), without.history)
    }

    @Test fun whoBrokeIsSavedAndOldSavesHaveNone() {
        val m = Matchup(id = "m", teams = listOf(ann, bo), history = mutableListOf(GameResult(1L, 1, 2), GameResult(2L, 2)))
        val reloaded = Storage.decode(Storage.encode(listOf(m))).single()
        assertEquals(listOf(GameResult(1L, 1, 2), GameResult(2L, 2, null)), reloaded.history)

        val odd = """[{"id":"x","teams":[{"players":["A"]},{"players":["B"]}],
            "history":[{"timestamp":1,"winnerTeam":1,"breakerTeam":5},{"timestamp":2,"winnerTeam":2}]}]"""
        assertEquals(listOf<Int?>(null, null), Storage.decode(odd).single().history.map { it.breakerTeam })
    }

    @Test fun periodFilterKeepsWhoBroke() {
        val m = Matchup(teams = listOf(ann, bo), history = mutableListOf(GameResult(1L, 1, 1), GameResult(5_000L, 2, 1)))
        val recent = listOf(m).playedSince(1_000L).single()
        assertEquals(1, recent.breakStats().games)
        assertEquals(0, recent.breakStats().breakerWins)
    }

    @Test fun playerCardCountsBreaksAcrossMatchupsAndForBothPartners() {
        val vsBo = matchup(ann, bo, games = listOf(1 to 1, 1 to 1, 2 to 1, 2 to 2, 1 to null))
        val doubles = matchup(
            Team(players = listOf("Ann", "Cy")), Team(players = listOf("Bo", "Di")),
            games = listOf(1 to 1, 2 to 1, 1 to 2)
        )
        val annCard = playerProfile(listOf(vsBo, doubles), "Ann")!!
        assertEquals(5, annCard.breaks)
        assertEquals(3, annCard.breakWins)
        val cyCard = playerProfile(listOf(vsBo, doubles), "cy")!!
        assertEquals(2, cyCard.breaks)
        assertEquals(1, cyCard.breakWins)
    }

    @Test fun onTheBreakHighlightNeedsEnoughBreaks() {
        val four = matchup(ann, bo, games = List(BREAK_HIGHLIGHT_MIN - 1) { 1 to 1 })
        assertNull(playerProfile(listOf(four), "Ann")!!.highlights().firstOrNull { it.kind == HighlightKind.ON_THE_BREAK })

        val m = matchup(ann, bo, games = listOf(1 to 1, 1 to 1, 1 to 1, 2 to 1, 1 to 1, 2 to 1, 2 to 2))
        val tile = playerProfile(listOf(m), "Ann")!!.highlights().first { it.kind == HighlightKind.ON_THE_BREAK }
        assertEquals("On the break", tile.title)
        assertEquals("4–2 · 67%", tile.value)
        assertEquals("On their own break: 4 wins, 2 losses, 67 percent", tile.spoken)
        assertTrue(tile.good)

        val bad = matchup(ann, bo, games = List(5) { (if (it < 2) 1 else 2) to 1 })
        assertFalse(playerProfile(listOf(bad), "Ann")!!.highlights().first { it.kind == HighlightKind.ON_THE_BREAK }.good)
    }
}
