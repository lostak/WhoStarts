package com.example.pooltracker

import kotlin.math.pow

/**
 * The app's look: follow the phone (System default), or always Light or Dark.
 * [key] is what's saved; [label] and [description] are what the Theme dialog shows.
 */
enum class ThemeMode(val key: String, val label: String, val description: String) {
    SYSTEM("system", "System default", "Switches with your phone's dark mode"),
    LIGHT("light", "Light", "Chalk white, for daylight and bright rooms"),
    DARK("dark", "Dark", "The pool-hall look, easy on the eyes in a dim bar");

    /** Whether the app draws dark, given whether the phone itself is in dark mode. */
    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    /** The line under "Theme" in More options ("System default · dark now"). */
    fun menuSummary(systemDark: Boolean): String =
        if (this == SYSTEM) "$label · ${if (systemDark) "dark" else "light"} now" else label

    companion object {
        /** The saved choice, or System default for anything unknown. */
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

/**
 * The theme before anyone has picked one. People who already have games saved
 * have only ever seen the dark pool-hall look, so they keep it; a fresh install
 * follows the phone.
 */
fun defaultThemeMode(hasSavedGames: Boolean): ThemeMode =
    if (hasSavedGames) ThemeMode.DARK else ThemeMode.SYSTEM

/**
 * Every colour the screens use, as ARGB, for one theme. The names come from the
 * original dark pool-hall palette and describe each colour's job there:
 * [cueCream] is the main text, [onSurfaceMuted] secondary text, [brass] the gold
 * accent (text, and buttons with [onBrass] on them), [feltGreenDark] the felt
 * panels (top bar, tonight card) and so on. The light theme keeps each job.
 */
data class PaletteSpec(
    val isDark: Boolean,
    /** Screen background. */
    val surface: Long,
    /** Cards and dialogs. */
    val surfaceVariant: Long,
    /** Felt panels: the top bar, the Tonight and recap cards, the who-won tile. */
    val feltGreenDark: Long,
    /** A selected row, an unranked badge. */
    val feltGreen: Long,
    /** Win-rate bars and the main button colour. */
    val feltGreenLight: Long,
    val brass: Long,
    val brassLight: Long,
    val onBrass: Long,
    val chalkBlue: Long,
    val cueCream: Long,
    val onSurfaceMuted: Long,
    /** The second player in a rivalry. */
    val rivalBlue: Long,
    val onRival: Long,
    val lossRed: Long,
    val medalSilver: Long,
    val medalBronze: Long,
    val error: Long,
    val onError: Long
) {
    /** The backgrounds text sits on, so team-coloured text can be checked against all of them. */
    val textBackgrounds: List<Long> get() = listOf(surface, surfaceVariant, feltGreenDark)

    /**
     * Each piece of text (or a filled button's label) and what it sits on, named
     * for the contrast test. Every one must reach 4.5:1 (WCAG AA for body text).
     */
    fun textPairs(): List<Triple<String, Long, Long>> {
        val pairs = mutableListOf<Triple<String, Long, Long>>()
        val onAnyBackground = listOf(
            "text" to cueCream, "muted text" to onSurfaceMuted, "brass" to brass,
            "brass light" to brassLight, "chalk blue" to chalkBlue, "rival blue" to rivalBlue,
            "loss red" to lossRed, "silver" to medalSilver, "bronze" to medalBronze, "error" to error
        )
        val backgrounds = listOf("surface" to surface, "card" to surfaceVariant, "felt" to feltGreenDark)
        for ((fgName, fg) in onAnyBackground) {
            for ((bgName, bg) in backgrounds) pairs += Triple("$fgName on $bgName", fg, bg)
        }
        pairs += Triple("text on selected row", cueCream, feltGreen)
        pairs += Triple("label on brass", onBrass, brass)
        pairs += Triple("label on rival blue", onRival, rivalBlue)
        pairs += Triple("label on error", onError, error)
        return pairs
    }
}

/** The original pool-hall look: felt green and brass on near-black. */
val DarkSpec = PaletteSpec(
    isDark = true,
    surface = 0xFF0E1A15,
    surfaceVariant = 0xFF16261F,
    feltGreenDark = 0xFF0B2F22,
    feltGreen = 0xFF14432F,
    feltGreenLight = 0xFF1C5A3D,
    brass = 0xFFC9A24B,
    brassLight = 0xFFE0C070,
    onBrass = 0xFF241A00,
    // Lighter than the old 0xFF4E7C8C, which was under 4.5:1 on the cards.
    chalkBlue = 0xFF7FB0C2,
    cueCream = 0xFFF3EFE2,
    onSurfaceMuted = 0xFFB7C6BE,
    rivalBlue = 0xFF8DBFCF,
    onRival = 0xFF10201A,
    lossRed = 0xFFE07A5F,
    medalSilver = 0xFFB9C2C8,
    medalBronze = 0xFFC58E5E,
    error = 0xFFE8838F,
    onError = 0xFF2D0009
)

/** Daylight: warm chalk-white paper, pale felt panels, deep brass and ink. */
val LightSpec = PaletteSpec(
    isDark = false,
    surface = 0xFFF3F0E6,
    surfaceVariant = 0xFFFFFDF7,
    feltGreenDark = 0xFFDCEAE1,
    feltGreen = 0xFFC9E0D1,
    feltGreenLight = 0xFF2E7350,
    brass = 0xFF7D5C12,
    brassLight = 0xFF6B4D00,
    onBrass = 0xFFFFFFFF,
    chalkBlue = 0xFF2C6577,
    cueCream = 0xFF1A2A22,
    onSurfaceMuted = 0xFF4D5E55,
    rivalBlue = 0xFF2A6A80,
    onRival = 0xFFFFFFFF,
    lossRed = 0xFFB3401F,
    medalSilver = 0xFF5C6870,
    medalBronze = 0xFF8E5428,
    error = 0xFFB3261E,
    onError = 0xFFFFFFFF
)

fun paletteSpec(dark: Boolean): PaletteSpec = if (dark) DarkSpec else LightSpec

/** WCAG relative luminance of an ARGB colour (alpha ignored). */
fun relativeLuminance(argb: Long): Double {
    fun channel(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF).toDouble() / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}

/** WCAG contrast ratio between two opaque colours, from 1.0 to 21.0. */
fun contrastRatio(a: Long, b: Long): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

/** Mixes [from] toward [to] by [t] (0..1), opaque. */
private fun mix(from: Long, to: Long, t: Double): Long {
    fun ch(shift: Int): Long {
        val a = (from shr shift) and 0xFF
        val b = (to shr shift) and 0xFF
        return Math.round(a + (b - a) * t) and 0xFF
    }
    return (0xFFL shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

/**
 * A team colour made readable as text on [backgrounds]: unchanged when it already
 * reaches [minRatio] on all of them, otherwise lightened (on a dark theme) or
 * darkened (on a light one) just enough. So a felt-green team's score still reads
 * on the dark cards, and a brass team's on the light ones, in the team's own hue.
 */
fun readableTextArgb(argb: Long, backgrounds: List<Long>, dark: Boolean, minRatio: Double = 4.5): Long {
    val opaque = argb or (0xFFL shl 24)
    fun ok(c: Long) = backgrounds.all { contrastRatio(c, it) >= minRatio }
    if (ok(opaque)) return opaque
    val toward = if (dark) 0xFFFFFFFF else 0xFF000000
    var step = 1
    while (step <= 20) {
        val c = mix(opaque, toward, step / 20.0)
        if (ok(c)) return c
        step++
    }
    return toward
}

/** Ink text on a team or medal colour, unless cream reads better (cue-ball cream: 0xFFF3EFE2, ink: 0xFF15231C). */
fun prefersDarkText(bgArgb: Long): Boolean =
    contrastRatio(0xFF15231C, bgArgb) >= contrastRatio(0xFFF3EFE2, bgArgb)
