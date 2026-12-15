package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** JVM tests for tournaments: bracket generation, byes, advancing winners, round robins, saving and backups. */
class TournamentTest {
    private val t0 = 1_800_000_000_000L
    private var clock = t0
    private var ids = 0
    private fun newId() = "m${++ids}"

    private fun knockout(vararg names: String, raceTo: Int = 2, handicap: Boolean = false) = Tournament(
        id = "t1", name = "Spring Cup", format = TournamentFormat.KNOCKOUT, players = names.toList(),
        raceTo = raceTo, handicap = handicap, seeding = Seeding.RANDOM, createdAt = t0
    )

    private fun roundRobin(vararg names: String, raceTo: Int = 2) =
        knockout(*names, raceTo = raceTo).copy(format = TournamentFormat.ROUND_ROBIN)

    /** Start [matchId], then play its race out: [winner] (a name) takes every game. */
    private fun Tournament.play(
        matchups: List<Matchup>,
        matchId: String,
        winner: String,
        loserGames: Int = 0
    ): Pair<Tournament, List<Matchup>> {
        val start = startMatch(matchId, matchups, emptyMap(), ++clock, ::newId)
        assertNotNull("$matchId should be ready", start)
        var ms = start!!.matchups
        val m = ms.first { it.id == start.matchupId }
        val race = m.currentRace()!!
        val winTeam = m.teams.indexOfFirst { it.players.any { p -> playerKey(p) == playerKey(winner) } } + 1
        val loseTeam = 3 - winTeam
        var current = m
        repeat(loserGames) { current = current.withResultRecorded(loseTeam, ++clock)!!.first }
        repeat(race.targetFor(winTeam)) { current = current.withResultRecorded(winTeam, ++clock)!!.first }
        ms = ms.map { if (it.id == current.id) current else it }
        return start.tournament.synced(ms) to ms
    }

    @Test fun bracketSizesAndSeedOrder() {
        assertEquals(4, bracketSize(3))
        assertEquals(8, bracketSize(5))
        assertEquals(16, bracketSize(16))
        assertEquals(listOf(1, 4, 2, 3), bracketOrder(4))
        assertEquals(listOf(1, 8, 4, 5, 2, 7, 3, 6), bracketOrder(8))
        // The top two seeds are in opposite halves, so they can only meet in the final.
        val sixteen = bracketOrder(16)
        assertTrue(sixteen.indexOf(1) < 8 && sixteen.indexOf(2) >= 8)
        assertEquals((1..16).toList(), sixteen.sorted())
    }

    @Test fun everyBracketFrom3To16HasTheRightByesAndRounds() {
        for (n in TOURNAMENT_MIN_PLAYERS..TOURNAMENT_MAX_PLAYERS) {
            val names = (1..n).map { "P$it" }.toTypedArray()
            val s = knockout(*names).state()
            val size = bracketSize(n)
            assertEquals("rounds for $n", Integer.numberOfTrailingZeros(size), s.rounds.size)
            val byes = s.rounds[0].filter { it.status == MatchStatus.BYE }
            assertEquals("byes for $n", knockoutByes(n), byes.size)
            // Byes go to the top seeds, and never pair two byes.
            assertEquals((0 until knockoutByes(n)).toSet(), byes.map { it.winnerSeed }.toSet())
            assertTrue(s.rounds[0].none { it.slots.all { slot -> slot is Slot.Bye } })
            assertEquals("matches for $n", tournamentMatchCount(TournamentFormat.KNOCKOUT, n), s.totalMatches)
            assertNull(s.champion)
            // Everyone appears exactly once in round 1.
            val seen = s.rounds[0].flatMap { m -> m.slots.mapNotNull { (it as? Slot.Player)?.seed } }
            assertEquals((0 until n).toList(), seen.sorted())
        }
    }

    @Test fun threePlayersTheTopSeedWaitsForTheFinal() {
        val s = knockout("Ann", "Bo", "Cy").state()
        assertEquals(2, s.rounds.size)
        val (bye, semi) = s.rounds[0]
        assertEquals(MatchStatus.BYE, bye.status)
        assertEquals(0, bye.winnerSeed)
        assertEquals(MatchStatus.READY, semi.status)
        assertEquals(listOf(1, 2), semi.seeds)
        val final = s.finalMatch!!
        assertEquals(MatchStatus.WAITING, final.status)
        assertEquals(Slot.Player(0), final.slots[0])
        assertEquals(Slot.WinnerOf(semi.id), final.slots[1])
        assertEquals(listOf(semi.id), s.upNext.map { it.id })
        assertEquals(RoundName.FINAL, knockoutRoundName(2, 2))
        assertEquals(RoundName.SEMI_FINALS, knockoutRoundName(1, 2))
    }

