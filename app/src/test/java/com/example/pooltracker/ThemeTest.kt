package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests for the theme choice and the contrast of both palettes. */
class ThemeTest {
    private fun ratio(a: Long, b: Long) = contrastRatio(a, b)

    @Test fun systemDefaultFollowsThePhoneAndTheOthersDont() {
        assertTrue(ThemeMode.SYSTEM.isDark(systemDark = true))
        assertFalse(ThemeMode.SYSTEM.isDark(systemDark = false))
        assertFalse(ThemeMode.LIGHT.isDark(systemDark = true))
        assertTrue(ThemeMode.DARK.isDark(systemDark = false))
    }

    @Test fun barIconsAreLightOnEveryDarkScreen() {
        assertFalse(lightBarIcons(darkTheme = false, darkScreen = false))
        assertTrue(lightBarIcons(darkTheme = false, darkScreen = true)) // the scoreboard, in the light theme
        assertTrue(lightBarIcons(darkTheme = true, darkScreen = false))
        assertTrue(lightBarIcons(darkTheme = true, darkScreen = true))
    }

    @Test fun savedKeysRoundTripAndAnythingElseMeansSystem() {
        ThemeMode.entries.forEach { assertEquals(it, ThemeMode.fromKey(it.key)) }
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("sepia"))
        // Keys are what's saved on the phone, so they must never change.
        assertEquals(listOf("system", "light", "dark"), ThemeMode.entries.map { it.key })
    }

    @Test fun existingPlayersKeepTheDarkLookAndNewInstallsFollowThePhone() {
        assertEquals(ThemeMode.DARK, defaultThemeMode(hasSavedGames = true))
        assertEquals(ThemeMode.SYSTEM, defaultThemeMode(hasSavedGames = false))
    }

    @Test fun menuSaysWhatSystemDefaultIsDoingRightNow() {
        assertEquals("System default · dark now", ThemeMode.SYSTEM.menuSummary(systemDark = true))
        assertEquals("System default · light now", ThemeMode.SYSTEM.menuSummary(systemDark = false))
        assertEquals("Light", ThemeMode.LIGHT.menuSummary(systemDark = true))
        assertEquals("Dark", ThemeMode.DARK.menuSummary(systemDark = false))
        ThemeMode.entries.forEach { assertTrue(it.description.isNotBlank()) }
    }

    @Test fun contrastRatioMatchesWcag() {
        assertEquals(21.0, ratio(0xFF000000, 0xFFFFFFFF), 0.01)
        assertEquals(1.0, ratio(0xFF7D5C12, 0xFF7D5C12), 0.0001)
        // WCAG's own example: #777777 on white is about 4.48:1.
        assertEquals(4.48, ratio(0xFF777777, 0xFFFFFFFF), 0.01)
        assertEquals(ratio(0xFF123456, 0xFFABCDEF), ratio(0xFFABCDEF, 0xFF123456), 1e-9)
    }

    @Test fun everyTextColourReadsOnEveryBackgroundInBothThemes() {
        for (spec in listOf(DarkSpec, LightSpec)) {
            val failures = spec.textPairs()
                .filter { (_, fg, bg) -> ratio(fg, bg) < 4.5 }
                .map { (name, fg, bg) -> "${if (spec.isDark) "dark" else "light"}: $name = ${"%.2f".format(ratio(fg, bg))}" }
            assertTrue(failures.joinToString("\n"), failures.isEmpty())
        }
    }

    @Test fun theTwoThemesReallyAreDarkAndLight() {
        assertTrue(relativeLuminance(DarkSpec.surface) < 0.05)
        assertTrue(relativeLuminance(LightSpec.surface) > 0.8)
        DarkSpec.textBackgrounds.forEach { assertTrue(relativeLuminance(it) < relativeLuminance(DarkSpec.cueCream)) }
        LightSpec.textBackgrounds.forEach { assertTrue(relativeLuminance(it) > relativeLuminance(LightSpec.cueCream)) }
        assertTrue(DarkSpec.isDark)
        assertFalse(LightSpec.isDark)
        assertEquals(DarkSpec, paletteSpec(dark = true))
        assertEquals(LightSpec, paletteSpec(dark = false))
    }

    @Test fun theDarkThemeKeepsItsPoolHallColours() {
        // The look people know: felt green and brass on near-black, cream text.
        assertEquals(0xFF0E1A15, DarkSpec.surface)
        assertEquals(0xFF0B2F22, DarkSpec.feltGreenDark)
        assertEquals(0xFFC9A24B, DarkSpec.brass)
        assertEquals(0xFFF3EFE2, DarkSpec.cueCream)
    }

    @Test fun everyTeamColourIsMadeReadableAsTextInBothThemes() {
        for (spec in listOf(DarkSpec, LightSpec)) {
            TeamColorArgbs.forEach { argb ->
                val team = argb.toLong() and 0xFFFFFFFFL
                val text = readableTextArgb(team, spec.textBackgrounds, spec.isDark)
                spec.textBackgrounds.forEach { bg ->
                    assertTrue(
                        "team %08X on %08X (%s) = %.2f".format(team, bg, if (spec.isDark) "dark" else "light", ratio(text, bg)),
                        ratio(text, bg) >= 4.5
                    )
                }
            }
        }
    }

    @Test fun aTeamColourThatAlreadyReadsIsLeftAlone() {
        // Brass on the dark cards is already over 4.5:1, so it keeps its exact colour.
        assertEquals(0xFFC9A24B, readableTextArgb(0xFFC9A24B, DarkSpec.textBackgrounds, dark = true))
        // Bright blue on the light theme too.
        val blue = 0xFF2F7FB3
        val onLight = readableTextArgb(blue, LightSpec.textBackgrounds, dark = false)
        assertTrue(ratio(onLight, LightSpec.surface) >= 4.5)
    }

    @Test fun aDarkTeamColourIsLightenedOnTheDarkThemeAndALightOneDarkenedOnTheLight() {
        val felt = 0xFF1C5A3D
        val onDark = readableTextArgb(felt, DarkSpec.textBackgrounds, dark = true)
        assertTrue(relativeLuminance(onDark) > relativeLuminance(felt))
        val brass = 0xFFC9A24B
        val onLight = readableTextArgb(brass, LightSpec.textBackgrounds, dark = false)
        assertTrue(relativeLuminance(onLight) < relativeLuminance(brass))
        // Still recognisably the team's hue: more red than blue for brass.
        assertTrue(((onLight shr 16) and 0xFF) > (onLight and 0xFF))
    }

    @Test fun labelsOnTeamAndMedalColoursPickWhicheverReadsBetter() {
        val ink = 0xFF15231C
        val cream = 0xFFF3EFE2
        val all = TeamColorArgbs.map { it.toLong() and 0xFFFFFFFFL } +
            listOf(DarkSpec.medalSilver, DarkSpec.medalBronze, LightSpec.medalSilver, LightSpec.medalBronze, DarkSpec.brass, LightSpec.brass)
        all.forEach { bg ->
            val text = if (prefersDarkText(bg)) ink else cream
            val other = if (prefersDarkText(bg)) cream else ink
            assertTrue("%08X".format(bg), ratio(text, bg) >= ratio(other, bg))
        }
        assertTrue(prefersDarkText(0xFFE0C070))
        assertFalse(prefersDarkText(0xFF1C5A3D))
    }
}
