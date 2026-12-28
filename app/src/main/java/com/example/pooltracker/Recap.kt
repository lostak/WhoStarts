package com.example.pooltracker

import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * The night's recap: once the Tonight card has gone ([SESSION_STALE_MS] after the
 * last game), the home screen sums up the finished session instead, with its MVP,
 * best run and races, until [RECAP_WINDOW_MS] after the last game, the next game,
 * or the user closes it. Player cards count how often someone was the night's MVP.
 */

/** The recap shows until this long after the session's last game. */
const val RECAP_WINDOW_MS = 36 * 60 * 60 * 1000L

/** A session needs this many games for a recap, and to crown an MVP. */
const val RECAP_MIN_GAMES = 3

/** The shortest winning run the recap mentions. */
const val RECAP_MIN_RUN = 3

/** Nights (sessions of [RECAP_MIN_GAMES] or more) a player needs before their card shows "MVP of the night". */
const val MVP_HIGHLIGHT_MIN_NIGHTS = 2

/**
 * A finished session's recap. [mvps] is the night's MVP: one player, or doubles
 * partners who won every game together, empty when the top spot is shared by
 * people who played against each other (or nobody won anything). [tied] holds
 * everyone on the top record in that case. [bestRun] is the longest winning run
 * anyone put together across the night's games (0 under [RECAP_MIN_RUN]), held
 * by [runners]. [gameNight] marks the recap of a game night (see GameNight.kt)
 * rather than of a session found by the gaps between games.
 */
data class NightRecap(
    val session: Session,
    val mvps: List<PlayerStanding>,
    val tied: List<PlayerStanding>,
    val bestRun: Int,
    val runners: List<String>,
    val gameNight: Boolean = false
)

/** Games from [start] to [end] (inclusive) only, with the races played within them. */
internal fun List<Matchup>.playedBetween(start: Long, end: Long): List<Matchup> =
    mapNotNull { m ->
        val history = m.history.filter { it.timestamp in start..end }.toMutableList()
        if (history.isEmpty()) return@mapNotNull null
        val played = m.racesPlayedSince(start)
        m.copy(history = history, races = played.filter { it.startedAt <= end })
    }

internal fun sessionBetween(matchups: List<Matchup>, start: Long, end: Long): Session {
    val played = matchups.playedBetween(start, end)
    return Session(
        start = start,
        end = end,
        games = played.sumOf { it.history.size },
        matchups = played,
        standings = playerStandings(played).filter { it.games > 0 }
    )
}

/** Every game's time across [matchups], oldest first (a primitive array, so big histories sort fast). */
internal fun sortedGameTimes(matchups: List<Matchup>): LongArray {
    val times = LongArray(matchups.sumOf { it.history.size })
    var i = 0
    for (m in matchups) for (g in m.history) times[i++] = g.timestamp
    times.sort()
    return times
}

/** The first game of the latest run of [times] (sorted) with no break longer than [gapMs]. */
private fun latestRunStart(times: LongArray, gapMs: Long): Long {
    var start = times.last()
    for (i in times.size - 2 downTo 0) {
        if (start - times[i] > gapMs) break
        start = times[i]
    }
    return start
}

/**
 * Every session in [matchups], oldest first: runs of games with no break longer
 * than [gapMs] between them, across every matchup.
 *
 * Each matchup's games are sorted into their sessions in one pass, so a history
 * of thousands of games over hundreds of nights takes milliseconds (the player
 * card's "MVP of the night" and the Year in review go through every night).
 */
fun allSessions(matchups: List<Matchup>, gapMs: Long = SESSION_GAP_MS): List<Session> {
    val times = sortedGameTimes(matchups)
    if (times.isEmpty()) return emptyList()
    val starts = ArrayList<Long>()
    val ends = ArrayList<Long>()
    var start = times[0]
    var end = times[0]
    for (i in 1 until times.size) {
        val t = times[i]
        if (t - end > gapMs) {
            starts += start
            ends += end
            start = t
        }
        end = t
    }
    starts += start
    ends += end

    val perSession = Array(starts.size) { mutableListOf<Matchup>() }
    for (m in matchups) {
        if (m.history.isEmpty()) continue
        // This matchup's games by session, in the order the history has them.
        val bySession = sortedMapOf<Int, MutableList<GameResult>>()
        for (g in m.history) {
            val idx = sessionIndex(starts, g.timestamp)
            bySession.getOrPut(idx) { mutableListOf() } += g
        }
        val ownTimes = m.sortedTimes()
        for ((idx, games) in bySession) {
            val s = starts[idx]
            val e = ends[idx]
            perSession[idx] += m.copy(
                history = games,
                // As in [playedBetween]: races begun by the session's end with none of their games before it.
                races = m.races.filter { it.startedAt <= e && (it.startedAt >= s || !anyBetween(ownTimes, it.startedAt, s)) }
            )
        }
    }
    return starts.indices.map { i ->
        val played = perSession[i]
        Session(
            start = starts[i],
            end = ends[i],
            games = played.sumOf { it.history.size },
            matchups = played,
            standings = playerStandings(played).filter { it.games > 0 }
        )
    }
}