    @Test fun winnersAdvanceAutomaticallyToAChampion() {
        var t = knockout("Ann", "Bo", "Cy", "Di", "Ed")
        var ms = emptyList<Matchup>()
        // 5 players: 8-place bracket, seeds 1-3 have byes, 4 v 5 plays first, and
        // seeds 2 and 3 can play their semi-final straight away.
        val ready = t.state().upNext
        assertEquals(listOf("k1-2", "k2-2"), ready.map { it.id })
        val first = ready.first()
        assertEquals(listOf(3, 4), first.seeds)
        t.play(ms, first.id, "Ed").let { (nt, nm) -> t = nt; ms = nm }
        var s = t.state()
        assertEquals(MatchStatus.DONE, s.match(first.id)!!.status)
        assertEquals(4, s.match(first.id)!!.winnerSeed)
        // Ed goes on to meet the top seed in the semi-final.
        val semis = s.rounds[1]
        assertEquals(listOf(0, 4), semis[0].seeds)
        assertEquals(listOf(1, 2), semis[1].seeds)
        assertEquals(2, s.upNext.size)
        t.play(ms, semis[0].id, "Ann", loserGames = 1).let { (nt, nm) -> t = nt; ms = nm }
        t.play(ms, semis[1].id, "Cy").let { (nt, nm) -> t = nt; ms = nm }
        s = t.state()
        val final = s.finalMatch!!
        assertEquals(listOf(0, 2), final.seeds)
        assertEquals(MatchStatus.READY, final.status)
        assertEquals(3, s.currentRound)
        t.play(ms, final.id, "Cy", loserGames = 1).let { (nt, nm) -> t = nt; ms = nm }
        s = t.state()
        assertEquals(2, s.champion)
        assertEquals("Cy", s.playerName(s.champion!!))
        assertEquals(listOf(1, 2), s.finalMatch!!.scores)
        assertEquals(s.finalMatch!!.record!!.endedAt, s.finishedAt)
        assertEquals(4, s.played)
        assertTrue(s.upNext.isEmpty() && s.playing.isEmpty())
    }

    @Test fun aMatchIsAnOrdinaryRaceInTheirOneOnOneMatchup() {
        val annBo = Matchup(id = "ab", teams = listOf(Team(players = listOf("bo"), id = "b"), Team(players = listOf("Ann"), id = "a")),
            history = mutableListOf(GameResult(t0 - 10_000, 1)))
        val doubles = Matchup(id = "dd", teams = listOf(Team(players = listOf("Ann", "Cy")), Team(players = listOf("Bo", "Di"))))
        val t = knockout("Ann", "Bo", "Cy", "Di")
        val semi = t.state().upNext.first { it.seeds == listOf(0, 3) }
        assertEquals(listOf(0, 3), semi.seeds)
        // Ann v Di have never played one on one: a new matchup.
        val s1 = t.startMatch(semi.id, listOf(annBo, doubles), emptyMap(), t0 + 1) { "new" }!!
        assertEquals("new", s1.matchupId)
        assertEquals(3, s1.matchups.size)
        val created = s1.matchups.last()
        assertEquals(listOf(listOf("Ann"), listOf("Di")), created.teams.map { it.players })
        assertEquals(2, created.currentRace()!!.target)
        assertEquals(MatchStatus.PLAYING, s1.tournament.state().match(semi.id)!!.status)
        // Already started: can't be started twice.
        assertNull(s1.tournament.startMatch(semi.id, s1.matchups, emptyMap(), t0 + 2))
        // Bo v Cy... and Ann v Bo reuses their matchup, even written the other way round.
        val t2 = knockout("Bo", "Ann", "Cy")
        val final = t2.withWalkover("k1-2", 1, t0)!!.state().finalMatch!!
        assertEquals(listOf(0, 1), final.seeds)
        val s2 = t2.withWalkover("k1-2", 1, t0)!!.startMatch(final.id, listOf(annBo), emptyMap(), t0 + 5)!!
        assertEquals("ab", s2.matchupId)
        assertEquals(1, s2.matchups.size)
        assertEquals(1, s2.matchups[0].history.size)
    }

