package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests for races on the leaderboard, player cards and the Tonight card. */
class RaceStandingsTest {
    private val minute = 60_000L

    private fun solo(name: String) = Team(players = listOf(name))

    /** Games ten minutes apart from [from], with races started at the given times. */
    private fun matchup(
        vararg teams: Team,
        winners: List<Int>,
        races: List<Race> = emptyList(),
        from: Long = 0L
    ) = Matchup(
        teams = teams.toList(),
        history = winners.mapIndexed { i, w -> GameResult(from + (i + 1) * 10 * minute, w) }.toMutableList(),
        races = races
    )

    @Test fun standingsCountFinishedRacesOnly() {
        // Race to 2 won by Ann (games 1-2), race to 3 won by Bo (games 3-6), then an unfinished race.
        val m = matchup(
            solo("Ann"), solo("Bo"),
            winners = listOf(1, 1, 2, 1, 2, 2, 1),
            races = listOf(Race(2, 0), Race(3, 25 * minute), Race(5, 65 * minute))
        )
        val table = playerStandings(listOf(m)).associateBy { it.name }
        assertEquals(2, table.getValue("Ann").races)
        assertEquals(1, table.getValue("Ann").racesWon)
        assertEquals(2, table.getValue("Bo").races)
        assertEquals(1, table.getValue("Bo").racesWon)
    }

    @Test fun doublesRacesCountForBothPartnersAndAcrossMatchups() {
        val doubles = matchup(
            Team(players = listOf("Ann", "Bo")), Team(players = listOf("Cy", "Di")),
            winners = listOf(1, 1),
            races = listOf(Race(2, 0))
        )
        val singles = matchup(solo("Ann"), solo("Cy"), winners = listOf(2, 2), races = listOf(Race(2, 0)))
        val table = playerStandings(listOf(doubles, singles)).associateBy { it.name }
        assertEquals(2, table.getValue("Ann").races)
        assertEquals(1, table.getValue("Ann").racesWon)
        assertEquals(1, table.getValue("Bo").racesWon)
        assertEquals(1, table.getValue("Cy").racesWon)
        assertEquals(0, table.getValue("Di").racesWon)
        assertEquals(1, table.getValue("Di").races)
    }

    @Test fun raceLabelAndSpokenSummary() {
        val none = PlayerStanding("Ann", games = 5, wins = 3, matchups = 1)
        assertNull(none.raceLabel())
        assertEquals("1st, Ann: 3 wins, 2 losses, 60 percent, in 1 matchup", none.spokenSummary(1))

        val raced = none.copy(races = 3, racesWon = 2)
        assertEquals("Races won 2 of 3", raced.raceLabel())
        assertEquals(
            "1st, Ann: 3 wins, 2 losses, 60 percent, in 1 matchup, 2 of 3 races won",
            raced.spokenSummary(1)
        )
        assertEquals(
            "Ann: 3 wins, 2 losses, 60 percent, in 1 matchup, 1 of 1 race won",
            none.copy(races = 1, racesWon = 1).spokenSummary(null)
        )
    }

    @Test fun racesDoNotChangeTheOrder() {
        val annVsBo = matchup(solo("Ann"), solo("Bo"), winners = listOf(2, 2, 1, 1, 1), races = listOf(Race(2, 0)))
        val names = playerStandings(listOf(annVsBo)).map { it.name }
        // Bo won the only race, but Ann has more wins.
        assertEquals(listOf("Ann", "Bo"), names)
    }

    @Test fun profileListsRaceResultsInTimeOrder() {
        val first = matchup(solo("Ann"), solo("Bo"), winners = listOf(2, 2), races = listOf(Race(2, 0)))
        val later = matchup(
            solo("Ann"), solo("Cy"),
            winners = listOf(1, 1, 1, 1),
            races = listOf(Race(2, 1000 * minute), Race(2, 1025 * minute)),
            from = 1000 * minute
        )
        val profile = playerProfile(listOf(later, first), "ann")!!
        assertEquals(listOf(false, true, true), profile.raceResults)
        assertEquals(3, profile.races)
        assertEquals(2, profile.racesWon)
    }

