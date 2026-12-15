package com.example.pooltracker

import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

/**
 * A plurals resource for a count ("1 game" / "12 games"), picked by the
 * phone's language rules. Compose's own pluralStringResource is still marked
 * experimental in this Compose version, so this is the stable equivalent: it
 * reads the configuration so a language change recomposes it.
 */
@Composable
fun pluralText(@PluralsRes id: Int, count: Int, vararg args: Any): String {
    LocalConfiguration.current
    return LocalContext.current.resources.getQuantityString(id, count, *args)
}