    @Test fun anArchivedMatchupComesBackForTheMatch() {
        val old = Matchup(id = "old", teams = listOf(Team(players = listOf("Ann")), Team(players = listOf("Bo"))), archived = true)
        val t = knockout("Ann", "Cy", "Bo").withWalkover("k1-2", 2, t0)!!
        val start = t.startMatch(t.state().finalMatch!!.id, listOf(old), emptyMap(), t0 + 1)!!
        assertEquals("old", start.matchupId)
        assertFalse(start.matchups.single().archived)
    }

    @Test fun handicapUsesTheFairRaceByRatingOnceRatingsSettle() {
        // Ann has beaten Bo 15 times: well apart, both settled.
        val history = (1..15).map { GameResult(t0 - 100_000 + it, 1) }.toMutableList()
        val ab = Matchup(id = "ab", teams = listOf(Team(players = listOf("Ann")), Team(players = listOf("Bo"))), history = history)
        val ratings = playerRatings(listOf(ab))
        val t = knockout("Ann", "Cy", "Bo", raceTo = 5, handicap = true).withWalkover("k1-2", 2, t0)!!
        val start = t.startMatch("k2-1", listOf(ab), ratings, t0 + 1)!!
        val rec = start.tournament.record("k2-1")!!
        assertEquals(5, rec.targets[0])
        assertTrue("Bo gets a head start: ${rec.targets}", rec.targets[1] < 5)
        val race = start.matchups.single().currentRace()!!
        assertTrue(race.isHandicapped)
        // Cy hasn't played: no rating, so an even race.
        val t2 = knockout("Ann", "Bo", "Cy", raceTo = 5, handicap = true)
        val s2 = t2.startMatch("k1-2", listOf(ab), ratings, t0 + 1)!!
        assertEquals(listOf(5, 5), s2.tournament.record("k1-2")!!.targets)
        // A single game can't be handicapped.
        assertFalse(newTournament("Quick", TournamentFormat.KNOCKOUT, listOf("A", "B", "C"), Seeding.RANDOM, 1, true, emptyMap(), t0)!!.handicap)
    }

    @Test fun undoingTheDecidingGameReopensTheMatchAndTheNextRound() {
        var t = knockout("Ann", "Bo", "Cy", "Di")
        var ms = emptyList<Matchup>()
        t.play(ms, "k1-1", "Ann").let { (nt, nm) -> t = nt; ms = nm }
        t.play(ms, "k1-2", "Bo").let { (nt, nm) -> t = nt; ms = nm }
        // The final starts between Ann and Bo...
        val start = t.startMatch("k2-1", ms, emptyMap(), ++clock)!!
        t = start.tournament; ms = start.matchups
        assertEquals(MatchStatus.PLAYING, t.state().finalMatch!!.status)
        // ...then Bo's deciding game in the semi is undone (it was really Cy's).
        val semi = ms.first { m -> m.teams.any { it.players == listOf("Cy") } }
        val last = semi.raceStates().first { it.isOver }
        val decider = semi.history.last { it.timestamp == last.endedAt }
        ms = ms.map { if (it.id == semi.id) semi.withoutResult(decider) else it }
        t = t.synced(ms)
        val s = t.state()
        assertEquals(MatchStatus.PLAYING, s.match("k1-2")!!.status)
        assertEquals(MatchStatus.WAITING, s.finalMatch!!.status)
        assertNull(s.champion)
        // Cy wins it after all: the final is now Ann v Cy, ready to start afresh.
        val semiNow = ms.first { it.id == semi.id }
        val cyTeam = semiNow.teams.indexOfFirst { it.players == listOf("Cy") } + 1
        var m = semiNow
        repeat(2) { m = m.withResultRecorded(cyTeam, ++clock)!!.first }
        ms = ms.map { if (it.id == m.id) m else it }
        t = t.synced(ms)
        val f = t.state().finalMatch!!
        assertEquals(listOf(0, 2), f.seeds)
        assertEquals(MatchStatus.READY, f.status)
    }

    @Test fun stoppingARaceFreesTheMatchButADeletedMatchupKeepsAResult() {
        var t = knockout("Ann", "Bo", "Cy", "Di")
        val start = t.startMatch("k1-1", emptyList(), emptyMap(), ++clock, ::newId)!!
        t = start.tournament
        val stopped = start.matchups.map { it.withRaceStopped() }
        assertEquals(MatchStatus.READY, t.synced(stopped).state().match("k1-1")!!.status)
        // Played out, then the matchup is deleted: the result stays.
        val (played, ms) = knockout("Ann", "Bo", "Cy", "Di").play(emptyList(), "k1-1", "Di")
        t = played
        assertEquals(3, t.state().match("k1-1")!!.winnerSeed)
        val after = t.synced(emptyList())
        assertSame(t, after)
        assertEquals(3, after.state().match("k1-1")!!.winnerSeed)
        assertTrue(ms.isNotEmpty())
    }

