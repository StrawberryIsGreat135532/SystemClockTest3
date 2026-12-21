package com.example.clockwork

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class ClockWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TAP_HOUR = "com.example.clockwork.TAP_HOUR"
        const val ACTION_TAP_MINUTE = "com.example.clockwork.TAP_MINUTE"
        const val ACTION_TAP_DATE = "com.example.clockwork.TAP_DATE"

        const val PREFS = "clock_code_prefs"
        const val KEY_STEP = "step"
        const val KEY_LAST_TAP = "last_tap"
        const val TIMEOUT_MS = 5000L

        fun resetAndRefresh(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_STEP, 0)
                .putLong(KEY_LAST_TAP, 0L)
                .apply()
            updateAllWidgets(context)
        }

        fun updateAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ClockWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, mgr, id)
            }
        }

        private fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val step = prefs.getInt(KEY_STEP, 0)
            val views = RemoteViews(context.packageName, R.layout.widget_clock)

            val hourPendingIntent = if (step == 3) {
                val launchIntent = Intent(context, WorkProfileDrawerActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                PendingIntent.getActivity(
                    context, 100, launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                broadcastIntent(context, ACTION_TAP_HOUR, 1)
            }

            views.setOnClickPendingIntent(R.id.clock_hour, hourPendingIntent)
            views.setOnClickPendingIntent(R.id.clock_minute, broadcastIntent(context, ACTION_TAP_MINUTE, 2))
            views.setOnClickPendingIntent(R.id.clock_date, broadcastIntent(context, ACTION_TAP_DATE, 3))
            mgr.updateAppWidget(widgetId, views)
        }

        private fun broadcastIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, ClockWidgetProvider::class.java).apply { this.action = action }
            return PendingIntent.getBroadcast(
                context, reqCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    override fun onUpdate(context: Context, mgr: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateWidget(context, mgr, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in listOf(ACTION_TAP_HOUR, ACTION_TAP_MINUTE, ACTION_TAP_DATE)) return

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastTap = prefs.getLong(KEY_LAST_TAP, 0L)
        var step = if (now - lastTap > TIMEOUT_MS) 0 else prefs.getInt(KEY_STEP, 0)

        step = when {
            step == 0 && action == ACTION_TAP_HOUR -> 1
            step == 1 && action == ACTION_TAP_MINUTE -> 2
            step == 2 && action == ACTION_TAP_DATE -> 3
            action == ACTION_TAP_HOUR -> 1
            else -> 0
        }

        prefs.edit()
            .putInt(KEY_STEP, step)
            .putLong(KEY_LAST_TAP, now)
            .apply()

        updateAllWidgets(context)
    }
}
