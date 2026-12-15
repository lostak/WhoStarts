package com.example.pooltracker

/** Race lengths offered as quick picks when starting a race. */
val RACE_QUICK_PICKS = listOf(3, 5, 7, 9)

/** The shortest and longest race you can start. */
val RACE_TARGET_RANGE = 2..25

/** A race length when nobody has raced this matchup yet. */
const val DEFAULT_RACE_TARGET = 5

/** What the shorter side of a handicapped race can be set to: a spot can go as far as a race to 1. */
val RACE_SPOT_RANGE = 1..RACE_TARGET_RANGE.last

/**
 * A race (a set): the first team to win [target] games takes it. Its games are
 * the results saved at or after [startedAt], up to the next race's start, so the
 * score always follows the history: Undo, fixing a past winner or deleting a game
 * changes the race too, and nothing about a race's score has to be saved.
 */
data class Race(
    val target: Int,
    val startedAt: Long,
    /**
     * A handicapped race: how many games each team needs (index 0 = team 1), so a
     * stronger player can race to 5 while a newer one races to 3. Empty for an
     * even race, where everyone races to [target]. When set, [target] is the
     * longest of them.
     */
    val targets: List<Int> = emptyList()
) {
    /** The games [team] (1-based) needs to take this race. */
    fun targetFor(team: Int): Int = targets.getOrNull(team - 1) ?: target

    /** Some team races to fewer games than another. */
    val isHandicapped: Boolean get() = targets.any { it != target }
}

/**
 * A race starting at [startedAt] in which each team needs [targets] games
 * (index 0 = team 1). Everyone on the same number is just an even race.
 */
fun raceOf(targets: List<Int>, startedAt: Long): Race {
    val longest = targets.maxOrNull() ?: DEFAULT_RACE_TARGET
    return if (targets.all { it == longest }) Race(longest, startedAt) else Race(longest, startedAt, targets)
}

/**
 * This race with its teams moved: [newPosition] gives each old team's (1-based)
 * new position, or null if it was removed; a team that wasn't in the race
 * before races to the full [Race.target]. Even races come back unchanged.
 */
fun Race.remapped(newTeamCount: Int, newPosition: (Int) -> Int?): Race {
    if (!isHandicapped) return this
    val moved = IntArray(newTeamCount) { target }
    targets.forEachIndexed { i, t -> newPosition(i + 1)?.takeIf { it in 1..newTeamCount }?.let { moved[it - 1] = t } }
    return raceOf(moved.toList(), startedAt)
}

/**
 * How a race stands: each team's games in it ([scores], index 0 = team 1), and
 * once someone reaches the target, who ([winner], 1-based) and when ([endedAt],
 * the time of the deciding game). [games] counts only the games that counted.
 */
data class RaceState(
    val race: Race,
    val scores: List<Int>,
    val winner: Int?,
    val endedAt: Long?,
    val games: Int
) {
    val target: Int get() = race.target
    val isOver: Boolean get() = winner != null
    val isHandicapped: Boolean get() = race.isHandicapped

    /** The games [team] (1-based) has to win to take the race. */
    fun targetFor(team: Int): Int = race.targetFor(team)

    /** Games [team] (1-based) still needs to take the race. */
    fun needs(team: Int): Int = (targetFor(team) - scores.getOrElse(team - 1) { 0 }).coerceAtLeast(0)

    /** Teams one game away from the race ("on the hill"), 1-based, while it's still going. */
    val onTheHill: List<Int>
        get() = if (isOver) emptyList() else scores.indices.filter { scores[it] == targetFor(it + 1) - 1 }.map { it + 1 }

    /**
     * The race's length for labels: "5", or for a handicapped race each team's
     * in team order, "5/3", matching the score beside it ("3–2").
     */
    fun lengthLabel(): String = if (!isHandicapped) "$target" else scores.indices.joinToString("/") { "${targetFor(it + 1)}" }

    /** [lengthLabel] with [team]'s (1-based) number first, to sit beside a score read from their side. */
    fun lengthFrom(team: Int): String {
        if (!isHandicapped) return "$target"
        val order = listOf(team) + scores.indices.map { it + 1 }.filter { it != team }
        return order.joinToString("/") { "${targetFor(it)}" }
    }
}

/**
 * Every race this matchup has played, oldest first. A race runs from its start
 * until someone reaches the target or the next race begins; games after the
 * winning one (and before another race starts) aren't part of any race.
 */
