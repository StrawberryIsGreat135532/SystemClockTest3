package com.example.clockwork

import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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

        const val STEP_IDLE = 0
        const val STEP_OPEN_1 = 1
        const val STEP_OPEN_2 = 2
        const val STEP_OPEN_ARMED = 3
        const val STEP_TOGGLE_1 = 10
        const val STEP_TOGGLE_ARMED = 11

        fun hidePersonalIcons(context: Context) {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            if (dpm.isProfileOwnerApp(context.packageName)) return
            val pm = context.packageManager
            for (cls in listOf(WorkDirectActivity::class.java, WorkBridgeActivity::class.java)) {
                pm.setComponentEnabledSetting(
                    ComponentName(context, cls),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }

        fun resetAndRefresh(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_STEP, STEP_IDLE)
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
            val step = prefs.getInt(KEY_STEP, STEP_IDLE)
            val views = RemoteViews(context.packageName, R.layout.widget_clock)

            val hourIntent = if (step == STEP_OPEN_ARMED) {
                activityIntent(context, WorkProfileDrawerActivity::class.java, 100)
            } else {
                broadcastIntent(context, ACTION_TAP_HOUR, 1)
            }

            val minuteIntent = if (step == STEP_TOGGLE_ARMED) {
                activityIntent(context, QuickToggleActivity::class.java, 101)
            } else {
                broadcastIntent(context, ACTION_TAP_MINUTE, 2)
            }

            views.setOnClickPendingIntent(R.id.clock_hour, hourIntent)
            views.setOnClickPendingIntent(R.id.clock_minute, minuteIntent)
            views.setOnClickPendingIntent(R.id.clock_date, broadcastIntent(context, ACTION_TAP_DATE, 3))
            mgr.updateAppWidget(widgetId, views)
        }

        private fun activityIntent(context: Context, cls: Class<*>, reqCode: Int): PendingIntent {
            val launch = Intent(context, cls).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context, reqCode, launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun broadcastIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, ClockWidgetProvider::class.java).apply { this.action = action }
            return PendingIntent.getBroadcast(
                context, reqCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        hidePersonalIcons(context)
    }

    override fun onUpdate(context: Context, mgr: AppWidgetManager, appWidgetIds: IntArray) {
        hidePersonalIcons(context)
        for (id in appWidgetIds) updateWidget(context, mgr, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in listOf(ACTION_TAP_HOUR, ACTION_TAP_MINUTE, ACTION_TAP_DATE)) return

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastTap = prefs.getLong(KEY_LAST_TAP, 0L)
        val prevStep = if (now - lastTap > TIMEOUT_MS) STEP_IDLE else prefs.getInt(KEY_STEP, STEP_IDLE)

        val nextStep = when {
            prevStep == STEP_OPEN_1 && action == ACTION_TAP_MINUTE -> STEP_OPEN_2
            prevStep == STEP_OPEN_2 && action == ACTION_TAP_DATE -> STEP_OPEN_ARMED
            prevStep == STEP_TOGGLE_1 && action == ACTION_TAP_DATE -> STEP_TOGGLE_ARMED
            action == ACTION_TAP_HOUR -> STEP_OPEN_1
            action == ACTION_TAP_DATE -> STEP_TOGGLE_1
            else -> STEP_IDLE
        }

        prefs.edit()
            .putInt(KEY_STEP, nextStep)
            .putLong(KEY_LAST_TAP, now)
            .apply()

        updateAllWidgets(context)
    }
}
