package com.jcmr5720.mel.ui.controller.viewfinder.controls

import com.jcmr5720.mel.ui.components.melIcon
import com.jcmr5720.mel.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.net.controller.ControllerConnection
import com.jcmr5720.mel.theme.*
import kotlinx.coroutines.delay

@Composable
internal fun CaptureDock(
    connection: ControllerConnection,
    mode: CaptureMode,
    onModeChange: (CaptureMode) -> Unit,
    delaySeconds: Int,
    onGalleryClick: () -> Unit
) {
    val recording by connection.isRecording.collectAsState()
    val timer by connection.timerRemaining.collectAsState()
    val status by connection.cameraStatus.collectAsState()
    val lenses by connection.availableCameras.collectAsState()
    val lens by connection.activeCameraIndex.collectAsState()
    val files by connection.galleryFiles.collectAsState()
    val thumbnails by connection.galleryThumbnails.collectAsState()
    val latest = files.firstOrNull()?.name
    var pending by remember { mutableStateOf(false) }
    var pendingStatus by remember { mutableStateOf("") }
    LaunchedEffect(status, recording, timer) {
        if (status != pendingStatus && (status.startsWith("PHOTO_") || status.startsWith("RECORD_")) || timer > 0) pending = false
    }
    LaunchedEffect(pending) {
        if (pending) { delay(3500); pending = false }
    }
    LaunchedEffect(connection) { connection.requestGallery() }
    LaunchedEffect(status) {
        if (status.startsWith("PHOTO_SUCCESS") || status.startsWith("RECORD_FINISHED"))
            connection.requestGallery()
    }
    val latestThumb = latest?.let { thumbnails[it] }
    LaunchedEffect(latest, latestThumb == null) { if (latest != null && latestThumb == null) connection.requestThumbnail(latest) }

    Column(Modifier.fillMaxWidth().background(DarkBg).padding(horizontal = 22.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ModeSwitch(mode, !recording && timer == 0 && !pending, onModeChange)
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(64.dp), contentAlignment = Alignment.Center) {
                IconButton(onClick = { if (connection.sendCommand("PAUSE_STREAM")) onGalleryClick() },
                    modifier = Modifier.size(56.dp)) {
                    val image = latestThumb
                    if (image != null) Image(image.asImageBitmap(), "Galería", Modifier.fillMaxSize().clip(RoundedCornerShape(9.dp)), contentScale = ContentScale.Crop)
                    else Icon(melIcon(R.drawable.mel_icon_photo_library), "Galería", tint = TextPrimary, modifier = Modifier.size(30.dp))
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                ShutterButton(mode, recording, !pending, 1f) {
                    pendingStatus = status
                    pending = true
                    when {
                        recording -> connection.sendCommand("STOP_RECORDING")
                        timer > 0 -> { connection.sendCommand("CANCEL_TIMER"); pending = false }
                        mode == CaptureMode.VIDEO -> connection.sendCommand("START_RECORDING")
                        else -> connection.takePhoto(delaySeconds)
                    }
                }
            }
            IconButton(enabled = lenses.size > 1 && !recording && timer == 0 && !pending,
                onClick = { connection.sendCommand("SET_CAMERA:${(lens + 1) % lenses.size}") },
                modifier = Modifier.size(64.dp)) {
                Icon(melIcon(R.drawable.mel_icon_switch_camera), "Cambiar cámara", tint = if (lenses.size > 1) TextPrimary else TextSecondary,
                    modifier = Modifier.size(34.dp))
            }
        }
    }
}
