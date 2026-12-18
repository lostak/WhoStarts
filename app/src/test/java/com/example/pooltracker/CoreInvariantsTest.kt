package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs

/**
 * Invariants that must hold for ANY history, checked over many seeded random
 * histories: shares add to 100, charts end on the real totals, ratings are
 * zero-sum, backups and merges round-trip, sessions and races account for
 * every game. A new feature that breaks one of these breaks a number a player
 * sees every night. Everything is seeded, so a failure names its seed and
 * replays exactly.
 */
class CoreInvariantsTest {
    private val t0 = 1_800_000_000_000L
    private val names = listOf("Ann", "Bo", "Cy", "Di", "Eve", "Fay", "Gus", "Hal")

    private fun solo(name: String, id: String = "id-$name") = Team(players = listOf(name), id = id)

    /** A random matchup of [teams] solo players drawn from [names], with [games] results at random gaps. */
    private fun randomMatchup(rnd: Random, teams: Int, games: Int, start: Long = t0, id: String = "m${rnd.nextInt(1_000_000)}"): Matchup {
        val who = names.shuffled(rnd).take(teams)
        var t = start
        val history = MutableList(games) {
            t += 60_000L * (1 + rnd.nextInt(30)) + rnd.nextInt(1000)
            GameResult(t, 1 + rnd.nextInt(teams), if (rnd.nextBoolean()) 1 + rnd.nextInt(teams) else null)
        }
        return Matchup(id = id, teams = who.map { solo(it, "$id-$it") }, history = history)
    }

    private fun seeds(n: Int = 60) = (1..n).map { it * 7919L }

    @Test fun winSharesAlwaysAddTo100AndStayWithinOnePointOfExact() {
        for (seed in seeds(200)) {
            val rnd = Random(seed)
            val m = randomMatchup(rnd, teams = 2 + rnd.nextInt(3), games = 1 + rnd.nextInt(40))
            val shares = m.winPercentages()
            val total = m.history.size
            assertEquals("seed $seed", 100, shares.sum())
            for (team in 1..m.teamCount) {
                val exact = m.winsFor(team) * 100.0 / total
                assertTrue("seed $seed team $team: ${shares[team - 1]} vs $exact", shares[team - 1] >= Math.floor(exact) && shares[team - 1] <= Math.ceil(exact))
            }
            // More wins never shows a smaller share.
            for (a in 1..m.teamCount) for (b in 1..m.teamCount) {
                if (m.winsFor(a) > m.winsFor(b)) assertTrue("seed $seed", shares[a - 1] >= shares[b - 1])
            }
        }
    }

    @Test fun handWorkedWinShares() {
        fun shares(vararg wins: Int): List<Int> {
            val history = wins.flatMapIndexed { i, n -> List(n) { i + 1 } }.mapIndexed { g, w -> GameResult(g.toLong(), w) }
            return Matchup(teams = wins.indices.map { solo(names[it]) }, history = history.toMutableList()).winPercentages()
        }
        assertEquals(listOf(34, 33, 33), shares(1, 1, 1))
        assertEquals(listOf(67, 33), shares(2, 1))
        assertEquals(listOf(0, 0, 100), shares(0, 0, 3))
        // 6 teams, one win each: 16.67 each, so four get 17 (the earliest) and two get 16.
        assertEquals(listOf(17, 17, 17, 17, 16, 16), shares(1, 1, 1, 1, 1, 1))
        // 1 of 7 = 14.29, 2 of 7 = 28.57, 4 of 7 = 57.14: floors 14+28+57 = 99, the point goes to .57.
        assertEquals(listOf(14, 29, 57), shares(1, 2, 4))
        assertEquals(listOf(0, 0), shares(0, 0))
    }

    @Test fun chartsEndOnTheRealTotals() {
        for (seed in seeds()) {
            val rnd = Random(seed)
            val m = randomMatchup(rnd, teams = 2 + rnd.nextInt(3), games = rnd.nextInt(30))
            val cumulative = m.cumulativeWins()
            assertEquals(m.teamCount, cumulative.size)
            for (team in 1..m.teamCount) {
                val line = cumulative[team - 1]
                assertEquals("seed $seed", m.history.size + 1, line.size)
                assertEquals("seed $seed", 0, line.first())
                assertEquals("seed $seed", m.winsFor(team), line.last())
                assertTrue("never goes down", line.zipWithNext().all { (a, b) -> b - a in 0..1 })
            }
            // Exactly one line steps up per game.
            for (g in 1..m.history.size) assertEquals(1, cumulative.sumOf { it[g] - it[g - 1] })
        }
    }