/** The index of the last session in [starts] (sorted) that began at or before [t]. */
private fun sessionIndex(starts: List<Long>, t: Long): Int {
    var lo = 0
    var hi = starts.size - 1
    while (lo < hi) {
        val mid = (lo + hi + 1) / 2
        if (starts[mid] <= t) lo = mid else hi = mid - 1
    }
    return lo
}

/** Whether sorted [times] has any at or after [from] and before [until]. */
internal fun anyBetween(times: LongArray, from: Long, until: Long): Boolean {
    if (from >= until) return false
    var lo = 0
    var hi = times.size
    while (lo < hi) {
        val mid = (lo + hi) / 2
        if (times[mid] < from) lo = mid + 1 else hi = mid
    }
    return lo < times.size && times[lo] < until
}

/** The most recent session in [matchups], however long ago; null before the first game. */
fun latestSession(matchups: List<Matchup>, gapMs: Long = SESSION_GAP_MS): Session? {
    val times = sortedGameTimes(matchups)
    if (times.isEmpty()) return null
    return sessionBetween(matchups, latestRunStart(times, gapMs), times.last())
}

/** When the latest session in [matchups] began and ended, without building it; null before the first game. */
internal fun latestSessionBounds(matchups: List<Matchup>, gapMs: Long = SESSION_GAP_MS): LongRange? {
    val times = sortedGameTimes(matchups)
    if (times.isEmpty()) return null
    return latestRunStart(times, gapMs)..times.last()
}

/**
 * Each of [names]' longest run of wins across every matchup in [matchups],
 * counted in the order the games were played (so a run can hop between tables).
 */
internal fun longestRuns(matchups: List<Matchup>, names: List<String>): Map<String, Int> =
    names.associateWith { name ->
        val key = playerKey(name)
        val form = matchups.flatMap { m ->
            val seat = m.seats()[key] ?: return@flatMap emptyList()
            m.history.map { it.timestamp to (it.winnerTeam in seat.teams) }
        }.sortedBy { it.first }.map { it.second }
        longestWinRun(form)
    }

/** Sort key for the night's best record: most wins, then best win rate, then most races won. */
private val nightOrder = compareByDescending<PlayerStanding> { it.wins }
    .thenByDescending { it.wins.toDouble() / maxOf(it.games, 1) }
    .thenByDescending { it.racesWon }

/**
 * True when [names] (player keys) sat on the same team in every game of the
 * session: doubles partners, who share an MVP rather than tie for it.
 */
private fun Session.alwaysTogether(names: List<String>): Boolean = matchups.all { m ->
    val seats = m.seats()
    val present = names.mapNotNull { seats[it]?.teams }
    present.isEmpty() || (present.size == names.size && present.toSet().size == 1)
}

/**
 * The recap of this session: its MVP (or who tied), and the best run. The MVP
 * has the most wins, then the best win rate, then the most races won; partners
 * who played every game together share it. Nobody is MVP of a session with
 * fewer than [RECAP_MIN_GAMES] games.
 */
fun Session.recap(): NightRecap {
    val ranked = standings.filter { it.wins > 0 }.sortedWith(nightOrder)
    val top = ranked.firstOrNull()
    val tied = if (top == null) emptyList() else ranked.filter { nightOrder.compare(it, top) == 0 }
    val mvps = if (games >= RECAP_MIN_GAMES && tied.isNotEmpty() && alwaysTogether(tied.map { playerKey(it.name) })) tied
        else emptyList()

    // Each player's longest run of wins across the night, in time order.
    val runs = longestRuns(matchups, standings.map { it.name })
    val best = runs.values.maxOrNull() ?: 0
    val bestRun = if (best >= RECAP_MIN_RUN) best else 0
    val runners = if (bestRun == 0) emptyList() else standings.map { it.name }.filter { runs[it] == bestRun }
    return NightRecap(this, mvps, if (mvps.isEmpty()) tied else emptyList(), bestRun, runners)
}

