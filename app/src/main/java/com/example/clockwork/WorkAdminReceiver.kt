package com.example.clockwork

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager

class WorkAdminReceiver : DeviceAdminReceiver() {
    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(context, WorkAdminReceiver::class.java)

        dpm.setProfileName(admin, "Work")
        dpm.setProfileEnabled(admin)

        // Enable bridge ONLY inside the Work Profile so personal-side intents forward cleanly
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, WorkBridgeActivity::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )

        dpm.addCrossProfileIntentFilter(
            admin,
            IntentFilter(WorkBridgeActivity.ACTION_BRIDGE),
            DevicePolicyManager.FLAG_PARENT_CAN_ACCESS_MANAGED
        )
    }
}