    @Test fun syncFindsTheRaceAfterAMergeGaveTheMatchupAnotherId() {
        var t = knockout("Ann", "Bo", "Cy", "Di")
        var ms = emptyList<Matchup>()
        t.play(ms, "k1-1", "Ann").let { (nt, nm) -> t = nt; ms = nm }
        val moved = ms.map { it.copy(id = "elsewhere") }
        val synced = t.synced(moved)
        assertEquals("elsewhere", synced.record("k1-1")!!.matchupId)
        assertEquals(0, synced.state().match("k1-1")!!.winnerSeed)
    }

    @Test fun aWalkoverSendsThePlayerThroughAndCanBeReopened() {
        val t = knockout("Ann", "Bo", "Cy", "Di")
        assertNull("not in the match", t.withWalkover("k1-1", 1, t0))
        assertNull("not ready", t.withWalkover("k2-1", 0, t0))
        val w = t.withWalkover("k1-1", 3, t0)!!
        val m = w.state().match("k1-1")!!
        assertEquals(MatchStatus.DONE, m.status)
        assertTrue(m.isWalkover)
        assertNull(m.scores)
        assertEquals(Slot.Player(3), w.state().finalMatch!!.slots[0])
        assertEquals(MatchStatus.READY, w.withoutRecord("k1-1").state().match("k1-1")!!.status)
    }

    @Test fun roundRobinEveryoneMeetsOnceAndOddNumbersSitOut() {
        for (n in TOURNAMENT_MIN_PLAYERS..TOURNAMENT_MAX_PLAYERS) {
            val rounds = roundRobinRounds(n)
            val pairs = rounds.flatten().filter { it.second != null }.map { setOf(it.first, it.second!!) }
            assertEquals("pairs for $n", n * (n - 1) / 2, pairs.size)
            assertEquals(pairs.size, pairs.toSet().size)
            assertEquals(if (n % 2 == 0) n - 1 else n, rounds.size)
            for (round in rounds) {
                val playing = round.flatMap { listOfNotNull(it.first, it.second) }
                assertEquals("nobody plays twice in a round", playing.size, playing.toSet().size)
                if (n % 2 == 1) assertEquals(1, round.count { it.second == null })
            }
        }
        val s = roundRobin("Ann", "Bo", "Cy").state()
        assertEquals(3, s.rounds.size)
        assertEquals(3, s.totalMatches)
        assertEquals(3, s.sittingOut.filterNotNull().toSet().size)
        assertEquals(3, s.upNext.size)
    }

    @Test fun roundRobinTableAndChampion() {
        var t = roundRobin("Ann", "Bo", "Cy", "Di")
        var ms = emptyList<Matchup>()
        // Ann beats everyone; Bo beats Cy and Di; Cy beats Di.
        val results = mapOf(setOf(0, 1) to "Ann", setOf(0, 2) to "Ann", setOf(0, 3) to "Ann",
            setOf(1, 2) to "Bo", setOf(1, 3) to "Bo", setOf(2, 3) to "Cy")
        val all = t.state().matches
        for (match in all) {
            val winner = results.getValue(match.seeds!!.toSet())
            t.play(ms, match.id, winner, loserGames = 1).let { (nt, nm) -> t = nt; ms = nm }
            if (match.id != all.last().id) assertNull(t.state().champion)
        }
        val s = t.state()
        assertEquals(listOf(0, 1, 2, 3), s.table.map { it.seed })
        assertEquals(listOf(3, 2, 1, 0), s.table.map { it.won })
        assertEquals(6, s.table[0].gamesFor)
        assertEquals(3, s.table[0].gamesAgainst)
        assertEquals(0, s.champion)
        assertNotNull(s.finishedAt)
    }

