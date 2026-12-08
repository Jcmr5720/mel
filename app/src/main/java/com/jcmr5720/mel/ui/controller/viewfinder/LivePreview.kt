package com.jcmr5720.mel.ui.controller.viewfinder

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.net.controller.ControllerConnection
import com.jcmr5720.mel.theme.*
import kotlinx.coroutines.delay

/** Only this preview observes the high-frequency bitmap flow. Grid/focus track the actual image. */
@Composable
internal fun LivePreview(connection: ControllerConnection, modifier: Modifier = Modifier, grid: Boolean = true) {
    val bitmap by connection.viewfinderState.collectAsState()
    val rotation by connection.cameraRotation.collectAsState()
    val haptic = LocalHapticFeedback.current
    var focus by remember(rotation) { mutableStateOf<Offset?>(null) }
    val focusFeedback by connection.focusFeedback.collectAsState()
    LaunchedEffect(focus) { if (focus != null) { delay(1800); focus = null } }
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
            Box(if (fitByWidth) Modifier.fillMaxWidth().aspectRatio(ratio)
                else Modifier.fillMaxHeight().aspectRatio(ratio)) {
                Image(frame.asImageBitmap(), "Vista previa en directo", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                Canvas(Modifier.fillMaxSize().semantics {
                    contentDescription = "Enfoque del visor"
                    onClick(label = "Enfocar en el centro") {
                        focus = Offset(.5f, .5f)
                        connection.focusAt(.5f, .5f)
                        true
                    }
                }.pointerInput(connection, rotation) {
                    detectTapGestures { tap ->
                        if (size.width > 0 && size.height > 0) {
                            val point = Offset(tap.x / size.width, tap.y / size.height)
                            focus = point
                            connection.focusAt(point.x, point.y)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                }) {
                    if (grid) {
                        for (f in listOf(1f/3f, 2f/3f)) {
                            drawLine(Color.White.copy(alpha = .28f), Offset(size.width*f, 0f), Offset(size.width*f,size.height), 1.dp.toPx())
                            drawLine(Color.White.copy(alpha = .28f), Offset(0f, size.height*f), Offset(size.width,size.height*f), 1.dp.toPx())
                        }
                    }
                    focus?.let { point ->
                        val radius = minOf(34.dp.toPx(), size.minDimension / 3)
                        val edge = 12.dp.toPx()
                        val x = (point.x * size.width).coerceIn(radius, (size.width-radius).coerceAtLeast(radius))
                        val y = (point.y * size.height).coerceIn(radius, (size.height-radius).coerceAtLeast(radius))
                        val tint = if (focusFeedback in listOf("UNAVAILABLE","UNCONFIRMED")) Warning else NeonCyan
                        for (dx in listOf(-1,1)) for (dy in listOf(-1,1)) {
                            val corner = Offset(x+dx*radius,y+dy*radius)
                            drawLine(tint, corner, corner-Offset(dx*edge,0f),3.dp.toPx(), StrokeCap.Round)
                            drawLine(tint, corner, corner-Offset(0f,dy*edge),3.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
            }
        }
    }
}
