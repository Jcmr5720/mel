package com.jcmr5720.mel.ui.controller.viewfinder

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.net.controller.ControllerConnection
import com.jcmr5720.mel.theme.*

/** Only the preview observes the high-frequency bitmap flow. */
@Composable
internal fun LivePreview(connection: ControllerConnection, modifier: Modifier = Modifier) {
    val bitmap by connection.viewfinderState.collectAsState()
    val rotation by connection.cameraRotation.collectAsState()
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(modifier.background(DarkBg), contentAlignment = Alignment.Center) {
        val frame = bitmap
        if (frame == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = NeonCyan, modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                Text("Cargando imagen…", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            val ratio = frame.width.toFloat() / frame.height.toFloat()
            val fitByWidth = maxWidth / ratio <= maxHeight
            Image(
                bitmap = frame.asImageBitmap(),
                contentDescription = "Vista previa en directo",
                contentScale = ContentScale.Fit,
                modifier = (if (fitByWidth) Modifier.fillMaxWidth().aspectRatio(ratio)
                    else Modifier.fillMaxHeight().aspectRatio(ratio))
                    .pointerInput(connection, rotation) {
                        detectTapGestures { tap ->
                            if (size.width > 0 && size.height > 0) {
                                connection.focusAt(tap.x / size.width, tap.y / size.height)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                    }
            )
        }
    }
}