    @Test fun momentumEndsOnTheWinDifference() {
        for (seed in seeds()) {
            val m = randomMatchup(Random(seed), teams = 2, games = Random(seed).nextInt(40))
            val momentum = m.momentum()
            assertEquals(m.history.size, momentum.size)
            assertEquals("seed $seed", m.winsFor(1) - m.winsFor(2), momentum.lastOrNull() ?: 0)
            assertTrue(momentum.zipWithNext().all { (a, b) -> abs(b - a) == 1 })
        }
    }

    @Test fun streaksAreConsistent() {
        for (seed in seeds()) {
            val rnd = Random(seed)
            val m = randomMatchup(rnd, teams = 2 + rnd.nextInt(2), games = 1 + rnd.nextInt(30))
            val streak = m.currentStreak()!!
            assertEquals(m.history.last().winnerTeam, streak.team)
            assertTrue("seed $seed", streak.length <= m.longestStreakFor(streak.team))
            assertTrue(m.longestStreakFor(streak.team) <= m.winsFor(streak.team))
            // Hand count of the longest run, the slow way.
            for (team in 1..m.teamCount) {
                val runs = m.history.joinToString("") { if (it.winnerTeam == team) "x" else "." }.split(".").maxOf { it.length }
                assertEquals("seed $seed team $team", runs, m.longestStreakFor(team))
            }
        }
    }

    @Test fun fullHistoryPagesListEveryGameOnceNewestFirst() {
        val m = randomMatchup(Random(3), teams = 2, games = 137)
        val seen = mutableListOf<GameResult>()
        var shown = 0
        while (true) {
            shown += FULL_HISTORY_PAGE
            val (page, rest) = m.fullHistoryPage(shown)
            assertEquals(m.history.size - page.size, rest)
            seen.clear(); seen += page
            if (rest == 0) break
        }
        assertEquals(m.history.reversed(), seen)
        assertEquals(150, shown)
        assertEquals(emptyList<GameResult>() to 137, m.fullHistoryPage(-5))
    }

    /** Singles, doubles and three-ways mixed: a random seating of distinct players per matchup. */
    private fun randomClub(rnd: Random, tables: Int): List<Matchup> = List(tables) { i ->
        val teamCount = 2 + rnd.nextInt(2)
        val perTeam = if (teamCount == 2 && rnd.nextBoolean()) 2 else 1
        val who = names.shuffled(rnd).take(teamCount * perTeam)
        val teams = who.chunked(perTeam).mapIndexed { j, p -> Team(players = p, id = "c$i-$j") }
        var t = t0 + i * 17L
        val history = MutableList(rnd.nextInt(25)) {
            t += 60_000L * (1 + rnd.nextInt(30))
            GameResult(t, 1 + rnd.nextInt(teamCount), if (rnd.nextBoolean()) 1 + rnd.nextInt(teamCount) else null)
        }
        Matchup(id = "c$i", teams = teams, history = history)
    }

    @Test fun playerCardsRivalriesAndTheLeaderboardAgree() {
        for (seed in seeds(40)) {
            val club = randomClub(Random(seed), tables = 1 + Random(seed).nextInt(5))
            val standings = playerStandings(club).associateBy { playerKey(it.name) }
            for ((key, standing) in standings) {
                val profile = playerProfile(club, standing.name)!!
                assertEquals("seed $seed $key", standing.games, profile.games)
                assertEquals("seed $seed $key", standing.wins, profile.wins)
                assertEquals(profile.games, profile.timeline.size)
                assertEquals(profile.wins, profile.timeline.count { it })
                // The current run is the tail of the timeline.
                val tail = profile.timeline.asReversed().takeWhile { it == profile.timeline.lastOrNull() }.size
                assertEquals("seed $seed $key", if (profile.timeline.isEmpty()) 0 else if (profile.timeline.last()) tail else -tail, profile.currentRun)
                // The card's Copy text opens with the same record line the leaderboard shares.
                val copied = profile.copyText("All time").lines()
                assertEquals("seed $seed $key", if (standing.games == 0) "${standing.name} · All time" else standing.shareLine(null) + " · All time", copied.first())
                assertEquals(profile.rivals.count { it.games > 0 } + profile.partners.count { it.games > 0 },
                    copied.count { it.startsWith("vs ") || it.startsWith("with ") })
                // The card lists rivals with games (as MainActivity does); a rivalry needs a game too.
                for (rival in profile.rivals) {
                    if (rival.games == 0) {
                        assertEquals(null, pairRivalry(club, standing.name, rival.opponent))
                        continue
                    }
                    val pair = pairRivalry(club, standing.name, rival.opponent)!!
                    assertEquals("seed $seed $key v ${rival.opponent}", rival.games, pair.games)
                    assertEquals(rival.wins, pair.aWins)
                    assertEquals(rival.losses, pair.bWins)
                    // And from the other side it's the mirror image.
                    val back = pairRivalry(club, rival.opponent, standing.name)!!
                    assertEquals(pair.aWins, back.bWins)
                    assertEquals(pair.bWins, back.aWins)
                    assertEquals(pair.othersWon, back.othersWon)
                    assertEquals(pair.oneOnOne.games + pair.teamGames.games, pair.games)
                }
            }
        }
    }

