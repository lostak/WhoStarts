package com.example.pooltracker

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel

class PoolViewModel(app: Application) : AndroidViewModel(app) {

    val matchups = mutableStateListOf<Matchup>()

    /** Tournaments, under way and finished; each match's score follows its race in [matchups]. */
    val tournaments = mutableStateListOf<Tournament>()

    /** Game nights, oldest first; the last may still be on (see GameNight.kt). */
    val gameNights = mutableStateListOf<GameNight>()

    /** The game night on now, if any. */
    val nightOn: GameNight? get() = gameNights.onNow()

    /** The game of Killer under way, or the last one finished; null when none was ever started. */
    var killer by mutableStateOf<KillerGame?>(null)
        private set

    /** Games being counted in points, one a matchup (see Points.kt). */
    var pointsGames by mutableStateOf<List<PointsGame>>(emptyList())
        private set

    /** Every distinct player name seen across all matchups, for autocomplete suggestions. */
    val knownPlayers: List<String>
        get() = matchups
            .flatMap { m -> m.teams.flatMap { it.players } }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sorted()

    /** Vibrate when a result is saved (More options > Vibrate on results). */
    var hapticsOn by mutableStateOf(true)
        private set

    /** The scoreboard's shot clock in seconds; 0 is off. */
    var shotClockSeconds by mutableStateOf(0)
        private set

    /** Whether the shot clock beeps (it buzzes with "Vibrate on results"). */
    var shotClockBeeps by mutableStateOf(true)
        private set

    /** System default, Light or Dark (More options > Theme). */
    var themeMode by mutableStateOf(ThemeMode.SYSTEM)
        private set

    /** Getting-started tips put away with "Got it" or "Hide tips". */
    var dismissedTips by mutableStateOf(emptySet<String>())
        private set

    /** The start of the session whose recap card was closed, so it stays closed. */
    var dismissedRecap by mutableStateOf<Long?>(null)
        private set

    /**
     * A backup that's been read and is waiting on the "Restore?" dialog. Kept here
     * rather than in the screen so turning the phone doesn't close the dialog.
     */
    var pendingRestore by mutableStateOf<Backup?>(null)

    init {
        matchups.addAll(Storage.load(app))
        tournaments.addAll(Storage.loadTournaments(app))
        syncTournaments()
        gameNights.addAll(Storage.loadGameNights(app))
        killer = Storage.loadKiller(app)
        pointsGames = Storage.loadPoints(app)
        hapticsOn = Storage.loadHaptics(app)
        shotClockSeconds = Storage.loadShotClock(app)
        shotClockBeeps = Storage.loadShotClockBeeps(app)
        themeMode = Storage.loadThemeMode(app)
        dismissedTips = Storage.loadDismissedTips(app)
        dismissedRecap = Storage.loadDismissedRecap(app)
    }

    /** Start (or go on with) a game of Killer. */
    fun playKiller(game: KillerGame?) {
        killer = game
        Storage.saveKiller(getApplication(), game)
    }

    /** One shot in the game of Killer; the one that wins it saves the game. */
    fun killerShot(shot: KillerShot, now: Long = System.currentTimeMillis()) {
        val next = killer?.after(shot) ?: return
        val won = next.saved(matchups.toList(), now)
        if (won != null) {
            val (_, updated) = won
            val idx = matchups.indexOfFirst { it.id == updated.id }
            if (idx == -1) matchups.add(updated) else matchups[idx] = updated
            persist()
        }
        playKiller(won?.first ?: next)
    }

    /** Take the last shot back, and the game out of the history if that shot had won it. */
    fun undoKillerShot() {
        val (before, without) = killer?.undone(matchups.toList()) ?: return
        if (without != null) replaceAll(without)
        playKiller(before)
    }

    /** Start (or go on with) a game for points. */
    fun playPoints(game: PointsGame) = keepPoints(pointsGames.with(game))

    /** Put the matchup's game for points away, so a new one can be set up. */
    fun endPoints(matchupId: String) = keepPoints(pointsGames.filterNot { it.matchupId == matchupId })

    private fun keepPoints(games: List<PointsGame>) {
        pointsGames = games
        Storage.savePoints(getApplication(), games)
    }

