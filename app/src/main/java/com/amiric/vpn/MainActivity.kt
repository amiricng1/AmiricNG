package com.amiric.vpn

import android.Manifest
import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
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
    val disconnect: () -> Unit, val addTile: () -> Unit,
)

/** True when Android may not put the app to sleep to save battery. */
fun batteryUnrestricted(c: Context): Boolean =
    Build.VERSION.SDK_INT < 23 || (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)

const val EXTRA_CONNECT = "connect"

open class MainActivity : ComponentActivity() {
    private val vpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) startVpn() else Repo.toast(L("دسترسی VPN رد شد", "VPN permission denied", "Доступ VPN отклонён", "VPN 权限被拒绝"))
    }
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private val createDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            contentResolver.openOutputStream(uri)?.use { it.write(Repo.exportJson().toByteArray()) }
            Repo.toast(L("پشتیبان ذخیره شد", "Backup saved", "Копия сохранена", "备份已保存"))
        }.onFailure { Repo.toast(it.message ?: "error") }
    }
    private val openDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("empty file")
            Repo.importJson(text)
            Repo.toast(L("بازیابی شد", "Restored", "Восстановлено", "已恢复"))
        }.onFailure { Repo.toast(L("فایل پشتیبان معتبر نیست", "Invalid backup file", "Неверный файл копии", "备份文件无效")) }
    }

    override fun onStart() {
        super.onStart()
        Repo.uiVisible = true
    }

    override fun onStop() {
        Repo.uiVisible = false
        super.onStop()
        // the launcher icon changes only when the user has left the app: doing it on screen can close the app under their finger
        if (waitingForResult || isChangingConfigurations) return
        if (Repo.state == VState.ON) runCatching {
            startService(Intent(this, AmiricVpnService::class.java).setAction(AmiricVpnService.ACTION_REFRESH))
        }
        if (AppIcon.apply(this)) finishAndRemoveTask()
    }

    /** Another screen (file picker, browser, system settings) was opened from here and the user will come back. */
    private var waitingForResult = false

    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        waitingForResult = true
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun onResume() {
        super.onResume()
        waitingForResult = false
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
            disconnect = ::disconnect, addTile = ::addTile,
        )
        setContent { AmiricTheme { AmiricApp(actions) } }
        // "connect when the app opens" and the quick settings button (first use: Android has to ask for VPN access)
        val fromTile = intent?.getBooleanExtra(EXTRA_CONNECT, false) == true
        if (savedInstanceState == null && (fromTile || Repo.settings.connectOnStart) && Repo.state == VState.OFF && Repo.selected() != null) {
            intent?.removeExtra(EXTRA_CONNECT)
            toggle()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_CONNECT, false) && Repo.state == VState.OFF && Repo.selected() != null) toggle()
    }

    private fun disconnect() { startService(Intent(this, AmiricVpnService::class.java).setAction(AmiricVpnService.ACTION_STOP)) }

    /** Android 13+ can put the button into quick settings itself; older phones: the user drags it there. */
    private fun addTile() {
        if (Build.VERSION.SDK_INT >= 33) runCatching {
            getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(this, AmiricTile::class.java), "AmiricNG", Icon.createWithResource(this, R.drawable.ic_stat), mainExecutor) {}
        } else Repo.toast(L("پنل بالای گوشی رو باز کن، ویرایش رو بزن و AmiricNG رو بکش داخلش.", "Open quick settings, tap edit and drag AmiricNG in.",
            "Откройте быстрые настройки, нажмите «изменить» и перетащите AmiricNG.", "打开快捷设置，点编辑，把 AmiricNG 拖进去。"))
    }

    private fun toggle() {
        if (Repo.state != VState.OFF) { disconnect(); return }
        if (Repo.selected() == null) { Repo.toast(L("اول یک سرور انتخاب کن.", "Select a server first.", "Сначала выберите сервер.", "请先选择服务器。")); return }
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
