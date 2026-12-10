package com.jcmr5720.mel.ui.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jcmr5720.mel.service.CameraService
import com.jcmr5720.mel.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** Foreground-only, in-memory preview of the explicitly activated camera. */
@Composable
internal fun OwnerLocalPreview(modifier: Modifier = Modifier, grid: Boolean = true) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var visible by remember(lifecycle) { mutableStateOf(false) }

    DisposableEffect(lifecycle) {
        fun syncVisibility() {
            visible = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            CameraService.setOwnerPreviewVisible(visible)
        }
        val observer = LifecycleEventObserver { _, _ -> syncVisibility() }
        lifecycle.addObserver(observer)
        syncVisibility()
        onDispose {
            lifecycle.removeObserver(observer)
            CameraService.setOwnerPreviewVisible(false)
        }
    }

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(visible) {
        bitmap = null
        if (!visible) return@LaunchedEffect
        CameraService.localPreview.collectLatest { frame ->
            if (frame == null) {
                bitmap = null
            } else {
                val decoded = withContext(Dispatchers.Default) {
                    runCatching {
                        val source = BitmapFactory.decodeByteArray(frame.jpeg, 0, frame.jpeg.size)
                            ?: return@runCatching null
                        if (frame.rotation == 0) source else {
                            val matrix = Matrix().apply { postRotate(frame.rotation.toFloat()) }
                            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
                        }
                    }.getOrNull()
                }
                bitmap = decoded
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxWidth().height(260.dp).background(Color.Black),
        contentAlignment = Alignment.Center) {
        val frame = if (visible) bitmap else null
        if (frame == null) {
            Text("Esperando imagen local…", color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium)
        } else {
            val ratio = frame.width.toFloat() / frame.height.toFloat()
            val fit = if (maxWidth / ratio <= maxHeight) Modifier.fillMaxWidth().aspectRatio(ratio)
                else Modifier.fillMaxHeight().aspectRatio(ratio)
            Box(fit) {
                Image(frame.asImageBitmap(), contentDescription = "Vista previa de la cámara local",
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                if (grid) Canvas(Modifier.fillMaxSize()) {
                    for (fraction in listOf(1f / 3f, 2f / 3f)) {
                        val tint = Color.White.copy(alpha = .28f)
                        drawLine(tint, Offset(size.width * fraction, 0f),
                            Offset(size.width * fraction, size.height), 1.dp.toPx())
                        drawLine(tint, Offset(0f, size.height * fraction),
                            Offset(size.width, size.height * fraction), 1.dp.toPx())
                    }
                }
            }
        }
    }
}
