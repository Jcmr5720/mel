package com.jcmr5720.mel.ui.camera

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.camera.engine.SensorCapabilities
import com.jcmr5720.mel.theme.TextPrimary
import com.jcmr5720.mel.theme.TextSecondary
import java.util.Locale

@Composable
internal fun OwnerSensorDiagnostics(capabilities: SensorCapabilities?) {
    Text("Capacidades del lente", color = TextPrimary,
        style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    if (capabilities == null) {
        Text("Información del sensor no disponible", color = TextSecondary)
        return
    }
    val c = capabilities
    fun support(value: Boolean?): String = when (value) {
        true -> "Compatible"
        false -> "No compatible"
        null -> "Sin datos"
    }
    val rows = listOf(
        "Flash" to support(c.flashAvailable),
        "Zoom" to (c.zoomLimits?.let {
            String.format(Locale.ROOT, "%.2f–%.2f×", it.start, it.endInclusive)
        } ?: "Sin datos"),
        "Compensación EV" to (c.exposureIndices?.let { range ->
            c.exposureStep?.let { step ->
                String.format(Locale.ROOT, "%+.2f a %+.2f EV", range.first * step, range.last * step)
            }
        } ?: "Sin datos"),
        "ISO manual" to (c.isoRange?.let { "${it.first}–${it.last}" } ?: "No confirmado"),
        "Obturación manual" to (c.shutterNanos?.let {
            String.format(Locale.ROOT, "%.3f–%.3f ms", it.first / 1_000_000.0, it.last / 1_000_000.0)
        } ?: "No confirmado"),
        "Enfoque manual" to support(c.manualFocus),
        "Modos de balance blanco" to (c.whiteBalanceModes?.toString() ?: "Sin datos"),
        "RAW" to support(c.rawAvailable),
        "Estabilización de video" to support(c.videoStabilization)
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { (label, value) -> InfoRow(label, value) }
    }
    Spacer(Modifier.height(8.dp))
    Text("Capacidades declaradas por el hardware. Los modos manuales y RAW todavía no están habilitados en MEL.",
        color = TextSecondary, style = MaterialTheme.typography.bodySmall)
}
