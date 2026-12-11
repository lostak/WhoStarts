package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Plain JVM tests for streaks, win percentages and taking back a result. */
class StatsTest {
    private val a = Team(name = "Ann")
    private val b = Team(name = "Bo")
    private val c = Team(name = "Cy")

    /** Builds a matchup whose history is the given winners, oldest first. */
    private fun played(vararg winners: Int, teams: List<Team> = listOf(a, b)) =
        Matchup(teams = teams, history = winners.mapIndexed { i, w -> GameResult(i.toLong(), w) }.toMutableList())

    @Test fun currentStreakCountsTheLatestRun() {
        assertNull(played().currentStreak())
        assertEquals(Streak(team = 1, length = 1), played(1).currentStreak())
        assertEquals(Streak(team = 2, length = 3), played(1, 1, 2, 2, 2).currentStreak())
        assertEquals(Streak(team = 1, length = 1), played(2, 2, 2, 1).currentStreak())
    }

    @Test fun longestStreakFindsTheBestRunAnywhereInHistory() {
        val m = played(1, 1, 1, 2, 1, 2, 2)
        assertEquals(3, m.longestStreakFor(1))
        assertEquals(2, m.longestStreakFor(2))
        assertEquals(0, m.longestStreakFor(3))
        assertEquals(0, played().longestStreakFor(1))
    }

    @Test fun winPercentagesAlwaysAddUpTo100() {
        assertEquals(listOf(0, 0), played().winPercentages())
        assertEquals(listOf(100, 0), played(1, 1).winPercentages())
        assertEquals(listOf(50, 50), played(1, 2).winPercentages())
        assertEquals(listOf(67, 33), played(1, 1, 2).winPercentages())
        // Three-way even split: plain truncation would give 33/33/33 = 99.
        val even = played(1, 2, 3, teams = listOf(a, b, c)).winPercentages()
        assertEquals(listOf(34, 33, 33), even)
        // 1/7 = 14.28.., 2/7 = 28.57.., 4/7 = 57.14.. -> the .57 remainder gets the spare point.
        val sevenths = played(1, 2, 2, 3, 3, 3, 3, teams = listOf(a, b, c)).winPercentages()
        assertEquals(listOf(14, 29, 57), sevenths)
        assertEquals(100, sevenths.sum())
    }

    @Test fun withoutResultRemovesOnlyThatResult() {
        val m = played(1, 2, 1)
        val undone = m.withoutResult(GameResult(2, 1))
        assertEquals(listOf(GameResult(0, 1), GameResult(1, 2)), undone.history)
        assertEquals(m.id, undone.id)
        // The original matchup is left untouched.
        assertEquals(3, m.history.size)
    }

    @Test fun withoutResultIsANoOpWhenTheResultIsGone() {
        val m = played(1, 2)
        assertSame(m, m.withoutResult(GameResult(99, 1)))
        val empty = played()
        assertSame(empty, empty.withoutResult(GameResult(0, 1)))
    }

    @Test fun lastWinnerLabelMentionsStreaksOfTwoOrMore() {
        assertEquals("No games recorded yet", played().lastWinnerLabel())
        assertEquals("Last winner: Bo", played(1, 2).lastWinnerLabel())
        assertEquals("Last winner: Ann · 3 in a row", played(2, 1, 1, 1).lastWinnerLabel())
    }

    @Test fun formBadgesUseOneLetterUnlessTeamsShareIt() {
        assertEquals(listOf("A", "B"), played().formBadges())
        val clash = Matchup(teams = listOf(Team(name = "alice"), Team(name = "Adam"), Team(name = "Cy")))
        assertEquals(listOf("Al", "Ad", "C"), clash.formBadges())
        // Two letters still clash: fall back to the team number.
        val twins = Matchup(teams = listOf(Team(name = "Alice"), Team(name = "Alicia")))
        assertEquals(listOf("A1", "A2"), twins.formBadges())
        // Player-only teams and punctuation-led names still get a letter.
        val odd = Matchup(teams = listOf(Team(players = listOf("Zed", "Kim")), Team(name = "#1 Seed")))
        assertEquals(listOf("Z", "1"), odd.formBadges())
    }

    @Test fun recentFormDescriptionGroupsBackToBackWins() {
        assertEquals("No games recorded yet", played().recentFormDescription())
        assertEquals("Last game: Bo", played(2).recentFormDescription())
        assertEquals(
            "Last 5 games, oldest first: Ann, Bo 3 times, Ann",
            played(1, 2, 2, 2, 1).recentFormDescription()
        )
        // Only the last [count] games are described.
        assertEquals("Last 2 games, oldest first: Bo 2 times", played(1, 1, 2, 2).recentFormDescription(count = 2))
    }

    @Test fun winShareDescriptionNamesEveryTeam() {
        assertEquals("Win share: Ann 67%, Bo 33%", played(1, 1, 2).winShareDescription())
        assertEquals("Win share: Ann 0%, Bo 0%, Cy 100%", played(3, teams = listOf(a, b, c)).winShareDescription())
    }

    @Test fun winnerSegmentStateDescribesPendingPickAndLastWinner() {
        assertNull(played().winnerSegmentState(1, pendingTeam = null))
        assertEquals("Picked, confirm below to save", played().winnerSegmentState(2, pendingTeam = 2))
        val m = played(2, 1, 1, 1)
        assertEquals("Won the last 3 games", m.winnerSegmentState(1, pendingTeam = null))
        assertNull(m.winnerSegmentState(2, pendingTeam = null))
        assertEquals(
            "Picked, confirm below to save. Won the last 3 games",
            m.winnerSegmentState(1, pendingTeam = 1)
        )
        assertEquals("Won the last game", played(1, 2).winnerSegmentState(2, pendingTeam = 1))
    }
}
