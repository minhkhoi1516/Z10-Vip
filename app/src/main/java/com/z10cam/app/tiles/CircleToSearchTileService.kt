package com.z10cam.app.tiles

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.z10cam.core.R as CoreR
import com.z10cam.core.model.Z10CamConstants

/**
 * Quick Settings Tile: Triggers Google Circle to Search (CTS) on OriginOS 6 cleanly.
 */
class CircleToSearchTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = getString(CoreR.string.qs_cts_label)
            subtitle = getString(CoreR.string.app_name)
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        unlockAndRun {
            Handler(Looper.getMainLooper()).postDelayed({
                runCatching {
                    val intent = Intent(Z10CamConstants.ACTION_TRIGGER_CTS)
                        .setPackage(Z10CamConstants.SYSTEMUI_PACKAGE)
                    sendBroadcast(intent)
                }
            }, 150L)
        }
    }
}
