package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.util.Locale

/** JVM tests for what finished tournaments add elsewhere: titles, runner-up, rivalries, the year in review and sharing. */
class TournamentStatsTest {
    private val utc = ZoneId.of("UTC")
    // 15 Jan 2027, 08:00 UTC.
    private val t0 = 1_800_000_000_000L
    private var clock = t0
    private var ids = 0
    private fun newId() = "m${++ids}"

    private fun knockout(vararg names: String, id: String = "t1", name: String = "Spring Cup", raceTo: Int = 2) = Tournament(
        id = id, name = name, format = TournamentFormat.KNOCKOUT, players = names.toList(),
        raceTo = raceTo, handicap = false, seeding = Seeding.RANDOM, createdAt = clock
    )

    private fun roundRobin(vararg names: String, id: String = "r1", name: String = "League") =
        knockout(*names, id = id, name = name).copy(format = TournamentFormat.ROUND_ROBIN)

    /** Start [matchId], then play its race out: [winner] (a name) takes every game after [loserGames] for the other. */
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

    /** A 3-player knockout: Ann has the bye, Cy beats Bo 2–1, then [champion] wins the final against Ann 2–[finalLoserGames]. */
    private fun threePlayerCup(
        champion: String = "Ann",
        finalLoserGames: Int = 1,
        matchups: List<Matchup> = emptyList(),
        id: String = "t1",
        name: String = "Spring Cup"
    ): Pair<Tournament, List<Matchup>> {
        var t = knockout("Ann", "Bo", "Cy", id = id, name = name)
        var ms = matchups
        t.play(ms, "k1-2", "Cy", loserGames = 1).let { (nt, nm) -> t = nt; ms = nm }
        t.play(ms, "k2-1", champion, loserGames = finalLoserGames).let { (nt, nm) -> t = nt; ms = nm }
        return t to ms
    }

    @Test fun aKnockoutsRunnerUpLostTheFinal() {
        val (t, _) = threePlayerCup(champion = "Cy")
        val s = t.state()
        assertEquals(2, s.champion)
        assertEquals(0, s.runnerUpSeed())
        val f = s.finish()!!
        assertEquals("Cy", f.champion)
        assertEquals("Ann", f.runnerUp)
        assertEquals(s.finishedAt, f.finishedAt)
        // Still going: no finish, no runner-up.
        val going = knockout("Ann", "Bo", "Cy").state()
        assertNull(going.finish())
        assertNull(going.runnerUpSeed())
    }

    @Test fun aRoundRobinsRunnerUpIsSecondOnTheTable() {
        var t = roundRobin("Ann", "Bo", "Cy")
        var ms = emptyList<Matchup>()
        // Ann beats both, Bo beats Cy.
        for (m in t.state().matches) {
            val names = m.seeds!!.map { t.players[it] }
            val winner = if ("Ann" in names) "Ann" else "Bo"
            t.play(ms, m.id, winner).let { (nt, nm) -> t = nt; ms = nm }
        }
        val f = t.state().finish()!!
        assertEquals("Ann", f.champion)
        assertEquals("Bo", f.runnerUp)
    }

    @Test fun tallyCountsTitlesAndFinalsInTheWindow() {
        val (cup1, ms1) = threePlayerCup(champion = "Ann", id = "a", name = "Spring Cup")
        val (cup2, ms2) = threePlayerCup(champion = "Cy", matchups = ms1, id = "b", name = "Summer Cup")
        val (cup3, _) = threePlayerCup(champion = "Ann", matchups = ms2, id = "c", name = "Autumn Cup")
        val states = listOf(cup1, cup2, cup3, knockout("Ann", "Di", "Ed", id = "d")).map { it.state() }

        val all = TournamentScope(states)
        assertEquals(listOf("Autumn Cup", "Summer Cup", "Spring Cup"), all.finishes.map { it.name })
        assertEquals(TournamentTally(entered = 3, won = 2, runnerUp = 1, latestWin = "Autumn Cup"), all.tally("ann"))
        assertEquals(TournamentTally(entered = 3, won = 1, runnerUp = 2, latestWin = "Summer Cup"), all.tally("Cy"))
        assertEquals(TournamentTally(entered = 3, won = 0, runnerUp = 0), all.tally("Bo"))
        // Di's tournament isn't over, so it doesn't count yet.
        assertEquals(0, all.tally("Di").entered)

        // A window from just after the first cup ended leaves it out.
        val since = TournamentScope(states, start = cup1.state().finishedAt!! + 1)
        assertEquals(listOf("Autumn Cup", "Summer Cup"), since.finishes.map { it.name })
        assertEquals(TournamentTally(entered = 2, won = 1, runnerUp = 1, latestWin = "Autumn Cup"), since.tally("Ann"))
        // And one that ends before the last cup finished leaves that out.
        val until = TournamentScope(states, end = cup3.state().finishedAt!!)
        assertEquals(listOf("Summer Cup", "Spring Cup"), until.finishes.map { it.name })
    }

