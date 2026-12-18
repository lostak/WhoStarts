package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Game night: the night's standings, its tables and who's up next, ending it
 * (by hand or by itself), the recap it leaves on the home screen, the badges it
 * settles, its share text and how it's saved. Every number here is worked out
 * by hand from the games in each test. Synthetic names only (public repo).
 */
class GameNightTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val hour = 60 * 60 * 1000L
    private val minute = 60 * 1000L

    /** [day] Dec 2026 (18th is a Friday) at [h]:[m] UTC. */
    private fun at(h: Int, m: Int = 0, day: Int = 18) =
        LocalDateTime.of(2026, 12, day, h, m).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun solo(name: String) = Team(players = listOf(name))

    private fun matchup(id: String, vararg teams: Team, games: List<Pair<Long, Int>> = emptyList(), archived: Boolean = false, races: List<Race> = emptyList()) =
        Matchup(
            id = id,
            teams = teams.toList(),
            history = games.map { GameResult(it.first, it.second) }.toMutableList(),
            archived = archived,
            races = races
        )

    private fun night(vararg players: String, start: Long = at(19), end: Long? = null) =
        GameNight(id = "n1", startedAt = start, players = players.toList(), endedAt = end)

    /**
     * Friday night from 19:00 with Ann, Bo and Cy on the list:
     * Ann vs Bo: 19:10 Ann, 19:20 Ann, 19:30 Bo, 20:10 Ann (Ann 3–1).
     * Bo vs Cy: 19:40 Cy, 19:50 Bo (1–1).
     * Plus an Ann vs Bo game the afternoon before (17th, 15:00, Bo) that isn't tonight's.
     */
    private fun friday(): List<Matchup> = listOf(
        matchup(
            "ab", solo("Ann"), solo("Bo"),
            games = listOf(at(15, day = 17) to 2, at(19, 10) to 1, at(19, 20) to 1, at(19, 30) to 2, at(20, 10) to 1)
        ),
        matchup("bc", solo("Bo"), solo("Cy"), games = listOf(at(19, 40) to 2, at(19, 50) to 1))
    )

    // ---- Starting a night ----

    @Test fun aNightNeedsTwoDifferentPlayersAndTidiesTheList() {
        assertNull(newGameNight(listOf("Ann"), at(19)))
        assertNull(newGameNight(listOf("Ann", " ann ", "ANN"), at(19)))
        val n = newGameNight(listOf("  Ann ", "Bo", "bo", "", "Cy  Dee"), at(19), id = "x")!!
        assertEquals(listOf("Ann", "Bo", "Cy Dee"), n.players)
        assertTrue(n.isOn)
        assertEquals(at(19), n.startedAt)
    }

    @Test fun theNightOnIsTheOneNotEnded() {
        val old = GameNight("a", at(19, day = 11), listOf("Ann", "Bo"), at(23, day = 11))
        val on = GameNight("b", at(19), listOf("Ann", "Bo"))
        assertEquals(on, listOf(old, on).onNow())
        assertNull(listOf(old).onNow())
        assertEquals(old, listOf(old, on).lastEnded())
    }

    // ---- Standings ----

    @Test fun standingsCountOnlyTonightsGamesBestFirstWithTheUnplayedLast() {
        val n = night("Ann", "Bo", "Cy", "Dee")
        val s = n.session(friday(), now = at(20, 30))
        assertEquals(6, s.games) // the afternoon game before isn't tonight's
        val rows = n.standings(s)
        assertEquals(listOf("Ann", "Bo", "Cy", "Dee"), rows.map { it.name })
        // Ann 3–1 (75%), Bo 2–4 (3 Ann games + 2 Cy games: wins 19:30 & 19:50), Cy 1–1.
        val ann = rows[0]
        assertEquals(3, ann.wins); assertEquals(1, ann.losses); assertEquals(75, ann.winPercent); assertEquals(1, ann.rank)
        val bo = rows[1]
        assertEquals(2, bo.wins); assertEquals(4, bo.losses); assertEquals(33, bo.winPercent); assertEquals(2, bo.rank)
        val cy = rows[2]
        assertEquals(1, cy.wins); assertEquals(1, cy.losses); assertEquals(3, cy.rank)
        val dee = rows[3]
        assertEquals(0, dee.games); assertNull(dee.rank); assertEquals("Not played yet", dee.detailLine())
    }

    @Test fun theCurrentRunHopsBetweenTablesInTheOrderPlayed() {
        // Ann wins at 19:10 and 19:20 (vs Bo), loses 19:30, then wins 20:10, 20:20 (vs Cy), 20:30 (vs Bo).
        val m = listOf(
            matchup("ab", solo("Ann"), solo("Bo"), games = listOf(at(19, 10) to 1, at(19, 20) to 1, at(19, 30) to 2, at(20, 30) to 1)),
            matchup("ac", solo("Ann"), solo("Cy"), games = listOf(at(20, 10) to 1, at(20, 20) to 1))
        )
        val n = night("Ann", "Bo", "Cy")
        val rows = n.standings(n.session(m, at(21)))
        val ann = rows.first { it.name == "Ann" }
        assertEquals(3, ann.run)
        assertEquals("3 in a row", ann.detailLine())
        // Bo's last game was a loss: no run.
        assertEquals(0, rows.first { it.name == "Bo" }.run)
    }

    @Test fun playersLevelOnEverythingShareAPlace() {
        val m = listOf(
            matchup("ab", solo("Ann"), solo("Bo"), games = listOf(at(19, 10) to 1, at(19, 20) to 2)),
            matchup("cd", solo("Cy"), solo("Dee"), games = listOf(at(19, 15) to 1))
        )
        val n = night("Ann", "Bo", "Cy", "Dee")
        val rows = n.standings(n.session(m, at(20)))
        // Cy 1–0 (100%) first; Ann and Bo 1–1 share 2nd; Dee 0–1 is 4th.
        assertEquals(listOf("Cy", "Ann", "Bo", "Dee"), rows.map { it.name })
        assertEquals(listOf(1, 2, 2, 4), rows.map { it.rank })
    }

    @Test fun someoneWhoPlaysWithoutBeingOnTheListJoinsAsAGuest() {
        val m = listOf(matchup("ae", solo("Ann"), solo("Eve"), games = listOf(at(19, 10) to 2)))
        val n = night("Ann", "Bo")
        val rows = n.standings(n.session(m, at(20)))
        val eve = rows.first { it.name == "Eve" }
        assertTrue(eve.guest)
        assertEquals("Joined tonight", eve.detailLine())
        assertFalse(rows.first { it.name == "Ann" }.guest)
        assertEquals("Bo", rows.last().name)
    }

    @Test fun namesAreSpeltAsOnTheNightsList() {
        val m = listOf(matchup("ab", solo("ann"), solo("BO"), games = listOf(at(19, 10) to 1)))
        val n = night("Ann", "Bo")
        assertEquals(listOf("Ann", "Bo"), n.standings(n.session(m, at(20))).map { it.name })
    }

    @Test fun spokenRowsReadTheRecordInFull() {
        val n = night("Ann", "Bo", "Cy", "Dee")
        val rows = n.standings(n.session(friday(), at(20, 30)))
        assertEquals("1st, Ann: 3 wins, 1 loss, 75 percent. 4 games.", rows[0].spoken())
        assertEquals("Dee: not played yet.", rows[3].spoken())
    }

    // ---- The leader banner ----

    @Test fun theBannerNamesTheMvpSoFarOnceThereAreThreeGames() {
        val n = night("Ann", "Bo", "Cy")
        val recap = n.session(friday(), at(20, 30)).recap()
        assertEquals("Ann" to "3–1 · 75%", recap.liveLeader())
        val early = n.session(friday(), at(19, 15)).recap() // one game in
        assertEquals("Ann leads with 1 win", early.liveLeader().first)
        val none = night("Ann", "Bo", start = at(21)).session(friday(), at(21, 5)).recap()
        assertEquals("No games yet" to null, none.liveLeader())
    }

    // ---- Tables ----

    @Test fun tablesArePlayedTonightFirstThenTheNightsOtherMatchups() {
        val m = friday() + listOf(
            matchup("ac", solo("Ann"), solo("Cy"), games = listOf(at(12, day = 1) to 1)),
            matchup("ae", solo("Ann"), solo("Eve")), // Eve isn't on the list
            matchup("cx", solo("Cy"), solo("Ann"), archived = true), // archived and not played tonight
            matchup("bc-old", solo("Bo"), solo("Cy"), games = listOf(at(12, day = 2) to 1))
        )
        val n = night("Ann", "Bo", "Cy")
        val tables = n.tables(m, at(20, 30))
        // ab last played 20:10, bc 19:50; then bc-old (2 Dec) and ac (1 Dec).
        assertEquals(listOf("ab", "bc", "bc-old", "ac"), tables.map { it.matchup.id })
        assertEquals(listOf(3, 1), tables[0].scores)
        assertEquals("3–1 tonight", tables[0].tonightLabel())
        assertEquals(listOf(1, 1), tables[1].scores)
        assertNull(tables[2].tonightLabel())
    }

    @Test fun aTablesLineHasTonightsScoreTheRaceAndWhoBreaks() {
        val n = night("Ann", "Bo", "Cy")
        val withRace = friday().map { if (it.id == "ab") it.copy(races = listOf(Race(target = 5, startedAt = at(19)))) else it }
        val ab = n.tables(withRace, at(20, 30)).first { it.matchup.id == "ab" }
        // Ann won 3 of the 4 since 19:00 (the race's games too) and won the last, so she breaks.
        assertEquals("3–1 tonight · Race to 5 · 3–1 · Ann breaks", ab.detailLine())
        // Nobody's played a new pairing: nobody knows who breaks yet.
        val fresh = NightTable(matchup("new", solo("Ann"), solo("Cy")), listOf(0, 0))
        assertEquals("Not played tonight", fresh.detailLine())
    }

    @Test fun anArchivedMatchupPlayedTonightStillShows() {
        val m = listOf(matchup("ab", solo("Ann"), solo("Bo"), games = listOf(at(19, 10) to 1), archived = true))
        assertEquals(listOf("ab"), night("Ann", "Bo").tables(m, at(20)).map { it.matchup.id })
    }

    // ---- Up next ----

    @Test fun upNextPicksTheTwoWhoHavePlayedLeast() {
        val n = night("Ann", "Bo", "Cy", "Dee")
        // Ann 4 games, Bo 6, Cy 2, Dee 0: Cy and Dee.
        assertEquals("Cy" to "Dee", n.nextUp(n.session(friday(), at(20, 30))))
    }

    @Test fun upNextBreaksTiesByWhoHasMetLeastThenWhoWaitedLongest() {
        // Everyone on 2 games. Ann–Bo met twice and Cy–Dee met twice; the other four pairs never.
        val m = listOf(
            matchup("ab", solo("Ann"), solo("Bo"), games = listOf(at(19, 10) to 1, at(19, 20) to 2)),
            matchup("cd", solo("Cy"), solo("Dee"), games = listOf(at(19, 30) to 1, at(19, 40) to 2))
        )
        val n = night("Ann", "Bo", "Cy", "Dee")
        val pick = n.nextUp(n.session(m, at(20)))!!
        // Of Ann–Cy, Ann–Dee, Bo–Cy and Bo–Dee, the later of each pair's last games is 19:40 (Cy's
        // or Dee's), so they're level on waiting too and the list order decides.
        assertEquals("Ann" to "Cy", pick)
    }

    @Test fun upNextNeedsThreePlayers() {
        val n = night("Ann", "Bo")
        assertNull(n.nextUp(n.session(friday(), at(20))))
    }

    @Test fun beforeAnyGamesUpNextIsTheFirstTwoPicked() {
        val n = night("Cy", "Ann", "Bo", start = at(21))
        assertEquals("Cy" to "Ann", n.nextUp(n.session(friday(), at(21))))
    }

    // ---- Pairings ----

    @Test fun aPairingUsesTheirOneOnOneMatchupBroughtBackFromTheArchive() {
        val m = listOf(
            matchup("old", solo("Ann"), solo("Cy"), games = listOf(at(12, day = 1) to 1), archived = true),
            matchup("doubles", Team(players = listOf("Ann", "Bo")), solo("Cy"))
        )
        val p = pairingMatchup(m, "cy", "ANN")!!
        assertEquals("old", p.id)
        assertFalse(p.archived)
        val fresh = pairingMatchup(m, "Bo", "Dee", newId = { "new" })!!
        assertEquals("new", fresh.id)
        assertEquals(listOf("Bo", "Dee"), fresh.teams.map { it.players.single() })
        assertNull(pairingMatchup(m, "Ann", " ann"))
    }

    // ---- Ending a night ----

    @Test fun aForgottenNightEndsByItselfAtItsLastGame() {
        val n = night("Ann", "Bo", "Cy")
        val m = friday() // last game 20:10
        assertTrue(n.autoEnded(m, at(20, 10) + 6 * hour).isOn)
        val ended = n.autoEnded(m, at(20, 10) + 6 * hour + 1)
        assertEquals(at(20, 10), ended.endedAt)
        // Nobody played: it ends at its start.
        val empty = night("Ann", "Bo", start = at(21))
        assertEquals(at(21), empty.autoEnded(m, at(21) + 6 * hour + 1).endedAt)
    }

    @Test fun anEndedNightsRecapShowsStraightAwayWithItsMvp() {
        val ended = night("Ann", "Bo", "Cy", end = at(20, 30))
        val recap = homeRecap(friday(), listOf(ended), now = at(20, 31))!!
        assertTrue(recap.gameNight)
        assertEquals(6, recap.session.games)
        assertEquals("Ann", recap.mvpName())
        assertEquals("3–1 · 75%", recap.mvpStat())
        assertEquals(at(19), recap.session.start)
        assertEquals("1 hr 30 min", recap.session.durationLabel())
        // The automatic recap wouldn't show yet (the Tonight card would still be up).
        assertNull(nightRecap(friday(), at(20, 31)))
    }

    @Test fun noRecapWhileANightIsOn() {
        assertNull(homeRecap(friday(), listOf(night("Ann", "Bo")), now = at(10, day = 19)))
    }

    @Test fun aGameAfterTheEndOrTheCrossPutsTheRecapAway() {
        val ended = night("Ann", "Bo", "Cy", end = at(20, 30))
        val later = friday().map { if (it.id == "bc") it.copy(history = (it.history + GameResult(at(21), 1)).toMutableList()) else it }
        assertNull(homeRecap(later, listOf(ended), now = at(21, 1)))
        assertNull(homeRecap(friday(), listOf(ended), now = at(20, 31), dismissedStart = at(19)))
    }

    @Test fun theNightsRecapLasts36HoursAndTheAutomaticOneNeverRepeatsIt() {
        val ended = night("Ann", "Bo", "Cy", end = at(20, 30))
        assertNotNull(homeRecap(friday(), listOf(ended), now = at(20, 30) + 36 * hour))
        // After that, the automatic recap of the same games doesn't come back.
        assertNull(homeRecap(friday(), listOf(ended), now = at(20, 30) + 36 * hour + 1))
        // And once closed, the automatic one (6 hours later) stays away too.
        assertNull(homeRecap(friday(), listOf(ended), now = at(20, 10) + 7 * hour, dismissedStart = at(19)))
    }

    @Test fun aNightWithNoGamesLeavesTheAutomaticRecapAlone() {
        val empty = night("Ann", "Bo", start = at(22), end = at(22, 30))
        // Friday's games (19:10–20:10) are before it, 7 hours on: the usual recap.
        val r = homeRecap(friday(), listOf(empty), now = at(20, 10) + 7 * hour)!!
        assertFalse(r.gameNight)
        assertEquals("Ann", r.mvpName())
    }

    @Test fun aLaterEmptyNightDoesntBringBackTheAutomaticRecapOfAnEarlierOne() {
        val played = night("Ann", "Bo", "Cy", end = at(20, 30))
        val empty = GameNight("n2", at(21), listOf("Ann", "Bo"), at(21, 30))
        // 7 hours after the last game: the first night's recap was closed, the second had no games.
        assertNull(homeRecap(friday(), listOf(played, empty), now = at(20, 10) + 7 * hour, dismissedStart = at(19)))
        // Without the game nights, that's exactly when the automatic recap would show.
        assertNotNull(homeRecap(friday(), emptyList(), now = at(20, 10) + 7 * hour))
    }

    @Test fun theTonightCardMakesWayForTheNight() {
        val s = currentSession(friday(), at(20, 30))
        assertTrue(tonightCardShows(s, emptyList()))
        assertFalse(tonightCardShows(s, listOf(night("Ann", "Bo"))))
        assertFalse(tonightCardShows(s, listOf(night("Ann", "Bo", end = at(20, 20)))))
        assertFalse(tonightCardShows(null, emptyList()))
        // A night that ended before tonight's games began doesn't hide them.
        val earlier = GameNight("old", at(12), listOf("Ann", "Bo"), at(13))
        assertTrue(tonightCardShows(s, listOf(earlier)))
    }

    // ---- Badges ----

    @Test fun endingTheNightAwardsItsMvpBadgeWithoutWaiting() {
        val m = friday()
        val now = at(20, 31)
        fun mvpAt(book: BadgeBook, who: String) = book.of(who).statuses.first { it.badge == Badge.NIGHT_MVP }.earnedAt
        // Without a game night, MVP waits until 3 hours after the last game.
        assertNull(mvpAt(badgeBook(m, emptyList(), now, utc), "Ann"))
        val ended = night("Ann", "Bo", "Cy", end = at(20, 30))
        val book = badgeBook(m, emptyList(), now, utc, gameNights = listOf(ended))
        assertEquals(at(20, 30), mvpAt(book, "Ann"))
        assertTrue(book.nightLine(at(19), at(20, 30))!!.contains("Ann: MVP"))
        // A game after the night ended doesn't take it back: the night is over.
        val later = m.map { if (it.id == "bc") it.copy(history = (it.history + GameResult(at(20, 40), 1)).toMutableList()) else it }
        assertEquals(at(20, 30), mvpAt(badgeBook(later, emptyList(), at(20, 41), utc, gameNights = listOf(ended)), "Ann"))
        // A night still on doesn't settle anything.
        assertNull(mvpAt(badgeBook(m, emptyList(), now, utc, gameNights = listOf(night("Ann", "Bo"))), "Ann"))
    }

    @Test fun theGameNightsMvpIsTheMvpEverywhereEvenWhenItStartedPartWayThroughTheEvening() {
        // Cy beat Dee three times before the night began (18:00–18:20), then the Friday games:
        // the whole evening's MVP would be Cy (4–1), but the game night's (19:00–20:30) is Ann (3–1).
        val m = friday() + matchup("cd", solo("Cy"), solo("Dee"), games = listOf(at(18) to 1, at(18, 10) to 1, at(18, 20) to 1))
        assertEquals("Cy", allSessions(m).last().recap().mvpName())
        val ended = night("Ann", "Bo", "Cy", end = at(20, 30))
        val nights = playedNights(m, listOf(ended))
        // The afternoon before, Cy's three games before the night, and the game night itself.
        assertEquals(listOf(1, 3, 6), nights.map { it.session.games })
        assertEquals(listOf(false, false, true), nights.map { it.gameNight })
        assertEquals("Ann", nights.last().session.recap().mvpName())
        // The recap, the badges and the player card's MVP count all agree on Ann.
        assertEquals("Ann", homeRecap(m, listOf(ended), at(20, 31))!!.mvpName())
        val book = badgeBook(m, emptyList(), at(20, 31), utc, gameNights = listOf(ended))
        assertTrue(book.nightLine(at(19), at(20, 30))!!.contains("Ann: MVP"))
        assertNull(book.of("Cy").statuses.first { it.badge == Badge.NIGHT_MVP }.earnedAt)
        assertEquals(1 to 1, mvpNights(m, "Ann", at(20, 31), listOf(ended)))
        assertEquals(0 to 1, mvpNights(m, "Bo", at(20, 31), listOf(ended)))
        // Three hours on, Cy's three early games are a finished night of their own, which Cy won.
        assertEquals(1 to 2, mvpNights(m, "Cy", at(23, 30), listOf(ended)))
    }

    @Test fun aNightStartedToCountTonightNeverOverlapsOneAlreadyEnded() {
        // Checked in the ViewModel; here, that played nights never count a game twice.
        val a = GameNight("a", at(19), listOf("Ann", "Bo"), at(19, 25))
        val b = GameNight("b", at(19, 25), listOf("Ann", "Bo", "Cy"), at(20, 30))
        val nights = playedNights(friday(), listOf(a, b))
        assertEquals(friday().sumOf { m -> m.history.count { it.timestamp >= at(19) } } + 1, nights.sumOf { it.session.games })
    }

    // ---- Share ----

    @Test fun theRecapSharesAsAGameNight() {
        val ended = night("Ann", "Bo", "Cy", end = at(20, 30))
        val recap = homeRecap(friday(), listOf(ended), now = at(20, 31))!!
        assertEquals(
            """
            WhoStarts · Game night · Earlier tonight · 6 games · 1 hr 30 min
            MVP: Ann · 3–1 · 75%
            New badges: Ann: MVP

            1. Ann · 3–1 · 75%
            2. Bo · 2–4 · 33%
            3. Cy · 1–1 · 50%
            """.trimIndent(),
            recap.shareText(at(20, 31), utc, "Ann: MVP")
        )
        assertTrue(recap.spokenSummary(at(20, 31), utc).startsWith("Earlier tonight's game night: 6 games over 1 hr 30 min. MVP: Ann, 3 wins, 1 loss."))
    }

    @Test fun theNightSoFarSharesWithWhoHasntPlayed() {
        val n = night("Ann", "Bo", "Cy", "Dee")
        val s = n.session(friday(), at(20, 30))
        assertEquals(
            """
            WhoStarts · Game night · 6 games · 1 hr 30 min
            MVP so far: Ann · 3–1 · 75%

            1. Ann · 3–1 · 75%
            2. Bo · 2–4 · 33%
            3. Cy · 1–1 · 50%
            Not played yet: Dee
            """.trimIndent(),
            n.liveShareText(s.recap(), n.standings(s))
        )
    }

    // ---- Past nights, renames, starting candidates ----

    @Test fun pastNightsAreNewestFirstAndSkipEmptyOnes() {
        val a = GameNight("a", at(19), listOf("Ann", "Bo", "Cy"), at(20, 30))
        val b = GameNight("b", at(22), listOf("Ann", "Bo"), at(23)) // no games
        val c = GameNight("c", at(19, day = 19), listOf("Ann", "Bo"), null) // still on
        val past = pastGameNights(listOf(a, b, c), friday())
        assertEquals(listOf("a"), past.map { it.first.id })
        assertEquals("Ann", past[0].second.mvpName())
    }

    @Test fun renamingAPlayerFollowsIntoTheNightsList() {
        val nights = listOf(night("Dave", "Bo"), GameNight("x", at(1), listOf("Cy", "Bo"), at(2)))
        val renamed = nights.withPlayerRenamed("dave", "David")
        assertEquals(listOf("David", "Bo"), renamed[0].players)
        assertEquals(nights[1], renamed[1])
        // Merging into someone already on the list leaves them once.
        assertEquals(listOf("Bo"), listOf(night("Dave", "Bo", "Cy")).withPlayerRenamed("Cy", "bo")[0].players.filter { playerKey(it) == "bo" })
    }

    @Test fun candidatesAreMostRecentlyPlayedFirst() {
        val m = listOf(
            matchup("ab", solo("Ann"), solo("Bo"), games = listOf(at(10, day = 1) to 1)),
            matchup("cd", solo("Cy"), solo("Dee"), games = listOf(at(10, day = 5) to 1)),
            matchup("ae", solo("ann"), solo("Eve"))
        )
        assertEquals(listOf("Cy", "Dee", "Ann", "Bo", "Eve"), nightCandidates(m))
    }

    // ---- Saving ----

    @Test fun nightsSurviveSavingExactly() {
        val nights = listOf(
            GameNight("a", at(19, day = 11), listOf("Ann", "Bo"), at(23, day = 11)),
            GameNight("b", at(19), listOf("Ann", "Bo", "Cy"), null)
        )
        assertEquals(nights, decodeGameNights(encodeGameNights(nights)))
    }

    @Test fun badSavedNightsAreSkippedNotFatal() {
        val json = """
            [{"id":"ok","startedAt":100,"players":["Ann","Bo"],"endedAt":200},
             {"id":"","startedAt":1,"players":["Ann","Bo"]},
             {"id":"solo","startedAt":1,"players":["Ann","ann"]},
             {"id":"backwards","startedAt":500,"players":["Ann","Bo"],"endedAt":400},
             {"id":"ok","startedAt":300,"players":["Cy","Dee"]},
             "junk",
             {"id":"open1","startedAt":1000,"players":["Ann","Bo"]},
             {"id":"open2","startedAt":2000,"players":["Ann","Bo"]}]
        """.trimIndent()
        val nights = decodeGameNights(json)
        assertEquals(listOf("ok", "open1", "open2"), nights.map { it.id })
        // Only the latest can still be on: the earlier open one ends where the next began.
        assertEquals(2000L, nights[1].endedAt)
        assertNull(nights[2].endedAt)
        assertEquals(emptyList<GameNight>(), decodeGameNights("not json"))
        assertEquals(emptyList<GameNight>(), decodeGameNights(null))
    }

    @Test fun onlyTheNewestNightsAreKept() {
        val many = (1..GAME_NIGHTS_KEPT + 5).map { GameNight("n$it", it * hour, listOf("Ann", "Bo"), it * hour + minute) }
        val kept = decodeGameNights(encodeGameNights(many))
        assertEquals(GAME_NIGHTS_KEPT, kept.size)
        assertEquals("n6", kept.first().id)
    }

    @Test fun mergingABackupAddsOnlyTheNightsThisPhoneDoesntHave() {
        val here = listOf(GameNight("a", at(19, day = 11), listOf("Ann", "Bo"), at(23, day = 11)))
        val incoming = listOf(
            GameNight("a", at(19, day = 11), listOf("Ann", "Bo", "Cy"), at(22, day = 11)), // same night, other phone
            GameNight("b", at(19, day = 4), listOf("Cy", "Dee"), at(21, day = 4)),
            GameNight("c", at(19), listOf("Ann", "Cy"), null)
        )
        val merged = mergeGameNights(here, incoming)
        assertEquals(listOf("b", "a", "c"), merged.map { it.id })
        assertEquals(here[0], merged[1]) // this phone's version kept
        assertTrue(merged[2].isOn)
        // Merging the same file twice adds nothing more.
        assertEquals(merged, mergeGameNights(merged, incoming))
        // Two nights left on: only the later stays on.
        val twoOn = mergeGameNights(listOf(GameNight("x", at(18), listOf("Ann", "Bo"))), listOf(GameNight("y", at(20), listOf("Ann", "Bo"))))
        assertEquals(at(20), twoOn[0].endedAt)
        assertTrue(twoOn[1].isOn)
    }
}
