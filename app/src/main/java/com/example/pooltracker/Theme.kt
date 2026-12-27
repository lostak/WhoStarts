package com.example.pooltracker

import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

/** One theme's colours, ready for Compose (built once from a [PaletteSpec]). */
class PoolColors(val spec: PaletteSpec) {
    val isDark = spec.isDark
    val surface = Color(spec.surface)
    val surfaceVariant = Color(spec.surfaceVariant)
    val feltGreenDark = Color(spec.feltGreenDark)
    val feltGreen = Color(spec.feltGreen)
    val feltGreenLight = Color(spec.feltGreenLight)
    val brass = Color(spec.brass)
    val brassLight = Color(spec.brassLight)
    val onBrass = Color(spec.onBrass)
    val chalkBlue = Color(spec.chalkBlue)
    val cueCream = Color(spec.cueCream)
    val onSurfaceMuted = Color(spec.onSurfaceMuted)
    val rivalBlue = Color(spec.rivalBlue)
    val onRival = Color(spec.onRival)
    val lossRed = Color(spec.lossRed)
    val medalSilver = Color(spec.medalSilver)
    val medalBronze = Color(spec.medalBronze)
    val error = Color(spec.error)
    val onError = Color(spec.onError)
}

private val DarkColors = PoolColors(DarkSpec)
private val LightColors = PoolColors(LightSpec)

/**
 * The colours in use right now. Snapshot state, so every screen (and every chart's
 * draw pass) that read a colour redraws when the theme changes, without the colour
 * names below needing a composable context.
 */
private var activeColors by mutableStateOf(DarkColors)

// The named colours the screens use; each follows the current theme (see PaletteSpec
// for each one's job). Text is CueCream, secondary text OnSurfaceMuted, and so on.
val FeltGreenDark: Color get() = activeColors.feltGreenDark
val FeltGreen: Color get() = activeColors.feltGreen
val FeltGreenLight: Color get() = activeColors.feltGreenLight
val Brass: Color get() = activeColors.brass
val BrassLight: Color get() = activeColors.brassLight
val OnBrass: Color get() = activeColors.onBrass
val ChalkBlue: Color get() = activeColors.chalkBlue
val CueCream: Color get() = activeColors.cueCream
val Surface: Color get() = activeColors.surface
val SurfaceVariant: Color get() = activeColors.surfaceVariant
val OnSurfaceMuted: Color get() = activeColors.onSurfaceMuted
val RivalBlue: Color get() = activeColors.rivalBlue
val OnRival: Color get() = activeColors.onRival
val LossRed: Color get() = activeColors.lossRed
val MedalSilver: Color get() = activeColors.medalSilver
val MedalBronze: Color get() = activeColors.medalBronze

/**
 * How much of the theme's green goes into a dialog's and a menu's [SurfaceVariant], so they stand off the
 * cards behind them. Material stopped doing this by itself in 1.3, so every AlertDialog and DropdownMenu asks for it.
 */
val DialogTint = 6.dp
val MenuTint = 3.dp

/** Whether the app is drawing its dark theme right now. */
val isDarkTheme: Boolean get() = activeColors.isDark

// Colours that don't change with the theme: things with a real-world colour of their
// own (the cue ball, the brass coin, team colours) and text on team colours.
/** Cue-ball white, and light text on a dark team colour. */
val Cream = Color(0xFFF3EFE2)
/** Dark text on a light team colour. */
val Ink = Color(0xFF15231C)
/** The brass team colour, and a brass coin's face. */
val BrassGold = Color(0xFFC9A24B)
val BrassGoldLight = Color(0xFFE0C070)
/** A won game in the W/L strip (always with [Cream] on it). */
val WinGreen = Color(0xFF2E7042)

/**
 * [color] (a team's colour) as text on this theme's cards: unchanged when it already
 * reads at 4.5:1, otherwise nudged lighter (dark theme) or darker (light theme).
 */
fun readableText(color: Color): Color {
    val colors = activeColors
    return Color(readableTextArgb(color.toArgb().toLong() and 0xFFFFFFFFL, colors.spec.textBackgrounds, colors.isDark))
}

