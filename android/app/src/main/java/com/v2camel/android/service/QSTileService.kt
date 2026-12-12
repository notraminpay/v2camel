package com.v2camel.android.service

import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.v2camel.android.data.storage.StorageManager

@RequiresApi(Build.VERSION_CODES.N)
class QSTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        if (CoreServiceManager.isRunning()) {
            CoreServiceManager.sendDaemonCommand(this, com.v2camel.android.AppConfig.MSG_STOP_SERVICE)
        } else {
            if (VpnService.prepare(this) == null && !StorageManager.getSelectedProfileId().isNullOrBlank()) {
                CoreServiceManager.startV2CamelService(this)
            }
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val running = CoreServiceManager.isRunning()
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        val profile = StorageManager.getProfile(StorageManager.getSelectedProfileId())
        tile.label = if (running) profile?.displayTitle()?.take(18) ?: "V2Camel" else "V2Camel"
        tile.updateTile()
    }
}
