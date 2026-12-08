package com.jcmr5720.mel.ui.controller.viewfinder

import com.jcmr5720.mel.ui.components.melIcon
import com.jcmr5720.mel.R
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.net.controller.ControllerConnection
import com.jcmr5720.mel.theme.*
import com.jcmr5720.mel.ui.controller.viewfinder.controls.*
import kotlinx.coroutines.delay

@Composable
internal fun ConnectedViewfinder(
    connection: ControllerConnection, onGalleryClick: () -> Unit, onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val recording by connection.isRecording.collectAsState()
    val recordingSeconds by connection.recordingSeconds.collectAsState()
    val status by connection.cameraStatus.collectAsState()
    val timer by connection.timerRemaining.collectAsState()
    val battery by connection.batteryLevel.collectAsState()
    val charging by connection.isCharging.collectAsState()
    val disk by connection.diskSpace.collectAsState()
    val torch by connection.isTorchOn.collectAsState()
    val rotation by connection.cameraRotation.collectAsState()
    val aspect by connection.aspect.collectAsState()
    val previewAspect by connection.previewAspect.collectAsState()
    val exposureRange by connection.exposureRange.collectAsState()
    val exposure by connection.exposureValue.collectAsState()
    val flash = remember { Animatable(0f) }
    var mode by rememberSaveable { mutableStateOf(CaptureMode.PHOTO) }
    var delaySeconds by rememberSaveable { mutableIntStateOf(0) }
    var grid by rememberSaveable { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var showExposure by remember { mutableStateOf(false) }
    var showZoom by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(recording) { if (recording) mode = CaptureMode.VIDEO }
    LaunchedEffect(status) {
        feedback = when {
            status.startsWith("PHOTO_SUCCESS") -> "Foto guardada"
            status.startsWith("PHOTO_ERROR") -> "No se pudo tomar la foto"
            status.startsWith("RECORD_FINISHED") -> "Video guardado"
            status.startsWith("RECORD_ERROR") -> "No se pudo grabar"
            status == "ASPECT_ERROR" -> "Encuadre no compatible"
            status == "CAMERA_SWITCH_ERROR" -> "La otra cámara no es compatible"
            else -> null
        }
        if (status.startsWith("PHOTO_SUCCESS")) { flash.snapTo(.72f); flash.animateTo(0f, tween(220)) }
        if (feedback != null) { delay(2500); feedback = null }
    }

    Column(modifier.fillMaxSize().background(DarkBg)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).background(GlassBg).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onBack) { Icon(melIcon(R.drawable.mel_icon_back), "Volver") }
            IconButton(onClick = { connection.sendCommand("TOGGLE_TORCH") }) {
                Icon(if (torch) melIcon(R.drawable.mel_icon_flash_on) else melIcon(R.drawable.mel_icon_flash_off), "Flash",
                    tint = if (torch) NeonCyan else TextPrimary)
            }
            IconButton(enabled = !recording && timer == 0 && mode == CaptureMode.PHOTO,
                onClick = { delaySeconds = when (delaySeconds) { 0 -> 3; 3 -> 5; 5 -> 10; else -> 0 } }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(melIcon(R.drawable.mel_icon_timer), "Temporizador", tint = if (delaySeconds > 0) NeonCyan else TextPrimary)
                    if (delaySeconds > 0) Text("${delaySeconds}s", style = MaterialTheme.typography.labelSmall)
                }
            }
            Box {
                TextButton(onClick = { menu = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(previewAspect ?: aspect ?: "Visor", color = TextPrimary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (aspect != null) listOf("4:3", "16:9").forEach { ratio ->
                        DropdownMenuItem(text = { Text("Encuadre $ratio (foto)") }, enabled = !recording && timer == 0,
                            onClick = { connection.sendCommand("SET_ASPECT:$ratio"); menu = false })
                    }
                    DropdownMenuItem(text = { Text(if (grid) "Ocultar cuadrícula" else "Mostrar cuadrícula") },
                        onClick = { grid = !grid; menu = false })
                    DropdownMenuItem(text = { Text("Girar visor") }, onClick = { connection.setRotation(rotation + 90); menu = false })
                    DropdownMenuItem(text = { Text(disk.replace(" free", " libres").ifBlank { "Almacenamiento no disponible" }) },
                        enabled = false, onClick = {})
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                Icon(if (charging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd, "Batería remota",
                    tint = if (battery in 0..19) SignalRed else NeonCyan, modifier = Modifier.size(19.dp))
                Text(if (battery < 0) "—" else "$battery%", style = MaterialTheme.typography.labelLarge)
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val landscape = maxWidth > maxHeight && maxHeight < 530.dp
            val preview: @Composable (Modifier) -> Unit = { m ->
                Box(m, contentAlignment = Alignment.Center) {
                    LivePreview(connection, Modifier.fillMaxSize(), grid)
                    if (flash.value > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
                    if (recording || timer > 0 || feedback != null) {
                        Surface(Modifier.align(Alignment.TopCenter).padding(12.dp), shape = CircleShape, color = DarkBg.copy(alpha = .75f)) {
                            Text(when { timer > 0 -> "${timer}s"; recording -> "REC %02d:%02d".format(recordingSeconds / 60, recordingSeconds % 60); else -> feedback.orEmpty() },
                                color = if (recording) SignalRed else NeonCyan, modifier = Modifier.padding(12.dp))
                        }
                    }
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
                        if (showExposure && exposureRange.first < exposureRange.second) {
                            var value by remember(exposure) { mutableFloatStateOf(exposure.toFloat()) }
                            Surface(color = DarkBg.copy(alpha = .85f), shape = CircleShape) {
                                Slider(value, { value = it }, Modifier.padding(horizontal = 14.dp),
                                    onValueChangeFinished = { connection.setExposure(value.toInt()) },
                                    valueRange = exposureRange.first.toFloat()..exposureRange.second.toFloat())
                            }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            if (exposureRange.first < exposureRange.second) {
                                TextButton(onClick = { showExposure = !showExposure; showZoom = false },
                                    modifier = Modifier.background(DarkBg.copy(alpha = .72f), CircleShape)) {
                                    Text("EV $exposure", color = TextPrimary)
                                }
                            }
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                ZoomControls(connection, showZoom) { showZoom = !showZoom; showExposure = false }
                            }
                        }
                    }
                }
            }
            if (landscape) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    preview(Modifier.weight(1f).fillMaxHeight())
                    Box(Modifier.width(230.dp)) { CaptureDock(connection, mode, { mode = it }, delaySeconds, onGalleryClick) }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    preview(Modifier.weight(1f).fillMaxWidth())
                    CaptureDock(connection, mode, { mode = it }, delaySeconds, onGalleryClick)
                }
            }
        }
    }
}
