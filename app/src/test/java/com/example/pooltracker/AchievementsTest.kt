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
import java.util.Locale
import kotlin.random.Random

/**
 * JVM tests for achievements (Achievements.kt): each badge is earned by exactly
 * the game, race, night or tournament that should earn it, at that moment, and
 * not a game earlier; the ones still to get show the right progress; and the
 * "X won" bar, the trophy room and the share text say so word for word.
 */
class AchievementsTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val minute = 60 * 1000L
    private val hour = 60 * minute

    /** [day] Dec 2026 (12th is a Saturday) at [h]:[m] UTC, in epoch millis. */
    private fun at(h: Int, m: Int = 0, day: Int = 12) =
        LocalDateTime.of(2026, 12, day, h, m).toInstant(ZoneOffset.UTC).toEpochMilli()

    /** A week later: every night in these tests is long over. */
    private val later = at(12, day = 25)

    private fun solo(name: String) = Team(players = listOf(name))
    private fun pair(a: String, b: String) = Team(players = listOf(a, b))

    private fun matchup(vararg teams: Team, games: List<Pair<Long, Int>>, races: List<Race> = emptyList()) =
        Matchup(teams = teams.toList(), history = games.map { GameResult(it.first, it.second) }.toMutableList(), races = races)

    /** Games a minute apart from [start], each digit the winning team: "1121" = team 1, 1, 2, 1. */
    private fun series(start: Long, winners: String): List<Pair<Long, Int>> =
        winners.mapIndexed { i, c -> start + i * minute to c.digitToInt() }

    private fun book(vararg ms: Matchup, now: Long = later, tournaments: List<TournamentState> = emptyList(), zone: ZoneId = utc) =
        badgeBook(ms.toList(), tournaments, now, zone)

    private fun BadgeBook.earnedAt(player: String, badge: Badge): Long? = of(player).status(badge).earnedAt

    // ---- Wins ----

    @Test fun winsBadgesAreEarnedOnTheGameThatReachesTheCount() {
        // Ann wins games 2, 3, 5, 6, ... : her 1st win is game 2, her 10th is game 13.
        val winners = "2112112111111112"
        val games = series(at(20), winners)
        val b = book(matchup(solo("Ann"), solo("Bo"), games = games))
        val annWins = games.filter { it.second == 1 }.map { it.first }
        assertEquals(annWins[0], b.earnedAt("Ann", Badge.FIRST_WIN))
        assertEquals(annWins[9], b.earnedAt("Ann", Badge.WINS_10))
        assertNull(b.earnedAt("Ann", Badge.WINS_50))
        assertEquals(annWins.size, b.of("Ann").status(Badge.WINS_50).progress)
        assertEquals("12 of 50 wins", Badge.WINS_50.progressLabel(12))
        // Bo's first win was the very first game.
        assertEquals(games[0].first, b.earnedAt("Bo", Badge.FIRST_WIN))
        assertEquals(4, b.of("Bo").status(Badge.WINS_10).progress)
    }

    @Test fun aPlayerWithNoWinsHasNoBadgesButKeepsProgress() {
        val b = book(matchup(solo("Ann"), solo("Bo"), games = series(at(20), "11111")))
        val bo = b.of("Bo")
        assertEquals(0, bo.earnedCount)
        assertTrue(bo.earned.isEmpty())
        // Five games against Ann count towards Old rivals.
        assertEquals(5, bo.status(Badge.OLD_RIVALS).progress)
        assertEquals("Play 50 games against one person · 5 of 50 games", bo.status(Badge.OLD_RIVALS).detailLine(utc))
        assertEquals("5 of 50", bo.status(Badge.OLD_RIVALS).statusLabel(utc))
    }

    @Test fun namesMatchWhateverTheCaseAndKeepTheFirstSpelling() {
        val a = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20) to 1))
        val c = matchup(solo(" ann "), solo("Cy"), games = listOf(at(20, 5) to 1, at(20, 10) to 1))
        val b = book(a, c)
        assertEquals("Ann", b.of("ANN").name)
        // One run across both tables: 3 in a row.
        assertEquals(at(20, 10), b.earnedAt("ann", Badge.HAT_TRICK))
    }

    // ---- Runs ----

    @Test fun runsHopBetweenTablesInTimeOrderAndALossStartsAgain() {
        val ab = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20) to 1, at(20, 20) to 1, at(20, 40) to 2, at(21) to 1))
        val ac = matchup(solo("Ann"), solo("Cy"), games = listOf(at(20, 10) to 1, at(20, 50) to 1, at(21, 10) to 1))
        val b = book(ab, ac)
        // Ann: 20:00 W, 20:10 W, 20:20 W (hat trick), 20:40 L, 20:50 W, 21:00 W, 21:10 W.
        assertEquals(at(20, 20), b.earnedAt("Ann", Badge.HAT_TRICK))
        assertNull(b.earnedAt("Ann", Badge.ON_FIRE))
        assertEquals(3, b.of("Ann").status(Badge.ON_FIRE).progress)
        assertEquals("Win 5 games in a row · 3 of 5 in a row", b.of("Ann").status(Badge.ON_FIRE).detailLine(utc))
    }

    @Test fun fiveAndTenInARow() {
        val b = book(matchup(solo("Ann"), solo("Bo"), games = series(at(20), "1111111111")))
        assertEquals(at(20, 4), b.earnedAt("Ann", Badge.ON_FIRE))
        assertEquals(at(20, 9), b.earnedAt("Ann", Badge.UNSTOPPABLE))
    }

    @Test fun aSpoilerEndsAnOpponentsRunOfFiveOrMore() {
        // Bo wins five, then Ann ends it.
        val five = book(matchup(solo("Ann"), solo("Bo"), games = series(at(20), "222221")))
        assertEquals(at(20, 5), five.earnedAt("Ann", Badge.SPOILER))
        assertNull(five.earnedAt("Bo", Badge.SPOILER))
        // A run of four isn't worth it.
        val four = book(matchup(solo("Ann"), solo("Bo"), games = series(at(20), "22221")))
        assertNull(four.earnedAt("Ann", Badge.SPOILER))
    }

    @Test fun doublesPartnersSpoilARunTogether() {
        val b = book(matchup(pair("Ann", "Di"), pair("Bo", "Cy"), games = series(at(20), "2222221")))
        assertEquals(at(20, 6), b.earnedAt("Ann", Badge.SPOILER))
        assertEquals(at(20, 6), b.earnedAt("Di", Badge.SPOILER))
        assertNull(b.earnedAt("Bo", Badge.SPOILER))
    }

    @Test fun aSpoilerOnlyCountsRunsInTheSameMatchup() {
        // Bo's five wins are against Cy; Ann beating Bo next door doesn't end that run.
        val bc = matchup(solo("Bo"), solo("Cy"), games = series(at(20), "11111"))
        val ab = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20, 10) to 1))
        assertNull(book(bc, ab).earnedAt("Ann", Badge.SPOILER))
    }

    // ---- Giant killer ----

    @Test fun beatingASettledPlayerRatedAHundredHigherIsAGiantKill() {
        // Bo beats Cy 12 times (1124 by then); then newcomer Ann (1000) beats Bo.
        val bc = matchup(solo("Bo"), solo("Cy"), games = series(at(18), "111111111111"))
        val ab = matchup(solo("Ann"), solo("Bo"), games = listOf(at(19) to 1))
        val ratings = playerRatings(listOf(bc, ab))
        assertEquals(1124, ratings.trackFor("Bo").ratingBefore(at(19)))
        val b = book(bc, ab)
        assertEquals(at(19), b.earnedAt("Ann", Badge.GIANT_KILLER))
        // Cy, beaten every time, never got one; nor did Bo, who was always the favourite.
        assertNull(b.earnedAt("Bo", Badge.GIANT_KILLER))
    }

    @Test fun aProvisionalRatingIsNoGiant() {
        // After 9 games Bo is on 1103, over 100 above Ann, but still provisional.
        val bc = matchup(solo("Bo"), solo("Cy"), games = series(at(18), "111111111"))
        val ab = matchup(solo("Ann"), solo("Bo"), games = listOf(at(19) to 1))
        assertEquals(1103, playerRatings(listOf(bc, ab)).trackFor("Bo").ratingBefore(at(19)))
        assertNull(book(bc, ab).earnedAt("Ann", Badge.GIANT_KILLER))
    }

    @Test fun aGiantKillIsOneOnOneOnly() {
        val bc = matchup(solo("Bo"), solo("Cy"), games = series(at(18), "111111111111"))
        val doubles = matchup(pair("Ann", "Di"), pair("Bo", "Ed"), games = listOf(at(19) to 1))
        assertNull(book(bc, doubles).earnedAt("Ann", Badge.GIANT_KILLER))
    }

    @Test fun theBinarySearchMatchesRatingBefore() {
        val ms = listOf(matchup(solo("Bo"), solo("Cy"), games = series(at(18), "1211121112")))
        val track = playerRatings(ms).trackFor("Bo")
        for (i in -1..11) {
            val t = at(18) + i * minute
            assertEquals(track.ratingBefore(t), track.ratingAt(t))
            assertEquals(track.points.count { it.timestamp < t }, track.gamesBefore(t))
        }
    }

    // ---- Races ----

    private fun raced(winners: String, target: Int = 5, targets: List<Int> = emptyList()) = matchup(
        solo("Ann"), solo("Bo"),
        games = series(at(20), winners),
        races = listOf(Race(target, at(19, 59), targets))
    )

    @Test fun winningARaceToThreeWithoutDroppingAGameIsACleanSweep() {
        val b = book(raced("111", target = 3))
        assertEquals(at(20, 2), b.earnedAt("Ann", Badge.RACE_WIN))
        assertEquals(at(20, 2), b.earnedAt("Ann", Badge.CLEAN_SWEEP))
        assertNull(b.earnedAt("Bo", Badge.RACE_WIN))
        // A race to 2 is too short, and one dropped game spoils it.
        assertNull(book(raced("11", target = 2)).earnedAt("Ann", Badge.CLEAN_SWEEP))
        assertNull(book(raced("1211", target = 3)).earnedAt("Ann", Badge.CLEAN_SWEEP))
        assertNotNull(book(raced("11", target = 2)).earnedAt("Ann", Badge.RACE_WIN))
    }

    @Test fun winningTheDecidingGameAtHillHill() {
        val b = book(raced("121212121"))
        assertEquals(at(20, 8), b.earnedAt("Ann", Badge.HILL_HILL))
        // 5–3 wasn't hill-hill.
        assertNull(book(raced("12121211")).earnedAt("Ann", Badge.HILL_HILL))
        // A race nobody finished earns nothing.
        val open = book(raced("12121212"))
        assertNull(open.earnedAt("Ann", Badge.RACE_WIN))
        assertNull(open.earnedAt("Ann", Badge.HILL_HILL))
    }

    @Test fun aComebackIsWinningARaceFromThreeGamesDown() {
        val b = book(raced("22211111"))
        assertEquals(at(20, 7), b.earnedAt("Ann", Badge.COMEBACK))
        // Two down and back isn't enough.
        assertNull(book(raced("2211111")).earnedAt("Ann", Badge.COMEBACK))
        // Three down but Bo held on.
        assertNull(book(raced("22211122")).earnedAt("Ann", Badge.COMEBACK))
    }

    @Test fun handicapRacesCountWhatEachSideStillNeeds() {
        // Ann races to 5, Bo to 3: at 0–0 Ann is already 2 behind; one game for Bo makes it 3.
        val come = book(raced("211111", targets = listOf(5, 3)))
        assertEquals(at(20, 5), come.earnedAt("Ann", Badge.COMEBACK))
        // Ann on 4 needing 1, Bo on 2 needing 1: hill-hill against their own numbers.
        val hill = book(raced("1122111", targets = listOf(5, 3)))
        assertEquals(at(20, 6), hill.earnedAt("Ann", Badge.HILL_HILL))
        // Bo winning his race to 3 at 3–0 is a clean sweep.
        assertEquals(at(20, 2), book(raced("222", targets = listOf(5, 3))).earnedAt("Bo", Badge.CLEAN_SWEEP))
    }

    @Test fun theDeficitIsTheMostTheWinnerWasEverBehind() {
        val (_, deficit) = raced("22211111").finishedRacesWithDeficit().single()
        assertEquals(3, deficit)
        val (_, even) = raced("12121212 1".replace(" ", "")).finishedRacesWithDeficit().single()
        assertEquals(0, even)
    }

    // ---- Nights ----

    @Test fun aMarathonIsTwentyGamesInOneNight() {
        val games = (0 until 20).map { at(19) + it * 5 * minute to (it % 2 + 1) }
        val b = book(matchup(solo("Ann"), solo("Bo"), games = games))
        assertEquals(games[19].first, b.earnedAt("Ann", Badge.MARATHON))
        assertEquals(games[19].first, b.earnedAt("Bo", Badge.MARATHON))
        val nineteen = book(matchup(solo("Ann"), solo("Bo"), games = games.dropLast(1)))
        assertNull(nineteen.earnedAt("Ann", Badge.MARATHON))
        assertEquals("19 of 20 games", Badge.MARATHON.progressLabel(nineteen.of("Ann").status(Badge.MARATHON).progress))
    }

    @Test fun aRegularHasPlayedOnTenNights() {
        // One game a night on the 1st to the 10th.
        val games = (1..10).map { at(20, day = it) to 1 }
        val b = book(matchup(solo("Ann"), solo("Bo"), games = games))
        assertEquals(at(20, day = 10), b.earnedAt("Ann", Badge.REGULAR))
        assertEquals(9, book(matchup(solo("Ann"), solo("Bo"), games = games.dropLast(1))).of("Ann").status(Badge.REGULAR).progress)
    }

    @Test fun twoGamesThreeHoursApartAreOneNight() {
        // 20:00, 23:00 and 02:00: no gap over 3 hours, so one night.
        val games = listOf(at(20) to 1, at(23) to 1, at(2, day = 13) to 1)
        assertEquals(1, book(matchup(solo("Ann"), solo("Bo"), games = games)).of("Ann").status(Badge.REGULAR).progress)
    }

    @Test fun aFlawlessNightWaitsForTheNightToEnd() {
        val games = series(at(20), "11111")
        val m = matchup(solo("Ann"), solo("Bo"), games = games)
        val last = games.last().first
        assertEquals(last, book(m).earnedAt("Ann", Badge.FLAWLESS))
        // An hour on, the night could still be going.
        assertNull(book(m, now = last + hour).earnedAt("Ann", Badge.FLAWLESS))
        assertEquals(last, book(m, now = last + SESSION_GAP_MS + 1).earnedAt("Ann", Badge.FLAWLESS))
        // Four wins aren't enough, and one loss spoils it.
        assertNull(book(matchup(solo("Ann"), solo("Bo"), games = series(at(20), "1111"))).earnedAt("Ann", Badge.FLAWLESS))
        assertNull(book(matchup(solo("Ann"), solo("Bo"), games = series(at(20), "111112"))).earnedAt("Ann", Badge.FLAWLESS))
    }

    @Test fun theNightsMvpGetsTheBadgeOnceTheNightIsOver() {
        // Ann wins 5 of 7 on Saturday night (as in RecapTest).
        val sat = matchup(
            solo("Ann"), solo("Bo"),
            games = listOf(at(20) to 2, at(20, 30) to 1, at(21) to 1, at(21, 30) to 1, at(22) to 1, at(23) to 2, at(23, 30) to 1)
        )
        val b = book(sat)
        assertEquals(at(23, 30), b.earnedAt("Ann", Badge.NIGHT_MVP))
        assertNull(b.earnedAt("Bo", Badge.NIGHT_MVP))
        assertNull(book(sat, now = at(23, 45)).earnedAt("Ann", Badge.NIGHT_MVP))
        // It agrees with the player card's MVP of the night count.
        assertEquals(1, mvpNights(listOf(sat), "Ann", later).first)
    }

    @Test fun aNightOwlWinsAfterMidnightLocalTime() {
        val m = matchup(solo("Ann"), solo("Bo"), games = listOf(at(0, 30, day = 13) to 1, at(1, day = 13) to 1, at(4, day = 14) to 2))
        val b = book(m)
        assertEquals(at(0, 30, day = 13), b.earnedAt("Ann", Badge.NIGHT_OWL))
        // Bo's win at 4am is too late, and losing after midnight doesn't count.
        assertNull(b.earnedAt("Bo", Badge.NIGHT_OWL))
        // 20:30 UTC is 01:30 five hours east.
        val east = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20, 30) to 1))
        assertNull(book(east).earnedAt("Ann", Badge.NIGHT_OWL))
        assertEquals(at(20, 30), book(east, zone = ZoneOffset.ofHours(5)).earnedAt("Ann", Badge.NIGHT_OWL))
    }

    // ---- Rivals and tournaments ----

    @Test fun oldRivalsCountGamesAgainstOnePersonInEveryMatchup() {
        // 30 one-on-one and 20 doubles games against Bo: Ann gets there on the 50th.
        val singles = matchup(solo("Ann"), solo("Bo"), games = (0 until 30).map { at(12, day = 1) + it * minute to 1 })
        val doubles = matchup(pair("Ann", "Di"), pair("Bo", "Ed"), games = (0 until 20).map { at(12, day = 2) + it * minute to 2 })
        val b = book(singles, doubles)
        assertEquals(at(12, day = 2) + 19 * minute, b.earnedAt("Ann", Badge.OLD_RIVALS))
        assertEquals(at(12, day = 2) + 19 * minute, b.earnedAt("Bo", Badge.OLD_RIVALS))
        // Di has played Bo 20 times; partners aren't rivals.
        assertNull(b.earnedAt("Di", Badge.OLD_RIVALS))
        assertEquals(20, b.of("Di").status(Badge.OLD_RIVALS).progress)
    }

    private var clock = at(18, day = 5)
    private var ids = 0

    /** Start [matchId], then play its race out: [winner] takes every game. */
    private fun Tournament.play(matchups: List<Matchup>, matchId: String, winner: String): Pair<Tournament, List<Matchup>> {
        val start = startMatch(matchId, matchups, emptyMap(), ++clock) { "m${++ids}" }
        assertNotNull("$matchId should be ready", start)
        val m = start!!.matchups.first { it.id == start.matchupId }
        val race = m.currentRace()!!
        val winTeam = m.teams.indexOfFirst { it.players.any { p -> playerKey(p) == playerKey(winner) } } + 1
        var current = m
        repeat(race.targetFor(winTeam)) { current = current.withResultRecorded(winTeam, ++clock)!!.first }
        val ms = start.matchups.map { if (it.id == current.id) current else it }
        return start.tournament.synced(ms) to ms
    }

    @Test fun winningATournamentMakesAChampion() {
        // Ann has the bye; Cy beats Bo, then Cy beats Ann in the final.
        var t = Tournament(
            id = "t1", name = "Friday Cup", format = TournamentFormat.KNOCKOUT, players = listOf("Ann", "Bo", "Cy"),
            raceTo = 2, handicap = false, seeding = Seeding.RANDOM, createdAt = clock
        )
        var ms = emptyList<Matchup>()
        t.play(ms, "k1-2", "Cy").let { (nt, nm) -> t = nt; ms = nm }
        val midway = t.state()
        assertFalse(midway.isFinished)
        // A tournament still going crowns nobody.
        assertNull(badgeBook(ms, listOf(midway), later, utc).earnedAt("Cy", Badge.CHAMPION))
        t.play(ms, "k2-1", "Cy").let { (nt, nm) -> t = nt; ms = nm }
        val state = t.state()
        assertTrue(state.isFinished)
        val b = badgeBook(ms, listOf(state), later, utc)
        assertEquals(state.finishedAt, b.earnedAt("Cy", Badge.CHAMPION))
        assertNull(b.earnedAt("Ann", Badge.CHAMPION))
        assertNull(b.earnedAt("Bo", Badge.CHAMPION))
    }

    // ---- The "X won" bar ----

    @Test fun theBarNamesTheBadgeTheGameJustEarned() {
        val m = matchup(solo("Ann"), solo("Bo"), games = series(at(20), "2111"))
        val b = badgeBook(listOf(m), emptyList(), at(20, 3), utc)
        assertEquals("Ann unlocks Hat trick", b.unlockCallout(m))
        assertEquals("Ann won · 3 in a row · Ann unlocks Hat trick", withUnlockCallout("Ann won · 3 in a row", b.unlockCallout(m)))
        // A game that earns nothing adds nothing.
        val quiet = matchup(solo("Ann"), solo("Bo"), games = series(at(20), "21112"))
        assertNull(badgeBook(listOf(quiet), emptyList(), at(20, 4), utc).unlockCallout(quiet))
        assertEquals("Bo won", withUnlockCallout("Bo won", null))
    }

    @Test fun partnersEarningTheSameBadgeAreNamedTogether() {
        val m = matchup(pair("Ann", "Di"), pair("Bo", "Cy"), games = listOf(at(20) to 1))
        val b = badgeBook(listOf(m), emptyList(), at(20), utc)
        assertEquals("Ann & Di unlock Off the mark", b.unlockCallout(m))
    }

    @Test fun theRarestBadgeIsNamedFirstAndTheRestCounted() {
        // Ann's tenth straight win at 00:09 is her 10th win and 10 in a row (Night owl came
        // with the first): Unstoppable (gold) first, then Double figures (bronze).
        val m = matchup(solo("Ann"), solo("Bo"), games = series(at(0, day = 13), "1111111111"))
        val b = badgeBook(listOf(m), emptyList(), at(0, 9, day = 13), utc)
        val unlocked = b.unlockedAt(at(0, 9, day = 13), listOf("ann", "bo")).map { it.second }
        assertEquals(listOf(Badge.UNSTOPPABLE, Badge.WINS_10), unlocked)
        assertEquals("Ann unlocks Unstoppable +1 more", b.unlockCallout(m))
        // The very first game: Off the mark and Night owl together.
        val first = matchup(solo("Ann"), solo("Bo"), games = listOf(at(0, 5, day = 13) to 1))
        assertEquals("Ann unlocks Off the mark +1 more", badgeBook(listOf(first), emptyList(), at(0, 5, day = 13), utc).unlockCallout(first))
    }

    @Test fun nightBadgesNeverComeUpOnTheBar() {
        // The fifth straight win of the night: Flawless and MVP wait for the night to end.
        val m = matchup(solo("Ann"), solo("Bo"), games = series(at(20), "11111"))
        val now = at(20, 4)
        val unlocked = badgeBook(listOf(m), emptyList(), now, utc).unlockedAt(now, listOf("ann")).map { it.second }
        assertEquals(listOf(Badge.ON_FIRE), unlocked)
    }

    @Test fun undoingTheGameTakesTheBadgeBack() {
        val m = matchup(solo("Ann"), solo("Bo"), games = series(at(20), "111"))
        assertNotNull(book(m).earnedAt("Ann", Badge.HAT_TRICK))
        val undone = m.copy(history = m.history.dropLast(1).toMutableList())
        assertNull(book(undone).earnedAt("Ann", Badge.HAT_TRICK))
        assertEquals(2, book(undone).of("Ann").status(Badge.HAT_TRICK).progress)
    }

    // ---- Lists, the trophy room and sharing ----

    @Test fun earnedBadgesAreNewestFirstAndTheRestClosestFirst() {
        // While the night is still going, so its MVP and Flawless night aren't in yet.
        val b = book(matchup(solo("Ann"), solo("Bo"), games = series(at(20), "1111111")), now = at(20, 6))
        val ann = b.of("Ann")
        assertEquals(listOf(Badge.ON_FIRE, Badge.HAT_TRICK, Badge.FIRST_WIN), ann.earned.map { it.badge })
        // 7 of 10 in a row and 7 of 10 wins (70%) lead the rest; list order breaks the tie.
        assertEquals(listOf(Badge.WINS_10, Badge.UNSTOPPABLE), ann.locked.take(2).map { it.badge })
        assertEquals(listOf(Badge.WINS_10, Badge.UNSTOPPABLE), ann.nextUp(2).map { it.badge })
        assertEquals("3 of 20", ann.countLabel())
        assertEquals(Badge.values().size, ann.statuses.size)
    }

    @Test fun badgeLinesAndWhatTalkBackReads() {
        val b = book(matchup(solo("Ann"), solo("Bo"), games = series(at(20), "111")))
        val hat = b.of("Ann").status(Badge.HAT_TRICK)
        assertEquals("Win 3 games in a row · 12 Dec 2026", hat.detailLine(utc, Locale.UK))
        assertEquals("Hat trick, earned 12 Dec 2026. Win 3 games in a row.", hat.spoken(utc, Locale.UK))
        val fire = b.of("Ann").status(Badge.ON_FIRE)
        assertEquals("On fire, not yet, 3 of 5 in a row. Win 5 games in a row.", fire.spoken(utc, Locale.UK))
        val sweep = b.of("Ann").status(Badge.CLEAN_SWEEP)
        assertEquals("Win a race to 3+ without dropping a game", sweep.detailLine(utc, Locale.UK))
        assertEquals("Clean sweep, not yet. Win a race to 3+ without dropping a game.", sweep.spoken(utc, Locale.UK))
        // Beside the name: the date, the progress, or nothing for a badge with no count.
        assertEquals("12 Dec 2026", hat.statusLabel(utc, Locale.UK))
        assertEquals("3 of 5", fire.statusLabel(utc, Locale.UK))
        assertNull(sweep.statusLabel(utc, Locale.UK))
        assertEquals(1f, hat.fraction)
        assertEquals(0.6f, fire.fraction, 0.0001f)
    }

    @Test fun theTrophyRoomRanksByBadgesThenWhoGotThereFirst() {
        // Ann: Off the mark, Hat trick and the night's MVP on the 12th. Cy: the same on the 13th.
        // Bo: one win.
        val ab = matchup(solo("Ann"), solo("Bo"), games = series(at(20), "1112"))
        val cd = matchup(solo("Cy"), solo("Di"), games = series(at(20, day = 13), "111"))
        val b = book(ab, cd)
        assertEquals(listOf("Ann", "Cy", "Bo"), b.ranking().map { it.name })
        // Di never won: not in the room.
        assertFalse(b.ranking().any { it.name == "Di" })
        // Newest first; at the same moment the rarer badge first.
        assertEquals(
            listOf("Cy" to Badge.NIGHT_MVP, "Cy" to Badge.HAT_TRICK, "Cy" to Badge.FIRST_WIN, "Ann" to Badge.NIGHT_MVP, "Bo" to Badge.FIRST_WIN),
            b.latestUnlocks(5).map { it.player to it.badge }
        )
        assertEquals(at(20, 2, day = 13), b.latestUnlocks(1).single().at)
        assertEquals("Latest: MVP · 12 Dec 2026", b.of("Ann").latestLine(utc, Locale.UK))
        assertEquals("Ann: 3 of 20 achievements. Latest: MVP, 12 Dec 2026", b.of("Ann").spokenSummary(utc, Locale.UK))
        assertEquals("Cy earned MVP on 13 Dec 2026: be the MVP of a night", b.latestUnlocks(1).single().spoken(utc, Locale.UK))
        assertEquals("No achievements yet", b.of("Di").latestLine(utc, Locale.UK))
    }

    @Test fun theTrophyRoomShareTextSharesPlacesForLevelPlayers() {
        val ab = matchup(solo("Ann"), solo("Bo"), games = series(at(20), "1112"))
        val cd = matchup(solo("Cy"), solo("Di"), games = series(at(20, day = 13), "111"))
        assertEquals(
            """
            WhoStarts · Achievements
            1. Ann · 3 of 20
            1. Cy · 3 of 20
            3. Bo · 1 of 20

            Latest unlocks
            Cy · MVP · 13 Dec 2026
            Cy · Hat trick · 13 Dec 2026
            """.trimIndent(),
            book(ab, cd).shareText(utc, Locale.UK, unlocks = 2)
        )
    }

    @Test fun aPlayersShareTextListsEarnedThenNextUp() {
        val b = book(matchup(solo("Ann"), solo("Bo"), games = series(at(20), "11112")))
        // Ann wins 4 of 5: Off the mark, Hat trick, and the night's MVP.
        val text = b.of("Ann").shareText(utc, Locale.UK)
        assertEquals(
            """
            Ann · 3 of 20 achievements
            MVP · Be the MVP of a night · 12 Dec 2026
            Hat trick · Win 3 games in a row · 12 Dec 2026
            Off the mark · Win a game · 12 Dec 2026

            Next up
            On fire · 4 of 5 in a row
            Double figures · 4 of 10 wins
            Unstoppable · 4 of 10 in a row

            WhoStarts
            """.trimIndent(),
            text
        )
    }

    @Test fun theNightsRecapListsTheBadgesEarnedThatNight() {
        // Friday: Ann's first win. Saturday: Ann wins 4 of 5 (Hat trick, MVP) and Bo his first.
        val fri = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20, day = 11) to 1))
        val sat = matchup(solo("Ann"), solo("Cy"), games = series(at(20), "11121"))
        val bo = matchup(solo("Bo"), solo("Cy"), games = listOf(at(20, 10) to 1))
        val b = book(fri, sat, bo)
        val night = allSessions(listOf(fri, sat, bo)).last()
        // Oldest first: Cy's first win at 20:03 comes after Ann's Hat trick at 20:02. The night
        // ends with Bo's first win at 20:10, which is when Ann's MVP counts too: the rarer first.
        assertEquals(
            listOf("Ann" to Badge.HAT_TRICK, "Cy" to Badge.FIRST_WIN, "Ann" to Badge.NIGHT_MVP, "Bo" to Badge.FIRST_WIN),
            b.unlocksBetween(night.start, night.end).map { it.player to it.badge }
        )
        // Each player's rarest first: MVP (silver) before Hat trick (bronze). Ann's Off the mark was Friday.
        assertEquals("Ann: MVP and Hat trick · Cy: Off the mark · Bo: Off the mark", b.nightLine(night.start, night.end))
        assertEquals("Ann: MVP and Hat trick · +2 more", b.nightLine(night.start, night.end, maxPlayers = 1))
        // A night with nothing new.
        val quiet = matchup(solo("Ann"), solo("Bo"), games = listOf(at(20, day = 11) to 1, at(20, day = 13) to 1))
        assertNull(book(quiet).nightLine(at(19, day = 13), at(21, day = 13)))
    }

    @Test fun theRecapShareTextAddsTheNightsBadges() {
        val sat = matchup(solo("Ann"), solo("Bo"), games = series(at(20), "1112"))
        val recap = allSessions(listOf(sat)).last().recap()
        val now = at(10, day = 13)
        val line = book(sat).nightLine(recap.session.start, recap.session.end)
        // Rarest first, then in the list's order.
        assertEquals("Ann: MVP, Off the mark and Hat trick · Bo: Off the mark", line)
        val shared = recap.shareText(now, utc, line).lines()
        assertTrue("New badges: Ann: MVP, Off the mark and Hat trick · Bo: Off the mark" in shared)
        // Without badges the text is as before.
        assertEquals(recap.shareText(now, utc).lines(), shared.filterNot { it.startsWith("New badges") })
    }

    @Test fun everyBadgeIsWellFormed() {
        val badges = Badge.values()
        assertEquals(20, badges.size)
        assertEquals(badges.size, badges.map { it.title }.toSet().size)
        for (b in badges) {
            assertTrue(b.title.isNotBlank() && b.requirement.isNotBlank())
            assertTrue(b.target >= 1)
            // A badge with a count has a unit to show progress in; one without has none.
            if (b.target > 1) assertNotNull(b.name, b.progressLabel(1)) else assertNull(b.name, b.progressLabel(0))
        }
        // Every tier and group is used.
        assertEquals(BadgeTier.values().toSet(), badges.map { it.tier }.toSet())
        assertEquals(BadgeGroup.values().toSet(), badges.map { it.group }.toSet())
    }

    @Test fun anEmptyTableHasNoBadges() {
        val b = book()
        assertTrue(b.ranking().isEmpty())
        assertTrue(b.latestUnlocks().isEmpty())
        assertEquals(0, b.of("Ann").earnedCount)
        assertEquals("Ann", b.of(" Ann ").name)
        assertEquals("WhoStarts · Achievements", b.shareText(utc))
    }

    // ---- Against the plain definitions, on a big random history ----

    private fun randomMatchups(seed: Int, matchups: Int = 6, games: Int = 400): List<Matchup> {
        val rnd = Random(seed)
        val names = listOf("Ann", "Bo", "Cy", "Di", "Ed")
        val start = 1_700_000_000_000L
        return (0 until matchups).map { i ->
            var t = start + rnd.nextLong(0, 5 * hour)
            val history = mutableListOf<GameResult>()
            repeat(games) {
                t += if (rnd.nextInt(8) == 0) rnd.nextLong(4 * hour, 72 * hour) else rnd.nextLong(minute, 40 * minute)
                history += GameResult(t, rnd.nextInt(2) + 1)
            }
            val races = history.filterIndexed { k, _ -> k % 9 == 0 }
                .map { g -> Race(3 + rnd.nextInt(3), g.timestamp - 1) }
                .distinctBy { it.startedAt }
            Matchup(
                teams = listOf(solo(names[i % 5]), solo(names[(i + 1 + i / 5) % 5])),
                history = history,
                races = races
            )
        }
    }

    @Test fun winsRunsNightsAndMvpsMatchThePlayerCard() {
        for (seed in 1..4) {
            val ms = randomMatchups(seed)
            val now = ms.maxOf { m -> m.history.last().timestamp } + 10 * hour
            val b = badgeBook(ms, emptyList(), now, utc)
            val sessions = allSessions(ms)
            for (s in playerStandings(ms)) {
                val p = playerProfile(ms, s.name)!!
                val badges = b.of(s.name)
                assertEquals(p.wins.coerceAtMost(100), badges.status(Badge.WINS_100).progress)
                assertEquals(p.wins > 0, badges.status(Badge.FIRST_WIN).earned)
                assertEquals(longestWinRun(p.timeline).coerceAtMost(10), badges.status(Badge.UNSTOPPABLE).progress)
                val nights = sessions.count { n -> n.standings.any { playerKey(it.name) == playerKey(s.name) } }
                assertEquals(nights.coerceAtMost(10), badges.status(Badge.REGULAR).progress)
                assertEquals(mvpNights(ms, s.name, now).first > 0, badges.status(Badge.NIGHT_MVP).earned)
                assertEquals(p.racesWon > 0, badges.status(Badge.RACE_WIN).earned)
                val mostAgainstOne = p.rivals.maxOfOrNull { it.games } ?: 0
                assertEquals(mostAgainstOne.coerceAtMost(50), badges.status(Badge.OLD_RIVALS).progress)
            }
        }
    }

    @Test fun aBigHistoryStaysQuick() {
        // About 7,500 games: the busiest table anyone will have.
        val ms = randomMatchups(7, matchups = 10, games = 750)
        val now = ms.maxOf { m -> m.history.last().timestamp } + 10 * hour
        badgeBook(ms, emptyList(), now, utc) // warm up
        val started = System.nanoTime()
        badgeBook(ms, emptyList(), now, utc)
        val took = (System.nanoTime() - started) / 1_000_000
        assertTrue("took $took ms", took < 1_500)
    }
}
