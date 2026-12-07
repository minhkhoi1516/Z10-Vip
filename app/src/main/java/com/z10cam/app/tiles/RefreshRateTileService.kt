package com.z10cam.app.tiles

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.z10cam.core.R as CoreR
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.core.util.RootToolkit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick Settings Tile: Cycles clean RMS Root Refresh Rate (Auto -> 144Hz -> 120Hz -> 90Hz -> 60Hz)
 * without touching Settings.System GameCube MEMC keys!
 */
class RefreshRateTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val repo = ConfigRepository.getInstance(applicationContext)
        val cur = repo.gameCubeConfig.value
        val nextHz = when {
            cur.refreshMode == 0 -> 144
            cur.globalRefreshHz >= 144 -> 120
            cur.globalRefreshHz >= 120 -> 90
            cur.globalRefreshHz >= 90 -> 60
            else -> 0
        }
        val nextMode = if (nextHz == 0) 0 else 1
        repo.updateGameCubeConfig {
            it.copy(
                refreshMode = nextMode,
                globalRefreshHz = if (nextHz == 0) it.globalRefreshHz else nextHz,
            )
        }
        refreshTile()
        scope.launch {
            RootToolkit.applyRootRefreshRate(nextHz, cur.refreshPriorityTier)
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val cfg = ConfigRepository.getInstance(applicationContext).gameCubeConfig.value
        if (cfg.refreshMode == 0) {
            tile.state = Tile.STATE_INACTIVE
            tile.label = "Z10 Hz"
            tile.subtitle = getString(CoreR.string.qs_hz_auto)
        } else {
            tile.state = Tile.STATE_ACTIVE
            tile.label = "Z10 ${cfg.globalRefreshHz}Hz"
            tile.subtitle = getString(CoreR.string.qs_hz_lock)
        }
        tile.updateTile()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
