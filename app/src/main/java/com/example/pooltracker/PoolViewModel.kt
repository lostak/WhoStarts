package com.example.pooltracker

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel

class PoolViewModel(app: Application) : AndroidViewModel(app) {

    val matchups = mutableStateListOf<Matchup>()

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
        hapticsOn = Storage.loadHaptics(app)
        themeMode = Storage.loadThemeMode(app)
        dismissedTips = Storage.loadDismissedTips(app)
        dismissedRecap = Storage.loadDismissedRecap(app)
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
    }

    fun setHaptics(on: Boolean) {
        if (hapticsOn == on) return
        hapticsOn = on
        Storage.saveHaptics(getApplication(), on)
    }

    fun chooseTheme(mode: ThemeMode) {
        if (themeMode == mode) return
        themeMode = mode
        Storage.saveThemeMode(getApplication(), mode)
    }

    private fun persist() {
        Storage.save(getApplication(), matchups)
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
        return RenameDone(plan, replaceAll(plan.matchups))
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

    /** Correct an earlier [result]: who really won and who broke ([breaker] null for "not known"). */
    fun fixResult(matchupId: String, result: GameResult, winner: Int, breaker: Int?) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1) return
        val current = matchups[idx]
        val updated = current.withResultFixed(result, winner, breaker)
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
