package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * End-to-end smoke test of the app's critical path on the pure model, with a fixed clock and seeded
 * randomness: a club night of ordinary games settles everyone's ratings, then a four-player knockout
 * with handicapped races to 3 is played game by game (who breaks, who wins) until it has a champion.
 * Checks the bracket, races, ratings, leaderboard, break stats and night recap, then that a backup file
 * restores all of it into an empty phone with every number the same.
 */
class TournamentNightSmokeTest {
    private val t0 = 1_766_080_800_000L          // a fixed evening
    private val players = listOf("Ann", "Bo", "Cy", "Dee")
    private val skill = mapOf("ann" to 0.8, "bo" to 0.6, "cy" to 0.45, "dee" to 0.3)

    private class Night(val matchups: List<Matchup>, val tournament: Tournament, val clock: Long, val log: List<String>)

    private fun playNight(): Night {
        val rnd = Random(20261218)
        var clock = t0
        val log = mutableListOf<String>()
        val pair = { a: String, b: String -> Matchup(id = "m-$a-$b", teams = listOf(Team(players = listOf(a), id = "t-$a-$b-1"), Team(players = listOf(b), id = "t-$a-$b-2"))) }
        // a club night beforehand: everyone plays everyone 4 times, so every rating settles (12 games each)
        var matchups = mutableListOf<Matchup>()
        for (i in players.indices) for (j in i + 1 until players.size) matchups += pair(players[i], players[j])
        repeat(4) {
            matchups = matchups.map { m -> m.playOne(rnd, clock.also { clock += 90_000 }) }.toMutableList()
        }
        val ratings = playerRatings(matchups)
        var tour = newTournament("Friday Cup", TournamentFormat.KNOCKOUT, players, Seeding.RATING, raceTo = 3, handicap = true,
            ratings = ratings, now = clock, random = Random(7), id = "friday-cup")!!
        var ids = 0
        while (!tour.state().isFinished) {
            val next = tour.state().upNext.first()
            val start = tour.startMatch(next.id, matchups, playerRatings(matchups), clock) { "new-${ids++}" }!!
            matchups = start.matchups.toMutableList()
            tour = start.tournament
            log += "${next.id}:${next.seeds!!.joinToString("v") { tour.players[it] }}:${start.tournament.record(next.id)!!.targets.joinToString("/")}"
            while (tour.record(next.id)!!.winner == null) {
                clock += 120_000
                matchups = matchups.map { if (it.id == start.matchupId) it.playOne(rnd, clock) else it }.toMutableList()
                tour = tour.synced(matchups)
            }
        }
        return Night(matchups, tour, clock, log)
    }

    /** One game: the stronger player's chance from [skill], the breaker by the matchup's own rule. */
    private fun Matchup.playOne(rnd: Random, time: Long): Matchup {
        val breaker = nextBreaker() ?: 1
        val p = skill.getValue(playerKey(teams[0].players[0])).let { a -> a / (a + skill.getValue(playerKey(teams[1].players[0]))) }
        val winner = if (rnd.nextDouble() < p + (if (breaker == 1) 0.05 else -0.05)) 1 else 2
        return copy(history = (history + GameResult(time, winner, breaker)).toMutableList(), rackStartedAt = null)
    }

    @Test fun aWholeTournamentNightPlaysThroughToAChampion() {
        val n = playNight()
        val st = n.tournament.state()
        assertTrue(st.isFinished)
        assertEquals(3, st.played)
        assertEquals(2, st.rounds.size)
        assertEquals(PINNED_SEEDS, n.tournament.players)
        assertEquals(PINNED_LOG, n.log)
        assertEquals(PINNED_CHAMPION, st.playerName(st.champion!!))
        assertNotNull(st.finishedAt)
        // every match is a decided race in its players' own matchup, and the final's score matches the record
        val final = st.finalMatch!!
        val rec = final.record!!
        val m = n.matchups.single { it.id == rec.matchupId }
        val race = m.raceStates().single { it.race.startedAt == rec.raceStartedAt }
        assertTrue(race.isOver)
        assertEquals(rec.scores.sorted(), race.scores.sorted())
        assertEquals(listOf(rec.targets[0], rec.targets[1]).max(), race.race.target)
        // the numbers the app shows
        val standings = playerStandings(n.matchups)
        assertEquals(n.matchups.sumOf { it.history.size } * 2, standings.sumOf { it.games })
        assertEquals(n.matchups.sumOf { it.history.size }, standings.sumOf { it.wins })
        assertEquals(PINNED_STANDINGS, standings.map { "${it.name} ${it.wins}-${it.losses}" })
        val ratings = playerRatings(n.matchups)
        assertEquals(4000.0, ratings.values.sumOf { it.points.last().rating }, 1e-6)
        assertEquals(PINNED_RATINGS, players.map { ratings.getValue(playerKey(it)).rating })
        // next morning: the night's recap covers every game of the evening
        val recap = nightRecap(n.matchups, n.clock + 8 * 3_600_000L)!!
        assertEquals(n.matchups.sumOf { it.history.size }, recap.session.games)
        assertEquals("Cy", recap.mvpName())
    }

    @Test fun theNightIsDeterministic() {
        val a = playNight(); val b = playNight()
        assertEquals(a.matchups, b.matchups)
        assertEquals(a.tournament, b.tournament)
    }

    @Test fun aBackupOfTheNightRestoresEveryNumberIntoAnEmptyPhone() {
        val n = playNight()
        val file = encodeBackup(n.matchups, savedAt = n.clock, hapticsOn = true, tournaments = listOf(n.tournament))
        val back = decodeBackup(file)
        val restored = mergeBackup(emptyList(), back.matchups).matchups
        val tours = mergeTournaments(emptyList(), back.tournaments!!)
        assertEquals(n.matchups, restored)
        assertEquals(listOf(n.tournament), tours)
        assertEquals(n.tournament.state(), tours.single().synced(restored).state())
        assertEquals(playerStandings(n.matchups), playerStandings(restored))
        assertEquals(playerRatings(n.matchups), playerRatings(restored))
        assertEquals(n.matchups.map { it.breakStats() }, restored.map { it.breakStats() })
        assertEquals(nightRecap(n.matchups, n.clock + 8 * 3_600_000L), nightRecap(restored, n.clock + 8 * 3_600_000L))
        // merging the same file again adds nothing
        assertTrue(mergeBackup(restored, back.matchups).nothingNew)
    }

    // Pinned from the current rules (Elo K 32, seeding by rating, fair race by rating, winner breaks).
    // Change them only together with a deliberate change to one of those rules.
    private companion object {
        val PINNED_SEEDS = listOf("Bo", "Cy", "Dee", "Ann")
        // Bo (rated higher) races to 3 and Ann gets a spot of 2: the handicap is in play
        val PINNED_LOG = listOf("k1-1:BovAnn:3/2", "k1-2:CyvDee:3/3", "k2-1:AnnvCy:3/3")
        const val PINNED_CHAMPION = "Cy"
        val PINNED_STANDINGS = listOf("Cy 12-8", "Bo 10-4", "Ann 7-11", "Dee 5-11")
        val PINNED_RATINGS = listOf(970, 1050, 1034, 946)   // Ann, Bo, Cy, Dee
    }
}
