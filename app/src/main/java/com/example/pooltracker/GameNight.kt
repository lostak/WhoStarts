package com.example.pooltracker

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Game night: a session started on purpose. Pick who's playing, log each game
 * with one tap from the night's screen (or the matchup cards, as ever), watch
 * the night's standings and its MVP as it goes, then end the night to get its
 * recap (MVP, best run, races, the badges earned) straight away, ready to share.
 *
 * A night counts every game played from [GameNight.startedAt] until it ends,
 * in every matchup, so a game saved on a card or the home-screen widget counts
 * as well; anyone who plays without being on the list joins the standings.
 */

/** Players a game night needs. */
const val GAME_NIGHT_MIN_PLAYERS = 2

/** Nights kept on the phone (the oldest go first); each is a few names and two times. */
const val GAME_NIGHTS_KEPT = 100

/**
 * One game night: who's playing ([players], as they were picked), when it
 * started, and when it ended (null while it's on).
 */
data class GameNight(
    val id: String = UUID.randomUUID().toString(),
    val startedAt: Long,
    val players: List<String>,
    val endedAt: Long? = null,
    /** The table's line, when they're playing winner stays on (see WinnerStays.kt). */
    val stays: WinnerStays? = null
) {
    val isOn: Boolean get() = endedAt == null
}

/** [names] tidied up ("  ann  " → "ann") with blanks and repeats (any case) dropped, in order. */
fun nightRoster(names: List<String>): List<String> =
    names.map { cleanPlayerName(it) }.filter { it.isNotEmpty() }.distinctBy { playerKey(it) }

/** A new game night for [players] from [startAt], or null with fewer than [GAME_NIGHT_MIN_PLAYERS]. */
fun newGameNight(players: List<String>, startAt: Long, id: String = UUID.randomUUID().toString()): GameNight? {
    val roster = nightRoster(players)
    if (roster.size < GAME_NIGHT_MIN_PLAYERS) return null
    return GameNight(id = id, startedAt = startAt, players = roster)
}

/** The night on now, if any: the latest one that hasn't ended. */
fun List<GameNight>.onNow(): GameNight? = lastOrNull { it.isOn }

/** The night that ended last, if any. */
fun List<GameNight>.lastEnded(): GameNight? = filter { it.endedAt != null }.maxByOrNull { it.endedAt!! }

/** The latest game in [matchups] played at or after [from], or null. */
internal fun lastGameSince(matchups: List<Matchup>, from: Long): Long? =
    matchups.maxOfOrNull { m -> m.history.maxOfOrNull { it.timestamp } ?: Long.MIN_VALUE }
        ?.takeIf { it != Long.MIN_VALUE && it >= from }

/**
 * A night left on by mistake ends by itself: once nothing has been played for
 * [SESSION_STALE_MS] (when the Tonight card would have gone), it's over as of its
 * last game (or its start, if nobody played). Unchanged otherwise.
 */
fun GameNight.autoEnded(matchups: List<Matchup>, now: Long): GameNight {
    if (!isOn) return this
    val last = lastGameSince(matchups, startedAt) ?: startedAt
    return if (now - last > SESSION_STALE_MS) copy(endedAt = last) else this
}

/** The night's games so far (or all of them, once it's ended), as a session from its start. */
fun GameNight.session(matchups: List<Matchup>, now: Long): Session =
    sessionBetween(matchups, startedAt, endedAt ?: maxOf(now, startedAt))

/**
 * One line of the night's standings. [run] is the winning run they're on
 * tonight (0 after a loss), counted across every table in the order played.
 * [rank] is shared by players level on wins, win rate and races won (the MVP's
 * order), null for someone who hasn't played yet. [guest] marks someone who
 * played tonight without being on the night's list.
 */
data class NightStanding(
    val name: String,
    val games: Int,
    val wins: Int,
    val races: Int,
    val racesWon: Int,
    val run: Int,
    val rank: Int?,
    val guest: Boolean
) {
    val losses: Int get() = games - wins
    val winPercent: Int get() = if (games == 0) 0 else Math.round(wins * 100.0 / games).toInt()
}

/** The night's order, as for its MVP: most wins, then best win rate, then most races won. */
private val nightStandingOrder = compareByDescending<NightStanding> { it.wins }
    .thenByDescending { it.wins.toDouble() / maxOf(it.games, 1) }
    .thenByDescending { it.racesWon }

/** Each of [names]' results in [matchups] in the order they were played: true for a win. */
internal fun formInOrder(matchups: List<Matchup>, name: String): List<Boolean> {
    val key = playerKey(name)
    return matchups.flatMap { m ->
        val seat = m.seats()[key] ?: return@flatMap emptyList()
        m.history.map { it.timestamp to (it.winnerTeam in seat.teams) }
    }.sortedBy { it.first }.map { it.second }
}