    @Test fun leaderboardBooksBalanceForSinglesMatchups() {
        for (seed in seeds()) {
            val rnd = Random(seed)
            val matchups = List(1 + rnd.nextInt(5)) { randomMatchup(rnd, teams = 2 + rnd.nextInt(2), games = rnd.nextInt(20), id = "m$it") }
            val standings = playerStandings(matchups)
            val games = matchups.sumOf { it.history.size }
            // Every game has exactly one winner, and each player sitting at the table plays it.
            assertEquals("seed $seed", games, standings.sumOf { it.wins })
            assertEquals("seed $seed", matchups.sumOf { it.history.size * it.teamCount }, standings.sumOf { it.games })
            assertEquals(matchups.sumOf { it.teamCount }, standings.sumOf { it.matchups })
            // Sorted as documented, and ranks never jump ahead of the position.
            assertTrue(standings.zipWithNext().all { (a, b) -> a.wins >= b.wins })
            val ranks = leaderboardRanks(standings)
            ranks.forEachIndexed { i, r -> if (r != null) assertTrue(r in 1..i + 1) }
            assertTrue(ranks.filterNotNull().zipWithNext().all { (a, b) -> a <= b })
        }
    }

    @Test fun ratingsAreZeroSumForSinglesAndThreeWayGames() {
        for (seed in seeds()) {
            val rnd = Random(seed)
            val matchups = List(1 + rnd.nextInt(4)) { randomMatchup(rnd, teams = 2 + rnd.nextInt(2), games = rnd.nextInt(25), id = "m$it") }
            val tracks = playerRatings(matchups)
            val sum = tracks.values.sumOf { it.points.lastOrNull()?.rating ?: START_RATING.toDouble() }
            assertEquals("seed $seed", START_RATING * tracks.size.toDouble(), sum, 1e-6)
            // Everyone's rating moved once per game they played.
            val standings = playerStandings(matchups).associateBy { playerKey(it.name) }
            for ((key, track) in tracks) assertEquals("seed $seed $key", standings.getValue(key).games, track.games)
        }
    }

    @Test fun ratingsDoNotDependOnTheOrderMatchupsAreListedIn() {
        val rnd = Random(11)
        // Distinct times across matchups, so the replay order is fully decided by time.
        val matchups = List(4) { randomMatchup(rnd, teams = 2, games = 15, start = t0 + it * 7L, id = "m$it") }
        val a = playerRatings(matchups).mapValues { it.value.rating }
        val b = playerRatings(matchups.reversed()).mapValues { it.value.rating }
        assertEquals(a, b)
    }

    @Test fun backupsRoundTripAnyHistoryAndAwkwardNames() {
        val awkward = listOf("Zoë", "O'Brien", "\"Fast\" Eddie", "Line\nbreak", "Tab\there", "Emoji 🎱", "back\\slash", "日本")
        for (seed in seeds(30)) {
            val rnd = Random(seed)
            val matchups = List(1 + rnd.nextInt(4)) { i ->
                val m = randomMatchup(rnd, teams = 2 + rnd.nextInt(2), games = rnd.nextInt(30), id = "m$i")
                val teams = m.teams.mapIndexed { j, t ->
                    t.copy(players = listOf(awkward[(i * 3 + j + seed.toInt()) % awkward.size]), name = if (rnd.nextBoolean()) "Team $j" else null)
                }
                val races = if (m.history.size > 2) listOf(raceOf(List(teams.size) { 2 + rnd.nextInt(3) }, m.history[1].timestamp)) else emptyList()
                m.copy(teams = teams, races = races, archived = rnd.nextBoolean(),
                    breakRule = BreakRule.values()[rnd.nextInt(BreakRule.values().size)])
            }
            val back = decodeBackup(encodeBackup(matchups, savedAt = t0, hapticsOn = seed % 2 == 0L))
            assertEquals("seed $seed", matchups, back.matchups)
            assertEquals(t0, back.savedAt)
            assertEquals(seed % 2 == 0L, back.hapticsOn)
            // And the numbers built from them are the same.
            assertEquals(playerStandings(matchups), playerStandings(back.matchups))
            assertEquals(matchups.map { it.raceStates() }, back.matchups.map { it.raceStates() })
        }
    }

