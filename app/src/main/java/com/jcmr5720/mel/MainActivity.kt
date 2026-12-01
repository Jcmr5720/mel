package com.jcmr5720.mel

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import com.jcmr5720.mel.notification.MelNotifications
import com.jcmr5720.mel.service.CameraService
import com.jcmr5720.mel.theme.MelTheme

class MainActivity : ComponentActivity() {
    private var requestedMode by mutableStateOf<String?>(null)
    private var pendingCameraStart = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Old plaintext pairings are intentionally revoked on upgrade to TLS.
        deleteSharedPreferences("mel_pairings")
        if (!CameraService.isRunning.value) {
            MelNotifications.showCameraIdleIfUsed(this)
        }
        handleLaunchIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            MelTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    // Respetar barras de estado, navegación por botones o gestos,
                    // recortes de pantalla y teclado sin perder el fondo edge-to-edge.
                    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                        MainNavigation(requestedMode)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) startPendingCamera()
    }

    override fun onResume() {
        super.onResume()
        startPendingCamera()
    }

    private fun startPendingCamera() {
        if (!pendingCameraStart) return
        pendingCameraStart = false
        if (!CameraService.isRunning.value) CameraService.start(this)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        val mode = intent?.getStringExtra(MelNotifications.EXTRA_OPEN_MODE)
        if (mode == MelNotifications.MODE_CAMERA) {
            // Android exige permiso de cámara en primer plano; una notificación
            // nunca debe intentar iniciar un FGS de cámara en segundo plano.
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED
            ) {
                requestedMode = mode
                pendingCameraStart = true
            } else {
                requestedMode = null
            }
        } else if (mode == MelNotifications.MODE_CONTROLLER) {
            requestedMode = mode
        }
    }
}
