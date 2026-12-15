package com.example.pooltracker

import java.util.UUID
import kotlin.random.Random

/**
 * Tournaments: 3 to 16 players in a knockout bracket (with byes for the top
 * seeds when the numbers don't fill it) or a round robin where everyone plays
 * everyone. Each match is an ordinary race in the two players' one-on-one
 * matchup, so its games count on the leaderboard, ratings and rivalries like
 * any other, and Undo or fixing a game in History changes the match too.
 *
 * The bracket itself is never stored: it's worked out from the seeds and the
 * match results ([Tournament.state]). What's saved is the seed order and, for
 * each match that has started, which race it is plus a copy of its score, so a
 * finished tournament still reads right if its matchups are later deleted.
 */

enum class TournamentFormat(val key: String) {
    KNOCKOUT("knockout"),
    ROUND_ROBIN("roundRobin");

    companion object {
        fun fromKey(key: String?): TournamentFormat? = entries.firstOrNull { it.key == key }
    }
}

/** How the seeds are picked: best rating first, or drawn at random. */
enum class Seeding(val key: String) {
    RATING("rating"),
    RANDOM("random");

    companion object {
        fun fromKey(key: String?): Seeding = entries.firstOrNull { it.key == key } ?: RANDOM
    }
}

const val TOURNAMENT_MIN_PLAYERS = 3
const val TOURNAMENT_MAX_PLAYERS = 16

/** A tournament match can be a single game (race to 1) up to the longest race. */
val TOURNAMENT_RACE_RANGE = 1..RACE_TARGET_RANGE.last

/** Race lengths offered as quick picks for a tournament: 1 is a single game. */
val TOURNAMENT_RACE_PICKS = listOf(1, 2, 3, 5)

const val DEFAULT_TOURNAMENT_RACE = 3

/**
 * One match that has started (or been awarded), saved with its tournament.
 * [players] are the two players as the bracket had them when it started; if an
 * earlier result is changed so someone else reaches this match, the record no
 * longer fits and is ignored. [targets], [scores] and [winner] (0 or 1, an index
 * into [players]) are copied from the race whenever the matchups change.
 */
data class MatchRecord(
    val matchId: String,
    val players: List<String>,
    val matchupId: String? = null,
    val raceStartedAt: Long? = null,
    val targets: List<Int> = emptyList(),
    val scores: List<Int> = listOf(0, 0),
    val winner: Int? = null,
    val endedAt: Long? = null,
    /** Awarded without being played (someone had to leave). */
    val walkover: Boolean = false
) {
    val isDecided: Boolean get() = winner != null
}

/**
 * A tournament. [players] is the seed order: players[0] is the top seed. Every
 * match is a race to [raceTo] (1 is a single game); with [handicap] on, a match
 * between two players whose ratings have settled is a fair race by rating.
 */
data class Tournament(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val format: TournamentFormat,
    val players: List<String>,
    val raceTo: Int,
    val handicap: Boolean,
    val seeding: Seeding,
    val createdAt: Long,
    val records: List<MatchRecord> = emptyList()
) {
    fun record(matchId: String): MatchRecord? = records.firstOrNull { it.matchId == matchId }

    /** A copy with [record] replacing any earlier one for the same match. */
    fun withRecord(record: MatchRecord): Tournament =
        copy(records = records.filterNot { it.matchId == record.matchId } + record)

    /** A copy with no result for [matchId]: it can be played again. */
    fun withoutRecord(matchId: String): Tournament =
        if (record(matchId) == null) this else copy(records = records.filterNot { it.matchId == matchId })
}

/** One side of a bracket match: a seeded player (0-based seed), a bye, or the winner of an earlier match. */
sealed class Slot {
    data class Player(val seed: Int) : Slot()
    object Bye : Slot()
    data class WinnerOf(val matchId: String) : Slot()
}

enum class MatchStatus {
    /** Waiting for an earlier match to finish. */
    WAITING,
    /** Both players known; nobody has started it. */
    READY,
    /** Its race is under way. */
    PLAYING,
    /** Won (or awarded). */
    DONE,
    /** One player had no opponent and goes straight through. */
    BYE
}

/** How far a knockout round is from the final, for its name. */
enum class RoundName { FINAL, SEMI_FINALS, QUARTER_FINALS, LAST_16 }

/**
 * One match as the bracket stands: who's in it ([slots], resolved to players
 * once known), its saved [record] if it still fits, who won ([winnerSeed]) and
 * where it stands ([status]). [round] is 1-based and [index] 0-based within it.
 */
