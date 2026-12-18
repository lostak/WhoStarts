package com.example.pooltracker

import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * The year in review: a whole calendar year at the table summed up on one
 * screen (More options > Year in review, or the leaderboard's This year), for
 * any year with games. Who won the most, who was MVP of the most nights, the
 * longest run, the biggest night, the rivalry of the year, the races and the
 * busiest month, with a Share button for the group chat.
 */

/** Two players need this many games against each other in a year to be its rivalry. */
const val YEAR_RIVALRY_MIN_GAMES = 3

/** The facts under the champion, in the order they're shown. */
enum class YearFactKind(val label: String) {
    MVP("MVP of the year"),
    BEST_RUN("Best run"),
    BIGGEST_NIGHT("Biggest night"),
    RIVALRY("Rivalry of the year"),
    TOURNAMENTS("Tournaments"),
    RACES("Races"),
    BUSIEST_MONTH("Busiest month")
}

/** One line of the review: "Best run · Cy · 9 in a row", and how TalkBack reads it. */
data class YearFact(val kind: YearFactKind, val value: String, val spoken: String)

/**
 * A calendar year's review, built by [yearReview].
 *
 * [standings] is the year's leaderboard (only people who played), [champions]
 * everyone sharing first place on it. [mvps] were MVP of the night most often
 * ([mvpCount] nights each); [mvpNightsPlayed] is how many recap-sized nights the
 * sole MVP played. [bestRun] is the longest run of wins anyone strung together
 * across every table (0 under [RECAP_MIN_RUN]), held by [runners].
 * [biggestNight] is the session with the most games, [rivalry] the two
 * opponents who met most, [races] the races finished, won most by
 * [raceLeaders], and [busiestMonth] the month with the most games.
 * [tournaments] are the tournaments that finished in the year, newest first.
 */
data class YearReview(
    val year: Int,
    val games: Int,
    val nights: Int,
    val minutes: Long,
    val standings: List<PlayerStanding>,
    val champions: List<PlayerStanding>,
    val mvps: List<String>,
    val mvpCount: Int,
    val mvpNightsPlayed: Int,
    val bestRun: Int,
    val runners: List<String>,
    val biggestNight: Session?,
    val rivalry: PairRivalry?,
    val races: Int,
    val raceLeaders: List<PlayerStanding>,
    val busiestMonth: Month?,
    val busiestMonthGames: Int,
    val tournaments: List<TournamentFinish> = emptyList()
)

/** The first and last millisecond of [year] in [zone]. */
fun yearBounds(year: Int, zone: ZoneId): LongRange {
    val start = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
    val next = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
    return start until next
}

private fun yearOf(timestamp: Long, zone: ZoneId): Int = Instant.ofEpochMilli(timestamp).atZone(zone).year

/** Every year with a game in it, newest first. */
fun reviewYears(matchups: List<Matchup>, zone: ZoneId): List<Int> =
    matchups.flatMap { m -> m.history.map { yearOf(it.timestamp, zone) } }.distinct().sortedDescending()

/**
 * Which year the review opens on: the latest with games, except in January,
 * when last year's (if it has games) comes first, since the new one has barely
 * started. Null when nothing's been played.
 */
fun defaultReviewYear(years: List<Int>, now: Long, zone: ZoneId): Int? {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    if (today.month == Month.JANUARY && (today.year - 1) in years) return today.year - 1
    return years.firstOrNull()
}

private fun names(list: List<String>): String = when (list.size) {
    0 -> ""
    1 -> list[0]
    else -> list.dropLast(1).joinToString(", ") + " and " + list.last()
}

/** "Ann", "Ann and Bo", "Ann, Bo and Cy", or "4 players" for more. */
private fun who(list: List<String>): String = if (list.size <= 3) names(list) else "${list.size} players"

private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

/**
 * The review of [year] in [zone] across every matchup (archived ones too),
 * or null if nothing was played that year. A night that could still be going
 * at [now] (last game under [SESSION_GAP_MS] ago) doesn't crown an MVP yet,
 * just like the player card's "MVP of the night". Tournaments in [tournaments]
 * that finished during the year are counted too.
 */
fun yearReview(
    matchups: List<Matchup>,
    year: Int,
    now: Long,
    zone: ZoneId,
    tournaments: List<TournamentState> = emptyList(),
    gameNights: List<GameNight> = emptyList()
): YearReview? {
    val bounds = yearBounds(year, zone)
    val played = matchups.playedBetween(bounds.first, bounds.last)
    val games = played.sumOf { it.history.size }
    if (games == 0) return null

    // Ended game nights are nights of their own (see [playedNights]).
    val nights = playedNights(played, gameNights)
    val sessions = nights.map { it.session }
    val standings = playerStandings(played).filter { it.games > 0 }
    val ranks = leaderboardRanks(standings)
    val champions = standings.filterIndexed { i, s -> ranks[i] == 1 && s.wins > 0 }

    // MVP of the year: MVP of the most nights (of RECAP_MIN_GAMES or more games).
    val mvpTally = LinkedHashMap<String, Int>()
    val nightsPlayed = HashMap<String, Int>()
    val spelling = HashMap<String, String>()
    for (night in nights) {
        val s = night.session
        if (s.games < RECAP_MIN_GAMES || !night.isOver(now)) continue
        for (p in s.standings) {
            val key = playerKey(p.name)
            nightsPlayed[key] = (nightsPlayed[key] ?: 0) + 1
        }
        for (p in s.recap().mvps) {
            val key = playerKey(p.name)
            spelling.getOrPut(key) { standings.firstOrNull { playerKey(it.name) == key }?.name ?: p.name }
            mvpTally[key] = (mvpTally[key] ?: 0) + 1
        }
    }
    val mvpCount = mvpTally.values.maxOrNull() ?: 0
    val mvpKeys = mvpTally.filterValues { it == mvpCount }.keys.toList()
    // Tied MVPs by name, so the line reads the same every time.
    val mvps = mvpKeys.map { spelling.getValue(it) }.sortedBy { it.lowercase() }

    // The year's longest run of wins, across every table, in the order they were played.
    val runs = longestRuns(played, standings.map { it.name })
    val best = runs.values.maxOrNull() ?: 0
    val bestRun = if (best >= RECAP_MIN_RUN) best else 0
    val runners = if (bestRun == 0) emptyList() else standings.map { it.name }.filter { runs[it] == bestRun }

    // Biggest night: the most games; the later night wins a tie (the fresher memory).
    val biggestNight = sessions.maxWithOrNull(compareBy<Session> { it.games }.thenBy { it.start })

    // Races finished this year, and who won the most of them.
    val races = played.sumOf { m -> m.raceStates().count { it.isOver } }
    val mostRaces = standings.maxOfOrNull { it.racesWon } ?: 0
    val raceLeaders = if (mostRaces == 0) emptyList()
        else standings.filter { it.racesWon == mostRaces }.sortedBy { it.name.lowercase() }

    // Busiest month: the most games; the earlier month wins a tie.
    val byMonth = played.flatMap { m -> m.history.map { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) } }
        .groupingBy { it }.eachCount()
    val busiest = byMonth.entries.sortedWith(compareByDescending<Map.Entry<YearMonth, Int>> { it.value }.thenBy { it.key })
        .firstOrNull()?.takeIf { byMonth.size >= 2 }

    return YearReview(
        year = year,
        games = games,
        nights = sessions.size,
        minutes = sessions.sumOf { (it.end - it.start) / 60_000 },
        standings = standings,
        champions = champions,
        mvps = mvps,
        mvpCount = mvpCount,
        mvpNightsPlayed = if (mvpKeys.size == 1) nightsPlayed[mvpKeys[0]] ?: 0 else 0,
        bestRun = bestRun,
        runners = runners,
        biggestNight = biggestNight?.takeIf { sessions.size >= 2 },
        rivalry = rivalryOfTheYear(played),
        races = races,
        raceLeaders = raceLeaders,
        busiestMonth = busiest?.key?.month,
        busiestMonthGames = busiest?.value ?: 0,
        tournaments = finishedTournaments(tournaments, bounds.first, bounds.last + 1)
    )
}