fun Matchup.raceStates(): List<RaceState> {
    val ordered = races.sortedBy { it.startedAt }
    return ordered.mapIndexed { i, race ->
        val until = ordered.getOrNull(i + 1)?.startedAt ?: Long.MAX_VALUE
        val scores = IntArray(teamCount)
        var winner: Int? = null
        var endedAt: Long? = null
        var games = 0
        for (r in history) {
            if (r.timestamp < race.startedAt || r.timestamp >= until) continue
            if (r.winnerTeam !in 1..teamCount) continue
            scores[r.winnerTeam - 1]++
            games++
            if (scores[r.winnerTeam - 1] >= race.targetFor(r.winnerTeam)) {
                winner = r.winnerTeam
                endedAt = r.timestamp
                break
            }
        }
        RaceState(race, scores.toList(), winner, endedAt, games)
    }
}

/** The race being played right now: the latest one, while nobody has won it. */
fun Matchup.currentRace(): RaceState? = raceStates().lastOrNull()?.takeIf { !it.isOver }

/**
 * The race that just finished, to show on the card ("Ann won the race to 5"):
 * the latest race, if it's over, no game has been played since, and it ended
 * within [SESSION_STALE_MS] of [now].
 */
fun Matchup.justFinishedRace(now: Long): RaceState? {
    val last = raceStates().lastOrNull() ?: return null
    val ended = last.endedAt ?: return null
    if (history.lastOrNull()?.timestamp != ended) return null
    return last.takeIf { now - ended <= SESSION_STALE_MS }
}

/** The race length to offer next time: the last one played here, or [DEFAULT_RACE_TARGET]. */
val Matchup.suggestedRaceTarget: Int
    get() = races.maxByOrNull { it.startedAt }?.target ?: DEFAULT_RACE_TARGET

/**
 * The spot given in the last race here, to offer again: the (1-based) team that
 * raced to fewer games and how many, or null when it was an even race (or a
 * three-way, where the race dialog doesn't offer handicaps).
 */
val Matchup.lastRaceSpot: Pair<Int, Int>?
    get() {
        val last = races.maxByOrNull { it.startedAt }?.takeIf { it.isHandicapped && isHeadToHead } ?: return null
        val shorter = (1..2).minByOrNull { last.targetFor(it) } ?: return null
        return shorter to last.targetFor(shorter)
    }

/**
 * A copy of this matchup with a race to [target] starting at [now]. A race still
 * being played is replaced (its games stay in the history, just not as a race).
 * Unchanged when [target] is outside [RACE_TARGET_RANGE].
 */
fun Matchup.withRaceStarted(target: Int, now: Long): Matchup {
    if (target !in RACE_TARGET_RANGE) return this
    val kept = currentRace()?.let { races - it.race } ?: races
    return copy(races = kept + Race(target, now))
}

/**
 * A copy with a handicapped race starting at [now]: each team needs [targets]
 * games (index 0 = team 1), so the longest is the race's length. All the same
 * is an even race. Unchanged unless there's one number per team, each in
 * [RACE_SPOT_RANGE], and the longest is in [RACE_TARGET_RANGE].
 */
fun Matchup.withRaceStarted(targets: List<Int>, now: Long): Matchup {
    if (targets.isEmpty()) return this
    if (targets.size != teamCount || targets.any { it !in RACE_SPOT_RANGE }) return this
    val race = raceOf(targets, now)
    if (race.target !in RACE_TARGET_RANGE) return this
    val kept = currentRace()?.let { races - it.race } ?: races
    return copy(races = kept + race)
}

/** A copy without the race being played (its games stay). Unchanged when there isn't one. */
fun Matchup.withRaceStopped(): Matchup {
    val current = currentRace() ?: return this
    return copy(races = races - current.race)
}

/** "3–2" in team order, or "3–2–1" for three teams. */
fun RaceState.scoreLabel(): String = scores.joinToString("–")

/** "4–2" with [team]'s (1-based) score first, then the others in order. */
private fun RaceState.scoreFrom(team: Int): String =
    (listOf(scores[team - 1]) + scores.filterIndexed { i, _ -> i != team - 1 }).joinToString("–")

/** "5–3", the winner's score first (for three teams, then the others in order). */
private fun RaceState.winnerFirstScore(): String = winner?.let { scoreFrom(it) } ?: scoreLabel()

/**
 * Who's ahead, or null when it's shared. 1-based. That's whoever needs the
 * fewest games, so in a handicapped race a side on 2 of 3 is ahead of one on
 * 3 of 5; in an even race it's simply the top score.
 */
private fun RaceState.leader(): Int? {
    val needs = scores.indices.map { needs(it + 1) }
    val least = needs.minOrNull() ?: return null
    return if (needs.count { it == least } == 1) needs.indexOf(least) + 1 else null
}

