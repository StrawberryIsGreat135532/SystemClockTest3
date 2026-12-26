package com.example.clockwork

import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class WorkDirectActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var listApps: ListView
    private val pkgs = ArrayList<String>()
    private val displayNames = ArrayList<String>()
    private lateinit var adapter: ArrayAdapter<String>

    private val apkPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) installApk(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (!dpm.isProfileOwnerApp(packageName)) {
            // If opened on Personal side somehow, hide it and exit
            packageManager.setComponentEnabledSetting(
                ComponentName(this, WorkDirectActivity::class.java),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            finish()
            return
        }

        WorkAdminReceiver.finalizeWorkProfile(this)

        setContentView(R.layout.activity_work_drawer)
        tvStatus = findViewById(R.id.tv_status)
        listApps = findViewById(R.id.list_apps)

        tvStatus.text = "Work Profile Apps"
        findViewById<Button>(R.id.btn_setup).visibility = View.GONE
        findViewById<LinearLayout>(R.id.controls_row).visibility = View.VISIBLE
        listApps.visibility = View.VISIBLE

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, displayNames)
        listApps.adapter = adapter

        findViewById<Button>(R.id.btn_install_apk).setOnClickListener {
            apkPicker.launch(arrayOf("application/vnd.android.package-archive"))
        }

        findViewById<Button>(R.id.btn_freeze_all).setOnClickListener {
            val admin = ComponentName(this, WorkAdminReceiver::class.java)
            for (pkg in pkgs) {
                if (pkg != packageName) dpm.setApplicationHidden(admin, pkg, true)
            }
            Toast.makeText(this, "Work apps frozen", Toast.LENGTH_SHORT).show()
            loadApps()
        }

        listApps.setOnItemClickListener { _, _, pos, _ ->
            val pkg = pkgs.getOrNull(pos) ?: return@setOnItemClickListener
            val admin = ComponentName(this, WorkAdminReceiver::class.java)
            dpm.setApplicationHidden(admin, pkg, false)
            val launch = packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                startActivity(launch)
            } else {
                Toast.makeText(this, "Unable to launch $pkg", Toast.LENGTH_SHORT).show()
            }
        }

        loadApps()
    }

    override fun onResume() {
        super.onResume()
        loadApps()
    }

    @Suppress("DEPRECATION")
    private fun loadApps() {
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(this, WorkAdminReceiver::class.java)
        val pm = packageManager

        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(query, PackageManager.MATCH_UNINSTALLED_PACKAGES)

        pkgs.clear()
        displayNames.clear()
        val seen = HashSet<String>()

        for (ri in resolved) {
            val pkg = ri.activityInfo.packageName
            if (pkg == packageName || !seen.add(pkg)) continue
            pkgs.add(pkg)
            val frozen = dpm.isApplicationHidden(admin, pkg)
            val tag = if (frozen) " [Frozen]" else ""
            displayNames.add("${ri.loadLabel(pm)}$tag")
        }
        adapter.notifyDataSetChanged()
    }

    private fun installApk(uri: Uri) {
        try {
            val installer = packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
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
        } catch (e: Exception) {
            Toast.makeText(this, "Install error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