/**
 * The two players who met most often on opposite sides in [matchups], with
 * their record, or null if no pair met [YEAR_RIVALRY_MIN_GAMES] times. A tie
 * goes to the closer score, then to the names in alphabetical order.
 */
internal fun rivalryOfTheYear(matchups: List<Matchup>): PairRivalry? {
    class Pair2(val a: String, val b: String) { var games = 0 }
    val pairs = LinkedHashMap<String, Pair2>()
    for (m in matchups) {
        if (m.history.isEmpty()) continue
        val seats = m.seats().entries.toList()
        for (i in seats.indices) for (j in i + 1 until seats.size) {
            val (ka, sa) = seats[i]
            val (kb, sb) = seats[j]
            if ((sa.teams intersect sb.teams).isNotEmpty()) continue
            val (first, second) = if (ka < kb) sa to sb else sb to sa
            val id = minOf(ka, kb) + "\u0000" + maxOf(ka, kb)
            pairs.getOrPut(id) { Pair2(first.name, second.name) }.games += m.history.size
        }
    }
    val most = pairs.values.maxOfOrNull { it.games } ?: return null
    if (most < YEAR_RIVALRY_MIN_GAMES) return null
    return pairs.values.filter { it.games == most }
        .mapNotNull { pairRivalry(matchups, it.a, it.b) }
        .sortedWith(
            compareBy<PairRivalry> { kotlin.math.abs(it.aWins - it.bWins) }
                .thenBy { it.a.lowercase() }
                .thenBy { it.b.lowercase() }
        )
        .firstOrNull()
}

