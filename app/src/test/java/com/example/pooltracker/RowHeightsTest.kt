package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for "one height per kind of row" (RowHeights.kt). The app has no
 * Compose UI tests that CI runs (the instrumented ones only take store
 * screenshots on an emulator), so these check the heights the rows are given,
 * and RowSourceTest checks every list row uses them with one-line text.
 */
class RowHeightsTest {

    private val eps = 0.001f

    private val tappable = mapOf(
        "FULL_HISTORY" to RowSpecs.FULL_HISTORY,
        "ARCHIVE" to RowSpecs.ARCHIVE,
        "TOURNAMENT_LIST" to RowSpecs.TOURNAMENT_LIST,
        "PLAYER_RECORD" to RowSpecs.PLAYER_RECORD,
        "TOURNAMENT_PICK" to RowSpecs.TOURNAMENT_PICK,
        "WIDGET_CHOICE" to RowSpecs.WIDGET_CHOICE,
        "BADGE_PLAYER" to RowSpecs.BADGE_PLAYER,
        "BADGE_UNLOCK" to RowSpecs.BADGE_UNLOCK,
        "LEADERBOARD(0)" to RowSpecs.leaderboard(0),
        "LEADERBOARD(3)" to RowSpecs.leaderboard(3)
    )

    // ---- The leaderboard ----

    private fun standing(name: String, games: Int = 10, races: Int = 0) =
        PlayerStanding(name, games = games, wins = games / 2, matchups = 1, races = races, racesWon = races / 2)

    @Test fun everyLeaderboardRowIsTheSameHeightWhateverItsLines() {
        // Short and long names; with and without a rating, races and tournaments.
        val rows = listOf(
            standing("Al") to 0,
            standing("Bartholomew-Fitzgerald the Third of Sheffield", races = 3) to 2,
            standing("Cy", races = 1) to 0,
            standing("Di", games = 0) to 0
        )
        val counts = rows.map { (s, entered) -> s.leaderboardDetailCount(hasRating = true, tournamentsEntered = entered) }
        assertEquals(listOf(1, 3, 2, 0), counts)
        val lines = leaderboardDetailLines(counts)
        assertEquals(3, lines)
        // Each row is drawn with the list's line count, so all four get one height.
        for (scale in listOf(0.85f, 1f, 1.3f, 2f)) {
            val heights = rows.map { RowSpecs.leaderboard(lines).heightDp(scale) }
            assertEquals("font scale $scale", 1, heights.distinct().size)
        }
    }

    @Test fun theDetailCountFollowsWhatTheRowShows() {
        val s = standing("Ann", races = 2)
        assertEquals(2, s.leaderboardDetailCount(hasRating = true, tournamentsEntered = 0))   // rating, races
        assertEquals(1, s.leaderboardDetailCount(hasRating = false, tournamentsEntered = 0))  // races
        assertEquals(2, s.leaderboardDetailCount(hasRating = false, tournamentsEntered = 1))  // races, tournaments
        // No games, no rating line.
        assertEquals(0, standing("Bo", games = 0).leaderboardDetailCount(hasRating = true, tournamentsEntered = 0))
    }

    @Test fun anEmptyLeaderboardNeedsNoDetailLines() {
        assertEquals(0, leaderboardDetailLines(emptyList()))
        assertEquals(0, leaderboardDetailLines(listOf(0, 0)))
    }

    @Test fun eachDetailLineAddsExactlyOneLineHeight() {
        val one = RowSpecs.leaderboard(1).heightDp(1f)
        val two = RowSpecs.leaderboard(2).heightDp(1f)
        assertEquals(LineSp.DETAIL, two - one, eps)
        assertEquals(RowSpecs.leaderboard(0).heightDp(1f), RowSpecs.leaderboard(-1).heightDp(1f), eps)
    }

    @Test fun theLeaderboardRowAtDefaultSizeIsWhatItsPartsAddUpTo() {
        // 6dp padding top and bottom, bar 4dp + 4dp spacer, 4dp slack; name 20sp, record 16sp, 3 details at 16sp.
        assertEquals(12f + 8f + 4f + 20f + 16f + 3 * 16f, RowSpecs.leaderboard(3).heightDp(1f), eps)
    }

    // ---- Every list ----

    @Test fun tappableRowsAreAtLeast48dpTallAtAnyTextSize() {
        for ((name, spec) in tappable) for (scale in listOf(0.85f, 1f, 2f)) {
            assertTrue("$name at $scale: ${spec.heightDp(scale)}", spec.heightDp(scale) >= 48f)
        }
    }