data class BracketMatch(
    val id: String,
    val round: Int,
    val index: Int,
    val slots: List<Slot>,
    val record: MatchRecord?,
    val winnerSeed: Int?,
    val status: MatchStatus
) {
    /** The two players' seeds once both are known (not for a bye or a match waiting on another). */
    val seeds: List<Int>? get() {
        val a = (slots[0] as? Slot.Player)?.seed ?: return null
        val b = (slots[1] as? Slot.Player)?.seed ?: return null
        return listOf(a, b)
    }

    /** The match's score in slot order, when it has one. */
    val scores: List<Int>? get() = record?.takeIf { !it.walkover && it.raceStartedAt != null }?.scores

    /** Games each side needs, in slot order, when the match has started. */
    val targets: List<Int>? get() = record?.takeIf { !it.walkover }?.targets?.takeIf { it.size == 2 }

    val isWalkover: Boolean get() = record?.walkover == true
}

/** A round-robin table row: matches won and lost, and games won and lost in them. */
data class RoundRobinRow(
    val seed: Int,
    val played: Int,
    val won: Int,
    val lost: Int,
    val gamesFor: Int,
    val gamesAgainst: Int
) {
    val gameDifference: Int get() = gamesFor - gamesAgainst
}

/**
 * Everything about a tournament as it stands. [rounds] holds every match in
 * play order; [champion] is the winner's seed once it's over, at [finishedAt].
 * A round robin also has its [table] (best first) and, per round, who sits out
 * ([sittingOut], for an odd number of players).
 */
data class TournamentState(
    val tournament: Tournament,
    val rounds: List<List<BracketMatch>>,
    val champion: Int?,
    val finishedAt: Long?,
    val table: List<RoundRobinRow> = emptyList(),
    val sittingOut: List<Int?> = emptyList()
) {
    val isFinished: Boolean get() = champion != null
    val matches: List<BracketMatch> get() = rounds.flatten()

    /** Matches whose races are under way, in bracket order. */
    val playing: List<BracketMatch> get() = matches.filter { it.status == MatchStatus.PLAYING }

    /** Matches ready to start, earliest round first: the first is who plays next. */
    val upNext: List<BracketMatch> get() = matches.filter { it.status == MatchStatus.READY }

    /** Matches with a real result (byes don't count). */
    val played: Int get() = matches.count { it.status == MatchStatus.DONE }

    /** Matches that will actually be played (byes don't count). */
    val totalMatches: Int get() = matches.count { it.status != MatchStatus.BYE }

    fun match(id: String): BracketMatch? = matches.firstOrNull { it.id == id }

    fun playerName(seed: Int): String = tournament.players.getOrElse(seed) { "?" }

    /** The round being played: the earliest with a match not yet decided, or the last. 1-based. */
    val currentRound: Int get() =
        rounds.indexOfFirst { round -> round.any { it.status == MatchStatus.READY || it.status == MatchStatus.PLAYING || it.status == MatchStatus.WAITING } }
            .let { if (it < 0) rounds.size else it + 1 }

    /** The final (knockout only). */
    val finalMatch: BracketMatch? get() =
        if (tournament.format == TournamentFormat.KNOCKOUT) rounds.lastOrNull()?.singleOrNull() else null
}

/** The smallest power of two that holds [n] players: the bracket's size. */
fun bracketSize(n: Int): Int {
    var size = 1
    while (size < n) size *= 2
    return size
}

/**
 * Where each seed (1-based) sits in a bracket of [size], top to bottom: 1 v 8,
 * 4 v 5, 2 v 7, 3 v 6 for eight. The top two seeds can only meet in the final,
 * and when there are fewer players than places, the missing seeds at the bottom
 * become byes for the top seeds, never two byes against each other.
 */
fun bracketOrder(size: Int): List<Int> {
    var order = listOf(1)
    var n = 1
    while (n < size) {
        n *= 2
        order = order.flatMap { listOf(it, n + 1 - it) }
    }
    return order
}

/** The name of knockout [round] (1-based) of [rounds], or null for an early round of a big bracket. */
fun knockoutRoundName(round: Int, rounds: Int): RoundName? = when (rounds - round) {
    0 -> RoundName.FINAL
    1 -> RoundName.SEMI_FINALS
    2 -> RoundName.QUARTER_FINALS
    3 -> RoundName.LAST_16
    else -> null
}

