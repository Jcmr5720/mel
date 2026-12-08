package com.jcmr5720.mel

import android.content.Intent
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
import com.jcmr5720.mel.notification.MelNotifications
import com.jcmr5720.mel.service.CameraService
import com.jcmr5720.mel.theme.MelTheme

class MainActivity : ComponentActivity() {
    private var requestedMode by mutableStateOf<String?>(null)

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
    }

    private fun handleLaunchIntent(intent: Intent?) {
        val mode = intent?.getStringExtra(MelNotifications.EXTRA_OPEN_MODE)
        if (mode == MelNotifications.MODE_CAMERA || mode == MelNotifications.MODE_CONTROLLER) {
            requestedMode = mode
        }
    }
}
