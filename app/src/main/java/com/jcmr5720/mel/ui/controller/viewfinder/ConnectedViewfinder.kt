package com.jcmr5720.mel.ui.controller.viewfinder

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.net.controller.ControllerConnection
import com.jcmr5720.mel.theme.*
import com.jcmr5720.mel.ui.controller.viewfinder.controls.CaptureDock
import com.jcmr5720.mel.ui.controller.viewfinder.controls.TelemetryChip
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun ConnectedViewfinder(
    connection: ControllerConnection,
    onGalleryClick: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val flash = remember { Animatable(0f) }
    val recording by connection.isRecording.collectAsState()
    val status by connection.cameraStatus.collectAsState()
    val timer by connection.timerRemaining.collectAsState()
    val battery by connection.batteryLevel.collectAsState()
    val charging by connection.isCharging.collectAsState()
    val disk by connection.diskSpace.collectAsState()
    val focus by connection.focusFeedback.collectAsState()
    var feedback by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(status, focus) {
        feedback = when {
            status.startsWith("PHOTO_SUCCESS") -> "Foto guardada"
            status.startsWith("PHOTO_ERROR") -> "No se pudo tomar la foto"
            status.startsWith("RECORD_FINISHED") -> "Video guardado"
            status.startsWith("RECORD_ERROR") -> "No se pudo grabar"
            focus == "OK" -> "Enfoque confirmado"
            focus == "UNAVAILABLE" -> "Enfoque no disponible"
            else -> null
        }
        if (feedback != null) { delay(2500); feedback = null }
    }
    Column(modifier.fillMaxSize().background(DarkBg).padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Volver", tint = TextPrimary) }
            if (recording) TelemetryChip(Icons.Default.FiberManualRecord, "REC", SignalRed)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TelemetryChip(Icons.Default.Storage, disk.replace(" free", ""), visible = disk.isNotBlank())
                TelemetryChip(if (charging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                    "$battery%", tint = if (battery < 20) SignalRed else NeonCyan)
            }
        }
        if (timer > 0 || feedback != null) {
            Text(if (timer > 0) "${timer}s" else feedback.orEmpty(), color = NeonCyan,
                style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val landscape = maxWidth > maxHeight && maxHeight < 520.dp
            val onFlash = { scope.launch { flash.snapTo(0.8f); flash.animateTo(0f, tween(220)) }; Unit }
            if (landscape) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        LivePreview(connection, Modifier.fillMaxSize())
                        if (flash.value > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
                    }
                    Column(Modifier.widthIn(max = 320.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        CaptureDock(connection, onGalleryClick, onFlash)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        LivePreview(connection, Modifier.fillMaxSize())
                        if (flash.value > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
                    }
                    CaptureDock(connection, onGalleryClick, onFlash)
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}
