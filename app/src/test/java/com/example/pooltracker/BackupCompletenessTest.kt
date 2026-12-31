package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * Regression net for backups: every saved field of every saved type survives a backup file round trip,
 * the phone's own save, and a merge into an empty phone, exactly. If you add a field to one of these
 * classes, this test fails until Storage encodes it, decodes it, and the fixture below sets it.
 */
class BackupCompletenessTest {
    private fun fieldsOf(c: Class<*>) = c.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }.map { it.name }.sorted()

    @Test fun theSavedTypesHaveExactlyTheFieldsThisTestCovers() {
        val msg = "a saved type changed: make Storage.encode/decode keep the new field, then add it to the fixture and this list"
        assertEquals(msg, listOf("breakerTeam", "how", "points", "timestamp", "winnerTeam"), fieldsOf(GameResult::class.java))
        assertEquals(msg, listOf("colorArgb", "id", "name", "players"), fieldsOf(Team::class.java))
        assertEquals(msg, listOf("startedAt", "target", "targets"), fieldsOf(Race::class.java))
        assertEquals(
            msg,
            listOf("archived", "breakRule", "firstBreakerId", "history", "id", "races", "rackStartedAt", "solidsTeam", "teams"),
            fieldsOf(Matchup::class.java)
        )
        assertEquals(
            msg,
            listOf("endedAt", "matchId", "matchupId", "players", "raceStartedAt", "scores", "targets", "walkover", "winner"),
            fieldsOf(MatchRecord::class.java)
        )
        assertEquals(
            msg,
            listOf("createdAt", "format", "handicap", "id", "name", "players", "raceTo", "records", "seeding"),
            fieldsOf(Tournament::class.java)
        )
    }

    // Every field set away from its default. Synthetic names only (public repo).
    private val t0 = 1_766_000_000_000L
    private val doubles = Matchup(
        id = "m-doubles",
        teams = listOf(
            Team(name = "The Breakers", players = listOf("Ann", "Bo"), colorArgb = 0xFF336699.toInt(), id = "team-a"),
            Team(name = null, players = listOf("Cy", "Dee"), colorArgb = 0xFFCC3300.toInt(), id = "team-b")
        ),
        history = mutableListOf(
            GameResult(t0, 1, null),
            GameResult(t0 + 60_000, 2, 1, HowWon.RUN_OUT),
            GameResult(t0 + 120_000, 2, 2, HowWon.BREAK_RUN),
            GameResult(t0 + 180_000, 1, 2),
            GameResult(t0 + 190_000, 2, 1, null, listOf(-2, 100))
        ),
        solidsTeam = 2,
        breakRule = BreakRule.ALTERNATE,
        firstBreakerId = "team-b",
        rackStartedAt = t0 + 200_000,
        archived = true,
        races = listOf(Race(target = 3, startedAt = t0), raceOf(listOf(5, 3), t0 + 150_000))
    )
    private val threeWay = Matchup(
        id = "m-three",
        teams = listOf(Team(players = listOf("Ann"), id = "x1"), Team(name = "Solo Team", id = "x2"), Team(players = listOf("Eve"), id = "x3")),
        history = mutableListOf(GameResult(t0 + 1_000, 3, 3), GameResult(t0 + 2_000, 2, null)),
        breakRule = BreakRule.WINNER
    )
    private val tournament = Tournament(
        id = "tour-1",
        name = "Winter Cup",
        format = TournamentFormat.KNOCKOUT,
        players = listOf("Ann", "Bo", "Cy", "Dee"),
        raceTo = 5,
        handicap = true,
        seeding = Seeding.RATING,
        createdAt = t0 - 5_000,
        records = listOf(
            MatchRecord("k1-0", listOf("Ann", "Dee"), matchupId = "m-x", raceStartedAt = t0 + 10, targets = listOf(5, 3), scores = listOf(5, 2), winner = 0, endedAt = t0 + 99),
            MatchRecord("k1-1", listOf("Bo", "Cy"), winner = 1, endedAt = t0 + 50, walkover = true)
        )
    )
    private val roundRobin = Tournament(
        id = "tour-2", name = "League", format = TournamentFormat.ROUND_ROBIN, players = listOf("Ann", "Bo", "Cy"),
        raceTo = 1, handicap = false, seeding = Seeding.RANDOM, createdAt = t0
    )

    @Test fun aBackupFileKeepsEveryFieldExactly() {
        val text = encodeBackup(listOf(doubles, threeWay), savedAt = t0 + 1, hapticsOn = false, tournaments = listOf(tournament, roundRobin))
        val back = decodeBackup(text)
        assertEquals(listOf(doubles, threeWay), back.matchups)
        assertEquals(listOf(tournament, roundRobin), back.tournaments)
        assertEquals(t0 + 1, back.savedAt)
        assertEquals(false, back.hapticsOn)
        // and the file read back writes the same file again
        assertEquals(text, encodeBackup(back.matchups, back.savedAt!!, back.hapticsOn, back.tournaments))
    }

    @Test fun thePhonesOwnSaveKeepsEveryFieldExactly() {
        assertEquals(listOf(doubles, threeWay), Storage.decode(Storage.encode(listOf(doubles, threeWay))))
        assertEquals(listOf(tournament, roundRobin), Storage.decodeTournaments(Storage.encodeTournaments(listOf(tournament, roundRobin))))
    }

    @Test fun mergingTheBackupIntoAnEmptyPhoneGivesTheSameMatchups() {
        val back = decodeBackup(encodeBackup(listOf(doubles, threeWay), savedAt = t0))
        val plan = mergeBackup(emptyList(), back.matchups)
        assertEquals(listOf(doubles, threeWay), plan.matchups)
        assertEquals(7, plan.newGames)
        assertEquals(listOf(tournament), mergeTournaments(emptyList(), listOf(tournament)))
    }

    @Test fun everyNumberWorkedOutFromTheGamesIsTheSameAfterARestore() {
        val before = listOf(doubles, threeWay)
        val after = decodeBackup(encodeBackup(before, savedAt = t0)).matchups
        assertEquals(playerStandings(before), playerStandings(after))
        assertEquals(playerRatings(before), playerRatings(after))
        assertEquals(before.map { it.breakStats() }, after.map { it.breakStats() })
        assertEquals(before.map { it.raceStates() }, after.map { it.raceStates() })
        assertEquals(before.map { it.nextBreaker() }, after.map { it.nextBreaker() })
        assertEquals(tournament.state(), decodeBackup(encodeBackup(before, t0, null, listOf(tournament))).tournaments!!.single().state())
        assertTrue(after.first().races.last().isHandicapped)
    }
}
