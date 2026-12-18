package com.example.pooltracker

/**
 * Plain text for the Copy actions: a long-press on a leaderboard row copies that
 * player's line, and a player card's Copy button copies the card. The same
 * wording as Share (Share.kt), so a copied line pasted into the group chat reads
 * like a shared one.
 */

/** A leaderboard row, as copied by a long-press: "1. Ann · 12–8 · 60% · races 2 of 3". */
fun PlayerStanding.copyLine(rank: Int?): String = shareLine(rank)

/**
 * A player card, as copied by its Copy button:
 *
 * ```
 * Ann · 12–8 · 60% · All time
 * Won the last 3 games
 * Rating · 1084 · +24 this month
 * Best run · 6 in a row
 * Achievements · 9 of 20
 *
 * vs Bo 4–2
 * vs Cy 3–1 · 1 won by others
 * with Di 2–0
 * ```
 *
 * The run line only shows for a run of two or more (as on the card), each
 * highlight is "title · value", [achievements] is the badge count ("9 of 20",
 * all time) when the card shows it, and opponents and partners with no games in the
 * period are left out. [versus] and [with] word the rows ("vs Bo", "with Di"), so
 * the card's own translated labels can be passed in.
 */
fun PlayerProfile.copyText(
    scopeLabel: String,
    highlights: List<Highlight> = emptyList(),
    achievements: String? = null,
    versus: (String) -> String = { "vs $it" },
    with: (String) -> String = { "with $it" }
): String {
    val pct = if (games == 0) 0 else Math.round(wins * 100.0 / games).toInt()
    val head = if (games == 0) "$name · $scopeLabel" else "$name · $wins–$losses · $pct% · $scopeLabel"
    val top = listOfNotNull(head, runLabel()) + highlights.map { "${it.title} · ${it.value}" } +
        listOfNotNull(achievements?.let { "Achievements · $it" })
    val rows = rivals.filter { it.games > 0 }.map { "${versus(it.opponent)} ${it.recordLabel()}" } +
        partners.filter { it.games > 0 }.map { "${with(it.partner)} ${it.recordLabel()}" }
    return (if (rows.isEmpty()) top else top + "" + rows).joinToString("\n")
}