    @Test fun rowsGrowWithTheFontSizeSoBigTextStillFits() {
        val all = tappable + ("RIVALRY_RECORD" to RowSpecs.RIVALRY_RECORD) + ("BADGE" to RowSpecs.BADGE)
        for ((name, spec) in all) {
            val normal = spec.heightDp(1f)
            val big = spec.heightDp(2f)
            // At 200% every text line takes twice its sp; the dp parts stay put.
            val expected = maxOf(spec.minDp, spec.fixedDp + 2 * spec.linesSp.sum())
            assertEquals(name, expected, big, eps)
            // Never shorter at a bigger size (a one-line row may stay at its 48dp minimum).
            assertTrue("$name: $big >= $normal", big >= normal)
            assertTrue("$name: never shorter than its lines at 200%", big >= spec.fixedDp + 2 * spec.linesSp.sum())
        }
    }

    @Test fun aRowIsNeverShorterThanItsOwnTextAndPadding() {
        for ((name, spec) in tappable + ("RIVALRY_RECORD" to RowSpecs.RIVALRY_RECORD)) {
            for (scale in listOf(1f, 1.5f, 2f)) {
                assertTrue(name, spec.heightDp(scale) + eps >= spec.fixedDp + spec.linesSp.sum() * scale)
            }
        }
    }

    @Test fun aNonlinearFontScaleIsUsedAsTheScreenGivesIt() {
        // Android 14 scales big text less than linearly; the row follows the screen's own sp-to-dp.
        val spec = RowSpecs.FULL_HISTORY
        val halfway = spec.heightDp { sp -> sp * 1.5f }
        assertEquals(maxOf(spec.minDp, spec.fixedDp + spec.linesSp.sum() * 1.5f), halfway, eps)
    }

    @Test fun aFullHistoryRowIs48dpAtTheDefaultTextSize() {
        // One 13sp line (18sp tall) and 8dp of padding fit well inside the 48dp touch target.
        assertEquals(1, RowSpecs.FULL_HISTORY.linesSp.size)
        assertEquals(48f, RowSpecs.FULL_HISTORY.heightDp(1f), eps)
        assertEquals(8f + 4f + 2 * 18f, RowSpecs.FULL_HISTORY.heightDp(2f), eps)
    }

    // ---- Achievements ----

    @Test fun everyBadgeRowIsTheSameHeightEarnedOrNotShortOrLong() {
        // An earned badge with a date and a locked one with progress, short and long names:
        // every row is drawn with the one BADGE spec, so all are one height at every size.
        val b = badgeBook(
            listOf(Matchup(teams = listOf(Team(players = listOf("Al")), Team(players = listOf("Bartholomew-Fitzgerald the Third"))),
                history = mutableListOf(GameResult(1_800_000_000_000L, 1)))),
            emptyList(), 1_900_000_000_000L, java.time.ZoneOffset.UTC
        )
        val rows = b.of("Al").statuses + b.of("Bartholomew-Fitzgerald the Third").statuses
        assertTrue(rows.any { it.earned } && rows.any { !it.earned })
        for (scale in listOf(0.85f, 1f, 1.3f, 2f)) {
            val heights = rows.map { RowSpecs.BADGE.heightDp(scale) }
            assertEquals("font scale $scale", 1, heights.distinct().size)
        }
    }

    @Test fun aBadgeRowAlwaysFitsItsMedal() {
        // The 40dp medal plus 8dp padding above and below.
        for (scale in listOf(0.85f, 1f, 2f)) assertTrue(RowSpecs.BADGE.heightDp(scale) >= 56f)
        // At the default size: padding 16, spacer 4, bar 4, slack 4, a 20sp title and a 16sp line.
        assertEquals(maxOf(56f, 16f + 4f + 4f + 4f + 20f + 16f), RowSpecs.BADGE.heightDp(1f), eps)
        assertEquals(16f + 4f + 4f + 4f + 2 * (20f + 16f), RowSpecs.BADGE.heightDp(2f), eps)
    }

    // ---- Game night ----

    @Test fun aGameNightTableAlwaysFitsItsTitleLineAndButtons() {
        // 12dp padding top and bottom, an 8dp spacer, the 48dp buttons and 4dp slack, plus a
        // 20sp title and a 16sp detail line: 120dp at the default size, the text growing with it.
        assertEquals(24f + 8f + 48f + 4f + 20f + 16f, RowSpecs.NIGHT_TABLE.heightDp(1f), eps)
        assertEquals(24f + 8f + 48f + 4f + 2 * (20f + 16f), RowSpecs.NIGHT_TABLE.heightDp(2f), eps)
        for (scale in listOf(0.85f, 1f, 1.3f, 2f)) {
            // The buttons keep their full 48dp touch target at any text size.
            assertTrue(RowSpecs.NIGHT_TABLE.heightDp(scale) - 24f - 8f - 4f - RowSpecs.NIGHT_TABLE.linesSp.sum() * scale >= 48f - eps)
            // And so does the scoreboard button beside the heading, small text included.
            assertTrue(RowSpecs.NIGHT_TABLE.heightDp(scale) - 24f - 48f >= 48f - eps)
        }
    }