/** A knockout match's id: "k2-1" is round 2's first match. */
private fun knockoutId(round: Int, index: Int) = "k$round-${index + 1}"

/** A round-robin match's id, from the two (0-based) seeds, lower first: "rr0-3". */
fun roundRobinId(a: Int, b: Int) = "rr${minOf(a, b)}-${maxOf(a, b)}"

/**
 * The round-robin schedule for [n] players by the circle method: every pair
 * meets once, nobody plays twice in a round, and with an odd number one player
 * sits out each round (the second of each pair is null for them).
 */
fun roundRobinRounds(n: Int): List<List<Pair<Int, Int?>>> {
    if (n < 2) return emptyList()
    val ring: MutableList<Int?> = (0 until n).map<Int, Int?> { it }.toMutableList()
    if (n % 2 == 1) ring.add(null)
    val m = ring.size
    val rounds = mutableListOf<List<Pair<Int, Int?>>>()
    repeat(m - 1) { r ->
        val pairs = mutableListOf<Pair<Int, Int?>>()
        for (i in 0 until m / 2) {
            val a = ring[i]
            val b = ring[m - 1 - i]
            // Swap sides each round so the top seed isn't always listed first.
            val (x, y) = if ((i + r) % 2 == 0) a to b else b to a
            when {
                x != null -> pairs.add(x to y)
                y != null -> pairs.add(y to null)
            }
        }
        rounds.add(pairs)
        // Rotate everyone but the first.
        val last = ring.removeAt(m - 1)
        ring.add(1, last)
    }
    return rounds
}

/** The saved record for a match between [seeds], if it fits them (the same two players, either way round). */
private fun Tournament.recordFor(matchId: String, seeds: List<Int>): MatchRecord? {
    val r = record(matchId) ?: return null
    if (r.players.size != 2) return null
    val want = seeds.map { playerKey(players[it]) }
    val have = r.players.map { playerKey(it) }
    return when (have) {
        want -> r
        want.reversed() -> r.copy(
            players = r.players.reversed(),
            targets = r.targets.reversed(),
            scores = r.scores.reversed(),
            winner = r.winner?.let { 1 - it }
        )
        else -> null
    }
}

/** Status and winner for a match between two known players, from its record. */
private fun Tournament.playedMatch(id: String, round: Int, index: Int, seeds: List<Int>): BracketMatch {
    val rec = recordFor(id, seeds)
    val winner = rec?.winner?.let { seeds.getOrNull(it) }
    val status = when {
        winner != null -> MatchStatus.DONE
        rec?.raceStartedAt != null -> MatchStatus.PLAYING
        else -> MatchStatus.READY
    }
    return BracketMatch(id, round, index, seeds.map { Slot.Player(it) }, rec, winner, status)
}

/** The tournament as it stands now: the bracket (or table), who's playing and who's won. */
fun Tournament.state(): TournamentState = when (format) {
    TournamentFormat.KNOCKOUT -> knockoutState()
    TournamentFormat.ROUND_ROBIN -> roundRobinState()
}

private fun Tournament.knockoutState(): TournamentState {
    val size = bracketSize(players.size)
    val order = bracketOrder(size)
    val rounds = mutableListOf<List<BracketMatch>>()
    // Round 1 from the seeds: anyone without an opponent has a bye.
    var slots: List<Slot> = order.map { seed -> if (seed <= players.size) Slot.Player(seed - 1) else Slot.Bye }
    var round = 1
    while (slots.size >= 2) {
        val matches = slots.chunked(2).mapIndexed { i, pair ->
            val id = knockoutId(round, i)
            val (a, b) = pair
            when {
                a is Slot.Player && b is Slot.Player -> playedMatch(id, round, i, listOf(a.seed, b.seed))
                a is Slot.Player && b is Slot.Bye -> BracketMatch(id, round, i, pair, null, a.seed, MatchStatus.BYE)
                a is Slot.Bye && b is Slot.Player -> BracketMatch(id, round, i, pair, null, b.seed, MatchStatus.BYE)
                else -> BracketMatch(id, round, i, pair, null, null, if (a is Slot.Bye && b is Slot.Bye) MatchStatus.BYE else MatchStatus.WAITING)
            }
        }
        rounds.add(matches)
        // The next round's slots: each match's winner once known, otherwise "winner of".
        slots = matches.map { m -> m.winnerSeed?.let { Slot.Player(it) } ?: if (m.status == MatchStatus.BYE) Slot.Bye else Slot.WinnerOf(m.id) }
        round++
    }
    val final = rounds.lastOrNull()?.singleOrNull()
    val champion = final?.winnerSeed?.takeIf { final.status == MatchStatus.DONE }
    return TournamentState(
        tournament = this,
        rounds = rounds,
        champion = champion,
        finishedAt = if (champion != null) final?.record?.endedAt else null
    )
}