/**
 * The night's standings from its [session]: everyone who's played, best first
 * (sharing a place when level), then the rest of the night's list, who haven't
 * played yet, in the order they were picked. Names are spelt as on the list.
 */
fun GameNight.standings(session: Session): List<NightStanding> {
    val rosterKeys = players.associateBy { playerKey(it) }
    val played = session.standings.filter { it.games > 0 }.map { s ->
        val key = playerKey(s.name)
        val form = formInOrder(session.matchups, s.name)
        NightStanding(
            name = rosterKeys[key] ?: s.name,
            games = s.games,
            wins = s.wins,
            races = s.races,
            racesWon = s.racesWon,
            run = form.asReversed().takeWhile { it }.size,
            rank = null,
            guest = key !in rosterKeys
        )
    }.sortedWith(nightStandingOrder.thenBy { it.name.lowercase() })
    val ranked = played.mapIndexed { i, s ->
        val first = played.indexOfFirst { nightStandingOrder.compare(it, s) == 0 }
        s.copy(rank = (if (first == -1) i else first) + 1)
    }
    val playedKeys = played.map { playerKey(it.name) }.toSet()
    val waiting = players.filter { playerKey(it) !in playedKeys }
        .map { NightStanding(it, 0, 0, 0, 0, 0, null, guest = false) }
    return ranked + waiting
}

/** A standings row's detail: "3 in a row", "Races won 1 of 2", "Joined tonight", or "Not played yet". */
fun NightStanding.detailLine(): String {
    if (games == 0) return "Not played yet"
    val parts = mutableListOf<String>()
    if (run >= 2) parts += "$run in a row"
    if (races > 0) parts += "Races won $racesWon of $races"
    if (guest) parts += "Joined tonight"
    return parts.joinToString(" · ").ifEmpty { if (games == 1) "1 game" else "$games games" }
}

/** TalkBack: "1st, Ann: 4 wins, 1 loss, 80 percent. 3 in a row." or "Cy: not played yet." */
fun NightStanding.spoken(): String {
    if (games == 0) return "$name: not played yet."
    val place = rank?.let { "${ordinal(it)}, " } ?: ""
    val w = if (wins == 1) "1 win" else "$wins wins"
    val l = if (losses == 1) "1 loss" else "$losses losses"
    return "$place$name: $w, $l, $winPercent percent. ${detailLine()}."
}

/**
 * The night's banner: "MVP so far · Ann · 4–1 · 80%" once there's an MVP
 * (3 games or more, as for a recap), otherwise who leads ("Ann leads with 2
 * wins", "No winner yet"), or "No games yet" before the first one.
 */
fun NightRecap.liveLeader(): Pair<String, String?> {
    if (session.games == 0) return "No games yet" to null
    val name = mvpName()
    return if (name != null) name to mvpStat() else (noMvpLine() ?: session.headline()) to null
}

/**
 * One table on the night's screen: a matchup the night's players play in, and
 * how many games each team has won tonight ([scores], in team order).
 */
data class NightTable(val matchup: Matchup, val scores: List<Int>) {
    val games: Int get() = scores.sum()
}

/**
 * The tables for a night: every matchup played since it started (archived or
 * not), and every other matchup on the home screen whose players are all on the
 * night's list. Played tonight first, most recent first, then the rest by when
 * they were last played.
 */
fun GameNight.tables(matchups: List<Matchup>, now: Long): List<NightTable> {
    val end = endedAt ?: maxOf(now, startedAt)
    val roster = players.map { playerKey(it) }.toSet()
    fun lastTonight(m: Matchup) = m.history.filter { it.timestamp in startedAt..end }.maxOfOrNull { it.timestamp }
    return matchups.mapNotNull { m ->
        val tonight = lastTonight(m)
        val keys = m.seats().keys
        val ours = !m.archived && keys.isNotEmpty() && roster.containsAll(keys)
        if (tonight == null && !ours) return@mapNotNull null
        val scores = (1..m.teams.size).map { team -> m.history.count { it.timestamp in startedAt..end && it.winnerTeam == team } }
        Triple(NightTable(m, scores), tonight, m.history.maxOfOrNull { it.timestamp })
    }.sortedWith(
        compareByDescending<Triple<NightTable, Long?, Long?>> { it.second ?: Long.MIN_VALUE }
            .thenByDescending { it.third ?: Long.MIN_VALUE }
            .thenBy { it.first.matchup.title().lowercase() }
    ).map { it.first }
}