private fun PoolColors.scheme(): ColorScheme = if (isDark) {
    darkColorScheme(
        primary = feltGreenLight,
        onPrimary = cueCream,
        primaryContainer = feltGreen,
        onPrimaryContainer = cueCream,
        secondary = brass,
        onSecondary = onBrass,
        secondaryContainer = feltGreen,
        onSecondaryContainer = cueCream,
        tertiary = chalkBlue,
        background = surface,
        onBackground = cueCream,
        surface = surfaceVariant,
        onSurface = cueCream,
        surfaceVariant = feltGreenDark,
        onSurfaceVariant = onSurfaceMuted,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surfaceVariant,
        surfaceContainer = surfaceVariant,
        surfaceContainerHigh = Color(0xFF1C2E26),
        surfaceContainerHighest = Color(0xFF22362C),
        inverseSurface = Cream,
        inverseOnSurface = Ink,
        inversePrimary = Color(0xFF7D5C12),
        outline = feltGreenLight,
        outlineVariant = feltGreen,
        error = error,
        onError = onError
    )
} else {
    lightColorScheme(
        primary = Color(0xFF1C5A3D),
        onPrimary = Color.White,
        primaryContainer = feltGreen,
        onPrimaryContainer = cueCream,
        secondary = brass,
        onSecondary = onBrass,
        secondaryContainer = feltGreen,
        onSecondaryContainer = cueCream,
        tertiary = chalkBlue,
        background = surface,
        onBackground = cueCream,
        surface = surfaceVariant,
        onSurface = cueCream,
        surfaceVariant = feltGreenDark,
        onSurfaceVariant = onSurfaceMuted,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = surfaceVariant,
        surfaceContainer = surfaceVariant,
        surfaceContainerHigh = Color(0xFFF7F4EC),
        surfaceContainerHighest = Color(0xFFEDE9DD),
        inverseSurface = Color(0xFF22332A),
        inverseOnSurface = Cream,
        inversePrimary = BrassGoldLight,
        outline = Color(0xFF7C8C83),
        outlineVariant = feltGreen,
        error = error,
        onError = onError
    )
}

/** Whether the phone itself is in dark mode, outside of Compose (before setContent). */
fun ComponentActivity.systemInDarkMode(): Boolean =
    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

/**
 * Edge to edge with see-through bars, and status/nav bar icons that read on the
 * theme's background: light icons on the dark theme, dark icons on the light one.
 * Also paints the window itself, so nothing flashes the other theme's colour.
 */
fun ComponentActivity.applyPoolSystemBars(dark: Boolean) {
    val transparent = android.graphics.Color.TRANSPARENT
    if (dark) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(transparent),
            navigationBarStyle = SystemBarStyle.dark(transparent)
        )
    } else {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(transparent, transparent),
            // Android 8.0 can't draw dark nav-bar icons, so it gets a dim scrim behind light ones.
            navigationBarStyle = SystemBarStyle.light(transparent, android.graphics.Color.argb(0x80, 0x1B, 0x1B, 0x1B))
        )
    }
    window.setBackgroundDrawable(ColorDrawable(paletteSpec(dark).surface.toInt()))
}

/** True while a screen that is dark in both themes (the scoreboard) fills the window, so the bar icons are light on it. */
var darkScreenOpen by mutableStateOf(false)

/** Whether the status and navigation bar icons are the light ones. */
fun lightBarIcons(darkTheme: Boolean, darkScreen: Boolean): Boolean = darkTheme || darkScreen

/**
 * The app's theme. [mode] is the player's choice (More options > Theme); System
 * default follows the phone's dark mode and switches with it.
 */
@Composable
fun PoolTrackerTheme(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val dark = mode.isDark(isSystemInDarkTheme())
    val target = if (dark) DarkColors else LightColors
    // Switch the shared colours before anything below reads them, so the first frame
    // after a change is already in the new theme.
    if (Snapshot.withoutReadObservation { activeColors } !== target) activeColors = target

    val activity = LocalView.current.context as? ComponentActivity
    val lightIcons = lightBarIcons(dark, darkScreenOpen)
    SideEffect { activity?.applyPoolSystemBars(lightIcons) }

    MaterialTheme(
        colorScheme = target.scheme(),
        typography = MaterialTheme.typography,
        content = content
    )
}
