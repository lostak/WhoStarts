package com.example.pooltracker

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Achievements: badges each player earns at the table, worked out from the games
 * themselves (every matchup, archived ones too, plus finished tournaments), so
 * nothing extra is saved: Undo, fixing a result, renaming or merging a player and
 * restoring a backup all keep them right by themselves.
 *
 * Each badge remembers when it was earned (the time of the game, race, night or
 * tournament that earned it, the first time), and the ones still to get show how
 * close the player is ("7 of 10").
 */

/** How rare a badge is: the medal colour on its tile, and which one the "X won" bar names first. */
enum class BadgeTier { BRONZE, SILVER, GOLD }

/** Which part of the game a badge is for, so the full list can be read in groups. */
enum class BadgeGroup { WINS, RUNS, RACES, NIGHTS, RIVALS }

/** Wins in a row a "Spoiler" has to end. */
const val SPOILER_MIN_RUN = 5

/** Rating points the loser must have over the winner for a "Giant killer". */
const val GIANT_KILLER_GAP = 100

/** Games behind (in what each side still needs) a race has to be won from for a "Comeback". */
const val COMEBACK_MIN_DEFICIT = 3

/** Games a "Flawless night" needs, every one of them won. */
const val FLAWLESS_MIN_GAMES = 5

/** "Night owl": a win from midnight up to this hour (local time). */
const val NIGHT_OWL_UNTIL_HOUR = 4

/**
 * Every badge, in the order the full list shows them. [title] is its name,
 * [requirement] what it takes, and [target] the count it needs (1 for a badge
 * you either have or haven't), so the ones still to get can show progress.
 */
enum class Badge(
    val title: String,
    val requirement: String,
    val target: Int,
    val tier: BadgeTier,
    val group: BadgeGroup,
    /** The unit progress is counted in, "7 of 10 wins"; null for a badge with no count. */
    private val unit: String? = null
) {
    FIRST_WIN("Off the mark", "Win a game", 1, BadgeTier.BRONZE, BadgeGroup.WINS),
    WINS_10("Double figures", "Win 10 games", 10, BadgeTier.BRONZE, BadgeGroup.WINS, "wins"),
    WINS_50("Half century", "Win 50 games", 50, BadgeTier.SILVER, BadgeGroup.WINS, "wins"),
    WINS_100("Century", "Win 100 games", 100, BadgeTier.GOLD, BadgeGroup.WINS, "wins"),
    HAT_TRICK("Hat trick", "Win 3 games in a row", 3, BadgeTier.BRONZE, BadgeGroup.RUNS, "in a row"),
    ON_FIRE("On fire", "Win 5 games in a row", 5, BadgeTier.SILVER, BadgeGroup.RUNS, "in a row"),
    UNSTOPPABLE("Unstoppable", "Win 10 games in a row", 10, BadgeTier.GOLD, BadgeGroup.RUNS, "in a row"),
    SPOILER("Spoiler", "End an opponent's run of $SPOILER_MIN_RUN+ wins", 1, BadgeTier.SILVER, BadgeGroup.RUNS),
    GIANT_KILLER("Giant killer", "Beat someone rated $GIANT_KILLER_GAP+ above you, one on one", 1, BadgeTier.SILVER, BadgeGroup.RUNS),
    BREAK_RUN("Break and run", "Break and clear the table", 1, BadgeTier.GOLD, BadgeGroup.RUNS),
    ON_BREAK("Golden break", "Win a game on the break", 1, BadgeTier.SILVER, BadgeGroup.RUNS),
    RACE_WIN("First past the post", "Win a race", 1, BadgeTier.BRONZE, BadgeGroup.RACES),
    CLEAN_SWEEP("Clean sweep", "Win a race to 3+ without dropping a game", 1, BadgeTier.SILVER, BadgeGroup.RACES),
    HILL_HILL("Hill-hill hero", "Win a race at hill-hill", 1, BadgeTier.SILVER, BadgeGroup.RACES),
    COMEBACK("Comeback", "Win a race from $COMEBACK_MIN_DEFICIT games down", 1, BadgeTier.GOLD, BadgeGroup.RACES),
    CHAMPION("Champion", "Win a tournament", 1, BadgeTier.GOLD, BadgeGroup.RACES),
    NIGHT_MVP("MVP", "Be the MVP of a night", 1, BadgeTier.SILVER, BadgeGroup.NIGHTS),
    FLAWLESS("Flawless night", "Win every game of a night ($FLAWLESS_MIN_GAMES+)", 1, BadgeTier.GOLD, BadgeGroup.NIGHTS),
    MARATHON("Marathon", "Play 20 games in one night", 20, BadgeTier.SILVER, BadgeGroup.NIGHTS, "games"),
    NIGHT_OWL("Night owl", "Win a game between midnight and ${NIGHT_OWL_UNTIL_HOUR}am", 1, BadgeTier.BRONZE, BadgeGroup.NIGHTS),
    REGULAR("Regular", "Play on 10 different nights", 10, BadgeTier.BRONZE, BadgeGroup.NIGHTS, "nights"),
    OLD_RIVALS("Old rivals", "Play 50 games against one person", 50, BadgeTier.GOLD, BadgeGroup.RIVALS, "games");

    /** "7 of 10 wins", or null for a badge with no count. */
    fun progressLabel(progress: Int): String? = unit?.let { "${progress.coerceAtMost(target)} of $target $it" }
}