/** "2–1 tonight", or "3–2–0" for three teams; null before they've played tonight. */
fun NightTable.tonightLabel(): String? = if (games == 0) null else scores.joinToString("–") + " tonight"

/**
 * The line under a table's name: tonight's score, any race being played and who
 * breaks next: "2–1 tonight · Race to 5 · 2–1 · Bo breaks", "Not played tonight · Ann breaks".
 */
fun NightTable.detailLine(): String {
    val race = matchup.currentRace()?.let { "Race to ${it.lengthLabel()} · ${it.scoreLabel()}" }
    val breaker = matchup.nextBreaker()?.let { "${matchup.teamName(it)} breaks" }
    return listOfNotNull(tonightLabel() ?: "Not played tonight", race, breaker).joinToString(" · ")
}

/**
 * Who should play next: the two players on the night's list who've played the
 * fewest games tonight, then who've met each other least tonight, then who've
 * waited longest since their last game (not played yet first), then the order
 * they were picked. Null with fewer than 3 players (it's always the same two).
 */
fun GameNight.nextUp(session: Session): Pair<String, String>? {
    if (players.size < 3) return null
    val games = HashMap<String, Int>()
    val lastPlayed = HashMap<String, Long>()
    val met = HashMap<Pair<String, String>, Int>()
    for (m in session.matchups) {
        val seats = m.seats()
        for ((key, _) in seats) {
            games[key] = (games[key] ?: 0) + m.history.size
            m.history.maxOfOrNull { it.timestamp }?.let { t -> lastPlayed[key] = maxOf(lastPlayed[key] ?: Long.MIN_VALUE, t) }
        }
        for ((a, sa) in seats) for ((b, sb) in seats) {
            if (a < b && sa.teams != sb.teams) met[a to b] = (met[a to b] ?: 0) + m.history.size
        }
    }
    val keys = players.map { playerKey(it) }
    var best: Pair<Int, Int>? = null
    var bestScore: List<Long>? = null
    for (i in keys.indices) for (j in i + 1 until keys.size) {
        val a = keys[i]
        val b = keys[j]
        val pair = if (a < b) a to b else b to a
        val score = listOf(
            ((games[a] ?: 0) + (games[b] ?: 0)).toLong(),
            (met[pair] ?: 0).toLong(),
            maxOf(lastPlayed[a] ?: Long.MIN_VALUE, lastPlayed[b] ?: Long.MIN_VALUE)
        )
        if (bestScore == null || compareScores(score, bestScore) < 0) {
            best = i to j
            bestScore = score
        }
    }
    return best?.let { (i, j) -> players[i] to players[j] }
}

private fun compareScores(a: List<Long>, b: List<Long>): Int {
    for (k in a.indices) if (a[k] != b[k]) return a[k].compareTo(b[k])
    return 0
}

/**
 * Whether [m] is a plain one-on-one matchup between exactly these two players
 * (any order, any case).
 */
internal fun Matchup.isOneOnOne(a: String, b: String): Boolean =
    playerKey(a) != playerKey(b) && oneOnOneKeys()?.toList()?.toSet() == setOf(playerKey(a), playerKey(b))

/**
 * The matchup for [a] against [b], one on one: their existing one (the most
 * recently played, brought back from the archive if need be), or a new one.
 * Null when [a] and [b] are the same player.
 */
fun pairingMatchup(matchups: List<Matchup>, a: String, b: String, newId: () -> String = { UUID.randomUUID().toString() }): Matchup? {
    if (playerKey(a) == playerKey(b) || cleanPlayerName(a).isEmpty() || cleanPlayerName(b).isEmpty()) return null
    val existing = matchups.filter { it.isOneOnOne(a, b) }
        .sortedWith(compareBy<Matchup> { it.archived }.thenByDescending { m -> m.history.maxOfOrNull { it.timestamp } ?: Long.MIN_VALUE })
        .firstOrNull()
    return existing?.copy(archived = false)
        ?: Matchup(id = newId(), teams = listOf(Team(players = listOf(cleanPlayerName(a))), Team(players = listOf(cleanPlayerName(b)))))
}

/**
 * The night so far, for the group chat:
 *
 * ```
 * WhoStarts · Game night · 7 games · 1 hr 40 min
 * MVP so far: Ann · 4–1 · 80%
 * Best run: Ann · 3 in a row
 *
 * 1. Ann · 4–1 · 80%
 * 2. Bo · 2–3 · 40%
 * Not played yet: Cy
 * ```
 */
