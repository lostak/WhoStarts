package com.example.pooltracker

import java.util.UUID

/**
 * Merging a backup into what's already on this phone, instead of replacing it:
 * two phones that both kept score, or an old backup found after starting afresh.
 *
 * Nothing on the phone is changed or removed. A backup matchup that is the same
 * as one here (the same matchup copied across, or the same teams set up on both
 * phones) gets the games this phone doesn't have yet; anything else is added as
 * a new matchup. Games are matched by the moment they were saved, so merging the
 * same file twice adds nothing the second time.
 */

/** What merging gives one matchup already on this phone: its [title] and what's new for it. */
data class MergeGain(val title: String, val games: Int, val races: Int)

/**
 * The result of merging a backup into this phone's [before]: the full list to
 * save ([matchups]), and what changed, for the preview and the snackbar.
 */
data class MergePlan(
    val before: List<Matchup>,
    val matchups: List<Matchup>,
    /** Backup matchups that weren't here, as they'll be added. */
    val added: List<Matchup>,
    /** Matchups already here that get new games or races. */
    val gains: List<MergeGain>,
    /** Games in the backup that are already on this phone (skipped). */
    val alreadyHere: Int,
    /** Games saved at the same moment on both, with a different winner: this phone's result is kept. */
    val conflicts: Int
) {
    /** Games added in all: to matchups already here and in the new ones. */
    val newGames: Int get() = gains.sumOf { it.games } + added.sumOf { it.history.size }
    val nothingNew: Boolean get() = added.isEmpty() && gains.isEmpty()
}

/** How a team is recognised on another phone: its players (any order, any case), or its name. */
internal fun Team.mergeKey(): String? {
    val people = players.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.sorted()
    if (people.isNotEmpty()) return "p:" + people.joinToString("\u0000")
    val n = name?.trim()?.lowercase().orEmpty()
    return if (n.isNotEmpty()) "n:$n" else null
}

/**
 * Which of [local]'s teams each of [incoming]'s teams is (0-based, by position in
 * [incoming]), or null when they aren't the same line-up. Teams are paired by id
 * first (the same matchup copied across, renames included), then by players or name.
 */
internal fun teamMapping(incoming: Matchup, local: Matchup): IntArray? {
    if (incoming.teams.size != local.teams.size) return null
    val map = IntArray(incoming.teams.size) { -1 }
    val taken = BooleanArray(local.teams.size)
    incoming.teams.forEachIndexed { i, t ->
        val j = local.teams.indexOfFirst { it.id == t.id }
        if (j >= 0 && !taken[j]) { map[i] = j; taken[j] = true }
    }
    incoming.teams.forEachIndexed { i, t ->
        if (map[i] >= 0) return@forEachIndexed
        val key = t.mergeKey() ?: return null
        val j = local.teams.indices.firstOrNull { !taken[it] && local.teams[it].mergeKey() == key } ?: return null
        map[i] = j
        taken[j] = true
    }
    return map
}

/**
 * Merge [backup] into this phone's [current] matchups. [newId] names a backup
 * matchup whose id is already used here by a different line-up (so neither is lost).
 */