    @Test fun mergingIsIdempotentAndSplitPhonesRebuildTheWholeHistory() {
        for (seed in seeds(40)) {
            val rnd = Random(seed)
            val full = randomMatchup(rnd, teams = 2 + rnd.nextInt(2), games = 2 + rnd.nextInt(30), id = "shared")
            // Two phones kept score on different nights: each has some of the games.
            val onA = full.copy(history = full.history.filterIndexed { i, _ -> i % 3 != 0 }.toMutableList())
            val onB = full.copy(id = "other-phone", teams = full.teams.map { it.copy(id = it.id + "-b") }.reversed(),
                history = full.history.filterIndexed { i, _ -> i % 3 != 1 }.map { g ->
                    // Phone B lists the teams the other way round.
                    g.copy(winnerTeam = full.teamCount + 1 - g.winnerTeam, breakerTeam = g.breakerTeam?.let { full.teamCount + 1 - it })
                }.toMutableList())

            val plan = mergeBackup(listOf(onA), listOf(onB)) { "new" }
            assertTrue("seed $seed: same line-up, so no new matchup", plan.added.isEmpty())
            val merged = plan.matchups.single()
            assertEquals("seed $seed", full.history, merged.history)
            assertEquals(0, plan.conflicts)
            assertEquals(full.history.indices.count { it % 3 == 2 }, plan.alreadyHere)
            assertEquals(full.history.indices.count { it % 3 == 0 }, plan.newGames)

            // Merging the same file again adds nothing; merging a phone into itself adds nothing.
            assertTrue(mergeBackup(plan.matchups, listOf(onB)).nothingNew)
            assertTrue(mergeBackup(listOf(full), listOf(full)).nothingNew)
            // Merging into an empty phone is a plain restore.
            assertEquals(listOf(full), mergeBackup(emptyList(), listOf(full)).matchups)
        }
    }

    @Test fun sessionsAccountForEveryGameAndAreSeparatedByTheGap() {
        for (seed in seeds(40)) {
            val rnd = Random(seed)
            // Nights of games a day or so apart, across several tables.
            val matchups = List(1 + rnd.nextInt(3)) { i ->
                val m = randomMatchup(rnd, teams = 2, games = 0, id = "m$i")
                val history = mutableListOf<GameResult>()
                for (night in 0 until 1 + rnd.nextInt(5)) {
                    var t = t0 + night * 86_400_000L + rnd.nextInt(3_600_000) + i * 13L
                    repeat(rnd.nextInt(6)) {
                        t += 60_000L * (1 + rnd.nextInt(90))
                        history += GameResult(t, 1 + rnd.nextInt(2))
                    }
                }
                m.copy(history = history)
            }
            val sessions = allSessions(matchups)
            val total = matchups.sumOf { it.history.size }
            assertEquals("seed $seed", total, sessions.sumOf { it.games })
            assertEquals(total, sessions.sumOf { s -> s.matchups.sumOf { it.history.size } })
            sessions.zipWithNext().forEach { (a, b) -> assertTrue("seed $seed", b.start - a.end > SESSION_GAP_MS) }
            for (s in sessions) {
                assertTrue(s.start <= s.end)
                assertEquals(s.games, s.standings.sumOf { it.wins })
                for (m in s.matchups) for (g in m.history) assertTrue(g.timestamp in s.start..s.end)
            }
            if (total > 0) assertEquals(sessions.last(), latestSession(matchups))
        }
    }

    @Test fun raceScoresFollowTheHistory() {
        for (seed in seeds()) {
            val rnd = Random(seed)
            var m = randomMatchup(rnd, teams = 2 + rnd.nextInt(2), games = 0, id = "r")
            var t = t0
            // Start a race now and then, play games in between.
            repeat(40) {
                t += 60_000
                if (rnd.nextInt(8) == 0) {
                    m = m.withRaceStarted(List(m.teamCount) { 1 + rnd.nextInt(5) }, t)
                } else {
                    m = m.withResultRecorded(1 + rnd.nextInt(m.teamCount), t)!!.first
                }
            }
            val states = m.raceStates()
            assertEquals(m.races.size, states.size)
            for (s in states) {
                assertEquals("seed $seed", s.games, s.scores.sum())
                for (team in 1..m.teamCount) assertTrue(s.scores[team - 1] <= s.targetFor(team))
                if (s.isOver) {
                    val w = s.winner!!
                    assertEquals(s.targetFor(w), s.scores[w - 1])
                    for (team in (1..m.teamCount) - w) assertTrue("seed $seed", s.scores[team - 1] < s.targetFor(team))
                    assertNotNull(m.history.firstOrNull { it.timestamp == s.endedAt && it.winnerTeam == w })
                } else {
                    for (team in 1..m.teamCount) assertTrue(s.scores[team - 1] < s.targetFor(team))
                }
            }
            // Races don't overlap: each counts games from its start to the next one's.
            assertTrue(states.sumOf { it.games } <= m.history.size)
        }
    }