/**
 * The recap to show at [now]: the latest session, once it's too old for the
 * Tonight card and until [RECAP_WINDOW_MS] after its last game, if it had at
 * least [RECAP_MIN_GAMES] games and wasn't closed ([dismissedStart] is the
 * start of the session the user closed the recap of). Null otherwise.
 */
fun nightRecap(matchups: List<Matchup>, now: Long, dismissedStart: Long? = null): NightRecap? {
    // Whether there's a recap to show is known from the times alone, so the
    // home screen only builds the night when it has one.
    val bounds = latestSessionBounds(matchups) ?: return null
    val age = now - bounds.last
    if (age <= SESSION_STALE_MS || age > RECAP_WINDOW_MS || bounds.first == dismissedStart) return null
    val latest = sessionBetween(matchups, bounds.first, bounds.last)
    if (latest.games < RECAP_MIN_GAMES) return null
    return latest.recap()
}

private fun names(list: List<String>): String = when (list.size) {
    0 -> ""
    1 -> list[0]
    else -> list.dropLast(1).joinToString(", ") + " and " + list.last()
}

/**
 * When the session was, from [now]: "Last night", "Earlier tonight" or "Saturday
 * night" for one that began between 5pm and 5am (small hours count as the night
 * before), otherwise "Earlier today", "Yesterday" or "Saturday".
 */
fun Session.recapTitle(now: Long, zone: ZoneId): String {
    val began = Instant.ofEpochMilli(start).atZone(zone)
    val evening = began.hour >= 17 || began.hour < 5
    val day = if (began.hour < 5) began.toLocalDate().minusDays(1) else began.toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val weekday = day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    return when (ChronoUnit.DAYS.between(day, today)) {
        0L -> if (evening) "Earlier tonight" else "Earlier today"
        1L -> if (evening) "Last night" else "Yesterday"
        else -> if (evening) "$weekday night" else weekday
    }
}

/** How long the session lasted: "3 hr 30 min", "2 hr", "45 min", or null under a minute. */
fun Session.durationLabel(): String? {
    val minutes = (end - start) / 60_000
    if (minutes < 1) return null
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0L -> "$m min"
        m == 0L -> "$h hr"
        else -> "$h hr $m min"
    }
}

/** "14 games · 3 hr 30 min" */
fun Session.gamesAndLength(): String =
    (if (games == 1) "1 game" else "$games games") + (durationLabel()?.let { " · $it" } ?: "")

/** The MVP's name, or partners' names: "Ann", "Ann and Bo". Null when there's no MVP. */
fun NightRecap.mvpName(): String? = mvps.takeIf { it.isNotEmpty() }?.let { names(it.map { s -> s.name }) }

/** The MVP's night: "6–2 · 75%", plus " · 2 races won" (or " · won the race"). Null without an MVP. */
fun NightRecap.mvpStat(): String? {
    val s = mvps.firstOrNull() ?: return null
    val races = when {
        s.racesWon == 0 -> ""
        s.racesWon == 1 && s.races == 1 -> " · won the race"
        s.racesWon == 1 -> " · 1 race won"
        else -> " · ${s.racesWon} races won"
    }
    return "${s.wins}–${s.losses} · ${s.winPercent}%$races"
}

/**
 * The line in the MVP's place when there isn't one: "All square · Ann and Bo on
 * 2 wins each", "4 players tied on 2 wins", or "No winner" when every game went
 * to a team with no named winner. Null when there is an MVP, or under
 * [RECAP_MIN_GAMES] games (nobody can be MVP yet).
 */
fun NightRecap.noMvpLine(): String? {
    // Too few games to crown anyone (a short game night): the headline says who leads instead.
    if (mvps.isNotEmpty() || session.games < RECAP_MIN_GAMES) return null
    if (tied.isEmpty()) return "No winner"
    val wins = tied[0].wins
    val winText = if (wins == 1) "1 win" else "$wins wins"
    return if (tied.size <= 3) "All square · ${names(tied.map { it.name })} on $winText each"
        else "${tied.size} players tied on $winText"
}

/** "Bo · 4 in a row", "Ann and Bo · 3 in a row", "4 players · 3 in a row". Null without a run worth a mention. */
fun NightRecap.bestRunLine(): String? {
    if (bestRun == 0) return null
    val who = if (runners.size <= 3) names(runners) else "${runners.size} players"
    return "$who · $bestRun in a row"
}

/**
 * What TalkBack reads for the recap card: "Last night's recap: 14 games over 3
 * hr 30 min. MVP: Ann, 6 wins, 2 losses. Best run: Bo, 4 in a row. Ann won the
 * race to 5, 5 games to 3. Ann 6 won, 2 lost. Bo 3 won, 5 lost."
 */
