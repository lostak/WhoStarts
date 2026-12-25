package com.example.pooltracker

/**
 * A second tap this soon after a game is saved from the scoreboard is a bounce (or
 * two people reaching for the phone at once), not the next game.
 */
const val SCOREBOARD_TAP_GUARD_MS = 1500L

/** The most pips a side shows for the games it needs; a longer race shows numbers only. */
const val SCOREBOARD_MAX_PIPS = 11

/** One team's half of the scoreboard. [team] is 1-based. */
data class ScoreboardSide(
    val team: Int,
    val name: String,
    /** Games won in the race, or in this session when there's no race. */
    val score: Int,
    /** Games this team needs to take the race; null when there's no race. */
    val target: Int?,
    /** Breaks the next game. */
    val breaks: Boolean,
    /** One game from the race. */
    val onTheHill: Boolean,
    /** Took the race that's just finished. */
    val won: Boolean
) {
    /** The row of pips under the number: how many, or 0 when a race is too long to draw (or isn't on). */
    val pips: Int get() = target?.takeIf { it <= SCOREBOARD_MAX_PIPS } ?: 0
}

/**
 * The full-screen scoreboard: the race being played (or just won), or without one,
 * the games this matchup has played this session.
 */
data class Scoreboard(
    val sides: List<ScoreboardSide>,
    /** "Race to 5", "Race to 5/3", or "This session". */
    val title: String,
    /** "Ann on the hill", "All time 40–38", "5 games" when tonight is all there is, or "Tap a side when they win a game". */
    val status: String,
    /** The race on the board, if any. */
    val race: RaceState?,
    /** The last game, if it's one of those on the board, so Undo never reaches into an older night. */
    val undo: GameResult?
) {
    /** The race has been won: no more games go on it until it's started again. */
    val isOver: Boolean get() = race?.isOver == true

    /** Who won [undo]'s game, for "Take back Ann's win". */
    val undoName: String? get() = undo?.let { r -> sides.firstOrNull { it.team == r.winnerTeam }?.name }
}

/**
 * This matchup's scoreboard at [now]. [sessionStart] is when tonight's session began
 * (its first game, or the game night's start); null when nothing's been played, which
 * is a fresh 0–0. An abandoned race still counts as the one being played, as on the card.
 */
fun Matchup.scoreboard(sessionStart: Long?, now: Long): Scoreboard {
    val race = currentRace() ?: justFinishedRace(now)
    val from = race?.race?.startedAt ?: sessionStart
    val counted = if (from == null) emptyList() else history.filter { it.timestamp >= from }
    val scores = race?.scores ?: (1..teamCount).map { t -> counted.count { it.winnerTeam == t } }
    val breaker = nextBreaker()
    val sides = (1..teamCount).map { t ->
        ScoreboardSide(
            team = t,
            name = teamName(t),
            score = scores[t - 1],
            target = race?.targetFor(t),
            breaks = breaker == t && race?.isOver != true,
            onTheHill = race != null && t in race.onTheHill,
            won = race?.winner == t
        )
    }
    val status = when {
        race != null && race.isOver -> raceResultLabel(race)
        race != null -> raceStatusLabel(race)
        history.isEmpty() -> "Tap a side when they win a game"
        counted.size == history.size -> if (counted.size == 1) "1 game" else "${counted.size} games"
        else -> "All time " + (1..teamCount).joinToString("–") { t -> "${history.count { it.winnerTeam == t }}" }
    }
    return Scoreboard(
        sides = sides,
        title = race?.let { "Race to ${it.lengthLabel()}" } ?: "This session",
        status = status,
        race = race,
        undo = history.lastOrNull()?.takeIf { from != null && it.timestamp >= from }
    )
}

/** What TalkBack reads for a side: "Ann, 3 of 5, on the hill, breaks next", or "Ann, 3 games". */
fun ScoreboardSide.description(): String = listOfNotNull(
    name,
    if (target != null) "$score of $target" else if (score == 1) "1 game" else "$score games",
    "won the race".takeIf { won },
    "on the hill".takeIf { onTheHill },
    "breaks next".takeIf { breaks }
).joinToString(", ")

/** Whether a tap at [now] may save a game, given when the last one was saved (same clock), or null. */
fun scoreboardTakesTap(lastSavedAt: Long?, now: Long): Boolean =
    lastSavedAt == null || now - lastSavedAt >= SCOREBOARD_TAP_GUARD_MS || now < lastSavedAt

/**
 * How big the score can be, in dp, inside a side [width] by [height] dp: as tall as
 * the room under the name allows, but never so wide that the digits touch the edges.
 * A bold digit is about 0.62 of its size wide.
 */
fun scoreSizeDp(width: Float, height: Float, digits: Int): Float {
    val byHeight = height / 1.18f
    val byWidth = width / (0.64f * digits.coerceAtLeast(1))
    return minOf(byHeight, byWidth, 340f).coerceAtLeast(28f)
}

/**
 * How [count] sides share the screen, as rows of how many: head-to-head is two halves
 * (one above the other upright, side by side on its side), and more teams make a grid
 * that keeps every side as near square as it can.
 */
fun scoreboardRows(count: Int, landscape: Boolean): List<Int> {
    if (count <= 0) return emptyList()
    val columns = when {
        landscape -> if (count <= 4) count else (count + 1) / 2
        count <= 3 -> 1
        else -> 2
    }
    return (0 until count).chunked(columns).map { it.size }
}