    @Test fun reorderingTeamsTwiceGivesBackTheSameMatchup() {
        for (seed in seeds()) {
            val rnd = Random(seed)
            val base = randomMatchup(rnd, teams = 2 + rnd.nextInt(3), games = rnd.nextInt(20))
            val m = base.withFirstBreaker(1 + rnd.nextInt(base.teamCount))
                .copy(solidsTeam = if (base.teamCount == 2) 1 else null)
            val reversed = m.withTeams(m.teams.reversed())
            for (team in 1..m.teamCount) assertEquals("seed $seed", m.winsFor(team), reversed.winsFor(m.teamCount + 1 - team))
            assertEquals(m.firstBreakerId, reversed.firstBreakerId)
            assertEquals(playerStandings(listOf(m)), playerStandings(listOf(reversed)))
            assertEquals(m, reversed.withTeams(reversed.teams.reversed()))
        }
    }

    @Test fun undoAlwaysTakesBackExactlyTheGameJustRecorded() {
        for (seed in seeds()) {
            val rnd = Random(seed)
            val m = randomMatchup(rnd, teams = 2 + rnd.nextInt(2), games = rnd.nextInt(15))
            val (after, result) = m.withResultRecorded(1 + rnd.nextInt(m.teamCount), t0 + 10_000_000_000L)!!
            assertEquals(m.history.size + 1, after.history.size)
            assertEquals(m.nextBreaker(), result.breakerTeam)
            assertEquals(m, after.withoutResult(result))
            assertFalse(after.withoutResult(result).history.contains(result))
        }
    }

    @Test fun knockoutsOfEverySizePlayNMinus1MatchesToOneChampion() {
        for (n in TOURNAMENT_MIN_PLAYERS..TOURNAMENT_MAX_PLAYERS) {
            var t = Tournament(
                id = "t$n", name = "Cup", format = TournamentFormat.KNOCKOUT, players = names.take(minOf(n, names.size)) +
                    (names.size until n).map { "P$it" },
                raceTo = 1, handicap = false, seeding = Seeding.RANDOM, createdAt = t0
            )
            assertEquals(n - 1, t.state().totalMatches)
            assertEquals(knockoutByes(n), t.state().rounds.first().count { it.status == MatchStatus.BYE })
            // The better (lower) seed wins every match by walkover.
            var guard = 0
            while (!t.state().isFinished) {
                val m = t.state().upNext.first()
                t = t.withWalkover(m.id, m.seeds!!.min(), t0 + ++guard)!!
                assertTrue("n=$n runaway", guard <= n)
            }
            val s = t.state()
            assertEquals("n=$n", n - 1, guard)
            assertEquals(0, s.champion)
            assertEquals(1, s.runnerUpSeed())
            assertEquals(n - 1, s.played)
            assertEquals(tournamentMatchCount(TournamentFormat.KNOCKOUT, n), s.played)
        }
    }

    @Test fun roundRobinsOfEverySizeCrownTheUnbeatenPlayer() {
        for (n in TOURNAMENT_MIN_PLAYERS..TOURNAMENT_MAX_PLAYERS) {
            var t = Tournament(
                id = "r$n", name = "League", format = TournamentFormat.ROUND_ROBIN, players = (0 until n).map { "P$it" },
                raceTo = 1, handicap = false, seeding = Seeding.RANDOM, createdAt = t0
            )
            var clock = t0
            // The higher seed (lower index) always wins: the table is the seed order.
            for (m in t.state().matches) t = t.withWalkover(m.id, m.seeds!!.min(), ++clock)!!
            val s = t.state()
            assertEquals(0, s.champion)
            assertEquals((0 until n).toList(), s.table.map { it.seed })
            assertEquals((0 until n).map { n - 1 - it }, s.table.map { it.won })
            assertEquals(tournamentMatchCount(TournamentFormat.ROUND_ROBIN, n), s.played)
            assertEquals(clock, s.finishedAt)
        }
    }
}
