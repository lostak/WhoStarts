package com.example.pooltracker

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * The widget's settings: which matchup this widget shows. Opens when the widget
 * is placed, from the launcher's "reconfigure" (Android 12+), and from the
 * widget itself when its pinned matchup has been archived or deleted.
 * "Latest matchup (follow)" is the default; picking a row saves and closes.
 */
class WidgetConfigActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind the system bars with light icons (the screen is always dark, even
        // when the phone is in light mode); the Scaffold's insets keep content clear of them.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // Backing out still adds the widget, showing whatever it's set to (by default
        // the latest matchup), and draws it now rather than leaving the preview up.
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        WhoStartsWidget.refresh(this)

        val matchups = Storage.load(this)
        val pinned = Storage.loadWidgetPin(this, widgetId)
        val choices = widgetChoices(matchups)
        val fallback = widgetPick(matchups, pinned).fallback
        // A pin that no longer resolves isn't a row any more, so "follow" shows as picked.
        val selected = pinned?.takeIf { id -> choices.any { it.matchupId == id } }
        setContent {
            PoolTrackerTheme {
                WidgetConfigScreen(
                    choices = choices,
                    selected = selected,
                    notice = when (fallback) {
                        PinFallback.ARCHIVED -> "The matchup this widget was pinned to is archived, so it's showing the latest. Unarchive it in the app to bring it back, or pick another."
                        PinFallback.DELETED -> "The matchup this widget was pinned to was deleted, so it's showing the latest. Pick another, or keep following."
                        null -> null
                    },
                    onPick = ::pick,
                    onClose = ::finish
                )
            }
        }
    }

    private fun pick(matchupId: String?) {
        Storage.saveWidgetPin(this, widgetId, matchupId)
        WhoStartsWidget.refresh(this)
        finish()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetConfigScreen(
    choices: List<WidgetChoice>,
    selected: String?,
    notice: String?,
    onPick: (String?) -> Unit,
    onClose: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Widget shows") },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                ),
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        // Clear of a camera cutout in landscape as well as the system bars.
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        val direction = LocalLayoutDirection.current
        LazyColumn(
            modifier = Modifier.selectableGroup(),
            // Scaffold's padding covers the top bar, status bar and nav bar (and the
            // sides in landscape), so no row ends up under any of them.
            contentPadding = PaddingValues(
                start = padding.calculateStartPadding(direction),
                end = padding.calculateEndPadding(direction),
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 16.dp
            )
        ) {
            if (notice != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(notice, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
                    }
                }
            }
            item {
                Text(
                    "Pick a matchup to keep this widget on it, or let it follow whichever you played last.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            items(choices, key = { it.matchupId ?: "follow" }) { choice ->
                val isSelected = choice.matchupId == selected
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onPick(choice.matchupId) })
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    // The row handles the tap and announces the state.
                    RadioButton(selected = isSelected, onClick = null)
                    Spacer(Modifier.width(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(choice.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            choice.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (choice.matchupId == null && choices.size > 1) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
}