private fun Tournament.roundRobinState(): TournamentState {
    val schedule = roundRobinRounds(players.size)
    val rounds = schedule.mapIndexed { r, pairs ->
        pairs.filter { it.second != null }.mapIndexed { i, (a, b) ->
            playedMatch(roundRobinId(a, b!!), r + 1, i, listOf(a, b))
        }
    }
    val sittingOut = schedule.map { pairs -> pairs.firstOrNull { it.second == null }?.first }
    val all = rounds.flatten()
    val table = roundRobinTable(all)
    val finished = all.isNotEmpty() && all.all { it.status == MatchStatus.DONE }
    return TournamentState(
        tournament = this,
        rounds = rounds,
        champion = if (finished) table.first().seed else null,
        finishedAt = if (finished) all.mapNotNull { it.record?.endedAt }.maxOrNull() else null,
        table = table,
        sittingOut = sittingOut
    )
}

/**
 * The round-robin table, best first: most matches won, then (between two
 * players level on wins) who won when they met, then game difference, then
 * games won, then the higher seed.
 */
private fun Tournament.roundRobinTable(matches: List<BracketMatch>): List<RoundRobinRow> {
    val rows = players.indices.associateWith { seed ->
        var played = 0; var won = 0; var gf = 0; var ga = 0
        for (m in matches) {
            val seeds = m.seeds ?: continue
            if (m.status != MatchStatus.DONE || seed !in seeds) continue
            val side = seeds.indexOf(seed)
            played++
            if (m.winnerSeed == seed) won++
            m.scores?.let { s -> gf += s[side]; ga += s[1 - side] }
        }
        RoundRobinRow(seed, played, won, played - won, gf, ga)
    }.values.toList()
    fun beat(a: Int, b: Int): Boolean =
        matches.any { it.status == MatchStatus.DONE && it.seeds?.toSet() == setOf(a, b) && it.winnerSeed == a }
    val comparator = Comparator<RoundRobinRow> { x, y ->
        if (x.won != y.won) return@Comparator y.won - x.won
        // Head to head decides it only when exactly these two are level.
        val level = rows.count { it.won == x.won }
        if (level == 2) {
            if (beat(x.seed, y.seed)) return@Comparator -1
            if (beat(y.seed, x.seed)) return@Comparator 1
        }
        if (x.gameDifference != y.gameDifference) return@Comparator y.gameDifference - x.gameDifference
        if (x.gamesFor != y.gamesFor) return@Comparator y.gamesFor - x.gamesFor
        x.seed - y.seed
    }
    return rows.sortedWith(comparator)
}

/**
 * The seed order for a new tournament: by [Seeding.RATING], best rating first
 * (players whose rating is still provisional after the settled ones, then by
 * name); by [Seeding.RANDOM], shuffled with [random]. Names are trimmed and the
 * same person typed twice (any case) is kept once.
 */
fun seedPlayers(
    names: List<String>,
    seeding: Seeding,
    ratings: Map<String, RatingTrack>,
    random: Random
): List<String> {
    val clean = names.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { playerKey(it) }
    return when (seeding) {
        Seeding.RANDOM -> clean.shuffled(random)
        Seeding.RATING -> clean.sortedWith(
            compareBy<String> { ratings.trackFor(it).provisional }
                .thenByDescending { ratings.trackFor(it).rating }
                .thenBy { it.lowercase() }
        )
    }
}

/** Why a new tournament can't start yet, or null when it can. */
enum class TournamentProblem { TOO_FEW, TOO_MANY, NO_NAME }

fun tournamentProblem(name: String, players: List<String>): TournamentProblem? {
    val count = players.map { playerKey(it) }.filter { it.isNotEmpty() }.distinct().size
    return when {
        name.isBlank() -> TournamentProblem.NO_NAME
        count < TOURNAMENT_MIN_PLAYERS -> TournamentProblem.TOO_FEW
        count > TOURNAMENT_MAX_PLAYERS -> TournamentProblem.TOO_MANY
        else -> null
    }
}

/**
 * A new tournament, seeded and ready to play, or null when it can't be made
 * (see [tournamentProblem]). The race length is kept within [TOURNAMENT_RACE_RANGE],
 * and a single game can't be handicapped.
 */