/**
 * One badge for one player: when they earned it ([earnedAt], null if they
 * haven't yet) and how far along they are ([progress], out of [Badge.target]).
 */
data class BadgeStatus(val badge: Badge, val earnedAt: Long?, val progress: Int) {
    val earned: Boolean get() = earnedAt != null

    /** How close they are, 0..1 (1 once it's earned). */
    val fraction: Float get() = if (earned) 1f else (progress.toFloat() / badge.target).coerceIn(0f, 1f)
}

/** A player's badges, every one of them in [Badge] order. [name] is the leaderboard's spelling. */
data class PlayerBadges(val name: String, val statuses: List<BadgeStatus>) {
    /** The ones they've earned, newest first (ties in list order). */
    val earned: List<BadgeStatus> get() = statuses.filter { it.earned }.sortedByDescending { it.earnedAt }
    val earnedCount: Int get() = statuses.count { it.earned }

    /** The ones still to get, closest first, then in list order. */
    val locked: List<BadgeStatus> get() = statuses.filterNot { it.earned }.sortedByDescending { it.fraction }

    /** Up to [max] badges they're on their way to (some progress, not yet earned), closest first. */
    fun nextUp(max: Int = 2): List<BadgeStatus> = locked.filter { it.progress > 0 && it.badge.target > 1 }.take(max)

    fun status(badge: Badge): BadgeStatus = statuses[badge.ordinal]
}

/** Every player's badges, keyed by [playerKey]. */
class BadgeBook(val players: Map<String, PlayerBadges>) {
    /** [name]'s badges (any case or spacing), or none earned if they haven't played. */
    fun of(name: String): PlayerBadges =
        players[playerKey(name)] ?: PlayerBadges(name.trim(), Badge.values().map { BadgeStatus(it, null, 0) })

    /** Players by badges earned (most first), then by who got their latest one first, then name. */
    fun ranking(): List<PlayerBadges> = players.values
        .filter { it.earnedCount > 0 }
        .sortedWith(
            compareByDescending<PlayerBadges> { it.earnedCount }
                .thenBy { it.earned.firstOrNull()?.earnedAt ?: Long.MAX_VALUE }
                .thenBy { it.name.lowercase() }
        )

    /** Everyone's unlocks, newest first: (player's name, badge, when). */
    fun latestUnlocks(max: Int = 10): List<Unlock> = players.values
        .flatMap { p -> p.earned.map { Unlock(p.name, it.badge, it.earnedAt!!) } }
        .sortedWith(compareByDescending<Unlock> { it.at }.thenByDescending { it.badge.tier }.thenBy { it.player.lowercase() })
        .take(max)

    companion object {
        val EMPTY = BadgeBook(emptyMap())
    }
}

/** One badge someone earned, for "Latest unlocks". */
data class Unlock(val player: String, val badge: Badge, val at: Long)

/**
 * Everyone's badges from every game in [matchups] (archived ones too) and the
 * finished [tournaments]. Names match the leaderboard's way (case and spaces
 * don't matter) with the first spelling seen.
 *
 * Games are gone through once, in time order across every matchup, as the
 * nights and ratings are, so a run can hop between tables. Badges for a whole
 * night (MVP, Flawless night) wait until the night is over: no game within
 * [SESSION_GAP_MS] of [now], or a game night in [gameNights] that's been ended
 * (whose games make one night of their own, see [playedNights]). [zone] says
 * when midnight is for "Night owl".
 */
