package com.meetpatel.jarvis.service

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.meetpatel.jarvis.JarvisApplication
import com.meetpatel.jarvis.MainActivity

/**
 * Android Quick Settings Tile — swipe down notification shade and tap "JARVIS Voice"
 * to toggle offline listening or open the HUD directly.
 */
class JarvisTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val app = application as? JarvisApplication ?: return
        val active = app.container.orchestrator.uiState.value.serviceActive

        if (active) {
            JarvisVoiceService.stopListening(this)
        } else if (app.container.audioCapture.hasRecordPermission()) {
            runCatching { JarvisVoiceService.startListening(this) }
                .onFailure {
                    // Android 14+ may require launching Activity for first mic FGS start
                    startActivityAndCollapse(
                        Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtra("extra_launch_action", "ptt")
                        }
                    )
                }
        } else {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val app = application as? JarvisApplication
        val active = app?.container?.orchestrator?.uiState?.value?.serviceActive == true
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (active) "JARVIS Listening" else "JARVIS Voice"
        tile.subtitle = if (active) "Offline Active" else "Tap to start"
        tile.updateTile()
    }
}
