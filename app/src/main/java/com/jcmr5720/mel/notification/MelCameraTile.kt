package com.jcmr5720.mel.notification

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.jcmr5720.mel.MainActivity
import com.jcmr5720.mel.service.CameraService

/**
 * Acceso rápido opcional desde ajustes rápidos de Android.
 * El usuario debe añadir manualmente el mosaico Mel a su panel.
 */
class MelCameraTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        if (CameraService.isRunning.value) {
            CameraService.stop(this)
            refreshTile()
        } else {
            // Iniciar un servicio FGS de cámara directamente desde segundo
            // plano no está permitido en todas las versiones de Android.
            val launch = Intent(this, MainActivity::class.java).apply {
                putExtra(MelNotifications.EXTRA_OPEN_MODE, MelNotifications.MODE_CAMERA)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            if (Build.VERSION.SDK_INT >= 34) {
                val pi = PendingIntent.getActivity(
                    this, 48, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pi)
            } else {
                collapseLegacy(launch)
            }
        }
    }

    // Android 10–13 expose only the Intent overload. The call is guarded
    // both at its caller and here; Android 14+ always uses PendingIntent.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun collapseLegacy(intent: Intent) {
        if (Build.VERSION.SDK_INT < 34) startActivityAndCollapse(intent)
    }

    private fun refreshTile() {
        qsTile?.apply {
            label = "Mel Cámara"
            state = if (CameraService.isRunning.value) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }

    companion object {
        fun notifyStateChanged(context: android.content.Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestListeningState(
                    context, ComponentName(context, MelCameraTile::class.java)
                )
            }
        }
    }
}