fun GameNight.liveShareText(recap: NightRecap, standings: List<NightStanding>, line: TableLine? = null): String {
    val (leader, stat) = recap.liveLeader()
    val leaderLine = if (recap.mvps.isNotEmpty()) "MVP so far: $leader · $stat" else leader
    val played = standings.filter { it.games > 0 }.map { s ->
        val place = s.rank?.let { "$it. " } ?: ""
        val races = if (s.races == 0) "" else " · races ${s.racesWon} of ${s.races}"
        "$place${s.name} · ${s.wins}–${s.losses} · ${s.winPercent}%$races"
    }
    val waiting = standings.filter { it.games == 0 }.map { it.name }
    return (
        listOfNotNull(
            "WhoStarts · Game night · ${recap.session.gamesAndLength()}",
            leaderLine,
            recap.bestRunLine()?.let { "Best run: $it" },
            recap.session.raceLine(),
            recap.session.finishesLine(),
            ""
        ) + (line?.shareLines()?.takeIf { it.isNotEmpty() }?.plus("") ?: emptyList()) + played + listOfNotNull(waiting.takeIf { it.isNotEmpty() }?.let { "Not played yet: " + it.joinToString(", ") })
    ).joinToString("\n").trimEnd()
}

/**
 * The recap card's night at [now]. A game night that's been ended shows its
 * recap straight away, until [RECAP_WINDOW_MS] after it ended, a game is played
 * after it, or its × is used ([dismissedStart] is the start of the night or
 * session whose recap was closed); it takes the place of the automatic recap of
 * the same games, so that night is never summed up twice. While a game night is
 * on there's no recap. Otherwise it's the automatic recap ([nightRecap]).
 */
fun homeRecap(matchups: List<Matchup>, nights: List<GameNight>, now: Long, dismissedStart: Long? = null): NightRecap? {
    if (nights.onNow() != null) return null
    val latest = latestSessionBounds(matchups) ?: return null
    val last = nights.lastEnded()
    if (last != null && latest.last <= last.endedAt!!) {
        val end = last.endedAt
        if (now - end <= RECAP_WINDOW_MS && dismissedStart != last.startedAt) {
            val s = sessionBetween(matchups, last.startedAt, end)
            if (s.games > 0) return s.recap().copy(gameNight = true)
        }
    }
    // The automatic recap never sums up games a game night already did.
    if (nights.any { it.covers(latest.first, latest.last) }) return null
    return nightRecap(matchups, now, dismissedStart)
}

/** Whether this night has ended and its time overlaps [from]..[to]. */
private fun GameNight.covers(from: Long, to: Long): Boolean =
    endedAt != null && from <= endedAt && to >= startedAt

/**
 * Whether the Tonight card shows: not while a game night is on (its own card
 * takes the top of the home screen), nor once a game night that covered this
 * session has ended (its recap does).
 */
fun tonightCardShows(session: Session?, nights: List<GameNight>): Boolean {
    if (session == null) return false
    if (nights.onNow() != null) return false
    return nights.none { it.covers(session.end, session.end) }
}

/** A night for the MVP and the night badges: its games, and whether it's a game night that was ended. */
data class PlayedNight(val session: Session, val gameNight: Boolean) {
    /** Over, so its MVP counts: a game night once ended, otherwise once nothing's been played for [SESSION_GAP_MS]. */
    fun isOver(now: Long): Boolean = gameNight || now - session.end > SESSION_GAP_MS
}

/**
 * Every night in [matchups], oldest first, for MVPs and night badges: each
 * ended game night's games (from its start to its end), and the sessions found
 * by the gaps between all the other games. A game belongs to one night only, so
 * a game night's MVP is its MVP everywhere (recap, badges, player cards, the
 * year in review), even when it began partway through an evening.
 */
fun playedNights(matchups: List<Matchup>, gameNights: List<GameNight> = emptyList()): List<PlayedNight> {
    val ended = gameNights.filter { it.endedAt != null }.sortedBy { it.startedAt }
    if (ended.isEmpty()) return allSessions(matchups).map { PlayedNight(it, false) }
    val starts = LongArray(ended.size) { ended[it].startedAt }
    fun inNight(t: Long): Boolean {
        // The last night that began at or before t, if t is before its end.
        var lo = 0
        var hi = starts.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (starts[mid] <= t) { found = mid; lo = mid + 1 } else hi = mid - 1
        }
        // Nights can't overlap, but check the one before too in case two share a start.
        return (found downTo maxOf(0, found - 1)).any { i -> i >= 0 && t <= ended[i].endedAt!! && t >= ended[i].startedAt }
    }
    val rest = matchups.map { m ->
        if (m.history.none { inNight(it.timestamp) }) m
        else m.copy(history = m.history.filterNot { inNight(it.timestamp) }.toMutableList())
    }
    val byGaps = allSessions(rest).map { PlayedNight(it, false) }
    val byHand = ended.map { sessionBetween(matchups, it.startedAt, it.endedAt!!) }.filter { it.games > 0 }.map { PlayedNight(it, true) }
    return (byGaps + byHand).sortedBy { it.session.start }
}

