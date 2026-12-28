package com.example.pooltracker

/**
 * How a game was won, when it's worth remembering: noted with one tap on the
 * "Ann won" bar (or later, in History), never asked for. Most games say nothing.
 *
 * [chip] is the button, [line] reads after "Ann won · ", [one] and [many] count
 * them ("1 break and run", "3 break and runs"). [byBreaker] says which side of
 * the break it belongs to: true needs the winner to have broken, false needs
 * someone else to have, null is either.
 */
enum class HowWon(val chip: String, val line: String, val one: String, val many: String, val byBreaker: Boolean?) {
    /** Broke, and cleared the table without the other side getting a shot. */
    BREAK_RUN("Break and run", "break and run", "break and run", "break and runs", true),

    /** The game ball went down on the break. */
    ON_BREAK("On the break", "won on the break", "win on the break", "wins on the break", true),

    /** The other side broke, and the winner cleared the table on their first visit. */
    RUN_OUT("Ran the table", "ran the table", "table run", "table runs", false),

    /** The other side lost it themselves: potted the 8 early, or fouled on it. */
    FOUL("Lost on the 8", "other side lost it on the 8", "gift on the 8", "gifts on the 8", null);

    /** How it's saved; stable even if the enum is renamed. */
    val storageKey: String get() = name.lowercase()

    companion object {
        fun fromStorage(key: String?): HowWon? = entries.firstOrNull { it.storageKey == key }

        /** What could be true of a game [winner] won when [breaker] broke (null: not known, so anything). */
        fun choices(winner: Int, breaker: Int?): List<HowWon> =
            entries.filter { breaker == null || it.byBreaker == null || it.byBreaker == (breaker == winner) }
    }
}

/** Who broke, when it's known: saved with the game, or plain from how it was won (a break and run). */
val GameResult.brokenBy: Int? get() = breakerTeam ?: winnerTeam.takeIf { how?.byBreaker == true }

/**
 * A copy of this matchup with [result] noted as won by [how] (null, or the same
 * one again, clears it), and the result as it's saved now. Null when the game
 * isn't here any more or it can't have been won that way.
 */
fun Matchup.withHowWon(result: GameResult, how: HowWon?): Pair<Matchup, GameResult>? {
    val idx = history.lastIndexOf(result)
    if (idx == -1) return null
    val picked = how.takeIf { it != result.how }
    if (picked != null && picked !in HowWon.choices(result.winnerTeam, result.breakerTeam)) return null
    val noted = result.copy(how = picked)
    return copy(history = history.toMutableList().apply { this[idx] = noted }) to noted
}

/** The latest game's "break and run", or "Bo lost it on the 8", for the "Ann won" bar; null when nobody noted it. */
fun Matchup.latestHowLine(): String? = history.lastOrNull()?.let { howLine(it) }

/** How [result] was won, to read after "Ann won · ". */
fun Matchup.howLine(result: GameResult): String? =
    if (result.how == HowWon.FOUL && isHeadToHead) "${teamName(3 - result.winnerTeam)} lost it on the 8" else result.how?.line

/** Counts of each way of winning, in the enum's order: "2 break and runs · 1 win on the break". Null when there are none. */
fun howWonLabel(counts: Map<HowWon, Int>): String? =
    HowWon.entries.mapNotNull { h -> (counts[h] ?: 0).takeIf { it > 0 }?.let { "$it ${if (it == 1) h.one else h.many}" } }
        .joinToString(" · ").ifEmpty { null }

/** How each team (index 0 = team 1) won the games that say so. */
fun Matchup.howWonByTeam(): List<Map<HowWon, Int>> =
    (1..teamCount).map { t -> history.filter { it.winnerTeam == t }.mapNotNull { it.how }.groupingBy { it }.eachCount() }

/** "Noted for 3 of 40 games. Tap a game below to add it.", or null when every game says how. */
fun Matchup.howWonNote(): String? {
    val noted = history.count { it.how != null }
    if (noted == history.size) return null
    return "Noted for $noted of ${history.size} games. Tap a game below to add it."
}

/**
 * The night's finishes for its banner and recap: who cleared the table or won on
 * the break, most first ("Ann: 2 break and runs · Bo: 1 table run"). Gifts on the 8
 * aren't anyone's doing, so they're left out. Null when nobody did.
 */
fun Session.finishesLine(): String? {
    val byPlayer = LinkedHashMap<String, Pair<String, MutableMap<HowWon, Int>>>()
    for (m in matchups) {
        val seats = m.seats()
        for (r in m.history) {
            val how = r.how?.takeIf { it != HowWon.FOUL } ?: continue
            for ((key, seat) in seats) if (r.winnerTeam in seat.teams) {
                val counts = byPlayer.getOrPut(key) { seat.name to sortedMapOf() }.second
                counts[how] = (counts[how] ?: 0) + 1
            }
        }
    }
    return byPlayer.values
        .sortedWith(compareByDescending<Pair<String, Map<HowWon, Int>>> { it.second.values.sum() }.thenBy { it.first.lowercase() })
        .joinToString(" · ") { (name, counts) -> "$name: ${howWonLabel(counts)!!.replace(" · ", ", ")}" }
        .ifEmpty { null }
}

/** The player card's "Finishes" tile: their break and runs, wins on the break and table runs. */
fun PlayerProfile.finishesHighlight(): Highlight? {
    val label = howWonLabel(howWon - HowWon.FOUL) ?: return null
    return Highlight(HighlightKind.FINISHES, title = "Finishes", value = label, spoken = "Finishes: ${label.replace(" · ", ", ")}")
}

/** Games lost on the 8 before a player card brings it up. */
const val LOST_ON_EIGHT_MIN = 3

/** The player card's gentle nudge: "Lost on the 8 · 4 times", from [LOST_ON_EIGHT_MIN]. */
fun PlayerProfile.lostOnEightHighlight(): Highlight? =
    if (lostOnEight < LOST_ON_EIGHT_MIN) null
    else Highlight(HighlightKind.LOST_ON_EIGHT, "Lost on the 8", "$lostOnEight times", "Lost on the 8 $lostOnEight times", good = false)
