package com.example.clockwork

import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.CrossProfileApps
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Messenger
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class WorkProfileDrawerActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var btnSetup: Button
    private lateinit var controlsRow: LinearLayout
    private lateinit var listApps: ListView

    private val pkgs = ArrayList<String>()
    private val displayNames = ArrayList<String>()
    private lateinit var adapter: ArrayAdapter<String>

    private val setupLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refreshUi() }

    private val apkPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) installApkInWorkProfile(uri)
    }

    private val bridgeHandler = Handler(Looper.getMainLooper()) { msg ->
        val data = msg.data
        when {
            data.containsKey("pkgs") -> {
                val p = data.getStringArrayList("pkgs") ?: arrayListOf()
                val l = data.getStringArrayList("labels") ?: arrayListOf()
                val h = data.getBooleanArray("hidden") ?: BooleanArray(0)

                pkgs.clear()
                displayNames.clear()
                for (i in p.indices) {
                    pkgs.add(p[i])
                    val tag = if (i < h.size && h[i]) " [Frozen]" else ""
                    displayNames.add("${l.getOrElse(i) { p[i] }}$tag")
                }
                adapter.notifyDataSetChanged()
            }
            data.containsKey("unfrozen") -> {
                val pkg = data.getString("unfrozen")
                if (pkg != null) launchWorkApp(pkg)
            }
            data.getBoolean("frozen_all", false) -> {
                Toast.makeText(this, "Work apps frozen", Toast.LENGTH_SHORT).show()
                requestWorkAppList()
            }
        }
        true
    }

    private val replyMessenger = Messenger(bridgeHandler)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(ClockWidgetProvider.PREFS, MODE_PRIVATE)
        val lastTap = prefs.getLong(ClockWidgetProvider.KEY_LAST_TAP, 0L)
        val step = prefs.getInt(ClockWidgetProvider.KEY_STEP, 0)
        val valid = (step == ClockWidgetProvider.STEP_OPEN_ARMED) &&
            (System.currentTimeMillis() - lastTap <= ClockWidgetProvider.TIMEOUT_MS)

        ClockWidgetProvider.resetAndRefresh(this)

        if (!valid) {
            finish()
            return
        }

        setContentView(R.layout.activity_work_drawer)

        packageManager.setComponentEnabledSetting(
            ComponentName(this, InitWorkActivity::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )

        tvStatus = findViewById(R.id.tv_status)
        btnSetup = findViewById(R.id.btn_setup)
        controlsRow = findViewById(R.id.controls_row)
        listApps = findViewById(R.id.list_apps)

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, displayNames)
        listApps.adapter = adapter

        btnSetup.setOnClickListener { startProvisioning() }
        findViewById<Button>(R.id.btn_install_apk).setOnClickListener {
            apkPicker.launch(arrayOf("application/vnd.android.package-archive"))
        }
        findViewById<Button>(R.id.btn_freeze_all).setOnClickListener {
            sendBridgeCommand("FREEZE_ALL") {
                putStringArrayListExtra("pkgs", ArrayList(pkgs))
            }
        }

        listApps.setOnItemClickListener { _, _, pos, _ ->
            val pkg = pkgs.getOrNull(pos) ?: return@setOnItemClickListener
            sendBridgeCommand("UNFREEZE") { putExtra("pkg", pkg) }
        }

        refreshUi()
    }

    override fun onResume() {
        super.onResume()
        if (getWorkProfile() != null) requestWorkAppList()
    }

    private fun getWorkProfile(): UserHandle? {
        val um = getSystemService(Context.USER_SERVICE) as UserManager
        val me = Process.myUserHandle()
        return um.userProfiles.firstOrNull { it != me }
    }

    private fun refreshUi() {
        val work = getWorkProfile()
        if (work == null) {
            tvStatus.text = "No Work Profile Set Up"
            btnSetup.visibility = View.VISIBLE
            controlsRow.visibility = View.GONE
            listApps.visibility = View.GONE
        } else {
            tvStatus.text = "Work Profile Apps"
            btnSetup.visibility = View.GONE
            controlsRow.visibility = View.VISIBLE
            listApps.visibility = View.VISIBLE
            requestWorkAppList()
        }
    }

    private fun startProvisioning() {
        val intent = Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE).apply {
            putExtra(
                DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME,
                ComponentName(this@WorkProfileDrawerActivity, WorkAdminReceiver::class.java)
            )
        }
        setupLauncher.launch(intent)
    }

    private fun requestWorkAppList() = sendBridgeCommand("LIST")

    private fun installApkInWorkProfile(uri: Uri) {
        sendBridgeCommand("INSTALL_URI") {
            data = uri
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun sendBridgeCommand(cmd: String, extra: Intent.() -> Unit = {}) {
        val cpa = getSystemService(CrossProfileApps::class.java)
        if (cpa != null && cpa.targetUserProfiles.isEmpty()) {
            tvStatus.text = "Work Profile exists, but Clock is NOT installed inside it (another app owns it)."
            return
        }

        val i = Intent(WorkBridgeActivity.ACTION_BRIDGE).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            putExtra("cmd", cmd)
            putExtra("reply", replyMessenger)
            extra()
        }
        try {
            startActivity(i)
            overridePendingTransition(0, 0)
        } catch (e: Exception) {
            val work = cpa?.targetUserProfiles?.firstOrNull()
            if (cpa != null && work != null) {
                try {
                    cpa.startMainActivity(ComponentName(this, InitWorkActivity::class.java), work)
                    Toast.makeText(this, "Activating Work bridge—reopen drawer!", Toast.LENGTH_LONG).show()
                    return
                } catch (_: Exception) {
                }
            }
            Toast.makeText(this, "Bridge error: ${e.javaClass.simpleName}", Toast.LENGTH_LONG).show()
        }
    }

    private fun launchWorkApp(pkg: String) {
        val work = getWorkProfile() ?: return
        val la = getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val activity = la.getActivityList(pkg, work).firstOrNull()
        if (activity != null) {
            la.startMainActivity(activity.componentName, work, null, null)
        } else {
            Toast.makeText(this, "Unable to launch $pkg", Toast.LENGTH_SHORT).show()
        }
    }
}