/** "2026 in review" */
fun YearReview.title(): String = "$year in review"

/** Time at the table: "96 hr", "45 min", or null under a minute. Hours are rounded. */
fun tableTimeLabel(minutes: Long): String? = when {
    minutes < 1 -> null
    minutes < 60 -> "$minutes min"
    else -> "${(minutes + 30) / 60} hr"
}

/** "412 games · 38 nights · 96 hr" */
fun YearReview.subtitle(): String =
    listOfNotNull(count(games, "game", "games"), count(nights, "night", "nights"), tableTimeLabel(minutes))
        .joinToString(" · ")

/** The champion's name: "Ann", "Ann and Bo" (a doubles pair, or a tie), "4 players". Null if nobody won. */
fun YearReview.championName(): String? = champions.takeIf { it.isNotEmpty() }?.let { who(it.map { s -> s.name }) }

/** The champion's record: "180–120 · 60%", plus " each" when it's shared. Null if nobody won. */
fun YearReview.championStat(): String? {
    val s = champions.firstOrNull() ?: return null
    return "${s.wins}–${s.losses} · ${s.winPercent}%" + if (champions.size > 1) " each" else ""
}

/** "Champion of 2026: Ann, 180 wins, 120 losses, 60 percent." */
fun YearReview.championSpoken(): String? {
    val s = champions.firstOrNull() ?: return null
    val each = if (champions.size > 1) " each" else ""
    return "Champion of $year: ${championName()}, ${count(s.wins, "win", "wins")}, " +
        "${count(s.losses, "loss", "losses")}$each, ${s.winPercent} percent."
}

/** The night a session belongs to: one that starts in the small hours counts as the night before. */
private fun Session.nightDate(zone: ZoneId): LocalDate {
    val began = Instant.ofEpochMilli(start).atZone(zone)
    return if (began.hour < 5) began.toLocalDate().minusDays(1) else began.toLocalDate()
}

private val nightFormat = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.ENGLISH)