fun badgeBook(
    matchups: List<Matchup>,
    tournaments: List<TournamentState> = emptyList(),
    now: Long,
    zone: ZoneId,
    gameNights: List<GameNight> = emptyList()
): BadgeBook {
    class Tally(val name: String) {
        val earned = HashMap<Badge, Long>()
        val progress = HashMap<Badge, Int>()
        var wins = 0
        var run = 0
        var nights = 0
        var lastNight = -1
        var nightGames = 0
        val opponents = HashMap<String, Int>()

        fun earn(badge: Badge, at: Long) {
            val was = earned[badge]
            if (was == null || at < was) earned[badge] = at
        }
        fun reach(badge: Badge, value: Int, at: Long) {
            if (value > (progress[badge] ?: 0)) progress[badge] = value
            if (value >= badge.target) earn(badge, at)
        }
    }

    val tallies = LinkedHashMap<String, Tally>()
    fun tally(key: String, name: String) = tallies.getOrPut(key) { Tally(name) }

    class Game(val time: Long, val order: Int, val m: Int, val winner: Int, val how: HowWon?)
    val seatsOf = matchups.map { it.seats() }
    // Each team's players (keys), per matchup.
    val sidesOf = matchups.mapIndexed { i, m ->
        (1..m.teamCount).map { team -> seatsOf[i].filterValues { team in it.teams }.keys.toList() }
    }
    val games = ArrayList<Game>()
    matchups.forEachIndexed { i, m ->
        for ((key, seat) in seatsOf[i]) tally(key, seat.name)
        for (r in m.history) if (r.winnerTeam in 1..m.teamCount) games += Game(r.timestamp, games.size, i, r.winnerTeam, r.how)
    }
    games.sortWith(compareBy<Game> { it.time }.thenBy { it.order })

    val ratings = playerRatings(matchups)
    // Each matchup's current run (team, length), as the games come in.
    val runTeam = IntArray(matchups.size)
    val runLength = IntArray(matchups.size)
    var night = -1
    var lastTime = Long.MIN_VALUE

    for (g in games) {
        if (night < 0 || g.time - lastTime > SESSION_GAP_MS) night++
        lastTime = g.time
        val seats = seatsOf[g.m]
        val sides = sidesOf[g.m]
        val brokenRun = if (runTeam[g.m] != 0 && runTeam[g.m] != g.winner) runLength[g.m] else 0
        val brokenTeam = runTeam[g.m]
        val owlHour = Instant.ofEpochMilli(g.time).atZone(zone).hour < NIGHT_OWL_UNTIL_HOUR

        for ((key, seat) in seats) {
            val t = tallies.getValue(key)
            if (t.lastNight != night) {
                t.lastNight = night
                t.nights++
                t.nightGames = 0
                t.reach(Badge.REGULAR, t.nights, g.time)
            }
            t.nightGames++
            t.reach(Badge.MARATHON, t.nightGames, g.time)

            for ((other, otherSeat) in seats) {
                if (other == key || (seat.teams intersect otherSeat.teams).isNotEmpty()) continue
                val n = (t.opponents[other] ?: 0) + 1
                t.opponents[other] = n
                t.reach(Badge.OLD_RIVALS, n, g.time)
            }

            val won = g.winner in seat.teams
            if (!won) {
                t.run = 0
                continue
            }
            t.wins++
            t.run++
            for (b in listOf(Badge.FIRST_WIN, Badge.WINS_10, Badge.WINS_50, Badge.WINS_100)) t.reach(b, t.wins, g.time)
            for (b in listOf(Badge.HAT_TRICK, Badge.ON_FIRE, Badge.UNSTOPPABLE)) t.reach(b, t.run, g.time)
            if (owlHour) t.earn(Badge.NIGHT_OWL, g.time)
            if (g.how == HowWon.BREAK_RUN) t.earn(Badge.BREAK_RUN, g.time)
            if (g.how == HowWon.ON_BREAK) t.earn(Badge.ON_BREAK, g.time)
            if (brokenRun >= SPOILER_MIN_RUN && brokenTeam !in seat.teams) t.earn(Badge.SPOILER, g.time)
        }

        // Giant killer: one on one, against a settled rating at least GIANT_KILLER_GAP above the winner's.
        if (sides.size == 2 && sides.all { it.size == 1 }) {
            val winner = sides[g.winner - 1][0]
            val loser = sides[2 - g.winner][0]
            if (winner != loser) {
                val w = ratings.getValue(winner)
                val l = ratings.getValue(loser)
                if (l.gamesBefore(g.time) >= RATING_SETTLED_GAMES && l.ratingAt(g.time) - w.ratingAt(g.time) >= GIANT_KILLER_GAP) {
                    tallies.getValue(winner).earn(Badge.GIANT_KILLER, g.time)
                }
            }
        }

        if (runTeam[g.m] == g.winner) runLength[g.m]++ else {
            runTeam[g.m] = g.winner
            runLength[g.m] = 1
        }
    }

    // Races: won, clean sweeps, hill-hill deciders and comebacks.
    matchups.forEachIndexed { i, m ->
        for ((state, deficit) in m.finishedRacesWithDeficit()) {
            val winner = state.winner ?: continue
            val ended = state.endedAt ?: continue
            val others = state.scores.indices.map { it + 1 }.filter { it != winner }
            val sweep = state.targetFor(winner) >= 3 && others.all { state.scores[it - 1] == 0 }
            val hillHill = state.target >= 2 && others.all { state.scores[it - 1] == state.targetFor(it) - 1 }
            for ((key, seat) in seatsOf[i]) {
                if (winner !in seat.teams) continue
                val t = tallies.getValue(key)
                t.earn(Badge.RACE_WIN, ended)
                if (sweep) t.earn(Badge.CLEAN_SWEEP, ended)
                if (hillHill) t.earn(Badge.HILL_HILL, ended)
                if (deficit >= COMEBACK_MIN_DEFICIT) t.earn(Badge.COMEBACK, ended)
            }
        }
    }

    // Finished nights: the MVP, and anyone who won every game of 5 or more.
    for (night in playedNights(matchups, gameNights)) {
        if (!night.isOver(now)) continue
        val s = night.session
        for (st in s.standings) {
            if (st.games >= FLAWLESS_MIN_GAMES && st.wins == st.games) tallies[playerKey(st.name)]?.earn(Badge.FLAWLESS, s.end)
        }
        if (s.games >= RECAP_MIN_GAMES) {
            for (mvp in s.recap().mvps) tallies[playerKey(mvp.name)]?.earn(Badge.NIGHT_MVP, s.end)
        }
    }

    // Tournaments won.
    for (f in finishedTournaments(tournaments)) {
        val key = playerKey(f.champion)
        tally(key, f.champion).earn(Badge.CHAMPION, f.finishedAt)
    }

    return BadgeBook(tallies.mapValues { (_, t) ->
        PlayerBadges(t.name, Badge.values().map { b ->
            val earned = t.earned[b]
            BadgeStatus(b, earned, if (earned != null) b.target else (t.progress[b] ?: 0).coerceAtMost(b.target))
        })
    })
}

