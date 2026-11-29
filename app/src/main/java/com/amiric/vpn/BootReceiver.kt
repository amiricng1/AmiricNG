package com.amiric.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Repo.init(context)
        if (!Repo.settings.bootConnect || Repo.selected() == null) return
        if (VpnService.prepare(context) != null) return      // permission not granted yet
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, AmiricVpnService::class.java).setAction(AmiricVpnService.ACTION_START))
        }
    }
}
