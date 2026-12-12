package com.example.pooltracker

import android.app.Application
import androidx.compose.runtime.mutableStateListOf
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

    init {
        matchups.addAll(Storage.load(app))
    }

    private fun persist() {
        Storage.save(getApplication(), matchups)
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
     * Update a matchup's teams (names, players, colors) and ball assignment.
     * History is kept, but results referring to teams that were removed are
     * dropped so win counts stay consistent with the new roster.
     */
    fun updateTeams(matchupId: String, teams: List<Team>, solidsTeam: Int?) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1 || teams.size < 2) return
        val current = matchups[idx]
        val prunedHistory = current.history.filter { it.winnerTeam in 1..teams.size }.toMutableList()
        matchups[idx] = current.copy(
            teams = teams,
            history = prunedHistory,
            solidsTeam = solidsTeam?.takeIf { teams.size == 2 && it in 1..2 },
            firstBreaker = current.firstBreaker?.takeIf { it in 1..teams.size }
        )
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
        // Build a brand-new history list (not a mutated in-place reference) so the
        // new Matchup is structurally *different* from the old one. Compose (and
        // SnapshotStateList) can otherwise decide nothing changed and skip redrawing.
        val result = GameResult(System.currentTimeMillis(), team)
        val newHistory = (current.history + result).toMutableList()
        matchups[idx] = current.copy(history = newHistory)
        persist()
        return result
    }

    /** Change a matchup's house rule for who breaks next. */
    fun setBreakRule(matchupId: String, rule: BreakRule) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1 || matchups[idx].breakRule == rule) return
        matchups[idx] = matchups[idx].copy(breakRule = rule)
        persist()
    }

    /** Remember who won the toss for the first break ([team] is 1-based). */
    fun setFirstBreaker(matchupId: String, team: Int) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1 || team !in 1..matchups[idx].teamCount || matchups[idx].firstBreaker == team) return
        matchups[idx] = matchups[idx].copy(firstBreaker = team)
        persist()
    }

    /** Everyone's record across all matchups, best first, for the leaderboard. */
    val standings: List<PlayerStanding>
        get() = playerStandings(matchups)

    /** Re-credit an earlier [result] to [team] (1-based), e.g. a game logged for the wrong side. */
    fun changeWinner(matchupId: String, result: GameResult, team: Int) {
        val idx = matchups.indexOfFirst { it.id == matchupId }
        if (idx == -1) return
        val current = matchups[idx]
        val updated = current.withWinnerChanged(result, team)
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