/** How many games of this track were played before [time]. */
internal fun RatingTrack.gamesBefore(time: Long): Int {
    var lo = 0
    var hi = points.size
    while (lo < hi) {
        val mid = (lo + hi) / 2
        if (points[mid].timestamp < time) lo = mid + 1 else hi = mid
    }
    return lo
}

/** [RatingTrack.ratingBefore] by binary search, for going through every game. */
internal fun RatingTrack.ratingAt(time: Long): Int {
    val n = gamesBefore(time)
    return (if (n == 0) START_RATING.toDouble() else points[n - 1].rating).roundToInt()
}

/**
 * Each finished race with the most games its winner was ever behind: the most,
 * at any point before the deciding game, that the winner still needed over the
 * team needing the fewest (so a handicap counts: racing to 3 against a race to
 * 5 at 0–0 is 2 games ahead, not level).
 */
internal fun Matchup.finishedRacesWithDeficit(): List<Pair<RaceState, Int>> {
    val states = raceStates()
    if (states.none { it.isOver }) return emptyList()
    val ordered = races.sortedBy { it.startedAt }
    return states.mapIndexedNotNull { i, state ->
        val winner = state.winner ?: return@mapIndexedNotNull null
        val ended = state.endedAt ?: return@mapIndexedNotNull null
        val until = ordered.getOrNull(i + 1)?.startedAt ?: Long.MAX_VALUE
        val scores = IntArray(teamCount)
        fun deficit(): Int {
            val need = { team: Int -> state.targetFor(team) - scores[team - 1] }
            val best = (1..teamCount).filter { it != winner }.minOfOrNull(need) ?: return 0
            return need(winner) - best
        }
        var worst = deficit()
        for (r in history) {
            if (r.timestamp < state.race.startedAt || r.timestamp >= until || r.timestamp > ended) continue
            if (r.winnerTeam !in 1..teamCount) continue
            scores[r.winnerTeam - 1]++
            if (scores[winner - 1] >= state.targetFor(winner)) break
            worst = maxOf(worst, deficit())
        }
        state to worst
    }
}

