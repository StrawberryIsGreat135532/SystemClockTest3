package com.example.clockwork

import android.app.Activity
import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Message
import android.os.Messenger
import android.widget.Toast

class WorkBridgeActivity : Activity() {

    companion object {
        const val ACTION_BRIDGE = "com.example.clockwork.ACTION_WORK_BRIDGE"
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(this, WorkAdminReceiver::class.java)
        val cmd = intent.getStringExtra("cmd")
        val reply = intent.getParcelableExtra<Messenger>("reply")

        if (!dpm.isProfileOwnerApp(packageName)) {
            finish()
            return
        }

        when (cmd) {
            "LIST" -> {
                val pm = packageManager
                val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val resolved = pm.queryIntentActivities(query, PackageManager.MATCH_UNINSTALLED_PACKAGES)

                val pkgs = ArrayList<String>()
                val labels = ArrayList<String>()
                val hiddenList = ArrayList<Boolean>()
                val seen = HashSet<String>()

                for (ri in resolved) {
                    val pkg = ri.activityInfo.packageName
                    if (pkg == packageName || !seen.add(pkg)) continue
                    pkgs.add(pkg)
                    labels.add(ri.loadLabel(pm).toString())
                    hiddenList.add(dpm.isApplicationHidden(admin, pkg))
                }

                val bundle = Bundle().apply {
                    putStringArrayList("pkgs", pkgs)
                    putStringArrayList("labels", labels)
                    putBooleanArray("hidden", hiddenList.toBooleanArray())
                }
                reply?.send(Message.obtain().apply { data = bundle })
            }

            "UNFREEZE" -> {
                val pkg = intent.getStringExtra("pkg")
                if (pkg != null) dpm.setApplicationHidden(admin, pkg, false)
                reply?.send(Message.obtain().apply {
                    data = Bundle().apply { putString("unfrozen", pkg) }
                })
            }

            "FREEZE_ALL" -> {
                val pkgs = intent.getStringArrayListExtra("pkgs") ?: arrayListOf()
                for (pkg in pkgs) {
                    if (pkg != packageName) dpm.setApplicationHidden(admin, pkg, true)
                }
                reply?.send(Message.obtain().apply {
                    data = Bundle().apply { putBoolean("frozen_all", true) }
                })
            }

            "TOGGLE_FREEZE" -> {
                val pm = packageManager
                val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val resolved = pm.queryIntentActivities(query, PackageManager.MATCH_UNINSTALLED_PACKAGES)
                val allPkgs = resolved.map { it.activityInfo.packageName }.filter { it != packageName }.distinct()

                val activePkgs = allPkgs.filter { !dpm.isApplicationHidden(admin, it) }
                val bridgePrefs = getSharedPreferences("bridge_prefs", Context.MODE_PRIVATE)

                if (activePkgs.isNotEmpty()) {
                    bridgePrefs.edit().putStringSet("last_active", activePkgs.toSet()).apply()
                    for (pkg in allPkgs) {
                        dpm.setApplicationHidden(admin, pkg, true)
                    }
                    Toast.makeText(this, "Work profile frozen", Toast.LENGTH_SHORT).show()
                } else {
                    val saved = bridgePrefs.getStringSet("last_active", emptySet()) ?: emptySet()
                    val toUnfreeze = if (saved.isNotEmpty()) {
                        allPkgs.filter { it in saved }
                    } else {
                        allPkgs.filter { pkg ->
                            val ai = pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES)
                            (ai.flags and ApplicationInfo.FLAG_SYSTEM) == 0
                        }
                    }
                    for (pkg in toUnfreeze) {
                        dpm.setApplicationHidden(admin, pkg, false)
                    }
                    Toast.makeText(this, "Work profile unfrozen", Toast.LENGTH_SHORT).show()
                }
            }

            "INSTALL_URI" -> {
                val uri = intent.data
                if (uri != null) {
                    try {
                        val installer = packageManager.packageInstaller
                        val params = PackageInstaller.SessionParams(
                            PackageInstaller.SessionParams.MODE_FULL_INSTALL
                        )
                        val sessionId = installer.createSession(params)
                        val session = installer.openSession(sessionId)
                        contentResolver.openInputStream(uri)?.use { input ->
                            session.openWrite("base.apk", 0, -1).use { output ->
                                input.copyTo(output)
                                session.fsync(output)
                            }
                        }
                        val cb = PendingIntent.getBroadcast(
                            this, sessionId,
                            Intent(this, InstallResultReceiver::class.java),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                        )
                        session.commit(cb.intentSender)
                        session.close()
                    } catch (_: Exception) {
                    }
                }
            }
        }

        finish()
        overridePendingTransition(0, 0)
    }
}