    @Test fun everyGameNightStandingIsOneHeightPlayedOrNot() {
        // A leader on a run, a guest, someone who hasn't played and a very long name: every row
        // is drawn with the one NIGHT_STANDING spec (one-line text), so they're all one height.
        val n = GameNight("n", 0L, listOf("Al", "Bartholomew-Fitzgerald the Third", "Cy"))
        val m = listOf(
            Matchup(teams = listOf(Team(players = listOf("Al")), Team(players = listOf("Bartholomew-Fitzgerald the Third"))),
                history = mutableListOf(GameResult(60_000L, 1), GameResult(120_000L, 1))),
            Matchup(teams = listOf(Team(players = listOf("Al")), Team(players = listOf("Eve"))), history = mutableListOf(GameResult(180_000L, 1)))
        )
        val rows = n.standings(n.session(m, 200_000L))
        assertEquals(setOf("Al", "Bartholomew-Fitzgerald the Third", "Cy", "Eve"), rows.map { it.name }.toSet())
        assertTrue(rows.any { it.guest } && rows.any { it.games == 0 } && rows.any { it.run >= 2 })
        for (scale in listOf(0.85f, 1f, 1.3f, 2f)) {
            assertEquals("font scale $scale", 1, rows.map { RowSpecs.NIGHT_STANDING.heightDp(scale) }.distinct().size)
            assertTrue(RowSpecs.NIGHT_STANDING.heightDp(scale) >= 48f)
        }
        // Same parts as a leaderboard row with no extra lines.
        assertEquals(RowSpecs.leaderboard(0).heightDp(1f), RowSpecs.NIGHT_STANDING.heightDp(1f), eps)
    }

    @Test fun gameNightPickAndPastRowsAreTouchTargets() {
        for (scale in listOf(0.85f, 1f, 2f)) {
            assertTrue(RowSpecs.NIGHT_PICK.heightDp(scale) >= 48f)
            assertTrue(RowSpecs.NIGHT_PAST.heightDp(scale) >= 48f)
        }
        assertEquals(RowSpecs.TOURNAMENT_PICK.heightDp(1.5f), RowSpecs.NIGHT_PICK.heightDp(1.5f), eps)
    }

    @Test fun rowsWrapWhereThereIsLittleRoomForWords() {
        // (screen in dp, Android's font size): a Pixel as it comes is roomy, one step of bigger letters too
        for ((w, font) in listOf(411 to 1f, 411 to 1.1f, 393 to 1f, 800 to 2f)) assertEquals("$w at $font", false, Tight.isTight(w.toFloat(), font))
        for ((w, font) in listOf(411 to 1.15f, 411 to 2f, 320 to 1f, 360 to 1.3f)) assertEquals("$w at $font", true, Tight.isTight(w.toFloat(), font))
        assertEquals(1, Tight.lines(1, false))
        assertEquals(Int.MAX_VALUE, Tight.lines(1, true))
    }

    @Test fun aLongWordInATeamNameShrinksUntilItFits() {
        assertEquals(1f, wordFit(100f, 200f), 0f)
        assertEquals(1f, wordFit(0f, 0f), 0f)
        assertTrue("fits, with a little air", 300f * wordFit(300f, 200f) <= 200f && 300f * wordFit(300f, 200f) > 190f)
        assertEquals("never too small to read", WORD_FIT_LEAST, wordFit(1000f, 100f), 0f)
    }

    @Test fun aLongDialogEndsAboveTheNavigationBar() {
        // the small phone of qa/tight.py (1280 px, bars of 48 and 48) and a Pixel with three buttons
        for ((screen, top, bottom) in listOf(Triple(1280, 48, 48), Triple(2400, 132, 126))) {
            val tall = tallestDialogPx(screen, top, bottom)
            // its window starts under the top bar; it is centred in the rest of the screen
            val end = top + (screen - top + tall) / 2
            assertTrue("$screen: ends at $end", end <= screen - bottom)
            assertTrue(tall > screen * 0.8)
        }
    }

    @Test fun aPhoneOnItsSideGetsAWideDialogAndNoOtherScreenDoes() {
        assertEquals(640, sideDialogWidthDp(914, 411))     // a Pixel
        assertEquals(592, sideDialogWidthDp(640, 360))     // a small phone, clear of both edges
        for ((w, h) in listOf(411 to 914, 360 to 640, 1280 to 800, 800 to 1280, 411 to 400)) assertNull("$w x $h", sideDialogWidthDp(w, h))
    }
}