private fun day(ms: Long, zone: ZoneId, locale: Locale): String =
    Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))

/**
 * The line under a badge's name: what it takes, then when it was earned or how
 * far along they are. "Win 10 games · 14 Dec 2026", "Win 10 games · 7 of 10 wins".
 */
fun BadgeStatus.detailLine(zone: ZoneId, locale: Locale = Locale.getDefault()): String {
    val after = when {
        earnedAt != null -> day(earnedAt, zone, locale)
        else -> badge.progressLabel(progress)
    }
    return if (after == null) badge.requirement else "${badge.requirement} · $after"
}

/**
 * What sits beside a badge's name on its row: the date it was earned, how far
 * along a badge with a count is ("7 of 10"), or null for one with no count yet.
 * The requirement goes on the line under it, so at a large font size the date
 * or progress stays in view while a long requirement ends in "…".
 */
fun BadgeStatus.statusLabel(zone: ZoneId, locale: Locale = Locale.getDefault()): String? = when {
    earnedAt != null -> day(earnedAt, zone, locale)
    badge.target > 1 -> "${progress.coerceAtMost(badge.target)} of ${badge.target}"
    else -> null
}

/** What TalkBack reads for a badge: "Hat trick, earned 14 Dec 2026. Win 3 games in a row." */
fun BadgeStatus.spoken(zone: ZoneId, locale: Locale = Locale.getDefault()): String {
    val state = when {
        earnedAt != null -> "earned ${day(earnedAt, zone, locale)}"
        else -> badge.progressLabel(progress)?.let { "not yet, $it" } ?: "not yet"
    }
    return "${badge.title}, $state. ${badge.requirement}."
}

/** "9 of 20" */
fun PlayerBadges.countLabel(): String = "$earnedCount of ${Badge.values().size}"

/**
 * The text Share sends for a player's badges:
 *
 * ```
 * Ann · 9 of 20 achievements
 * Champion · Win a tournament · 12 Dec 2026
 * ...
 *
 * Next up
 * Century · 87 of 100 wins
 * ```
 */
fun PlayerBadges.shareText(zone: ZoneId, locale: Locale = Locale.getDefault()): String {
    val head = "$name · ${countLabel()} achievements"
    val got = earned.map { "${it.badge.title} · ${it.detailLine(zone, locale)}" }
    val next = nextUp(3).mapNotNull { s -> s.badge.progressLabel(s.progress)?.let { "${s.badge.title} · $it" } }
    val lines = mutableListOf(head)
    lines += got
    if (next.isNotEmpty()) {
        lines += ""
        lines += "Next up"
        lines += next
    }
    lines += ""
    lines += "WhoStarts"
    return lines.joinToString("\n")
}

/**
 * The badges the game at [time] just earned for [players] (player keys, the
 * matchup's), best first: gold, then silver, then bronze, then list order.
 * Partners who earn the same badge together are named together. Night badges
 * (MVP, Flawless night) are earned once the night is over, so they never come
 * up here.
 */
fun BadgeBook.unlockedAt(time: Long, players: Collection<String>): List<Pair<List<String>, Badge>> {
    val byBadge = LinkedHashMap<Badge, MutableList<String>>()
    for (key in players) {
        val p = this.players[key] ?: continue
        for (s in p.statuses) if (s.earnedAt == time) byBadge.getOrPut(s.badge) { mutableListOf() } += p.name
    }
    return byBadge.entries
        .sortedWith(compareByDescending<Map.Entry<Badge, MutableList<String>>> { it.key.tier }.thenBy { it.key.ordinal })
        .map { it.value.toList() to it.key }
}

/**
 * What the "X won" bar adds when the game just saved in [matchup] earned a
 * badge: "Ann unlocks Hat trick", "Ann & Di unlock Clean sweep", with "+1 more"
 * when it earned others too. Null when it earned none.
 */
fun BadgeBook.unlockCallout(matchup: Matchup): String? {
    val last = matchup.history.lastOrNull() ?: return null
    val unlocked = unlockedAt(last.timestamp, matchup.seats().keys)
    val (names, badge) = unlocked.firstOrNull() ?: return null
    val who = names.joinToString(" & ")
    val verb = if (names.size == 1) "unlocks" else "unlock"
    val more = unlocked.size - 1
    return "$who $verb ${badge.title}" + if (more > 0) " +$more more" else ""
}