    @Test fun racesWonHighlight() {
        val base = PlayerProfile("Ann", games = 10, wins = 5, rivals = emptyList(), partners = emptyList(), recentForm = emptyList(), currentRun = 0)
        assertNull(base.raceHighlight())

        val one = base.copy(raceResults = listOf(true)).raceHighlight()!!
        assertEquals(HighlightKind.RACES, one.kind)
        assertEquals("Races won", one.title)
        assertEquals("1 of 1", one.value)
        assertEquals("Races won: 1 of 1 race", one.spoken)
        assertTrue(one.good)

        val streak = base.copy(raceResults = listOf(false, true, true, true)).raceHighlight()!!
        assertEquals("3 of 4 · last 3 straight", streak.value)
        assertEquals("Races won: 3 of 4 races, including the last 3 in a row", streak.spoken)

        val losing = base.copy(raceResults = listOf(true, false, false)).raceHighlight()!!
        assertEquals("1 of 3", losing.value)
        assertFalse(losing.good)
        // Level is still fine.
        assertTrue(base.copy(raceResults = listOf(false, true)).raceHighlight()!!.good)
    }

    @Test fun racesHighlightComesAfterBestRun() {
        val m = matchup(solo("Ann"), solo("Bo"), winners = listOf(1, 1, 1), races = listOf(Race(3, 0)))
        val kinds = playerProfile(listOf(m), "Ann")!!.highlights().map { it.kind }
        assertEquals(listOf(HighlightKind.BEST_RUN, HighlightKind.RACES), kinds)
    }

    @Test fun aPeriodDropsRacesThatStartedBeforeIt() {
        // A race to 3 starts at 0; the period starts at 25 minutes, after two of its games.
        val m = matchup(solo("Ann"), solo("Bo"), winners = listOf(1, 1, 2, 2, 2), races = listOf(Race(3, 0)))
        val trimmed = listOf(m).playedSince(25 * minute).single()
        assertTrue(trimmed.races.isEmpty())
        val bo = playerStandings(listOf(trimmed)).first { it.name == "Bo" }
        assertEquals(0, bo.races)
        // All time keeps it: Bo came back from 0-2 to win it 3-2.
        val allTime = playerStandings(listOf(m).playedSince(null)).first { it.name == "Bo" }
        assertEquals(1, allTime.racesWon)
    }

    @Test fun aRaceSetUpJustBeforeThePeriodStillCounts() {
        // Started at 5 minutes, first game at 10; the period starts at 8.
        val m = matchup(solo("Ann"), solo("Bo"), winners = listOf(2, 2), races = listOf(Race(2, 5 * minute)))
        val trimmed = listOf(m).playedSince(8 * minute).single()
        assertEquals(1, trimmed.races.size)
        assertEquals(1, m.racesSince(8 * minute).size)
        assertEquals(1, playerStandings(listOf(trimmed)).first { it.name == "Bo" }.racesWon)
    }

    @Test fun tonightCardNamesTheOnlyRace() {
        val m = matchup(solo("Ann"), solo("Bo"), winners = listOf(1, 2, 1), races = listOf(Race(2, 0)))
        val session = currentSession(listOf(m), now = 40 * minute)!!
        assertEquals("Ann won the race to 2 · 2–1", session.raceLine())
        assertTrue(session.spokenSummary(java.time.ZoneOffset.UTC).contains("Ann won the race to 2, 2 games to 1. "))
    }

    @Test fun tonightCardTalliesSeveralRaces() {
        val annBo = matchup(solo("Ann"), solo("Bo"), winners = listOf(1, 1, 2, 2), races = listOf(Race(2, 0), Race(2, 25 * minute)))
        val annCy = matchup(solo("Ann"), solo("Cy"), winners = listOf(1, 1), races = listOf(Race(2, 0)), from = 5 * minute)
        val session = currentSession(listOf(annBo, annCy), now = 50 * minute)!!
        assertEquals("3 races · Ann 2, Bo 1", session.raceLine())
        assertTrue(session.spokenSummary(java.time.ZoneOffset.UTC).contains("3 races: Ann won 2, Bo won 1. "))
    }

    @Test fun tonightCardIgnoresRacesFromAnEarlierSessionOrStillGoing() {
        val earlier = matchup(solo("Ann"), solo("Bo"), winners = listOf(1, 1), races = listOf(Race(2, 0)))
        // Four hours later a new session starts with a race still under way.
        val later = earlier.copy(
            history = (earlier.history + GameResult(260 * minute, 2)).toMutableList(),
            races = earlier.races + Race(5, 250 * minute)
        )
        val session = currentSession(listOf(later), now = 270 * minute)!!
        assertEquals(1, session.games)
        assertNull(session.raceLine())
    }
}