fun mergeBackup(
    current: List<Matchup>,
    backup: List<Matchup>,
    newId: () -> String = { UUID.randomUUID().toString() }
): MergePlan {
    val merged = current.toMutableList()
    val claimed = BooleanArray(current.size)
    val pairing = arrayOfNulls<Pair<Int, IntArray>>(backup.size)

    // 1. The same matchup copied across (same id), when its teams still line up.
    backup.forEachIndexed { b, m ->
        val l = current.indexOfFirst { it.id == m.id }
        if (l < 0 || claimed[l]) return@forEachIndexed
        val map = teamMapping(m, current[l]) ?: return@forEachIndexed
        pairing[b] = l to map
        claimed[l] = true
    }
    // 2. The same teams set up separately on each phone. Where there's a choice, the
    // pairs sharing the most games go first, then the backup's order, then this phone's.
    class Candidate(val b: Int, val l: Int, val map: IntArray, val shared: Int)
    val candidates = backup.indices.filter { pairing[it] == null }.flatMap { b ->
        val stamps = backup[b].history.map { it.timestamp }.toSet()
        current.indices.filter { !claimed[it] }.mapNotNull { l ->
            teamMapping(backup[b], current[l])?.let { map ->
                Candidate(b, l, map, current[l].history.count { it.timestamp in stamps })
            }
        }
    }.sortedWith(compareByDescending<Candidate> { it.shared }.thenBy { it.b }.thenBy { it.l })
    for (c in candidates) {
        if (pairing[c.b] != null || claimed[c.l]) continue
        pairing[c.b] = c.l to c.map
        claimed[c.l] = true
    }

    val added = mutableListOf<Matchup>()
    val gains = mutableListOf<MergeGain>()
    var alreadyHere = 0
    var conflicts = 0
    val usedIds = current.map { it.id }.toMutableSet()

    backup.forEachIndexed { b, m ->
        val pair = pairing[b]
        if (pair == null) {
            val id = if (m.id in usedIds) newId() else m.id
            usedIds += id
            val fresh = m.copy(id = id, history = m.history.sortedBy { it.timestamp }.distinctBy { it.timestamp }.toMutableList())
            added += fresh
            merged += fresh
            return@forEachIndexed
        }
        val (l, map) = pair
        val here = merged[l]
        val byTime = here.history.associateBy { it.timestamp }
        val newGames = mutableListOf<GameResult>()
        for (g in m.history.distinctBy { it.timestamp }) {
            val winner = map.getOrNull(g.winnerTeam - 1)?.plus(1) ?: continue
            val breaker = g.breakerTeam?.let { map.getOrNull(it - 1)?.plus(1) }
            val existing = byTime[g.timestamp]
            when {
                existing == null -> newGames += g.copy(
                    winnerTeam = winner,
                    breakerTeam = breaker,
                    points = remappedPoints(g.points, here.teamCount) { team -> map.getOrNull(team - 1)?.plus(1) }
                )
                existing.winnerTeam == winner -> alreadyHere++
                else -> conflicts++
            }
        }
        val raceStarts = here.races.map { it.startedAt }.toSet()
        // A handicap follows its team, whatever order the teams are in on this phone.
        val newRaces = m.races.filter { it.startedAt !in raceStarts }.distinctBy { it.startedAt }
            .map { race -> race.remapped(here.teamCount) { team -> map.getOrNull(team - 1)?.plus(1) } }
        if (newGames.isEmpty() && newRaces.isEmpty()) return@forEachIndexed
        merged[l] = here.copy(
            history = (here.history + newGames).sortedBy { it.timestamp }.toMutableList(),
            races = (here.races + newRaces).sortedBy { it.startedAt }
        )
        gains += MergeGain(here.title(), newGames.size, newRaces.size)
    }
    return MergePlan(current.toList(), merged, added, gains, alreadyHere, conflicts)
}

private fun plural(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

/** The merge preview's headline: "Adds 2 matchups and 37 games", or that there's nothing new. */
fun MergePlan.summary(): String {
    if (nothingNew) return "Everything in this backup is already on this phone."
    val raceOnly = gains.sumOf { it.races }
    val parts = buildList {
        if (added.isNotEmpty()) add(plural(added.size, "matchup", "matchups"))
        if (newGames > 0) add(plural(newGames, "game", "games"))
        if (isEmpty() && raceOnly > 0) add(plural(raceOnly, "race", "races"))
    }
    return "Adds " + parts.joinToString(" and ")
}

/**
 * What the merge adds, matchup by matchup, new ones first: "Cy vs Ed · new ·
 * 12 games", "Ann vs Bo · +25 games", then "and 3 more" past [max].
 */
fun MergePlan.detailLines(max: Int = 5): List<String> {
    val lines = added.map { it.title() + " · new · " + plural(it.history.size, "game", "games") } +
        gains.map { g ->
            g.title + " · " + listOfNotNull(
                g.games.takeIf { it > 0 }?.let { "+" + plural(it, "game", "games") },
                g.races.takeIf { it > 0 }?.let { "+" + plural(it, "race", "races") }
            ).joinToString(" · ")
        }
    val shown = lines.take(max)
    return if (lines.size > shown.size) shown + "and ${lines.size - shown.size} more" else shown
}

/** The small print under the preview: what's skipped, and that nothing here is lost. */
fun MergePlan.footnote(): String = buildList {
    if (alreadyHere > 0) add(plural(alreadyHere, "game is", "games are") + " already here, so skipped.")
    if (conflicts > 0) {
        add(plural(conflicts, "game was", "games were") + " saved with a different winner on each phone; this phone's result is kept.")
    }
    add("Nothing on this phone is changed or removed. You can undo straight after.")
}.joinToString(" ")

/** The snackbar after merging: "Merged 2 matchups · 37 games". */
fun MergePlan.mergedMessage(): String {
    if (nothingNew) return "Nothing new to merge"
    return "Merged " + summary().removePrefix("Adds ").replace(" and ", " · ")
}