fun newTournament(
    name: String,
    format: TournamentFormat,
    players: List<String>,
    seeding: Seeding,
    raceTo: Int,
    handicap: Boolean,
    ratings: Map<String, RatingTrack>,
    now: Long,
    random: Random = Random(now),
    id: String = UUID.randomUUID().toString()
): Tournament? {
    if (tournamentProblem(name, players) != null) return null
    val race = raceTo.coerceIn(TOURNAMENT_RACE_RANGE)
    return Tournament(
        id = id,
        name = name.trim(),
        format = format,
        players = seedPlayers(players, seeding, ratings, random),
        raceTo = race,
        handicap = handicap && race in RACE_TARGET_RANGE,
        seeding = seeding,
        createdAt = now
    )
}

/** How many matches a tournament of [players] will play: n - 1 for a knockout, every pair for a round robin. */
fun tournamentMatchCount(format: TournamentFormat, players: Int): Int = when (format) {
    TournamentFormat.KNOCKOUT -> (players - 1).coerceAtLeast(0)
    TournamentFormat.ROUND_ROBIN -> players * (players - 1) / 2
}

/** Byes in round 1 of a knockout for [players]: the empty places in the bracket. */
fun knockoutByes(players: Int): Int = bracketSize(players) - players

/**
 * Whether [m] is a plain one-on-one matchup between exactly these two players
 * (any order, any case), so a tournament match can be played in it.
 */
private fun Matchup.isOneOnOne(a: String, b: String): Boolean {
    if (!isHeadToHead) return false
    val sides = teams.map { t ->
        t.players.map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(t.displayName().trim()) }
    }
    if (sides.any { it.size != 1 }) return false
    return sides.map { playerKey(it[0]) }.toSet() == setOf(playerKey(a), playerKey(b)) && playerKey(a) != playerKey(b)
}

/** The (1-based) team [player] is on in this matchup, or null. */
fun Matchup.teamOfPlayer(player: String): Int? = seats()[playerKey(player)]?.teams?.singleOrNull()

/** What starting a match gives: every matchup to save, the tournament, and which matchup the race is in. */
data class MatchStart(val matchups: List<Matchup>, val tournament: Tournament, val matchupId: String)

/**
 * Start match [matchId] of this tournament at [now]: its race goes into the two
 * players' one-on-one matchup (the most recently played one, brought back from
 * the archive if need be) or a new one if they've never played one on one. With
 * [Tournament.handicap] on and both ratings settled, it's the fair race by rating
 * for [Tournament.raceTo]; otherwise an even race. Null when the match isn't
 * ready to start (players not known yet, already started or decided).
 */
fun Tournament.startMatch(
    matchId: String,
    matchups: List<Matchup>,
    ratings: Map<String, RatingTrack>,
    now: Long,
    newId: () -> String = { UUID.randomUUID().toString() }
): MatchStart? {
    val match = state().match(matchId) ?: return null
    if (match.status != MatchStatus.READY) return null
    val seeds = match.seeds ?: return null
    val (a, b) = seeds.map { players[it] }

    val existing = matchups.filter { it.isOneOnOne(a, b) }
        .sortedWith(compareBy<Matchup> { it.archived }.thenByDescending { m -> m.history.maxOfOrNull { it.timestamp } ?: Long.MIN_VALUE })
        .firstOrNull()
    val base = existing?.copy(archived = false)
        ?: Matchup(id = newId(), teams = listOf(Team(players = listOf(a)), Team(players = listOf(b))))
    val ta = base.teamOfPlayer(a) ?: return null
    val tb = base.teamOfPlayer(b) ?: return null

    val fair = if (handicap) base.fairRace(ratings, raceTo)?.takeIf { !it.isEven } else null
    val teamTargets = fair?.targets ?: listOf(raceTo, raceTo)
    // A race still going in that matchup gives way to the tournament's (its games stay).
    val kept = base.currentRace()?.let { base.races - it.race } ?: base.races
    val updated = base.copy(races = kept + raceOf(teamTargets, now))

    val record = MatchRecord(
        matchId = matchId,
        players = listOf(a, b),
        matchupId = updated.id,
        raceStartedAt = now,
        targets = listOf(teamTargets[ta - 1], teamTargets[tb - 1]),
        scores = listOf(0, 0)
    )
    val newMatchups = if (existing != null) matchups.map { if (it.id == existing.id) updated else it } else matchups + updated
    return MatchStart(newMatchups, withRecord(record), updated.id)
}

