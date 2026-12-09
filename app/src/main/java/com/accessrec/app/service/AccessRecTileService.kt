package com.accessrec.app.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class AccessRecTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val state = RecorderCoordinator.state.value
        if (!state.serviceConnected) {
            refreshTile()
            return
        }
        RecorderCoordinator.sendCommand(RecorderCommand.ToggleRecording)
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val state = RecorderCoordinator.state.value
        tile.label = "AccessRec"
        when {
            !state.serviceConnected -> {
                tile.state = Tile.STATE_UNAVAILABLE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Enable Service"
                }
            }
            state.status == RecordingStatus.RECORDING -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "${state.frameCount} frames"
                }
            }
            state.status == RecordingStatus.PAUSED -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Paused"
                }
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Tap to record"
                }
            }
        }
        tile.updateTile()
    }
}
