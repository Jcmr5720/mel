package com.jcmr5720.mel.ui.camera

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.service.CameraService
import com.jcmr5720.mel.theme.TextPrimary
import com.jcmr5720.mel.theme.TextSecondary
import java.util.Locale

/** Local adjustments are deliberately unavailable during a remote session. */
@Composable
internal fun OwnerOpticsPanel() {
    var optics by remember { mutableStateOf(CameraService.readOwnerOptics()) }
    var applying by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }

    fun apply(action: ((Boolean) -> Unit) -> Unit) {
        if (applying) return
        applying = true
        feedback = null
        action { success ->
            optics = CameraService.readOwnerOptics()
            feedback = if (success) "Ajuste confirmado" else "Ajuste no disponible o no confirmado"
            applying = false
        }
    }

    Text("Ajustes fotográficos locales", color = TextPrimary,
        style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    val current = optics
    val zoom = current?.zoom
    val zoomRange = current?.zoomRange
    if (zoom != null && zoomRange != null && zoomRange.start < zoomRange.endInclusive) {
        Text(String.format(Locale.ROOT, "Zoom %.2f×", zoom), color = TextSecondary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { apply { done -> CameraService.setOwnerZoom(zoom - .25f, done) } },
                enabled = !applying && zoom > zoomRange.start, modifier = Modifier.weight(1f)
            ) { Text("Reducir zoom") }
            OutlinedButton(
                onClick = { apply { done -> CameraService.setOwnerZoom(zoom + .25f, done) } },
                enabled = !applying && zoom < zoomRange.endInclusive, modifier = Modifier.weight(1f)
            ) { Text("Aumentar zoom") }
        }
    }
    val exposure = current?.exposureIndex
    val exposureRange = current?.exposureRange
    val step = current?.exposureStep
    if (exposure != null && exposureRange != null && step != null) {
        Spacer(Modifier.height(8.dp))
        Text(String.format(Locale.ROOT, "Exposición %+.2f EV", exposure * step), color = TextSecondary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { apply { done -> CameraService.setOwnerExposure(exposure - 1, done) } },
                enabled = !applying && exposure > exposureRange.first, modifier = Modifier.weight(1f)
            ) { Text("Menos luz") }
            OutlinedButton(
                onClick = { apply { done -> CameraService.setOwnerExposure(exposure + 1, done) } },
                enabled = !applying && exposure < exposureRange.last, modifier = Modifier.weight(1f)
            ) { Text("Más luz") }
        }
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick = { apply { done -> CameraService.focusOwnerCenter(done) } },
        enabled = !applying && current != null, modifier = Modifier.fillMaxWidth()) {
        Text("Enfocar al centro")
    }
    if (current == null) {
        TextButton(onClick = { optics = CameraService.readOwnerOptics() },
            enabled = !applying, modifier = Modifier.fillMaxWidth()) {
            Text("Actualizar controles")
        }
    }
    feedback?.let { Text(it, color = TextSecondary, style = MaterialTheme.typography.bodySmall) }
}
