package com.amiric.vpn

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle

/** The accent colour of the theme, for the notification. */
fun accentInt(accent: String): Int = when (accent) {
    "violet" -> 0xFF7C5CFF
    "emerald" -> 0xFF10B981
    "amber" -> 0xFFF08C00
    "rose" -> 0xFFE8457C
    else -> 0xFF1456D9
}.toInt()

/**
 * Android cannot repaint a launcher icon, so there is one entry per colour and only one of them is switched on.
 * Blue is the activity itself (the icon people already have on their home screen), the others are aliases in the manifest.
 */
object AppIcon {
    private val ENTRIES = mapOf(
        "blue" to "MainActivity", "violet" to "IconViolet", "emerald" to "IconEmerald", "amber" to "IconAmber", "rose" to "IconRose",
    )

    /** Returns true when the icon was changed. */
    fun apply(c: Context): Boolean = runCatching {
        val pm = c.packageManager
        val want = if (Repo.settings.themedIcon && Repo.settings.accent in ENTRIES) Repo.settings.accent else "blue"
        fun name(id: String) = ComponentName(c.packageName, "com.amiric.vpn." + ENTRIES.getValue(id))
        fun isOn(id: String): Boolean {
            val state = pm.getComponentEnabledSetting(name(id))
            return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (id == "blue" && state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        }
        var changed = false
        // the new one first: there must never be a moment without an icon
        if (!isOn(want)) {
            pm.setComponentEnabledSetting(name(want), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            changed = true
        }
        for (id in ENTRIES.keys) if (id != want && isOn(id)) {
            pm.setComponentEnabledSetting(name(id), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            changed = true
        }
        changed
    }.getOrElse { Repo.log("icon change failed: $it"); false }

    /** The activity that goes with the icon that is switched on now. */
    fun screen(c: Context): Class<out Activity> {
        val blue = c.packageManager.getComponentEnabledSetting(ComponentName(c, MainActivity::class.java))
        return if (blue == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) ThemedActivity::class.java else MainActivity::class.java
    }
}

/** What the icons of the other colours open; the same screen as MainActivity. */
class ThemedActivity : MainActivity()

/** The notification and the quick settings button come through here: it always exists, whichever icon is switched on. */
class OpenActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val open = Intent(this, AppIcon.screen(this)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent?.extras?.let { open.putExtras(it) }
        startActivity(open)
        finish()
    }
}
