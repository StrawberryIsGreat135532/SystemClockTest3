package com.example.clockwork

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager

class WorkAdminReceiver : DeviceAdminReceiver() {

    companion object {
        fun finalizeWorkProfile(context: Context) {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admin = ComponentName(context, WorkAdminReceiver::class.java)
            if (!dpm.isProfileOwnerApp(context.packageName)) return

            dpm.setProfileName(admin, "Work")
            dpm.setProfileEnabled(admin)

            context.packageManager.setComponentEnabledSetting(
                ComponentName(context, WorkBridgeActivity::class.java),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )

            dpm.clearCrossProfileIntentFilters(admin)
            dpm.addCrossProfileIntentFilter(
                admin,
                IntentFilter(WorkBridgeActivity.ACTION_BRIDGE),
                DevicePolicyManager.FLAG_PARENT_CAN_ACCESS_MANAGED
            )
            dpm.addCrossProfileIntentFilter(
                admin,
                IntentFilter(WorkBridgeActivity.ACTION_BRIDGE).apply { addCategory(Intent.CATEGORY_DEFAULT) },
                DevicePolicyManager.FLAG_PARENT_CAN_ACCESS_MANAGED
            )
        }
    }

    override fun onEnabled(context: Context, intent: Intent) {
        finalizeWorkProfile(context)
    }

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        finalizeWorkProfile(context)
    }
}
