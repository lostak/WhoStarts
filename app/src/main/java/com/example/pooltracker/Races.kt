package com.example.pooltracker

/** Race lengths offered as quick picks when starting a race. */
val RACE_QUICK_PICKS = listOf(3, 5, 7, 9)

/** The shortest and longest race you can start. */
val RACE_TARGET_RANGE = 2..25

/** A race length when nobody has raced this matchup yet. */
const val DEFAULT_RACE_TARGET = 5

/**
 * A race (a set): the first team to win [target] games takes it. Its games are
 * the results saved at or after [startedAt], up to the next race's start, so the
 * score always follows the history: Undo, fixing a past winner or deleting a game
 * changes the race too, and nothing about a race's score has to be saved.
 */
data class Race(val target: Int, val startedAt: Long)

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

    /** Games [team] (1-based) still needs to take the race. */
    fun needs(team: Int): Int = (target - scores.getOrElse(team - 1) { 0 }).coerceAtLeast(0)

    /** Teams one game away from the race ("on the hill"), 1-based, while it's still going. */
    val onTheHill: List<Int>
        get() = if (isOver) emptyList() else scores.indices.filter { scores[it] == target - 1 }.map { it + 1 }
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
            if (scores[r.winnerTeam - 1] >= race.target) {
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
 * A copy of this matchup with a race to [target] starting at [now]. A race still
 * being played is replaced (its games stay in the history, just not as a race).
 * Unchanged when [target] is outside [RACE_TARGET_RANGE].
 */
fun Matchup.withRaceStarted(target: Int, now: Long): Matchup {
    if (target !in RACE_TARGET_RANGE) return this
    val kept = currentRace()?.let { races - it.race } ?: races
    return copy(races = kept + Race(target, now))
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

/** Who's ahead, or null when the top is shared. 1-based. */
private fun RaceState.leader(): Int? {
    val top = scores.maxOrNull() ?: return null
    return if (scores.count { it == top } == 1) scores.indexOf(top) + 1 else null
}

/**
 * The line under the score on the card: "Hill-hill · next game takes it",
 * "Ann on the hill", "Ann leads", "All square", or "First to 5" before a game's
 * been played.
 */
fun Matchup.raceStatusLabel(state: RaceState): String {
    if (state.isOver) return "${teamName(state.winner!!)} won the race"
    if (state.games == 0) return "First to ${state.target}"
    val hill = state.onTheHill
    return when {
        hill.size >= 2 && hill.size == teamCount -> "Hill-hill · next game takes it"
        hill.size >= 2 -> "${joinTeamNames(hill)} on the hill"
        hill.size == 1 -> "${teamName(hill[0])} on the hill"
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
    return listOfNotNull("Race to ${state.target}", tally, needs, status).joinToString(". ")
}

/** "Ann won the race to 5 · 5–3", for the card and History. */
fun Matchup.raceResultLabel(state: RaceState): String =
    if (state.isOver) "${teamName(state.winner!!)} won the race to ${state.target} · ${state.winnerFirstScore()}"
    else "Race to ${state.target} · ${state.scoreLabel()}"

/** Spoken: "Ann won the race to 5, 5 games to 3" (three teams: "5 games to 3 and 1"). */
fun Matchup.raceResultDescription(state: RaceState): String {
    val w = state.winner ?: return "Race to ${state.target}, ${state.scoreLabel()}, not finished"
    val others = state.scores.filterIndexed { i, _ -> i != w - 1 }.joinToString(" and ")
    return "${teamName(w)} won the race to ${state.target}, ${state.scores[w - 1]} games to $others"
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
        return RaceCallout("${teamName(state.winner!!)} wins the race to ${state.target} · ${state.winnerFirstScore()}", true)
    }
    // A game outside the race (the race started after it) isn't news here.
    if (state.games == 0) return null
    // The score reads from the leader's side ("Bo leads 3–1"), or the winner's when level.
    val front = state.leader() ?: last.winnerTeam
    val score = "${state.scoreFrom(front)} in the race to ${state.target}"
    val hill = state.onTheHill
    val text = when {
        hill.size >= 2 && hill.size == teamCount -> "hill-hill · $score"
        hill.size >= 2 -> "${joinTeamNames(hill)} on the hill · $score"
        hill.size == 1 -> "${teamName(hill[0])} on the hill · $score"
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
    return "Race to ${state.target}$breaker"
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
        else "Race to ${last.target} under way, ${last.scoreLabel()}"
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
