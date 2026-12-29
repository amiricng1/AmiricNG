package com.amiric.vpn

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class Actions(
    val toggle: () -> Unit, val reconnect: () -> Unit, val backup: () -> Unit, val restore: () -> Unit,
    val vpnSettings: () -> Unit, val openUrl: (String) -> Unit, val battery: () -> Unit,
)

/** True when Android may not put the app to sleep to save battery. */
fun batteryUnrestricted(c: Context): Boolean =
    Build.VERSION.SDK_INT < 23 || (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)

class MainActivity : ComponentActivity() {
    private val vpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) startVpn() else Repo.toast(L("دسترسی VPN رد شد", "VPN permission denied"))
    }
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private val createDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            contentResolver.openOutputStream(uri)?.use { it.write(Repo.exportJson().toByteArray()) }
            Repo.toast(L("پشتیبان ذخیره شد", "Backup saved"))
        }.onFailure { Repo.toast(it.message ?: "error") }
    }
    private val openDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("empty file")
            Repo.importJson(text)
            Repo.toast(L("بازیابی شد", "Restored"))
        }.onFailure { Repo.toast(L("فایل پشتیبان معتبر نیست", "Invalid backup file")) }
    }

    override fun onStart() {
        super.onStart()
        Repo.uiVisible = true
    }

    override fun onStop() {
        Repo.uiVisible = false
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Repo.init(this)
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        val actions = Actions(
            toggle = ::toggle, reconnect = ::applyIfOn,
            backup = { createDoc.launch("amiric-backup.json") },
            restore = { openDoc.launch(arrayOf("*/*")) },
            vpnSettings = { runCatching { startActivity(Intent(AndroidSettings.ACTION_VPN_SETTINGS)) } },
            openUrl = { u -> runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } },
            battery = ::askBattery,
        )
        setContent { AmiricTheme { AmiricApp(actions) } }
    }

    private fun toggle() {
        if (Repo.state != VState.OFF) {
            startService(Intent(this, AmiricVpnService::class.java).setAction(AmiricVpnService.ACTION_STOP))
            return
        }
        if (Repo.selected() == null) { Repo.toast(L("اول یک سرور انتخاب کن.", "Select a server first.")); return }
        if (Repo.settings.mode == "vpn") {
            val i = VpnService.prepare(this)
            if (i != null) vpnPermission.launch(i) else startVpn()
        } else startVpn()
    }

    private fun applyIfOn() { if (Repo.state != VState.OFF) startVpn() }

    private fun startVpn() {
        ContextCompat.startForegroundService(this, Intent(this, AmiricVpnService::class.java).setAction(AmiricVpnService.ACTION_START))
        // once: phones that save battery aggressively stop the VPN in the background, and notifications stop with it
        if (!Repo.settings.askedBattery && Repo.settings.mode == "vpn") {
            updSettings { it.copy(askedBattery = true) }
            if (!batteryUnrestricted(this)) askBattery()
        }
    }

    /** Android's own "let this app always run in the background?" dialog; the battery list if it is missing. */
    @SuppressLint("BatteryLife")
    private fun askBattery() {
        if (Build.VERSION.SDK_INT < 23) return
        val list = Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        val ask = Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        runCatching { startActivity(if (batteryUnrestricted(this)) list else ask) }.onFailure { runCatching { startActivity(list) } }
    }
}