/** "Ann to 5 · Bo to 3", each team's games to win in a handicapped race. */
fun Matchup.raceTargetsLabel(state: RaceState): String =
    (1..teamCount).joinToString(" · ") { "${teamName(it)} to ${state.targetFor(it)}" }

/** "Ann needs 3 · Bo needs 1". */
private fun Matchup.raceNeedsLabel(state: RaceState, separator: String = " · "): String =
    (1..teamCount).joinToString(separator) { "${teamName(it)} needs ${state.needs(it)}" }

/** Spoken: "Race to 5", or "Handicap race, Ann to 5 and Bo to 3". */
private fun Matchup.spokenRaceName(state: RaceState): String {
    if (!state.isHandicapped) return "Race to ${state.target}"
    val parts = (1..teamCount).map { "${teamName(it)} to ${state.targetFor(it)}" }
    return "Handicap race, " + parts.dropLast(1).joinToString(", ") + " and " + parts.last()
}

/** Spoken "the race to 5" or "the handicap race". */
private fun RaceState.spokenTheRace(): String = if (isHandicapped) "the handicap race" else "the race to $target"

/**
 * The line under the score on the card: "Hill-hill · next game takes it",
 * "Ann on the hill", "Ann leads", "All square", or "First to 5" before a game's
 * been played.
 */
fun Matchup.raceStatusLabel(state: RaceState): String {
    if (state.isOver) return "${teamName(state.winner!!)} won the race"
    if (state.games == 0) return if (state.isHandicapped) raceTargetsLabel(state) else "First to ${state.target}"
    val hill = state.onTheHill
    return when {
        hill.size >= 2 && hill.size == teamCount -> "Hill-hill · next game takes it"
        hill.size >= 2 -> "${joinTeamNames(hill)} on the hill"
        hill.size == 1 -> "${teamName(hill[0])} on the hill"
        // Ahead on the score isn't ahead in a handicap race: say what each still needs.
        state.isHandicapped -> raceNeedsLabel(state)
        else -> state.leader()?.let { "${teamName(it)} leads" } ?: "All square"
    }
}

/**
 * What TalkBack reads for the race on the card: "Race to 5. Ann 3, Bo 2. Ann
 * needs 2 more, Bo needs 3. Ann on the hill." Once won: "Ann won the race to 5,
 * 5 games to 3".
 */
fun Matchup.raceDescription(state: RaceState): String {
    if (state.isOver) return raceResultDescription(state)
    val tally = state.scores.indices.joinToString(", ") { "${teamName(it + 1)} ${state.scores[it]}" }
    val needs = (1..teamCount).joinToString(", ") { t ->
        val n = state.needs(t)
        if (t == 1) "${teamName(t)} needs $n more" else "${teamName(t)} needs $n"
    }
    val status = raceStatusLabel(state).takeIf { state.games > 0 && state.onTheHill.isNotEmpty() }
    return listOfNotNull(spokenRaceName(state), tally, needs, status).joinToString(". ")
}

/** "Ann won the race to 5 · 5–3", for the card and History. */
fun Matchup.raceResultLabel(state: RaceState): String =
    if (state.isOver) "${teamName(state.winner!!)} won the race to ${state.lengthFrom(state.winner)} · ${state.winnerFirstScore()}"
    else "Race to ${state.lengthLabel()} · ${state.scoreLabel()}"

/** Spoken: "Ann won the race to 5, 5 games to 3" (three teams: "5 games to 3 and 1"). */
fun Matchup.raceResultDescription(state: RaceState): String {
    val w = state.winner ?: return "${spokenRaceName(state)}, ${state.scoreLabel()}, not finished"
    val others = state.scores.filterIndexed { i, _ -> i != w - 1 }.joinToString(" and ")
    val result = "${teamName(w)} won ${state.spokenTheRace()}, ${state.scores[w - 1]} games to $others"
    return if (state.isHandicapped) "$result. " + (1..teamCount).joinToString(", ") { "${teamName(it)} to ${state.targetFor(it)}" } else result
}

/**
 * What the "X won" bar says about the race, for the game just recorded, or null
 * when it wasn't part of a race:
 * - the deciding game: "Ann wins the race to 5 · 5–3" (the whole headline);
 * - otherwise a phrase after "Ann won": "Ann leads 3–1 in the race to 5",
 *   "Ann on the hill · 4–2 in the race to 5", "hill-hill · 4–4 in the race to 5".
 */
data class RaceCallout(val text: String, val decided: Boolean)

