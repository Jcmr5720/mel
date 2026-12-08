package com.jcmr5720.mel.ui.visual

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.jcmr5720.mel.media.GalleryFile
import com.jcmr5720.mel.net.controller.ControllerConnection
import com.jcmr5720.mel.net.controller.DownloadState
import com.jcmr5720.mel.net.controller.RemoteCameraState
import com.jcmr5720.mel.theme.MelTheme
import com.jcmr5720.mel.ui.camera.CameraModeScreen
import com.jcmr5720.mel.ui.controller.discovery.CameraPicker
import com.jcmr5720.mel.ui.controller.viewfinder.ConnectedViewfinder
import com.jcmr5720.mel.ui.gallery.GalleryContent
import com.jcmr5720.mel.ui.main.DashboardScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Screenshots are evidence from real Compose layouts; no real camera, PIN or personal files. */
class VisualContractTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            MelTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                        Box(Modifier.fillMaxSize().testTag("visual-content")) { content() }
                    }
                }
            }
        }
        compose.waitForIdle()
        val image = compose.onNodeWithTag("visual-content").captureToImage().asAndroidBitmap()
        val dir = File(compose.activity.filesDir, "visual").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    private fun fixtureBitmap(width: Int, height: Int, variant: Int = 0): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            canvas.drawColor(android.graphics.Color.rgb(72 + variant * 7, 134, 186))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = android.graphics.Color.rgb(52, 103 + variant * 4, 91)
            canvas.drawRect(0f, height * .45f, width.toFloat(), height.toFloat(), paint)
            paint.color = android.graphics.Color.rgb(204, 183, 146)
            canvas.drawRect(width * .44f, height * .30f, width * .65f, height * .88f, paint)
        }

    @Test fun home() = capture("home") { DashboardScreen({}) }
    @Test fun camera() = capture("camera") { CameraModeScreen({}) }
    @Test fun pairing() {
        val connection = ControllerConnection(compose.activity)
        capture("pairing") { CameraPicker(connection, ControllerConnection.ConnectionState.Disconnected, {}, discoveryEnabled = false) }
    }
    @Test fun viewfinder() {
        val remote = RemoteCameraState().apply {
            viewfinder.value = fixtureBitmap(720, 960)
            zoomLimits.value = 1f to 5f
            zoomPresets.value = listOf(1f, 2f, 5f)
            exposureRange.value = -3 to 3
            aspect.value = "4:3"
            batteryLevel.value = 84
            availableCameras.value = listOf("Trasera", "Frontal")
        }
        val connection = ControllerConnection(compose.activity, remote)
        capture("viewfinder") { ConnectedViewfinder(connection, {}, {}) }
    }
    @Test fun gallery() {
        val files = List(12) { i ->
            GalleryFile("fixture_$i", 1000L, if (i in listOf(1, 6, 10)) "video/mp4" else "image/jpeg",
                durationMillis = if (i in listOf(1, 6, 10)) 18000L else null)
        }
        val thumbnails = files.mapIndexed { i, file -> file.name to fixtureBitmap(160, 160, i) }.toMap()
        capture("gallery") {
            GalleryContent(files, listOf("Hoy" to files.take(9), "Ayer" to files.drop(9)), thumbnails,
                DownloadState.Idle, emptyMap(), true, false, false, 0, true,
                {}, {}, {}, {}, {}, {}, {})
        }
    }
}