/**
 * Award match [matchId] to [winnerSeed] without playing it (someone had to go
 * home). Null unless both players are known and it isn't decided yet.
 */
fun Tournament.withWalkover(matchId: String, winnerSeed: Int, now: Long): Tournament? {
    val match = state().match(matchId) ?: return null
    val seeds = match.seeds ?: return null
    if (match.status == MatchStatus.DONE || winnerSeed !in seeds) return null
    return withRecord(
        MatchRecord(
            matchId = matchId,
            players = seeds.map { players[it] },
            winner = seeds.indexOf(winnerSeed),
            endedAt = now,
            walkover = true
        )
    )
}

/**
 * This tournament with each started match's score copied from its race in
 * [matchups]: the race is found by its matchup and start time (or, after a
 * backup was merged and the matchup has another id, by any one-on-one matchup
 * of the same two players with a race starting then). A race that's gone
 * before anyone won it (stopped, or replaced by another race) frees the match
 * to be started again; a decided match whose matchup was deleted keeps its
 * result. Comes back as the same instance when nothing changed.
 */
fun Tournament.synced(matchups: List<Matchup>): Tournament {
    if (records.none { it.raceStartedAt != null && !it.walkover }) return this
    var changed = false
    val out = records.mapNotNull { r ->
        val started = r.raceStartedAt
        if (started == null || r.walkover || r.players.size != 2) return@mapNotNull r
        val (a, b) = r.players
        fun hasRace(m: Matchup) = m.races.any { it.startedAt == started }
        val m = matchups.firstOrNull { it.id == r.matchupId && hasRace(it) && it.isOneOnOne(a, b) }
            ?: matchups.firstOrNull { hasRace(it) && it.isOneOnOne(a, b) }
        val race = m?.raceStates()?.firstOrNull { it.race.startedAt == started }
        val ta = m?.teamOfPlayer(a)
        val tb = m?.teamOfPlayer(b)
        if (m == null || race == null || ta == null || tb == null) {
            // Gone: keep a result, free a match nobody had won.
            if (r.winner == null) changed = true
            return@mapNotNull if (r.winner != null) r else null
        }
        val updated = r.copy(
            matchupId = m.id,
            targets = listOf(race.targetFor(ta), race.targetFor(tb)),
            scores = listOf(race.scores[ta - 1], race.scores[tb - 1]),
            winner = when (race.winner) { ta -> 0; tb -> 1; else -> null },
            endedAt = race.endedAt
        )
        if (updated != r) changed = true
        updated
    }
    return if (changed) copy(records = out) else this
}

/**
 * Tournaments listed: those under way first (newest first), then finished ones,
 * most recently finished first.
 */
fun tournamentOrder(tournaments: List<Tournament>): List<TournamentState> {
    val states = tournaments.map { it.state() }
    val (done, going) = states.partition { it.isFinished }
    return going.sortedByDescending { it.tournament.createdAt } +
        done.sortedByDescending { it.finishedAt ?: it.tournament.createdAt }
}

/**
 * This tournament with the player [fromKey] (a [playerKey]) renamed to [to]
 * everywhere it names them, after a rename on their player card. Unchanged if
 * they aren't in it, or if [to] is already another player in it (a merge of two
 * people who are both in the tournament would break the bracket).
 */
fun Tournament.withPlayerRenamed(fromKey: String, to: String): Tournament {
    if (players.none { playerKey(it) == fromKey }) return this
    val toKey = playerKey(to)
    if (toKey != fromKey && players.any { playerKey(it) == toKey }) return this
    fun swap(name: String) = if (playerKey(name) == fromKey) to else name
    return copy(
        players = players.map(::swap),
        records = records.map { r -> r.copy(players = r.players.map(::swap)) }
    )
}

/**
 * Merge a backup's [incoming] tournaments into this phone's [current] ones:
 * a tournament that isn't here is added; one that is (the same id) gets any
 * match results this phone doesn't have. Nothing here is changed or removed.
 */
fun mergeTournaments(current: List<Tournament>, incoming: List<Tournament>): List<Tournament> {
    val out = current.toMutableList()
    for (t in incoming) {
        val i = out.indexOfFirst { it.id == t.id }
        if (i < 0) {
            out.add(t)
            continue
        }
        val here = out[i]
        val missing = t.records.filter { r -> here.record(r.matchId) == null }
        if (missing.isNotEmpty()) out[i] = here.copy(records = here.records + missing)
    }
    return out
}
