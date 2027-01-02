package com.amiric.vpn

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat

/** The VPN button in the phone's quick settings panel. */
class AmiricTile : TileService() {
    override fun onStartListening() { Repo.init(this); show(Repo.state != VState.OFF) }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    override fun onClick() {
        Repo.init(this)
        val service = Intent(this, AmiricVpnService::class.java)
        if (Repo.state != VState.OFF || Repo.blocked) {
            startService(service.setAction(AmiricVpnService.ACTION_STOP)); show(false)
        } else if (Repo.selected() != null && VpnService.prepare(this) == null) {
            runCatching { ContextCompat.startForegroundService(this, service.setAction(AmiricVpnService.ACTION_START)); show(true) }
        } else {
            val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(EXTRA_CONNECT, true)
            if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 4, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            else startActivityAndCollapse(open)
        }
    }

    private fun show(on: Boolean) {
        val t = qsTile ?: return
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "AmiricNG"
        t.updateTile()
    }
}
