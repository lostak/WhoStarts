package com.example.pooltracker

/**
 * The table's house rule for who breaks the next rack. Saved per matchup, so a
 * singles rivalry can play "loser breaks" while a three-way game takes turns.
 */
enum class BreakRule(val label: String) {
    /** Whoever won the last game breaks the next one. The default. */
    WINNER("Winner breaks"),

    /** Whoever lost the last game breaks. Head-to-head only: three teams have no single loser. */
    LOSER("Loser breaks"),

    /** Teams take turns in the order they're listed, starting from whoever broke first. */
    ALTERNATE("Take turns");

    /** How the rule is saved; stable even if the enum is renamed. */
    val storageKey: String get() = name.lowercase()

    companion object {
        /** The saved rule, or [WINNER] for older saves (or anything unrecognised). */
        fun fromStorage(key: String?): BreakRule = values().firstOrNull { it.storageKey == key } ?: WINNER
    }
}

/** The rules that make sense for this matchup: "Loser breaks" needs exactly two teams. */
fun Matchup.availableBreakRules(): List<BreakRule> =
    if (isHeadToHead) BreakRule.values().toList() else listOf(BreakRule.WINNER, BreakRule.ALTERNATE)

/** The rule actually applied: a saved "Loser breaks" falls back to "Winner breaks" once a third team joins. */
val Matchup.effectiveBreakRule: BreakRule
    get() = if (breakRule in availableBreakRules()) breakRule else BreakRule.WINNER

/**
 * Who breaks the next game (1-based team), or null when that isn't known yet:
 * no games played and no coin toss for the first break.
 *
 * - Winner breaks: the last game's winner.
 * - Loser breaks: the other team.
 * - Take turns: counting on from [Matchup.firstBreaker] (team 1 if nobody tossed)
 *   one team per game played, wrapping round.
 *
 * Before the first game it's whoever won the toss, for every rule.
 */
fun Matchup.nextBreaker(): Int? {
    val first = firstBreaker?.takeIf { it in 1..teamCount }
    val rule = effectiveBreakRule
    if (rule == BreakRule.ALTERNATE) {
        val start = (first ?: 1) - 1
        return (start + history.size) % teamCount + 1
    }
    val last = lastWinner ?: return first
    return when (rule) {
        BreakRule.LOSER -> if (last == 1) 2 else 1
        else -> last
    }
}

/** The pill on each card: "Bo breaks next", "Ann breaks first", or null when nobody knows yet. */
fun Matchup.nextBreakLabel(): String? {
    val team = nextBreaker() ?: return null
    return if (history.isEmpty()) "${teamName(team)} breaks first" else "${teamName(team)} breaks next"
}

/**
 * What TalkBack reads for the next-break pill, e.g. "Next break: Bo. House rule:
 * loser breaks". Before anyone's decided: "Nobody's broken yet. House rule:
 * winner breaks".
 */
fun Matchup.nextBreakDescription(): String {
    val rule = "House rule: ${effectiveBreakRule.label.lowercase()}"
    val team = nextBreaker() ?: return "Nobody's broken yet. $rule"
    val which = if (history.isEmpty()) "First break" else "Next break"
    return "$which: ${teamName(team)}. $rule"
}

/**
 * The "X won" bar, plus who breaks next when that isn't simply the winner (loser
 * breaks, or taking turns): "Ann won · takes the lead · Bo breaks next". Under
 * "winner breaks" it's the same as [resultMessage].
 */
fun Matchup.resultMessageWithBreak(): String {
    val message = resultMessage()
    val breaker = nextBreaker() ?: return message
    return if (breaker == lastWinner) message else "$message · ${teamName(breaker)} breaks next"
}
