package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The night-by-night sums (the player card's "MVP of the night", the Year in review,
 * the recap and Tonight cards) are worked out in one pass over the games, so a
 * history of thousands of games stays quick. These check they match the plain
 * definition exactly, and stay fast.
 */
class SessionSpeedTest {

    private val hour = 3_600_000L

    /** The plain definition: each night is every matchup trimmed to that night's games. */
    private fun referenceSessions(matchups: List<Matchup>): List<Session> {
        val times = matchups.flatMap { m -> m.history.map { it.timestamp } }.sorted()
        if (times.isEmpty()) return emptyList()
        val bounds = mutableListOf<Pair<Long, Long>>()
        var start = times[0]
        var end = times[0]
        for (t in times.drop(1)) {
            if (t - end > SESSION_GAP_MS) {
                bounds += start to end
                start = t
            }
            end = t
        }
        bounds += start to end
        return bounds.map { (s, e) ->
            val played = matchups.playedBetween(s, e)
            Session(s, e, played.sumOf { it.history.size }, played, playerStandings(played).filter { it.games > 0 })
        }
    }

    /** Random nights over a few months, with races, some begun before a night's first game. */
    private fun randomMatchups(seed: Int, matchups: Int = 5, games: Int = 300): List<Matchup> {
        val rnd = Random(seed)
        val names = listOf("Ann", "Bo", "Cy", "Di", "Ed")
        val start = 1_700_000_000_000L
        return (0 until matchups).map { i ->
            var t = start + rnd.nextLong(0, 5 * hour)
            val history = mutableListOf<GameResult>()
            repeat(games) {
                t += if (rnd.nextInt(8) == 0) rnd.nextLong(4 * hour, 72 * hour) else rnd.nextLong(60_000, 40 * 60_000)
                history += GameResult(t, rnd.nextInt(2) + 1, rnd.nextInt(2) + 1)
            }
            val races = history.filterIndexed { k, _ -> k % 9 == 0 }
                .map { g -> Race(3 + rnd.nextInt(3), g.timestamp - rnd.nextLong(0, 6 * hour)) }
                .sortedBy { it.startedAt }.distinctBy { it.startedAt }
            Matchup(
                teams = listOf(Team(players = listOf(names[i % 5])), Team(players = listOf(names[(i + 1 + i / 5) % 5]))),
                history = history,
                races = races
            )
        }
    }

    @Test
    fun allSessionsMatchesThePlainDefinition() {
        for (seed in 1..6) {
            val ms = randomMatchups(seed)
            val fast = allSessions(ms)
            val plain = referenceSessions(ms)
            assertEquals(plain.size, fast.size)
            plain.zip(fast).forEach { (p, f) -> assertEquals(p, f) }
        }
    }

    @Test
    fun latestSessionAndRecapMatchThePlainDefinition() {
        for (seed in 1..6) {
            val ms = randomMatchups(seed)
            val last = referenceSessions(ms).last()
            assertEquals(last, latestSession(ms))
            assertEquals(last.start..last.end, latestSessionBounds(ms))
            // Ten hours on: the recap of that night.
            val recap = nightRecap(ms, last.end + 10 * hour)
            if (last.games >= RECAP_MIN_GAMES) assertEquals(last.recap(), recap) else assertNull(recap)
            // Within the night it's the Tonight card instead.
            assertEquals(last, currentSession(ms, last.end + hour))
            assertNull(nightRecap(ms, last.end + hour))
        }
    }

    @Test
    fun emptyAndUnplayedMatchupsHaveNoSessions() {
        val unplayed = listOf(Matchup(teams = listOf(Team(players = listOf("Ann")), Team(players = listOf("Bo")))))
        assertTrue(allSessions(emptyList()).isEmpty())
        assertTrue(allSessions(unplayed).isEmpty())
        assertNull(latestSession(unplayed))
        assertNull(currentSession(unplayed, 0L))
        assertNull(nightRecap(unplayed, 0L))
    }

    @Test
    fun aBigHistoryStaysQuick() {
        // About 7,500 games over two years: the busiest table anyone will have.
        val ms = randomMatchups(7, matchups = 10, games = 750)
        val now = ms.maxOf { m -> m.history.last().timestamp } + 10 * hour
        allSessions(ms) // warm up
        val started = System.nanoTime()
        mvpHighlight(ms, "Ann", now)
        nightRecap(ms, now)
        currentSession(ms, now)
        val ms_ = (System.nanoTime() - started) / 1_000_000
        // The plain definition took several seconds here; one pass takes well under one.
        assertTrue("took $ms_ ms", ms_ < 1_500)
    }
}
