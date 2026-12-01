package com.jcmr5720.mel.ui.controller.viewfinder.controls

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.net.controller.ControllerConnection
import kotlin.math.abs

@Composable
internal fun ZoomControls(connection: ControllerConnection, expanded: Boolean, onToggle: () -> Unit) {
    val bounds by connection.zoomLimits.collectAsState()
    val zoom by connection.currentZoom.collectAsState()
    val presets by connection.zoomPresets.collectAsState()
    var drag by remember { mutableStateOf<Float?>(null) }
    val (min, max) = bounds
    if (max <= min) return
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = expanded, onClick = onToggle, label = { Text(String.format("%.1fx", zoom)) },
                leadingIcon = { Icon(Icons.Default.ZoomIn, "Ajustar zoom", modifier = Modifier.size(16.dp)) })
            Row(Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                presets.filter { it in min..max }.forEach { preset ->
                    FilterChip(selected = abs(zoom - preset) < 0.05f,
                        onClick = { drag = null; connection.setZoom(preset, immediate = true) }, label = { Text("${preset}x") })
                }
            }
        }
        if (expanded) {
            Slider(value = (drag ?: zoom).coerceIn(min, max),
                onValueChange = { drag = it; connection.setZoom(it) },
                onValueChangeFinished = { connection.setZoom(drag ?: zoom, immediate = true); drag = null },
                valueRange = min..max, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Nivel de zoom" })
        }
    }
}