    @Test fun thePlayerCardTile() {
        val h = TournamentTally(entered = 5, won = 2, runnerUp = 2, latestWin = "Friday Cup").highlight()!!
        assertEquals(HighlightKind.TOURNAMENTS, h.kind)
        assertEquals("Tournaments won", h.title)
        assertEquals("2 of 5 · runner-up twice", h.value)
        assertEquals("Tournaments won: 2 of 5 tournaments, runner-up twice. Latest: Friday Cup", h.spoken)
        assertTrue(h.good)

        val once = TournamentTally(entered = 1, won = 0, runnerUp = 1).highlight()!!
        assertEquals("0 of 1 · runner-up once", once.value)
        assertEquals("Tournaments won: 0 of 1 tournament, runner-up once", once.spoken)
        assertTrue(once.good)

        val none = TournamentTally(entered = 3, won = 0, runnerUp = 0).highlight()!!
        assertEquals("0 of 3", none.value)
        assertFalse(none.good)
        assertEquals("runner-up 3 times", TournamentTally(4, 1, 3).highlight()!!.value.substringAfter(" · "))

        assertNull(TournamentTally(0, 0, 0).highlight())
    }

    @Test fun theTileGoesAfterTheHeadlineHighlights() {
        fun tile(kind: HighlightKind) = Highlight(kind, kind.name, "", "")
        val tally = TournamentTally(entered = 2, won = 1, runnerUp = 0)
        val card = listOf(tile(HighlightKind.RATING), tile(HighlightKind.BEST_RUN), tile(HighlightKind.MVP_NIGHTS), tile(HighlightKind.RACES))
        assertEquals(
            listOf(HighlightKind.RATING, HighlightKind.BEST_RUN, HighlightKind.MVP_NIGHTS, HighlightKind.TOURNAMENTS, HighlightKind.RACES),
            withTournamentHighlight(card, tally).map { it.kind }
        )
        assertEquals(listOf(HighlightKind.TOURNAMENTS, HighlightKind.RACES), withTournamentHighlight(listOf(tile(HighlightKind.RACES)), tally).map { it.kind })
        assertEquals(card, withTournamentHighlight(card, TournamentTally(0, 0, 0)))
        assertEquals(card, withTournamentHighlight(card, null))
    }

    @Test fun rivalsMeetingsInTournamentsNewestFirst() {
        // Ann beats Cy 2–1 in the first final; Cy beats Ann 2–0 in the second.
        val (cup1, ms1) = threePlayerCup(champion = "Ann", finalLoserGames = 1, id = "a", name = "Spring Cup")
        val (cup2, _) = threePlayerCup(champion = "Cy", finalLoserGames = 0, matchups = ms1, id = "b", name = "Summer Cup")
        // A final between them won on a walkover in a third tournament is listed but not counted.
        val cup3 = knockout("Ann", "Bo", "Cy", id = "c", name = "Winter Cup")
            .withWalkover("k1-2", 2, ++clock)!!
            .withWalkover("k2-1", 2, ++clock)!!
        val states = listOf(cup1, cup2, cup3).map { it.state() }

        val meetings = tournamentMeetings(states, "ANN", "cy")
        assertEquals(listOf("Winter Cup", "Summer Cup", "Spring Cup"), meetings.map { it.state.tournament.name })
        val (walkover, second, first) = meetings
        assertTrue(walkover.walkover)
        assertNull(walkover.scores)
        assertTrue(walkover.isFinal)
        assertEquals(Meeting.B, walkover.winner)
        assertEquals(Meeting.B, second.winner)
        assertEquals(listOf(0, 2), second.scores)
        assertTrue(second.isFinal)
        assertEquals(Meeting.A, first.winner)
        assertEquals(listOf(2, 1), first.scores)
        assertEquals(1 to 1, tournamentRecord(meetings))

        // From the other side, the scores turn round.
        val other = tournamentMeetings(states, "Cy", "Ann")
        assertEquals(listOf(1, 2), other.last().scores)
        assertEquals(Meeting.B, other.last().winner)
        // Bo met Cy in both semi-finals and lost.
        assertEquals(0 to 2, tournamentRecord(tournamentMeetings(states, "Bo", "Cy")))
        // A window, and nobody against themselves.
        assertEquals(listOf("Winter Cup"), TournamentScope(states, start = cup2.state().finishedAt!! + 1).meetings("Ann", "Cy").map { it.state.tournament.name })
        assertTrue(tournamentMeetings(states, "Ann", "ann").isEmpty())
    }

    @Test fun shareAKnockout() {
        val (t, _) = threePlayerCup(champion = "Ann", finalLoserGames = 1, name = "Friday Cup")
        val s = t.state()
        assertEquals(
            """
            WhoStarts · Friday Cup
            Knockout · 3 players · race to 2
            Champion: Ann · beat Cy 2–1 in the final
            Runner-up: Cy
            Finished 15 Jan 2027

            Semi-finals
            Ann · bye
            Cy beat Bo 2–1

            Final
            Ann beat Cy 2–1
            """.trimIndent(),
            s.shareText(utc, Locale.ENGLISH)
        )
    }