/** The "X won" bar's text with any badge the game earned added on the end. */
fun withUnlockCallout(message: String, callout: String?): String =
    if (callout == null) message else "$message · $callout"

/** The trophy room's line under a player: "Latest: Hat trick · 14 Dec 2026". */
fun PlayerBadges.latestLine(zone: ZoneId, locale: Locale = Locale.getDefault()): String {
    val latest = earned.firstOrNull() ?: return "No achievements yet"
    return "Latest: ${latest.badge.title} · ${day(latest.earnedAt!!, zone, locale)}"
}

/** What TalkBack reads for a trophy room row: "Ann: 9 of 20 achievements. Latest: Hat trick, 14 Dec 2026". */
fun PlayerBadges.spokenSummary(zone: ZoneId, locale: Locale = Locale.getDefault()): String {
    val latest = earned.firstOrNull()?.let { ". Latest: ${it.badge.title}, ${day(it.earnedAt!!, zone, locale)}" } ?: ""
    return "$name: ${countLabel()} achievements$latest"
}

/** "14 Dec 2026" */
fun Unlock.dateLabel(zone: ZoneId, locale: Locale = Locale.getDefault()): String = day(at, zone, locale)

/** "Ann earned Hat trick on 14 Dec 2026: win 3 games in a row" */
fun Unlock.spoken(zone: ZoneId, locale: Locale = Locale.getDefault()): String =
    "$player earned ${badge.title} on ${day(at, zone, locale)}: ${badge.requirement.replaceFirstChar { it.lowercase() }}"

/**
 * The trophy room as text for Share and Copy:
 *
 * ```
 * WhoStarts · Achievements
 * 1. Ann · 9 of 20
 * 2. Bo · 6 of 20
 *
 * Latest unlocks
 * Ann · Hat trick · 14 Dec 2026
 * ```
 *
 * Players level on badges share a place.
 */
fun BadgeBook.shareText(zone: ZoneId, locale: Locale = Locale.getDefault(), unlocks: Int = 5): String {
    val ranked = ranking()
    val lines = mutableListOf("WhoStarts · Achievements")
    var place = 0
    ranked.forEachIndexed { i, p ->
        if (i == 0 || p.earnedCount != ranked[i - 1].earnedCount) place = i + 1
        lines += "$place. ${p.name} · ${p.countLabel()}"
    }
    val latest = latestUnlocks(unlocks)
    if (latest.isNotEmpty()) {
        lines += ""
        lines += "Latest unlocks"
        latest.forEach { lines += "${it.player} · ${it.badge.title} · ${day(it.at, zone, locale)}" }
    }
    return lines.joinToString("\n")
}

/** Everyone's unlocks from [start] to [end] (inclusive), oldest first; at the same moment the rarer first. */
fun BadgeBook.unlocksBetween(start: Long, end: Long): List<Unlock> = players.values
    .flatMap { p -> p.earned.filter { it.earnedAt!! in start..end }.map { Unlock(p.name, it.badge, it.earnedAt!!) } }
    .sortedWith(compareBy<Unlock> { it.at }.thenByDescending { it.badge.tier }.thenBy { it.badge.ordinal })

/**
 * The night's recap line for the badges earned that night, by player in the
 * order they got their first one, each player's rarest first: "Ann: MVP and
 * Hat trick · Bo: Off the mark", with "· +2 more" past [maxPlayers] players.
 * Null when nobody earned one.
 */
fun BadgeBook.nightLine(start: Long, end: Long, maxPlayers: Int = 3): String? {
    val unlocks = unlocksBetween(start, end)
    if (unlocks.isEmpty()) return null
    val byPlayer = LinkedHashMap<String, MutableList<Badge>>()
    for (u in unlocks) byPlayer.getOrPut(u.player) { mutableListOf() } += u.badge
    val parts = byPlayer.entries.take(maxPlayers).map { (player, badges) ->
        val titles = badges.sortedWith(compareByDescending<Badge> { it.tier }.thenBy { it.ordinal }).map { it.title }
        "$player: " + when (titles.size) {
            1 -> titles[0]
            else -> titles.dropLast(1).joinToString(", ") + " and " + titles.last()
        }
    }
    val more = byPlayer.size - maxPlayers
    return parts.joinToString(" · ") + if (more > 0) " · +$more more" else ""
}