/** Every night with [from]'s name on its list renamed to [to] (a rename or merge from a player card). */
fun List<GameNight>.withPlayerRenamed(from: String, to: String): List<GameNight> {
    val key = playerKey(from)
    val clean = cleanPlayerName(to)
    return map { n ->
        if (n.players.none { playerKey(it) == key }) n
        else n.copy(
            players = nightRoster(n.players.map { if (playerKey(it) == key) clean else it }),
            stays = n.stays?.renamed(key, clean)
        )
    }
}

/** Past nights, newest first, that had at least one game: for the "Past game nights" list. */
fun pastGameNights(nights: List<GameNight>, matchups: List<Matchup>): List<Pair<GameNight, NightRecap>> =
    nights.filter { it.endedAt != null }
        .sortedByDescending { it.startedAt }
        .mapNotNull { n ->
            val s = sessionBetween(matchups, n.startedAt, n.endedAt!!)
            if (s.games == 0) null else n to s.recap().copy(gameNight = true)
        }

/** Players to offer when starting a night: tonight's first, then by who played most recently. */
fun nightCandidates(matchups: List<Matchup>): List<String> {
    val last = HashMap<String, Pair<String, Long>>()
    for (m in matchups) {
        val at = m.history.maxOfOrNull { it.timestamp } ?: Long.MIN_VALUE
        for ((key, seat) in m.seats()) {
            val prev = last[key]
            if (prev == null || at > prev.second) last[key] = (prev?.first ?: seat.name) to at
        }
    }
    return last.values.sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first.lowercase() }).map { it.first }
}

/** The saved JSON for [nights] (the newest [GAME_NIGHTS_KEPT]). */
fun encodeGameNights(nights: List<GameNight>): String {
    val arr = JSONArray()
    for (n in nights.takeLast(GAME_NIGHTS_KEPT)) {
        val obj = JSONObject()
            .put("id", n.id)
            .put("startedAt", n.startedAt)
            .put("players", JSONArray(n.players))
        if (n.endedAt != null) obj.put("endedAt", n.endedAt)
        if (n.stays != null) obj.put("winnerStays", n.stays.toJson())
        arr.put(obj)
    }
    return arr.toString()
}

/**
 * Game nights from saved JSON, oldest first. A night that doesn't make sense
 * (no id, under two players, ending before it began, a repeated id) is skipped
 * rather than failing the rest, and only the latest night can still be on.
 */
fun decodeGameNights(json: String?): List<GameNight> {
    if (json.isNullOrBlank()) return emptyList()
    val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    val out = mutableListOf<GameNight>()
    for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val id = obj.optString("id", "")
        if (id.isBlank() || out.any { it.id == id }) continue
        if (!obj.has("startedAt")) continue
        val started = obj.optLong("startedAt", -1L).takeIf { it >= 0 } ?: continue
        val players = obj.optJSONArray("players")?.let { a -> nightRoster((0 until a.length()).map { a.optString(it, "") }) } ?: continue
        if (players.size < GAME_NIGHT_MIN_PLAYERS) continue
        val ended = if (obj.has("endedAt") && !obj.isNull("endedAt")) obj.optLong("endedAt", -1L).takeIf { it >= started } ?: continue else null
        out += GameNight(id, started, players, ended, winnerStaysFrom(obj.optJSONObject("winnerStays")))
    }
    return tidyNights(out)
}

/**
 * [nights] oldest first, the newest [GAME_NIGHTS_KEPT], with only the latest
 * still on: any earlier night left open ends where the next one began.
 */
private fun tidyNights(nights: List<GameNight>): List<GameNight> {
    val out = nights.sortedBy { it.startedAt }.toMutableList()
    for (i in 0 until out.size - 1) {
        if (out[i].endedAt == null) out[i] = out[i].copy(endedAt = maxOf(out[i].startedAt, out[i + 1].startedAt))
    }
    return out.takeLast(GAME_NIGHTS_KEPT)
}

/**
 * Merging a backup: this phone's nights, plus the backup's that it doesn't have
 * (by id). A night on both keeps this phone's version.
 */
fun mergeGameNights(current: List<GameNight>, incoming: List<GameNight>): List<GameNight> {
    val ids = current.map { it.id }.toSet()
    return tidyNights(current + incoming.filter { it.id !in ids })
}