    @Test fun shareAWalkoverFinalAndSingleGames() {
        val t = knockout("Ann", "Bo", "Cy", name = "Quick Cup", raceTo = 1)
            .withWalkover("k1-2", 1, t0)!!
            .withWalkover("k2-1", 1, t0 + 1)!!
        val text = t.state().shareText(utc, Locale.ENGLISH)
        assertTrue(text, text.startsWith("WhoStarts · Quick Cup\nKnockout · 3 players · single games\nChampion: Bo · won the final on a walkover\nRunner-up: Ann\n"))
        assertTrue(text, text.endsWith("Final\nBo beat Ann (walkover)"))
    }

    @Test fun shareARoundRobinWithItsTable() {
        var t = roundRobin("Ann", "Bo", "Cy", name = "League")
        var ms = emptyList<Matchup>()
        for (m in t.state().matches) {
            val names = m.seeds!!.map { t.players[it] }
            val winner = if ("Ann" in names) "Ann" else "Bo"
            t.play(ms, m.id, winner, loserGames = 1).let { (nt, nm) -> t = nt; ms = nm }
        }
        val s = t.state()
        val text = s.shareText(utc, Locale.ENGLISH)
        val lines = text.lines()
        assertEquals("WhoStarts · League", lines[0])
        assertEquals("Round robin · 3 players · race to 2", lines[1])
        assertEquals("Champion: Ann · won 2 of 2 matches", lines[2])
        assertEquals("Runner-up: Bo", lines[3])
        val table = lines.indexOf("Table")
        assertEquals(
            listOf("1. Ann · won 2, lost 0 · games 4–2", "2. Bo · won 1, lost 1 · games 3–3", "3. Cy · won 0, lost 2 · games 2–4"),
            lines.subList(table + 1, table + 4)
        )
        // Every round's result, and nobody sitting out is listed as a match.
        for (r in 1..s.rounds.size) assertTrue(text, "Round $r" in lines)
        assertEquals(3, lines.count { " beat " in it })
    }

    @Test fun aTournamentStillGoingSharesItsResultsSoFar() {
        var t = knockout("Ann", "Bo", "Cy", name = "Spring Cup")
        t.play(emptyList(), "k1-2", "Bo").let { (nt, _) -> t = nt }
        val text = t.state().shareText(utc, Locale.ENGLISH)
        assertFalse(text, "Champion" in text)
        assertTrue(text, text.endsWith("Semi-finals\nAnn · bye\nBo beat Cy 2–0"))
    }

    @Test fun theYearInReviewCountsTheYearsTournaments() {
        val (cup1, ms1) = threePlayerCup(champion = "Ann", id = "a", name = "Spring Cup")
        val (cup2, ms2) = threePlayerCup(champion = "Cy", matchups = ms1, id = "b", name = "Summer Cup")
        val states = listOf(cup1, cup2).map { it.state() }
        val later = clock + 30L * 24 * 3600 * 1000

        val review = yearReview(ms2, 2027, later, utc, states)!!
        assertEquals(listOf("Summer Cup", "Spring Cup"), review.tournaments.map { it.name })
        val fact = review.facts(utc).single { it.kind == YearFactKind.TOURNAMENTS }
        assertEquals("2 tournaments · Ann and Cy won 1 each", fact.value)
        assertEquals("2 tournaments, Ann and Cy won 1 each", fact.spoken)
        assertTrue(review.shareText(utc).contains("\nTournaments: 2 tournaments · Ann and Cy won 1 each\n"))
        // The facts keep their order: tournaments after the rivalry, before races.
        val kinds = review.facts(utc).map { it.kind }
        assertTrue(kinds.indexOf(YearFactKind.TOURNAMENTS) < kinds.indexOf(YearFactKind.RACES))

        // Another year has none of them; and leaving tournaments out changes nothing else.
        assertTrue(yearReview(ms2, 2027, later, utc)!!.facts(utc).none { it.kind == YearFactKind.TOURNAMENTS })
        assertNull(yearReview(ms2, 2026, later, utc, states))
    }

    @Test fun theYearsTournamentLine() {
        fun finish(name: String, champion: String, runnerUp: String?, at: Long) =
            TournamentFinish(knockout("A", "B", "C", name = name).state(), champion, runnerUp, at)
        assertNull(yearTournamentLine(emptyList()))
        assertEquals(
            "Friday Cup · won by Ann" to "Friday Cup, won by Ann, runner-up Bo",
            yearTournamentLine(listOf(finish("Friday Cup", "Ann", "Bo", 1)))
        )
        assertEquals(
            "3 tournaments · Ann won 2" to "3 tournaments, Ann won 2",
            yearTournamentLine(listOf(finish("A", "Ann", "Bo", 3), finish("B", "Bo", "Ann", 2), finish("C", "ann", "Bo", 1)))
        )
        assertEquals(
            "4 tournaments · 4 players won 1 each",
            yearTournamentLine(listOf(finish("A", "Ann", null, 1), finish("B", "Bo", null, 2), finish("C", "Cy", null, 3), finish("D", "Di", null, 4)))!!.first
        )
    }
}
