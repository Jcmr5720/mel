package com.jcmr5720.mel.ui.camera

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.jcmr5720.mel.camera.engine.OwnerCodecDiagnostics
import com.jcmr5720.mel.camera.engine.OwnerCodecSupport
import com.jcmr5720.mel.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext

/** Only composed while the owner camera is stopped. */
@Composable
internal fun OwnerCodecPanel(enabled: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val results by produceState<Map<String, OwnerCodecSupport>?>(null, expanded, enabled, lifecycle) {
        value = null
        if (expanded && enabled) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                value = withContext(Dispatchers.IO) { OwnerCodecDiagnostics.read() }
                awaitCancellation()
            } finally {
                value = null
            }
        }
    }
    TextButton(
        onClick = { expanded = !expanded },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(if (expanded) "Ocultar compatibilidad de video" else "Compatibilidad de video")
    }
    if (expanded && enabled) {
        val current = results
        if (current == null) {
            Text("Consultando capacidades…", color = TextSecondary)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                current.forEach { (label, support) ->
                    val description = when (support) {
                        OwnerCodecSupport.HARDWARE -> "Hardware declarado"
                        OwnerCodecSupport.SOFTWARE -> "Solo software"
                        OwnerCodecSupport.UNSPECIFIED -> "Tipo no confirmado"
                        OwnerCodecSupport.UNAVAILABLE -> "No encontrado"
                        OwnerCodecSupport.UNKNOWN -> "Sin datos"
                    }
                    InfoRow(label, description)
                }
            }
        }
        Text("Diagnóstico del dispositivo. No indica el códec usado por MEL ni garantiza una resolución o rendimiento.",
            color = TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
}
