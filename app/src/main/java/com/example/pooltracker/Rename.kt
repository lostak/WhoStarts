package com.example.pooltracker

/**
 * Renaming a player everywhere at once, from their player card: fixing a typo
 * ("Anne" for "Ann") in every matchup, archived ones too, or merging two
 * spellings of one person ("Dave" and "David") so the leaderboard, player cards,
 * rivalries and recaps count them as one.
 *
 * Only names change. Each team keeps its id, colour, results, races and coin
 * toss, so nothing about who won or who breaks next moves.
 */

/** Why a rename can't be saved as typed. */
enum class RenameProblem {
    /** Nothing typed (spaces only). */
    BLANK,

    /** Exactly the name it already has everywhere, so nothing would change. */
    UNCHANGED,

    /**
     * The new name belongs to someone who plays with or against this player in
     * at least one matchup ([PlayerRenamePlan.clashes]), so they can't be one person.
     */
    SAME_TABLE
}

/**
 * What renaming [from] to [to] would do, worked out before anything is saved so
 * the dialog can preview it.
 *
 * [to] is the name everyone ends up with: what was typed, tidied up, or the
 * spelling already in use when it [mergeInto]s an existing player. [matchups] is
 * the whole list with the rename applied (unchanged when there's a [problem]).
 */
data class PlayerRenamePlan(
    val from: String,
    val to: String,
    val matchups: List<Matchup>,
    /** How many matchups get the new name, and how many games they hold. */
    val changedMatchups: Int,
    val changedGames: Int,
    /** The existing player this one would be merged into, as they're spelled now; null for a plain rename. */
    val mergeInto: String? = null,
    /** How many matchups and games the existing player already has (0 for a plain rename). */
    val mergeMatchups: Int = 0,
    val mergeGames: Int = 0,
    /** Matchups where both names sit at the table, which rules a merge out. */
    val clashes: List<Matchup> = emptyList(),
    val problem: RenameProblem? = null
) {
    val isMerge: Boolean get() = mergeInto != null

    /** Whether Save should be enabled. */
    val canApply: Boolean get() = problem == null && changedMatchups > 0
}

/** A name as it will be saved: no spaces at the ends, and single spaces inside ("Ann  Lee" becomes "Ann Lee"). */
fun cleanPlayerName(name: String): String = name.trim().replace(Regex("\\s+"), " ")

/**
 * Plan renaming the player [from] to [to] in every one of [matchups]. Names are
 * matched like the leaderboard matches them ([playerKey]: case and surrounding
 * spaces don't matter), so every spelling of [from] ("ann", "Ann ") is renamed.
 *
 * - Typing a name that differs only in case ("ann" to "Ann") just fixes the spelling.
 * - Typing someone else's name merges the two, keeping that player's spelling,
 *   unless they play together or against each other anywhere ([RenameProblem.SAME_TABLE]).
 * - A team with no player names (just "The Sharks") is on the leaderboard under its
 *   team name, so that name is what gets renamed; a team name over named players stays.
 */
fun planPlayerRename(matchups: List<Matchup>, from: String, to: String): PlayerRenamePlan {
    val fromKey = playerKey(from)
    val typed = cleanPlayerName(to)
    val toKey = playerKey(typed)

    if (typed.isEmpty()) {
        return PlayerRenamePlan(from, typed, matchups, 0, 0, problem = RenameProblem.BLANK)
    }

    // Someone else already called this? Then it's a merge, under their spelling.
    var mergeInto: String? = null
    var mergeMatchups = 0
    var mergeGames = 0
    val clashes = mutableListOf<Matchup>()
    if (toKey != fromKey) {
        for (m in matchups) {
            val seats = m.seats()
            val existing = seats[toKey] ?: continue
            if (mergeInto == null) mergeInto = existing.name
            mergeMatchups++
            mergeGames += m.history.size
            if (fromKey in seats) clashes += m
        }
    }
    val finalName = mergeInto ?: typed

    val renamed = matchups.map { it.withPlayerRenamed(fromKey, finalName) }
    val changed = matchups.indices.filter { renamed[it] !== matchups[it] }
    val changedGames = changed.sumOf { matchups[it].history.size }

    val problem = when {
        clashes.isNotEmpty() -> RenameProblem.SAME_TABLE
        changed.isEmpty() -> RenameProblem.UNCHANGED
        else -> null
    }
    return PlayerRenamePlan(
        from = from,
        to = finalName,
        matchups = if (problem == null) renamed else matchups,
        changedMatchups = changed.size,
        changedGames = changedGames,
        mergeInto = mergeInto,
        mergeMatchups = mergeMatchups,
        mergeGames = mergeGames,
        clashes = clashes,
        problem = problem
    )
}

/**
 * This matchup with every spelling of the player keyed [fromKey] changed to
 * [newName], or this very object when nothing needed changing. A name that
 * would then appear twice in one team is kept once.
 */
internal fun Matchup.withPlayerRenamed(fromKey: String, newName: String): Matchup {
    var any = false
    val newTeams = teams.map { team ->
        val named = team.players.filter { it.isNotBlank() }
        if (named.isNotEmpty()) {
            if (team.players.none { playerKey(it) == fromKey && it != newName }) return@map team
            any = true
            val players = team.players
                .map { if (playerKey(it) == fromKey) newName else it }
                .distinctBy { playerKey(it) }
            team.copy(players = players)
        } else {
            // A team without player names is on the leaderboard under its name.
            val shown = team.displayName().trim()
            if (playerKey(shown) != fromKey || shown == newName) return@map team
            any = true
            team.copy(name = newName, players = emptyList())
        }
    }
    return if (any) copy(teams = newTeams) else this
}

/** A rename that has been saved, kept while the player card is open so it can be undone. */
data class RenameDone(
    val plan: PlayerRenamePlan,
    val before: List<Matchup>,
    /** The tournaments before the rename (null when the caller didn't touch them). */
    val tournamentsBefore: List<Tournament>? = null,
    /** The game nights before the rename (null when the caller didn't touch them). */
    val nightsBefore: List<GameNight>? = null,
    /** The game of Killer before the rename, if there was one. */
    val killerBefore: KillerGame? = null
)