fun Matchup.latestRaceCallout(): RaceCallout? {
    val last = history.lastOrNull() ?: return null
    val state = raceStates().lastOrNull { last.timestamp >= it.race.startedAt } ?: return null
    if (state.isOver) {
        if (state.endedAt != last.timestamp) return null
        val w = state.winner!!
        return RaceCallout("${teamName(w)} wins the race to ${state.lengthFrom(w)} · ${state.winnerFirstScore()}", true)
    }
    // A game outside the race (the race started after it) isn't news here.
    if (state.games == 0) return null
    // The score reads from the leader's side ("Bo leads 3–1"), or the winner's when level.
    val front = state.leader() ?: last.winnerTeam
    val score = "${state.scoreFrom(front)} in the race to ${state.lengthFrom(front)}"
    val hill = state.onTheHill
    val text = when {
        hill.size >= 2 && hill.size == teamCount -> "hill-hill · $score"
        hill.size >= 2 -> "${joinTeamNames(hill)} on the hill · $score"
        hill.size == 1 -> "${teamName(hill[0])} on the hill · $score"
        state.isHandicapped -> "${raceNeedsLabel(state, ", ")} · $score"
        else -> state.leader()?.let { "${teamName(it)} leads $score" } ?: "all square · $score"
    }
    return RaceCallout(text, false)
}

/** A race-deciding game, or one that leaves everyone on the hill, deserves the double buzz. */
fun Matchup.latestRaceIsBig(): Boolean {
    val callout = latestRaceCallout() ?: return false
    if (callout.decided) return true
    val state = currentRace() ?: return false
    return state.onTheHill.size >= 2 && state.onTheHill.size == teamCount
}

/** The confirmation after starting a race: "Race to 5 · Ann breaks", or just "Race to 5". */
fun Matchup.raceStartedMessage(): String {
    val state = currentRace() ?: return "Race started"
    val breaker = nextBreaker()?.let { " · ${teamName(it)} breaks" } ?: ""
    val length = if (state.isHandicapped) raceTargetsLabel(state) else "Race to ${state.target}"
    return "$length$breaker"
}

/** Races won by each team (index 0 = team 1), among [states]. */
fun Matchup.racesWon(states: List<RaceState>): List<Int> =
    (1..teamCount).map { t -> states.count { it.winner == t } }

/**
 * Whether every game of [race] was played at or after [start]: none of this
 * matchup's games fall between the race's start and [start]. A race started
 * just before [start] (set up before the first game of the night, or at 11:58
 * on the 31st) still counts once its first game is inside.
 */
fun Matchup.racePlayedSince(race: Race, start: Long): Boolean =
    history.none { it.timestamp >= race.startedAt && it.timestamp < start }

/** This matchup's game times, oldest first. */
internal fun Matchup.sortedTimes(): LongArray = LongArray(history.size) { history[it].timestamp }.also { it.sort() }

/**
 * The races [racePlayedSince] keeps for [start], with one sort of the history rather
 * than a pass over it per race (a long-running table has hundreds of races).
 */
internal fun Matchup.racesPlayedSince(start: Long): List<Race> {
    if (races.isEmpty()) return races
    val times = sortedTimes()
    return races.filter { !anyBetween(times, it.startedAt, start) }
}

/** The races in History's period: those played wholly at or after [start] (all of them when null). */
fun Matchup.racesSince(start: Long?): List<RaceState> =
    raceStates().filter { it.games > 0 && (start == null || racePlayedSince(it.race, start)) }

/**
 * Spoken summary of History's Races section: "Races: Ann won 3, Bo won 1.
 * Latest: Ann won the race to 5, 5 games to 3." With a [scope], "Races in
 * December 2026: ...". A race still going ends it with "Race to 5 under way, 3–2".
 */
fun Matchup.racesSummaryDescription(states: List<RaceState>, scope: String? = null): String {
    val heading = if (scope == null) "Races" else "Races in $scope"
    if (states.isEmpty()) return "$heading: none yet"
    val won = racesWon(states)
    val tally = won.indices.joinToString(", ") { "${teamName(it + 1)} won ${won[it]}" }
    val last = states.last()
    val latest = if (last.isOver) "Latest: ${raceResultDescription(last)}"
        else "${spokenRaceName(last)} under way, ${last.scoreLabel()}"
    return "$heading: $tally. $latest"
}

/** "Ann", "Ann and Bo", "Ann, Bo and Cy" for 1-based teams. */
private fun Matchup.joinTeamNames(teams: List<Int>): String {
    val names = teams.map { teamName(it) }
    return when (names.size) {
        0 -> ""
        1 -> names[0]
        else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
    }
}