    @Test fun roundRobinHeadToHeadSplitsTwoLevelPlayers() {
        // Bo and Cy both win 2, but Cy beat Bo.
        var t = roundRobin("Ann", "Bo", "Cy", "Di")
        var ms = emptyList<Matchup>()
        val results = mapOf(setOf(0, 1) to "Bo", setOf(0, 2) to "Cy", setOf(0, 3) to "Ann",
            setOf(1, 2) to "Cy", setOf(1, 3) to "Bo", setOf(2, 3) to "Di")
        for (match in t.state().matches) {
            // Bo wins big to get the better game difference; head to head still puts Cy first.
            val winner = results.getValue(match.seeds!!.toSet())
            val close = if (winner == "Cy") 1 else 0
            t.play(ms, match.id, winner, loserGames = close).let { (nt, nm) -> t = nt; ms = nm }
        }
        val table = t.state().table
        assertEquals(listOf(2, 2, 1, 1), table.map { it.won })
        assertEquals(2, table[0].seed)
        assertEquals(1, table[1].seed)
    }

    @Test fun seedingByRatingAndAtRandom() {
        val ab = Matchup(teams = listOf(Team(players = listOf("Ann")), Team(players = listOf("Bo"))),
            history = (1..12).map { GameResult(t0 + it, if (it % 4 == 0) 1 else 2) }.toMutableList())
        val ratings = playerRatings(listOf(ab))
        // Bo has won 9 of 12, Ann settled lower, Cy and di unrated (after, by name).
        assertEquals(listOf("Bo", "Ann", "Cy", "di"), seedPlayers(listOf("di", "Ann", "Cy", "Bo"), Seeding.RATING, ratings, Random(1)))
        val names = listOf("A", "B", "C", "D", "E", "F")
        val shuffled = seedPlayers(names, Seeding.RANDOM, emptyMap(), Random(7))
        assertEquals(names.toSet(), shuffled.toSet())
        assertEquals(shuffled, seedPlayers(names, Seeding.RANDOM, emptyMap(), Random(7)))
        // Duplicates (any case) and blanks are dropped.
        assertEquals(listOf("Ann", "Bo"), seedPlayers(listOf("Ann", " ann ", "", "Bo"), Seeding.RATING, emptyMap(), Random(1)))
    }

    @Test fun newTournamentChecksItsPlayers() {
        assertEquals(TournamentProblem.TOO_FEW, tournamentProblem("Cup", listOf("A", "B", "b")))
        assertEquals(TournamentProblem.TOO_MANY, tournamentProblem("Cup", (1..17).map { "P$it" }))
        assertEquals(TournamentProblem.NO_NAME, tournamentProblem(" ", listOf("A", "B", "C")))
        assertNull(tournamentProblem("Cup", listOf("A", "B", "C")))
        assertNull(newTournament("Cup", TournamentFormat.KNOCKOUT, listOf("A", "B"), Seeding.RANDOM, 3, false, emptyMap(), t0))
        val t = newTournament(" Cup ", TournamentFormat.ROUND_ROBIN, listOf("A", "B", "C"), Seeding.RATING, 99, false, emptyMap(), t0)!!
        assertEquals("Cup", t.name)
        assertEquals(TOURNAMENT_RACE_RANGE.last, t.raceTo)
        assertEquals(15, tournamentMatchCount(TournamentFormat.KNOCKOUT, 16))
        assertEquals(120, tournamentMatchCount(TournamentFormat.ROUND_ROBIN, 16))
    }

    @Test fun aSingleGameMatchIsARaceToOneThatSurvivesSaving() {
        var t = knockout("Ann", "Bo", "Cy", "Di", raceTo = 1)
        var ms = emptyList<Matchup>()
        t.play(ms, "k1-1", "Ann").let { (nt, nm) -> t = nt; ms = nm }
        assertEquals(listOf(1, 0), t.state().match("k1-1")!!.scores)
        // The race to 1 loads back, so the result still follows the games.
        val reloaded = Storage.decode(Storage.encode(ms))
        assertEquals(ms, reloaded)
        assertSame(t, t.synced(reloaded))
    }

    @Test fun saveAndLoadRoundTrip() {
        var t = knockout("Ann", "Bo", "Cy", "Di", "Ed", raceTo = 3, handicap = true)
        var ms = emptyList<Matchup>()
        t.play(ms, "k1-2", "Di", loserGames = 2).let { (nt, nm) -> t = nt; ms = nm }
        t = t.withWalkover("k2-1", 0, ++clock)!!
        val started = t.startMatch("k2-2", ms, emptyMap(), ++clock, ::newId)!!
        t = started.tournament
        val rr = roundRobin("X", "Y", "Z").copy(id = "t2", seeding = Seeding.RATING)
        val back = Storage.decodeTournaments(Storage.encodeTournaments(listOf(t, rr)))
        assertEquals(listOf(t, rr), back)
        assertEquals(t.state(), back[0].state())
    }