/** The lines under the champion, in [YearFactKind] order; each only when there's something to say. */
fun YearReview.facts(zone: ZoneId): List<YearFact> {
    val out = mutableListOf<YearFact>()

    if (mvps.isNotEmpty()) {
        val value = if (mvps.size == 1) "${mvps[0]} · $mvpCount of ${count(mvpNightsPlayed, "night", "nights")}"
            else "${who(mvps)} · ${count(mvpCount, "night", "nights")} each"
        val spoken = if (mvps.size == 1) "${mvps[0]}, MVP of $mvpCount of ${count(mvpNightsPlayed, "night", "nights")} played"
            else "${who(mvps)}, MVP of ${count(mvpCount, "night", "nights")} each"
        out += YearFact(YearFactKind.MVP, value, spoken)
    }

    if (bestRun > 0) {
        out += YearFact(YearFactKind.BEST_RUN, "${who(runners)} · $bestRun in a row", "${who(runners)}, $bestRun wins in a row")
    }

    biggestNight?.let { night ->
        val date = night.nightDate(zone).format(nightFormat)
        val length = night.durationLabel()?.let { " · $it" } ?: ""
        out += YearFact(
            YearFactKind.BIGGEST_NIGHT,
            "$date · ${count(night.games, "game", "games")}$length",
            "$date, ${count(night.games, "game", "games")}" + (night.durationLabel()?.let { " over $it" } ?: "")
        )
    }

    rivalry?.let { r ->
        val head = r.headline()
        out += YearFact(
            YearFactKind.RIVALRY,
            "${r.a} vs ${r.b} · ${count(r.games, "game", "games")} · $head",
            "${r.a} against ${r.b}, ${count(r.games, "game", "games")}. ${head.replace("–", " to ")}"
        )
    }

    yearTournamentLine(tournaments)?.let { (value, spoken) ->
        out += YearFact(YearFactKind.TOURNAMENTS, value, spoken)
    }

    if (races > 0) {
        val leaders = raceLeaders.map { it.name }
        val most = raceLeaders.firstOrNull()?.racesWon ?: 0
        val won = when {
            leaders.isEmpty() -> null
            races == 1 -> "${who(leaders)} won it"
            leaders.size == 1 -> "${leaders[0]} won $most"
            else -> "${who(leaders)} won $most each"
        }
        val value = listOfNotNull(count(races, "race", "races"), won).joinToString(" · ")
        out += YearFact(YearFactKind.RACES, value, listOfNotNull(count(races, "race", "races"), won).joinToString(", "))
    }

    busiestMonth?.let { month ->
        val name = month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        val games = count(busiestMonthGames, "game", "games")
        out += YearFact(YearFactKind.BUSIEST_MONTH, "$name · $games", "$name, $games")
    }
    return out
}

/**
 * What TalkBack reads for the review's summary: "2026 in review: 412 games over
 * 38 nights, 96 hr at the table. Champion of 2026: Ann, ..."
 */
fun YearReview.spokenSummary(): String {
    val time = tableTimeLabel(minutes)?.let { ", $it at the table" } ?: ""
    val champion = championSpoken()?.let { " $it" } ?: ""
    return "${title()}: ${count(games, "game", "games")} over ${count(nights, "night", "nights")}$time.$champion"
}

/**
 * The review for the group chat:
 *
 * ```
 * WhoStarts · 2026 in review
 * 412 games · 38 nights · 96 hr
 * Champion: Ann · 180–120 · 60%
 * MVP of the year: Bo · 9 of 30 nights
 * Best run: Cy · 9 in a row
 * ...
 *
 * 1. Ann · 180–120 · 60%
 * 2. Bo · ...
 * ```
 */
fun YearReview.shareText(zone: ZoneId): String =
    (
        listOfNotNull(
            "WhoStarts · ${title()}",
            subtitle(),
            championName()?.let { "Champion: $it · ${championStat()}" }
        ) + facts(zone).map { "${it.kind.label}: ${it.value}" } + "" + rankedShareLines(standings)
    ).joinToString("\n")
