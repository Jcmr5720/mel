package com.jcmr5720.mel.ui.controller.viewfinder.controls

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.net.controller.ControllerConnection
import com.jcmr5720.mel.theme.*

@Composable
internal fun CaptureDock(connection: ControllerConnection, onGalleryClick: () -> Unit, onPhotoFlash: () -> Unit) {
    val recording by connection.isRecording.collectAsState()
    val timer by connection.timerRemaining.collectAsState()
    val lenses by connection.availableCameras.collectAsState()
    val lens by connection.activeCameraIndex.collectAsState()
    val exposureRange by connection.exposureRange.collectAsState()
    val exposure by connection.exposureValue.collectAsState()
    val torch by connection.isTorchOn.collectAsState()
    val rotation by connection.cameraRotation.collectAsState()
    var mode by rememberSaveable { mutableStateOf(CaptureMode.PHOTO) }
    var delaySeconds by rememberSaveable { mutableIntStateOf(0) }
    var showExposure by remember { mutableStateOf(false) }
    var showZoom by remember { mutableStateOf(false) }
    var dragExposure by remember { mutableStateOf<Float?>(null) }
    val pulse by rememberInfiniteTransition(label = "record").animateFloat(
        0.2f, 1f, infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse), label = "recordPulse"
    )
    LaunchedEffect(recording) { if (recording) mode = CaptureMode.VIDEO }

    Surface(shape = RoundedCornerShape(24.dp), color = DarkBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, GlassBorder)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                if (!recording && mode == CaptureMode.PHOTO) {
                    FilterChip(selected = delaySeconds != 0, onClick = {
                        delaySeconds = when (delaySeconds) { 0 -> 3; 3 -> 5; 5 -> 10; else -> 0 }
                    }, label = { Text("${delaySeconds}s") },
                        leadingIcon = { Icon(Icons.Default.Timer, "Temporizador", modifier = Modifier.size(16.dp)) })
                }
                if (exposureRange.first < exposureRange.second) {
                    FilterChip(selected = showExposure, onClick = { showExposure = !showExposure; showZoom = false },
                        label = { Text("EV ${if (exposure > 0) "+" else ""}$exposure") })
                }
                OverlayIconButton(Icons.Default.CropRotate, "Girar imagen", NeonCyan) {
                    connection.setRotation(rotation + 90)
                }
                OverlayIconButton(if (torch) Icons.Default.FlashOn else Icons.Default.FlashOff,
                    "Activar o desactivar flash", if (torch) NeonCyan else TextSecondary) {
                    connection.sendCommand("TOGGLE_TORCH")
                }
            }
            if (showExposure && exposureRange.first < exposureRange.second) {
                Slider(
                    value = (dragExposure ?: exposure.toFloat()).coerceIn(exposureRange.first.toFloat(), exposureRange.second.toFloat()),
                    onValueChange = { dragExposure = it },
                    onValueChangeFinished = { dragExposure?.let { connection.setExposure(it.toInt()) }; dragExposure = null },
                    valueRange = exposureRange.first.toFloat()..exposureRange.second.toFloat(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            ZoomControls(connection, showZoom, onToggle = { showZoom = !showZoom; showExposure = false })
            ModeSwitch(mode, !recording && timer == 0, { mode = it }, Modifier.align(Alignment.CenterHorizontally))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(64.dp), contentAlignment = Alignment.Center) {
                    IconButton(onClick = {
                        if (connection.sendCommand("PAUSE_STREAM")) onGalleryClick()
                    }) { Icon(Icons.Default.PhotoLibrary, "Galería", tint = TextPrimary) }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    ShutterButton(mode, recording, true, pulse) {
                        when {
                            recording -> connection.sendCommand("STOP_RECORDING")
                            mode == CaptureMode.VIDEO -> connection.sendCommand("START_RECORDING")
                            timer > 0 -> connection.sendCommand("CANCEL_TIMER")
                            else -> { connection.takePhoto(delaySeconds); if (delaySeconds == 0) onPhotoFlash() }
                        }
                    }
                }
                Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(enabled = lenses.size > 1 && !recording && timer == 0, onClick = {
                        if (lenses.isNotEmpty()) connection.sendCommand("SET_CAMERA:${(lens + 1) % lenses.size}")
                    }) { Icon(Icons.Default.SwitchCamera, "Cambiar cámara") }
                    Text(lenses.getOrNull(lens)?.substringBefore(" ") ?: "Lente", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
        }
    }
}
