package com.example.clockwork

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

class QuickToggleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(ClockWidgetProvider.PREFS, MODE_PRIVATE)
        val lastTap = prefs.getLong(ClockWidgetProvider.KEY_LAST_TAP, 0L)
        val step = prefs.getInt(ClockWidgetProvider.KEY_STEP, 0)
        val valid = (step == ClockWidgetProvider.STEP_TOGGLE_ARMED) &&
            (System.currentTimeMillis() - lastTap <= ClockWidgetProvider.TIMEOUT_MS)

        ClockWidgetProvider.resetAndRefresh(this)

        if (valid) {
            try {
                val i = Intent(WorkBridgeActivity.ACTION_BRIDGE).apply {
                    putExtra("cmd", "TOGGLE_FREEZE")
                }
                startActivity(i)
            } catch (e: Exception) {
                Toast.makeText(this, "Use hour>min>date>hour to freeze on this tablet", Toast.LENGTH_LONG).show()
            }
        }

        finish()
        overridePendingTransition(0, 0)
    }
}
