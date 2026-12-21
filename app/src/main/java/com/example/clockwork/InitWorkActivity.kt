package com.example.clockwork

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast

class InitWorkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (dpm.isProfileOwnerApp(packageName)) {
            WorkAdminReceiver.finalizeWorkProfile(this)
            Toast.makeText(this, "Work bridge activated!", Toast.LENGTH_SHORT).show()
        }

        packageManager.setComponentEnabledSetting(
            ComponentName(this, InitWorkActivity::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )

        finish()
        overridePendingTransition(0, 0)
    }
}
