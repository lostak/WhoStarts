package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Plain JVM tests for the night's recap card, its MVP, and the "MVP of the night" highlight. */
class RecapTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val hour = 60 * 60 * 1000L
    private val minute = 60 * 1000L

    /** [day] Dec 2026 (12th is a Saturday) at [h]:[m] UTC, in epoch millis. */
    private fun at(h: Int, m: Int = 0, day: Int = 12) =
        LocalDateTime.of(2026, 12, day, h, m).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun solo(name: String) = Team(players = listOf(name))
    private fun pair(a: String, b: String) = Team(players = listOf(a, b))

    private fun matchup(vararg teams: Team, games: List<Pair<Long, Int>>, races: List<Race> = emptyList()) =
        Matchup(
            teams = teams.toList(),
            history = games.map { GameResult(it.first, it.second) }.toMutableList(),
            races = races
        )

    /** Ann vs Bo on Saturday night: 20:00 to 23:30, Ann wins 5 of 7 with a 4-game run. */
    private fun saturday() = matchup(
        solo("Ann"), solo("Bo"),
        games = listOf(
            at(20) to 2, at(20, 30) to 1, at(21) to 1, at(21, 30) to 1,
            at(22) to 1, at(23) to 2, at(23, 30) to 1
        )
    )

    @Test fun noRecapWhileTheTonightCardIsUp() {
        val m = listOf(saturday())
        assertNotNull(currentSession(m, now = at(23, 30) + 6 * hour))
        assertNull(nightRecap(m, now = at(23, 30) + 6 * hour))
    }

    @Test fun theRecapTakesOverWhenTheTonightCardGoesAndLasts36Hours() {
        val m = listOf(saturday())
        val justAfter = at(23, 30) + 6 * hour + 1
        assertNull(currentSession(m, now = justAfter))
        assertNotNull(nightRecap(m, now = justAfter))
        assertNotNull(nightRecap(m, now = at(23, 30) + 36 * hour))
        assertNull(nightRecap(m, now = at(23, 30) + 36 * hour + 1))
    }

    @Test fun shortSessionsGetNoRecap() {
        val m = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20) to 1, at(20, 30) to 2))
        assertNull(nightRecap(listOf(m), now = at(10, day = 13)))
    }

    @Test fun closingTheRecapHidesItForThatSessionOnly() {
        val m = listOf(saturday())
        val sunday = at(10, day = 13)
        assertNull(nightRecap(m, now = sunday, dismissedStart = at(20)))
        assertNotNull(nightRecap(m, now = sunday, dismissedStart = at(19)))
    }

    @Test fun theRecapCoversOnlyTheLatestSession() {
        val older = matchup(solo("Ann"), solo("Cy"), games = listOf(at(19, day = 10) to 2, at(20, day = 10) to 2, at(21, day = 10) to 2))
        val r = nightRecap(listOf(older, saturday()), now = at(10, day = 13))!!
        assertEquals(at(20), r.session.start)
        assertEquals(7, r.session.games)
        assertEquals(listOf("Ann", "Bo"), r.session.standings.map { it.name })
    }

    @Test fun mvpHasTheMostWinsAndTheBestRun() {
        val r = nightRecap(listOf(saturday()), now = at(10, day = 13))!!
        assertEquals("Ann", r.mvpName())
        assertEquals("5–2 · 71%", r.mvpStat())
        assertNull(r.noMvpLine())
        assertEquals(4, r.bestRun)
        assertEquals("Ann · 4 in a row", r.bestRunLine())
    }

    @Test fun winRateBreaksATieOnWins() {
        // Ann 3–1 over Bo; Cy 3–3 against Di. Ann's rate is better.
        val annBo = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20) to 1, at(20, 10) to 1, at(20, 20) to 2, at(20, 30) to 1))
        val cyDi = matchup(solo("Cy"), solo("Di"), games = (0 until 6).map { at(21, it * 5) to (if (it % 2 == 0) 1 else 2) })
        val r = allSessions(listOf(annBo, cyDi)).single().recap()
        assertEquals("Ann", r.mvpName())
    }

    @Test fun racesWonBreakATieOnRecord() {
        // Both 3–2 overall, but Bo took the race to 2 against Cy.
        val annDi = matchup(solo("Ann"), solo("Di"), games = listOf(at(20) to 1, at(20, 5) to 1, at(20, 10) to 1, at(20, 15) to 2, at(20, 20) to 2))
        val boCy = matchup(
            solo("Bo"), solo("Cy"),
            games = listOf(at(21) to 1, at(21, 5) to 1, at(21, 10) to 2, at(21, 15) to 2, at(21, 20) to 1),
            races = listOf(Race(target = 2, startedAt = at(20, 59)))
        )
        val r = allSessions(listOf(annDi, boCy)).single().recap()
        assertEquals("Bo", r.mvpName())
        assertEquals("3–2 · 60% · won the race", r.mvpStat())
    }

    @Test fun doublesPartnersShareTheMvp() {
        val m = matchup(pair("Ann", "Cy"), pair("Bo", "Di"), games = listOf(at(20) to 1, at(20, 10) to 1, at(20, 20) to 2))
        val r = allSessions(listOf(m)).single().recap()
        assertEquals("Ann and Cy", r.mvpName())
        assertEquals("2–1 · 67%", r.mvpStat())
    }

    @Test fun opponentsLevelOnEverythingMeansAllSquare() {
        val m = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20) to 1, at(20, 10) to 2, at(20, 20) to 1, at(20, 30) to 2))
        val r = allSessions(listOf(m)).single().recap()
        assertNull(r.mvpName())
        assertNull(r.mvpStat())
        assertEquals("All square · Ann and Bo on 2 wins each", r.noMvpLine())
        assertNull(r.bestRunLine())
    }

    @Test fun manyLevelPlayersAreCounted() {
        val ab = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20) to 1, at(20, 10) to 2))
        val cd = matchup(solo("Cy"), solo("Di"), games = listOf(at(20, 20) to 1, at(20, 30) to 2))
        val r = allSessions(listOf(ab, cd)).single().recap()
        assertEquals("4 players tied on 1 win", r.noMvpLine())
    }

    @Test fun aRunThroughSeveralMatchupsCountsInTimeOrder() {
        // Bo beats Ann twice, then Cy twice: 4 in a row across two tables.
        val annBo = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20) to 2, at(20, 30) to 2, at(22) to 1))
        val boCy = matchup(solo("Bo"), solo("Cy"), games = listOf(at(21) to 1, at(21, 30) to 1))
        val r = allSessions(listOf(annBo, boCy)).single().recap()
        assertEquals(4, r.bestRun)
        assertEquals(listOf("Bo"), r.runners)
    }

    @Test fun sessionsSplitOnLongBreaksAndKeepTheirOwnGames() {
        val m = matchup(
            solo("Ann"), solo("Bo"),
            games = listOf(at(20, day = 10) to 1, at(21, day = 10) to 1, at(20) to 2, at(22) to 2, at(23, 59) to 2)
        )
        val sessions = allSessions(listOf(m))
        assertEquals(listOf(2, 3), sessions.map { it.games })
        assertEquals(listOf("Ann 2–0", "Bo 0–2"), sessions[0].standings.map { it.sessionChip() })
        assertEquals(listOf("Bo 3–0", "Ann 0–3"), sessions[1].standings.map { it.sessionChip() })
        assertTrue(allSessions(emptyList()).isEmpty())
    }

    @Test fun latestSessionMatchesTheLastOfAllSessions() {
        val older = matchup(solo("Ann"), solo("Cy"), games = listOf(at(19, day = 10) to 2, at(20, day = 10) to 2))
        val all = listOf(older, saturday())
        assertEquals(allSessions(all).last(), latestSession(all))
        assertNull(latestSession(emptyList()))
    }

    @Test fun titlesSayWhenItWas() {
        val night = allSessions(listOf(saturday())).single()
        assertEquals("Last night", night.recapTitle(now = at(10, day = 13), zone = utc))
        assertEquals("Saturday night", night.recapTitle(now = at(9, day = 14), zone = utc))

        // A session that starts after midnight belongs to the night before.
        val late = matchup(solo("Ann"), solo("Bo"), games = listOf(at(1, day = 13) to 1, at(1, 30, day = 13) to 1, at(2, day = 13) to 2))
        assertEquals("Last night", allSessions(listOf(late)).single().recapTitle(now = at(12, day = 13), zone = utc))

        val afternoon = matchup(solo("Ann"), solo("Bo"), games = listOf(at(13) to 1, at(14) to 1, at(15) to 2))
        val s = allSessions(listOf(afternoon)).single()
        assertEquals("Earlier today", s.recapTitle(now = at(22), zone = utc))
        assertEquals("Yesterday", s.recapTitle(now = at(9, day = 13), zone = utc))
        assertEquals("Saturday", s.recapTitle(now = at(9, day = 14), zone = utc))
    }

    @Test fun anEarlyEveningSessionRecappedTheSameEveningIsEarlierTonight() {
        val m = matchup(solo("Ann"), solo("Bo"), games = listOf(at(17) to 1, at(17, 10) to 1, at(17, 20) to 2))
        assertEquals("Earlier tonight", allSessions(listOf(m)).single().recapTitle(now = at(23, 40), zone = utc))
    }

    @Test fun durationLabels() {
        fun span(minutes: Long) = Session(at(20), at(20) + minutes * minute, 3, emptyList(), emptyList())
        assertNull(span(0).durationLabel())
        assertEquals("45 min", span(45).durationLabel())
        assertEquals("2 hr", span(120).durationLabel())
        assertEquals("3 hr 30 min", span(210).durationLabel())
        assertEquals("3 games · 3 hr 30 min", span(210).gamesAndLength())
        assertEquals("3 games", span(0).gamesAndLength())
    }

    @Test fun shareTextAndSpokenSummary() {
        val r = nightRecap(listOf(saturday()), now = at(10, day = 13))!!
        assertEquals(
            listOf(
                "WhoStarts · Last night · 7 games · 3 hr 30 min",
                "MVP: Ann · 5–2 · 71%",
                "Best run: Ann · 4 in a row",
                "",
                "1. Ann · 5–2 · 71%",
                "2. Bo · 2–5 · 29%"
            ).joinToString("\n"),
            r.shareText(now = at(10, day = 13), zone = utc)
        )
        assertEquals(
            "Last night's recap: 7 games over 3 hr 30 min. MVP: Ann, 5 wins, 2 losses. " +
                "Best run: Ann, 4 in a row. Ann 5 won, 2 lost. Bo 2 won, 5 lost.",
            r.spokenSummary(now = at(10, day = 13), zone = utc)
        )
    }

    @Test fun shareTextWithoutAnMvpSaysItWasLevel() {
        val m = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20) to 1, at(20, 10) to 2, at(20, 20) to 1, at(20, 30) to 2))
        val r = nightRecap(listOf(m), now = at(10, day = 13))!!
        assertEquals("All square · Ann and Bo on 2 wins each", r.shareText(at(10, day = 13), utc).lines()[1])
        assertTrue(r.spokenSummary(at(10, day = 13), utc).contains("All square: Ann and Bo on 2 wins each."))
    }

    @Test fun mvpNightsCountFinishedNightsWithEnoughGames() {
        val m = matchup(
            solo("Ann"), solo("Bo"),
            games = listOf(
                // 10th: Ann MVP. 11th: two games only, doesn't count. 12th: Bo MVP. 14th: still going.
                at(20, day = 10) to 1, at(20, 10, day = 10) to 1, at(20, 20, day = 10) to 2,
                at(20, day = 11) to 1, at(20, 10, day = 11) to 1,
                at(20) to 2, at(20, 10) to 2, at(20, 20) to 1,
                at(20, day = 14) to 1, at(20, 10, day = 14) to 1, at(20, 20, day = 14) to 1
            )
        )
        val now = at(21, day = 14)
        assertEquals(1 to 2, mvpNights(listOf(m), "ann", now))
        assertEquals(1 to 2, mvpNights(listOf(m), "Bo", now))
        // Once the 14th can't continue, it counts.
        assertEquals(2 to 3, mvpNights(listOf(m), "Ann", at(20, 20, day = 14) + 3 * hour + 1))
        assertEquals(0 to 0, mvpNights(listOf(m), "Cy", now))

        val h = mvpHighlight(listOf(m), "Ann", now)!!
        assertEquals(HighlightKind.MVP_NIGHTS, h.kind)
        assertEquals("MVP of the night", h.title)
        assertEquals("1 of 2 nights", h.value)
        assertEquals("MVP of the night 1 time in 2 nights", h.spoken)
    }

    @Test fun noMvpTileOnASingleNightOrWithoutAnMvp() {
        assertNull(mvpHighlight(listOf(saturday()), "Ann", at(10, day = 13)))
        val level = matchup(
            solo("Ann"), solo("Bo"),
            games = listOf(at(20, day = 10) to 1, at(20, 10, day = 10) to 2, at(20, 20, day = 10) to 1, at(20, 30, day = 10) to 2) +
                listOf(at(20) to 2, at(20, 10) to 2, at(20, 20) to 1)
        )
        assertNull(mvpHighlight(listOf(level), "Ann", at(10, day = 13)))
        assertNotNull(mvpHighlight(listOf(level), "Bo", at(10, day = 13)))
    }

    @Test fun theMvpTileSitsAfterBestRun() {
        val mvp = Highlight(HighlightKind.MVP_NIGHTS, "MVP of the night", "2 of 3 nights", "")
        val run = Highlight(HighlightKind.BEST_RUN, "Best run", "4 in a row", "")
        val races = Highlight(HighlightKind.RACES, "Races won", "1 of 1", "")
        assertEquals(listOf(run, mvp, races), withMvpHighlight(listOf(run, races), mvp))
        assertEquals(listOf(mvp, races), withMvpHighlight(listOf(races), mvp))
        assertEquals(listOf(run), withMvpHighlight(listOf(run), null))
    }
}
