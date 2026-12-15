package com.example.pooltracker

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews

/**
 * The home-screen widget: the matchup being played, who breaks next, the score
 * or race, and a "won" button per team (up to three) that saves the result
 * straight away, with Undo for a few minutes after. Tapping anywhere else opens
 * the app. Each widget follows the latest matchup unless it's pinned to one in
 * [WidgetConfigActivity]. What it shows is worked out in [widgetState].
 */
class WhoStartsWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context, manager, ids)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        render(context, manager, intArrayOf(id))
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        for (id in ids) Storage.saveWidgetPin(context, id, null)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_RECORD -> {
                val matchupId = intent.getStringExtra(EXTRA_MATCHUP)
                val teamId = intent.getStringExtra(EXTRA_TEAM)
                if (matchupId != null && teamId != null) {
                    val saved = recordFromWidget(Storage.load(context), matchupId, teamId, System.currentTimeMillis())
                    if (saved != null) {
                        Storage.save(context, saved.first)
                        Storage.saveWidgetRecord(context, saved.second)
                    }
                }
                refresh(context)
            }
            ACTION_PINNED -> {
                // The launcher added a widget the app asked for. Launchers don't open a
                // widget's settings in that case, so leave a note for the app to open
                // the "Widget shows" picker as soon as it's back in front.
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    Storage.savePendingWidgetSetup(context, PendingWidgetSetup(id, System.currentTimeMillis()))
                }
                refresh(context)
            }
            ACTION_UNDO -> {
                val record = Storage.loadWidgetRecord(context)
                val undone = record?.let { undoFromWidget(Storage.load(context), it) }
                if (undone != null) Storage.save(context, undone)
                Storage.saveWidgetRecord(context, null)
                refresh(context)
            }
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        private const val ACTION_RECORD = "com.example.pooltracker.widget.RECORD"
        private const val ACTION_UNDO = "com.example.pooltracker.widget.UNDO"
        private const val ACTION_PINNED = "com.example.pooltracker.widget.PINNED"
        private const val REQUEST_PINNED = -1
        private const val EXTRA_MATCHUP = "matchupId"
        private const val EXTRA_TEAM = "teamId"

        private val CELLS = intArrayOf(R.id.widget_team1, R.id.widget_team2, R.id.widget_team3)
        private val DOTS = intArrayOf(R.id.widget_team1_dot, R.id.widget_team2_dot, R.id.widget_team3_dot)
        private val LABELS = intArrayOf(R.id.widget_team1_label, R.id.widget_team2_label, R.id.widget_team3_label)

        private fun provider(context: Context) = ComponentName(context, WhoStartsWidget::class.java)

        /** Redraw every WhoStarts widget from what's saved (after any change in the app). */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(provider(context))
            if (ids.isNotEmpty()) render(context, manager, ids)
        }

        /** Whether a WhoStarts widget is on the home screen. */
        fun isPlaced(context: Context): Boolean =
            AppWidgetManager.getInstance(context)?.getAppWidgetIds(provider(context))?.isNotEmpty() == true

        /** Whether the launcher lets the app offer to add its widget (Android 8+, most launchers). */
        fun canPin(context: Context): Boolean =
            AppWidgetManager.getInstance(context)?.isRequestPinAppWidgetSupported == true

        /**
         * Ask the launcher to add the widget; it shows its own confirmation. False if it
         * can't. Once it's added, the launcher calls back with the new widget's id
         * (filled into the intent, so the PendingIntent has to be mutable) and the
         * app follows up with the "Widget shows" picker.
         */
        fun requestPin(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context) ?: return false
            if (!manager.isRequestPinAppWidgetSupported) return false
            val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val callback = PendingIntent.getBroadcast(
                context,
                REQUEST_PINNED,
                Intent(context, WhoStartsWidget::class.java).setAction(ACTION_PINNED),
                PendingIntent.FLAG_UPDATE_CURRENT or mutable
            )
            return manager.requestPinAppWidget(provider(context), null, callback)
        }

        /** Open the "Widget shows" picker for widget [widgetId]. */
        fun openSettings(context: Context, widgetId: Int) {
            context.startActivity(
                Intent(context, WidgetConfigActivity::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            )
        }

        /** Whether widget [widgetId] is still on the home screen. */
        fun exists(context: Context, widgetId: Int): Boolean =
            AppWidgetManager.getInstance(context)?.getAppWidgetIds(provider(context))?.contains(widgetId) == true

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val matchups = Storage.load(context)
            val now = System.currentTimeMillis()
            val record = Storage.loadWidgetRecord(context)
            // Each widget can be pinned to its own matchup, so each gets its own views.
            for (id in ids) {
                val state = widgetState(matchups, now, record, Storage.loadWidgetPin(context, id))
                manager.updateAppWidget(id, views(context, id, state))
            }
        }

        /**
         * A tap on widget [widgetId]'s [slot]. The request code is unique per widget
         * and slot so two widgets showing different matchups don't share (and
         * overwrite) each other's PendingIntents.
         */
        private fun requestCode(widgetId: Int, slot: Int) = widgetId * 16 + slot

        private fun broadcast(context: Context, requestCode: Int, action: String, extras: Intent.() -> Unit): PendingIntent {
            val intent = Intent(context, WhoStartsWidget::class.java).setAction(action).apply(extras)
            return PendingIntent.getBroadcast(
                context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun views(context: Context, widgetId: Int, state: WidgetState): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_whostarts)
            views.setTextViewText(R.id.widget_title, state.title)
            views.setTextViewText(R.id.widget_headline, state.headline)
            views.setViewVisibility(R.id.widget_headline_dot_frame, if (state.headlineColorArgb != null) View.VISIBLE else View.GONE)
            state.headlineColorArgb?.let { views.setInt(R.id.widget_headline_dot, "setColorFilter", it) }
            views.setTextViewText(R.id.widget_detail, state.detail.orEmpty())
            views.setViewVisibility(R.id.widget_detail, if (state.detail != null) View.VISIBLE else View.GONE)

            // The whole widget opens the app (back where it was, like the launcher icon),
            // or, when its pinned matchup has gone, its settings to pick another;
            // the buttons and Undo take their own taps.
            val open = if (state.pinFallback != null) {
                Intent(context, WidgetConfigActivity::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            } else {
                Intent(context, MainActivity::class.java)
                    .setAction(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(
                    context, requestCode(widgetId, 0), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setContentDescription(R.id.widget_root, state.description)

            views.setViewVisibility(R.id.widget_buttons, if (state.buttons.isEmpty()) View.GONE else View.VISIBLE)
            for (i in CELLS.indices) {
                val button = state.buttons.getOrNull(i)
                if (button == null || state.matchupId == null) {
                    views.setViewVisibility(CELLS[i], View.GONE)
                    continue
                }
                views.setViewVisibility(CELLS[i], View.VISIBLE)
                views.setTextViewText(LABELS[i], button.label)
                views.setInt(DOTS[i], "setColorFilter", button.colorArgb)
                views.setContentDescription(CELLS[i], button.description)
                views.setOnClickPendingIntent(
                    CELLS[i],
                    broadcast(context, requestCode(widgetId, 1 + i), ACTION_RECORD) {
                        putExtra(EXTRA_MATCHUP, state.matchupId)
                        putExtra(EXTRA_TEAM, button.teamId)
                    }
                )
            }

            if (state.undoLabel != null) {
                views.setViewVisibility(R.id.widget_undo, View.VISIBLE)
                views.setContentDescription(R.id.widget_undo, context.getString(R.string.widget_undo_description, state.undoLabel))
                views.setOnClickPendingIntent(R.id.widget_undo, broadcast(context, requestCode(widgetId, 10), ACTION_UNDO) {})
            } else {
                views.setViewVisibility(R.id.widget_undo, View.GONE)
            }
            return views
        }
    }
}