fun NightRecap.spokenSummary(now: Long, zone: ZoneId): String {
    val count = if (session.games == 1) "1 game" else "${session.games} games"
    val over = session.durationLabel()?.let { " over $it" } ?: ""
    val mvp = mvpName()?.let { name ->
        val s = mvps[0]
        "MVP: $name, ${if (s.wins == 1) "1 win" else "${s.wins} wins"}, ${if (s.losses == 1) "1 loss" else "${s.losses} losses"}. "
    } ?: noMvpLine()?.let { "${it.replace(" · ", ": ")}. " } ?: ""
    val run = bestRunLine()?.let { "Best run: ${it.replace(" · ", ", ")}. " } ?: ""
    val races = session.raceDescription()?.let { "$it. " } ?: ""
    val records = session.standings.joinToString(" ") { "${it.name} ${it.wins} won, ${it.losses} lost." }
    val what = if (gameNight) "game night" else "recap"
    return "${session.recapTitle(now, zone)}'s $what: $count$over. $mvp$run$races$records".trimEnd()
}

/**
 * The recap for the group chat:
 *
 * ```
 * WhoStarts · Last night · 14 games · 3 hr 30 min
 * MVP: Ann · 6–2 · 75%
 * Best run: Bo · 4 in a row
 * Ann won the race to 5 · 5–3
 * New badges: Ann: MVP and Hat trick · Bo: Spoiler
 *
 * 1. Ann · 6–2 · 75%
 * 2. Bo · 3–5 · 38%
 * ```
 *
 * [badges] is the night's badge line ([BadgeBook.nightLine]), left out when null.
 */
fun NightRecap.shareText(now: Long, zone: ZoneId, badges: String? = null): String {
    val mvp = mvpName()?.let { "MVP: $it · ${mvpStat()}" } ?: noMvpLine()
    return (
        listOfNotNull(
            "WhoStarts · " + (if (gameNight) "Game night · " else "") + "${session.recapTitle(now, zone)} · ${session.gamesAndLength()}",
            mvp,
            bestRunLine()?.let { "Best run: $it" },
            session.raceLine(),
            session.finishesLine(),
            badges?.let { "New badges: $it" },
            ""
        ) + rankedShareLines(session.standings)
    ).joinToString("\n")
}

/**
 * How many of [player]'s nights they were MVP of, across [matchups]: nights
 * with at least [RECAP_MIN_GAMES] games that they played in. A session that
 * could still be going at [now] (last game within [SESSION_GAP_MS]) isn't
 * counted yet. Ended [gameNights] are nights of their own ([playedNights]).
 * Returns (times MVP, nights played).
 */
fun mvpNights(matchups: List<Matchup>, player: String, now: Long, gameNights: List<GameNight> = emptyList()): Pair<Int, Int> {
    val key = playerKey(player)
    var nights = 0
    var mvp = 0
    for (night in playedNights(matchups, gameNights)) {
        val s = night.session
        if (s.games < RECAP_MIN_GAMES || !night.isOver(now)) continue
        if (s.standings.none { playerKey(it.name) == key }) continue
        nights++
        if (s.recap().mvps.any { playerKey(it.name) == key }) mvp++
    }
    return mvp to nights
}

/**
 * The player card's "MVP of the night · 3 of 7 nights" tile, once they've been
 * MVP at least once over [MVP_HIGHLIGHT_MIN_NIGHTS] or more nights. Null otherwise.
 */
fun mvpHighlight(matchups: List<Matchup>, player: String, now: Long, gameNights: List<GameNight> = emptyList()): Highlight? {
    val (mvp, nights) = mvpNights(matchups, player, now, gameNights)
    if (mvp == 0 || nights < MVP_HIGHLIGHT_MIN_NIGHTS) return null
    return Highlight(
        HighlightKind.MVP_NIGHTS,
        title = "MVP of the night",
        value = "$mvp of $nights nights",
        spoken = "MVP of the night $mvp ${if (mvp == 1) "time" else "times"} in $nights nights"
    )
}

/** [highlights] with [mvp] added after Best run (or first, when there's no Best run tile). */
fun withMvpHighlight(highlights: List<Highlight>, mvp: Highlight?): List<Highlight> {
    if (mvp == null) return highlights
    val at = highlights.indexOfFirst { it.kind == HighlightKind.BEST_RUN } + 1
    return highlights.toMutableList().apply { add(at, mvp) }
}