    @Test fun loadingSkipsWhatDoesNotMakeSense() {
        val json = """[
            {"id":"a","name":"Ok","format":"knockout","players":["A","B","C"],"raceTo":3,"seeding":"rating","createdAt":5,
             "matches":[{"match":"k1-2","players":["B","C"],"scores":[1,0],"winner":7},
                        {"match":"k1-2","players":["B","C"]},
                        {"match":"x","players":["B"]},
                        {"match":"w","players":["B","C"],"walkover":true}]},
            {"id":"b","name":"Two","format":"knockout","players":["A","B"]},
            {"id":"c","name":"Dup","format":"knockout","players":["A","a","B"]},
            {"id":"d","name":"Odd","format":"swiss","players":["A","B","C"]},
            {"id":"a","name":"Again","format":"knockout","players":["A","B","C"]},
            {"id":"e","format":"roundRobin","players":["A","B","C"],"raceTo":0}
        ]"""
        val got = Storage.decodeTournaments(json)
        assertEquals(listOf("a", "e"), got.map { it.id })
        val a = got[0]
        assertEquals(1, a.records.size)
        assertNull("a winner index that doesn't fit is dropped", a.records[0].winner)
        assertEquals("Tournament", got[1].name)
        assertEquals(DEFAULT_TOURNAMENT_RACE, got[1].raceTo)
        assertEquals(Seeding.RANDOM, got[1].seeding)
    }

    @Test fun backupsCarryTournamentsAndOldBackupsStillLoad() {
        var t = knockout("Ann", "Bo", "Cy", "Di")
        var ms = emptyList<Matchup>()
        t.play(ms, "k1-1", "Ann").let { (nt, nm) -> t = nt; ms = nm }
        val text = encodeBackup(ms, savedAt = t0, hapticsOn = true, tournaments = listOf(t))
        val back = decodeBackup(text)
        assertEquals(ms, back.matchups)
        assertEquals(listOf(t), back.tournaments)
        // A backup from before tournaments: no list at all, so the phone's are left alone.
        val old = decodeBackup(encodeBackup(ms, savedAt = t0))
        assertNull(old.tournaments)
        assertEquals(ms, old.matchups)
        // A garbled tournaments list doesn't stop the games restoring.
        val broken = text.replace("\"tournaments\": [", "\"tournaments\": [42, ")
        assertEquals(ms, decodeBackup(broken).matchups)
    }

    @Test fun mergingAddsNewTournamentsAndMissingResults() {
        val here = knockout("Ann", "Bo", "Cy", "Di").withWalkover("k1-1", 0, t0)!!
        val there = knockout("Ann", "Bo", "Cy", "Di").withWalkover("k1-2", 2, t0)!!.withWalkover("k1-1", 3, t0)!!
        val other = roundRobin("X", "Y", "Z").copy(id = "t9")
        val merged = mergeTournaments(listOf(here), listOf(there, other))
        assertEquals(listOf("t1", "t9"), merged.map { it.id })
        val s = merged[0].state()
        assertEquals("this phone's result is kept", 0, s.match("k1-1")!!.winnerSeed)
        assertEquals(2, s.match("k1-2")!!.winnerSeed)
        assertEquals(merged, mergeTournaments(merged, listOf(there, other)))
    }

    @Test fun renamingAPlayerFollowsIntoTheBracket() {
        val t = knockout("Dave", "Bo", "Cy").withWalkover("k1-2", 1, t0)!!
        val renamed = t.withPlayerRenamed(playerKey("dave"), "David")
        assertEquals(listOf("David", "Bo", "Cy"), renamed.players)
        assertSame(t, t.withPlayerRenamed(playerKey("Zed"), "Zack"))
        // Merging into someone already in it would break the bracket: left alone.
        assertSame(t, t.withPlayerRenamed(playerKey("Dave"), "bo"))
    }

    @Test fun listingPutsTournamentsUnderWayFirst() {
        val done = knockout("A", "B", "C").copy(id = "done", createdAt = t0 + 5)
            .withWalkover("k1-2", 1, t0 + 6)!!.withWalkover("k2-1", 0, t0 + 7)!!
        val going = knockout("A", "B", "C").copy(id = "going", createdAt = t0)
        val order = tournamentOrder(listOf(done, going))
        assertEquals(listOf("going", "done"), order.map { it.tournament.id })
        assertTrue(order[1].isFinished)
        assertEquals(t0 + 7, order[1].finishedAt)
    }
}