    /** One tap in a game for points; the ball that wins it saves the game. Says whether it did. */
    fun pointsTap(matchupId: String, tap: PointsTap, now: Long = System.currentTimeMillis()): Boolean {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        val next = matchups.getOrNull(idx)?.let { pointsGames.forMatchup(it) }?.after(tap) ?: return false
        val won = next.saved(matchups[idx], now)
        if (won != null) {
            matchups[idx] = won.second
            persist()
        }
        playPoints(won?.first ?: next)
        return won != null
    }

    /** Take the last tap back, and the game out of the history if that ball had won it. */
    fun undoPointsTap(matchupId: String) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        val (before, without) = matchups.getOrNull(idx)?.let { m -> pointsGames.forMatchup(m)?.undone(m) } ?: return
        if (without != null) {
            matchups[idx] = without
            persist()
        }
        playPoints(before)
    }

    private fun saveGameNights() = Storage.saveGameNights(getApplication(), gameNights.toList())

    /**
     * Start a game night for [players] from [startAt] (now, or the start of tonight's
     * session to count the games already played). A night still on ends first.
     * Returns the new night, or null with fewer than two players.
     */
    fun startGameNight(players: List<String>, startAt: Long, now: Long = System.currentTimeMillis()): GameNight? {
        // Nights never overlap: one counting tonight's games starts after any night that's ended.
        val lastEnd = gameNights.mapNotNull { it.endedAt }.maxOrNull() ?: Long.MIN_VALUE
        val night = newGameNight(players, minOf(maxOf(startAt, lastEnd), now)) ?: return null
        val on = gameNights.indexOfFirst { it.isOn }
        if (on != -1) gameNights[on] = gameNights[on].copy(endedAt = maxOf(gameNights[on].startedAt, now))
        gameNights.add(night)
        while (gameNights.size > GAME_NIGHTS_KEPT) gameNights.removeAt(0)
        saveGameNights()
        return night
    }

    /** Change who's on the night's list (at least two). */
    fun setNightPlayers(players: List<String>) {
        val idx = gameNights.indexOfFirst { it.isOn }
        if (idx == -1) return
        val roster = nightRoster(players)
        if (roster.size < GAME_NIGHT_MIN_PLAYERS || roster == gameNights[idx].players) return
        val before = gameNights[idx]
        gameNights[idx] = before.copy(
            players = roster,
            // Newcomers join the back of the winner-stays line; anyone dropped leaves it.
            stays = before.stays?.withRoster(before.players, roster, System.currentTimeMillis())
        )
        saveGameNights()
    }

    private fun changeStays(change: (GameNight) -> WinnerStays?) {
        val idx = gameNights.indexOfFirst { it.isOn }
        if (idx == -1) return
        gameNights[idx] = gameNights[idx].copy(stays = change(gameNights[idx]))
        saveGameNights()
    }

    /** Play winner stays on from now, in [order], or (null) stop. */
    fun setWinnerStays(stays: WinnerStays?) = changeStays { stays }

    /** Someone on the winner-stays line lets the next one go first ([LineMoveKind.SKIP]), leaves or joins. */
    fun moveInLine(player: String, kind: LineMoveKind, now: Long = System.currentTimeMillis()) =
        changeStays { it.stays?.with(now, kind, player) }

    /**
     * [winner] won the game on the winner-stays table. It's saved in the two players' own
     * one-on-one matchup, like any other game, with the break the line's rule gives.
     * Two who have never played get a new matchup, put straight in the archive: with six
     * people in the line there would soon be fifteen new cards on the home screen.
     */
    fun recordLineResult(winner: String, now: Long = System.currentTimeMillis()): LoggedGame? {
        val stays = nightOn?.stays ?: return null
        val line = stays.line(matchups.toList())
        val (a, b) = line.pair ?: return null
        val seat = listOf(a, b).indexOfFirst { playerKey(it) == playerKey(winner) }.takeIf { it != -1 } ?: return null
        val known = pairingMatchup(matchups.toList(), a, b) ?: return null
        val idx = matchups.indexOfFirst { it.id == known.id }
        val m = if (idx == -1) known.copy(archived = true) else matchups[idx]
        fun teamOf(name: String) = if (m.oneOnOneKeys()!!.first == playerKey(name)) 1 else 2
        val breaker = line.breaker?.let { teamOf(listOf(a, b)[it]) }
        // The line first: a game is only sure to count for it once its time is noted.
        val (updated, result) = m.withResultRecorded(teamOf(listOf(a, b)[seat]), now, breaker) ?: return null
        changeStays { it.stays?.copy(logged = stays.logged + now) }
        if (idx == -1) matchups.add(updated) else matchups[idx] = updated
        persist()
        return LoggedGame(m.id, result, loggedMessage(m.id, result), addedMatchup = idx == -1)
    }

    /** The bar for a game logged on the night's screen: "Ann won · Cy is up" from the line, otherwise who breaks next. */
    fun loggedMessage(matchupId: String, result: GameResult): String {
        val m = matchups.firstOrNull { it.id == matchupId } ?: return ""
        val stays = nightOn?.stays?.takeIf { result.timestamp in it.logged } ?: return m.resultMessageWithBreak()
        return m.lineMessage(stays.line(matchups.toList()))
    }

    /** Undo a game just logged; a matchup made only for it goes too. */
    fun undoLogged(game: LoggedGame) {
        undoResult(game.matchupId, game.result)
        if (!game.addedMatchup) return
        if (matchups.removeAll { it.id == game.matchupId && it.history.isEmpty() }) persist()
    }

    /** Note how a game just saved was won (the same one again clears it). Returns the game as it's saved now. */
    fun noteHowWon(matchupId: String, result: GameResult, how: HowWon): GameResult? {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1) return null
        val (updated, noted) = matchups[idx].withHowWon(result, how) ?: return null
        matchups[idx] = updated
        persist()
        return noted
    }

    /** End the night that's on at [now]. Returns the ended night (for the recap and Undo), or null. */
    fun endGameNight(now: Long = System.currentTimeMillis()): GameNight? {
        val idx = gameNights.indexOfFirst { it.isOn }
        if (idx == -1) return null
        val ended = gameNights[idx].copy(endedAt = maxOf(gameNights[idx].startedAt, now))
        gameNights[idx] = ended
        saveGameNights()
        return ended
    }

    /** Undo ending [night]: it's on again, as long as no other night has started since. */
    fun resumeGameNight(night: GameNight) {
        val idx = gameNights.indexOfFirst { it.id == night.id }
        if (idx == -1 || gameNights.any { it.isOn } || idx != gameNights.lastIndex) return
        gameNights[idx] = gameNights[idx].copy(endedAt = null)
        saveGameNights()
    }

    /** A night left on with nothing played for hours ends by itself (see [autoEnded]). */
    fun endStaleNight(now: Long = System.currentTimeMillis()) {
        val idx = gameNights.indexOfFirst { it.isOn }
        if (idx == -1) return
        val ended = gameNights[idx].autoEnded(matchups.toList(), now)
        if (ended == gameNights[idx]) return
        gameNights[idx] = ended
        saveGameNights()
    }

    /**
     * Put [a] and [b]'s one-on-one matchup on the table for the night: their
     * existing one (back from the archive if need be) or a new one. Returns its id.
     */
    fun addPairing(a: String, b: String): String? {
        val m = pairingMatchup(matchups.toList(), a, b) ?: return null
        val at = matchups.indexOfFirst { it.id == m.id }
        if (at == -1) matchups.add(m) else if (matchups[at] != m) matchups[at] = m else return m.id
        persist()
        return m.id
    }

    /** Close the recap of the session that began at [sessionStart] (its ×). */
    fun dismissRecap(sessionStart: Long) {
        dismissedRecap = sessionStart
        Storage.saveDismissedRecap(getApplication(), sessionStart)
    }

    /** Put [tip] away ("Got it"), or every tip when [tip] is null ("Hide tips"). */
    fun dismissTip(tip: Tip?) {
        dismissedTips = dismissedTips + (tip?.key ?: Tip.ALL_KEY)
        Storage.saveDismissedTips(getApplication(), dismissedTips)
    }

    /**
     * Pick up results saved from the home-screen widget while the app was in the
     * background. Called whenever the app comes back to the front; nothing
     * changes when what's saved already matches what's on screen.
     */
    fun reloadIfChanged() {
        val stored = Storage.load(getApplication())
        if (Storage.encode(stored) == Storage.encode(matchups)) return
        matchups.clear()
        matchups.addAll(stored)
        syncTournaments()
    }

    fun setHaptics(on: Boolean) {
        if (hapticsOn == on) return
        hapticsOn = on
        Storage.saveHaptics(getApplication(), on)
    }

    fun chooseShotClock(seconds: Int) {
        shotClockSeconds = shotClockLength(seconds)
        Storage.saveShotClock(getApplication(), shotClockSeconds)
    }

    fun chooseShotClockBeeps(on: Boolean) {
        shotClockBeeps = on
        Storage.saveShotClockBeeps(getApplication(), on)
    }

    fun chooseTheme(mode: ThemeMode) {
        if (themeMode == mode) return
        themeMode = mode
        Storage.saveThemeMode(getApplication(), mode)
    }

    private fun persist() {
        Storage.save(getApplication(), matchups)
        syncTournaments()
        // Keep the home-screen widget in step with every change made in the app.
        WhoStartsWidget.refresh(getApplication())
    }

    /**
     * Swap every matchup for [restored] (a backup being restored, or the Undo
     * straight after one). Returns what was there before, for that Undo.
     */
    fun replaceAll(restored: List<Matchup>): List<Matchup> {
        val before = matchups.toList()
        matchups.clear()
        matchups.addAll(restored)
        persist()
        return before
    }

    /**
     * Rename the player [from] to [to] in every matchup (archived ones too), or merge
     * them into the player already called [to]. Worked out afresh from what's saved
     * now; returns what was done and what was there before (for Undo), or null when
     * the rename can't go ahead (see [planPlayerRename]).
     */
    fun renamePlayer(from: String, to: String): RenameDone? {
        val plan = planPlayerRename(matchups.toList(), from, to)
        if (!plan.canApply) return null
        // Tournaments name players too: rename them there as well, so the bracket follows
        // (before the matchups are saved, which brings every match's score up to date).
        val tournamentsBefore = tournaments.toList()
        replaceTournaments(tournamentsBefore.map { it.withPlayerRenamed(playerKey(from), cleanPlayerName(to)) })
        // Game nights' lists follow too.
        val nightsBefore = gameNights.toList()
        replaceGameNights(nightsBefore.withPlayerRenamed(from, to))
        // And a game of Killer still going.
        val killerBefore = killer
        killerBefore?.let { playKiller(it.renamed(playerKey(from), cleanPlayerName(to))) }
        return RenameDone(plan, replaceAll(plan.matchups), tournamentsBefore, nightsBefore, killerBefore)
    }

    /** Swap every game night for [list] (a restore, a rename, or their Undo). Returns what was there before. */
    fun replaceGameNights(list: List<GameNight>): List<GameNight> {
        val before = gameNights.toList()
        if (list == before) return before
        gameNights.clear()
        gameNights.addAll(list)
        saveGameNights()
        return before
    }

    /** Undo a rename from the player card: the matchups and the tournaments as they were. */
    fun undoRename(done: RenameDone) {
        done.tournamentsBefore?.let { replaceTournaments(it) }
        done.nightsBefore?.let { replaceGameNights(it) }
        done.killerBefore?.let { playKiller(it) }
        replaceAll(done.before)
    }

    /**
     * Copy each tournament match's score from its race. Called after every change to
     * the matchups, so a game saved on a card (or the widget), an Undo or a fixed
     * result moves the bracket on, or back.
     */
    private fun syncTournaments() {
        var changed = false
        for (i in tournaments.indices) {
            val synced = tournaments[i].synced(matchups)
            if (synced !== tournaments[i]) {
                tournaments[i] = synced
                changed = true
            }
        }
        if (changed) saveTournaments()
    }

    private fun saveTournaments() = Storage.saveTournaments(getApplication(), tournaments.toList())

    /**
     * Swap every tournament for [list] (a restore, a rename, or their Undo). Returns
     * what was there before. Scores aren't brought up to date here: when the matchups
     * are being swapped too, do this first, and [replaceAll] then syncs both together.
     */
    fun replaceTournaments(list: List<Tournament>): List<Tournament> {
        val before = tournaments.toList()
        if (list == before) return before
        tournaments.clear()
        tournaments.addAll(list)
        saveTournaments()
        return before
    }

    fun addTournament(tournament: Tournament) {
        tournaments.removeAll { it.id == tournament.id }
        tournaments.add(tournament)
        saveTournaments()
    }

    /** Delete a tournament (its games stay in each matchup). Returns it and where it was, for Undo. */
    fun deleteTournament(id: String): Pair<Int, Tournament>? {
        val idx = tournaments.indexOfFirst { it.id == id }
        if (idx == -1) return null
        val gone = tournaments.removeAt(idx)
        saveTournaments()
        return idx to gone
    }

    fun restoreTournament(index: Int, tournament: Tournament) {
        if (tournaments.any { it.id == tournament.id }) return
        tournaments.add(index.coerceIn(0, tournaments.size), tournament.synced(matchups))
        saveTournaments()
    }

    /**
     * Start a tournament match: its race goes into the two players' one-on-one
     * matchup (made if they don't have one). Returns that matchup's id, or null
     * when the match can't start.
     */
    fun startTournamentMatch(tournamentId: String, matchId: String, now: Long = System.currentTimeMillis()): String? {
        val idx = tournaments.indexOfFirst { it.id == tournamentId }
        if (idx == -1) return null
        val all = matchups.toList()
        val start = tournaments[idx].startMatch(matchId, all, playerRatings(all), now) ?: return null
        tournaments[idx] = start.tournament
        saveTournaments()
        for (m in start.matchups) {
            val at = matchups.indexOfFirst { it.id == m.id }
            if (at == -1) matchups.add(m) else if (matchups[at] != m) matchups[at] = m
        }
        persist()
        return start.matchupId
    }

    /** Send [winnerSeed] through match [matchId] without playing it. */
    fun awardWalkover(tournamentId: String, matchId: String, winnerSeed: Int) {
        val idx = tournaments.indexOfFirst { it.id == tournamentId }
        if (idx == -1) return
        val updated = tournaments[idx].withWalkover(matchId, winnerSeed, System.currentTimeMillis()) ?: return
        tournaments[idx] = updated
        saveTournaments()
    }

    /** Take back a walkover so the match can be played. */
    fun reopenMatch(tournamentId: String, matchId: String) {
        val idx = tournaments.indexOfFirst { it.id == tournamentId }
        if (idx == -1) return
        val updated = tournaments[idx].withoutRecord(matchId)
        if (updated === tournaments[idx]) return
        tournaments[idx] = updated
        saveTournaments()
    }

    fun addMatchup(teams: List<Team>) {
        if (teams.size < 2) return
        matchups.add(Matchup(teams = teams))
        persist()
    }

    fun removeMatchup(matchup: Matchup) {
        matchups.remove(matchup)
        persist()
    }

    /**
     * Update a matchup's teams (names, players, colors, added or removed teams).
     * History, solids and the coin-toss winner follow each team by its id (see
     * [withTeams]), so a removed team's results go with it and nobody else's
     * wins or toss get re-credited to the wrong side.
     */
    fun updateTeams(matchupId: String, teams: List<Team>) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1 || teams.size < 2) return
        matchups[idx] = matchups[idx].withTeams(teams)
        persist()
    }

    /** Which team is on solids (1-based), or null to clear it. Head-to-head only. */
    fun setSolids(matchupId: String, solidsTeam: Int?) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1) return
        val current = matchups[idx]
        val solids = solidsTeam?.takeIf { current.isHeadToHead && it in 1..2 }
        if (current.solidsTeam == solids) return
        matchups[idx] = current.copy(solidsTeam = solids)
        persist()
    }

    /**
     * Record who won the most recent game. [team] is a 1-based team index.
     * Returns the saved result (so it can be undone), or null if nothing was saved.
     */
    fun recordResult(matchup: Matchup, team: Int): GameResult? {
        val idx = matchups.indexOfFirst { it.id == matchup.id }
        if (idx == -1) return null
        val current = matchups[idx]
        if (team !in 1..current.teams.size) return null
        // Remember who broke this game (the breaker the card was showing), for the break stats.
        val (updated, result) = current.withResultRecorded(team, System.currentTimeMillis()) ?: return null
        matchups[idx] = updated
        persist()
        return result
    }

    /**
     * Start the next rack of this matchup at [now]: solids/stripes is cleared for
     * the open table and the card shows the game as under way, with the breaker
     * the house rule picks. Returns the matchup as it was just before (for the
     * "Game 9 · Bo breaks" message), or null when nobody can break yet.
     */
    fun rematch(matchupId: String, now: Long = System.currentTimeMillis()): Matchup? {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1) return null
        val current = matchups[idx]
        val updated = current.withRematch(now)
        if (updated === current) return null
        matchups[idx] = updated
        persist()
        return current
    }

    /**
     * Start a race to [target] (first to win that many games) from [now]. A race
     * still going is replaced. Returns the updated matchup (for the "Race to 5 ·
     * Ann breaks" message), or null when nothing changed. With [targets] (one
     * per team) it's a handicapped race: each team needs its own number of games.
     */
    fun startRace(
        matchupId: String,
        target: Int,
        targets: List<Int> = emptyList(),
        now: Long = System.currentTimeMillis()
    ): Matchup? {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1) return null
        val m = matchups[idx]
        val updated = if (targets.isEmpty()) m.withRaceStarted(target, now) else m.withRaceStarted(targets, now)
        if (updated === matchups[idx]) return null
        matchups[idx] = updated
        persist()
        return updated
    }

    /**
     * Stop the race being played; its games stay in the history. Returns the
     * races as they were (so the bar's Undo can put it back), or null if there
     * was no race going.
     */
    fun stopRace(matchupId: String): List<Race>? {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1) return null
        val current = matchups[idx]
        val updated = current.withRaceStopped()
        if (updated === current) return null
        matchups[idx] = updated
        persist()
        return current.races
    }

    /** Put a matchup's races back as they were (Undo after stopping one). */
    fun restoreRaces(matchupId: String, races: List<Race>) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1 || matchups[idx].races == races) return
        matchups[idx] = matchups[idx].copy(races = races)
        persist()
    }

    /** Move a matchup off the home screen (or back). Its games still count everywhere else. */
    fun setArchived(matchupId: String, archived: Boolean) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1 || matchups[idx].archived == archived) return
        matchups[idx] = matchups[idx].copy(archived = archived)
        persist()
    }

    /** Change a matchup's house rule for who breaks next. */
    fun setBreakRule(matchupId: String, rule: BreakRule) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1 || matchups[idx].breakRule == rule) return
        matchups[idx] = matchups[idx].copy(breakRule = rule)
        persist()
    }

    /** Remember who won the toss for the first break ([team] is 1-based; saved by team id). */
    fun setFirstBreaker(matchupId: String, team: Int) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1) return
        val updated = matchups[idx].withFirstBreaker(team)
        if (updated === matchups[idx]) return
        matchups[idx] = updated
        persist()
    }

    /** Everyone's record across all matchups, best first, for the leaderboard. */
    val standings: List<PlayerStanding>
        get() = playerStandings(matchups)

    /** Correct an earlier [result]: who really won, who broke ([breaker] null for "not known") and [how] it was won. */
    fun fixResult(matchupId: String, result: GameResult, winner: Int, breaker: Int?, how: HowWon?) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1) return
        val current = matchups[idx]
        val updated = current.withResultFixed(result, winner, breaker, how)
        if (updated === current) return
        matchups[idx] = updated
        persist()
    }

    /**
     * Take back a result, either one just recorded by [recordResult] (the snackbar's
     * Undo) or any past game deleted from History.
     */
    fun undoResult(matchupId: String, result: GameResult) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1) return
        val current = matchups[idx]
        val updated = current.withoutResult(result)
        if (updated === current) return
        matchups[idx] = updated
        persist()
    }
}
