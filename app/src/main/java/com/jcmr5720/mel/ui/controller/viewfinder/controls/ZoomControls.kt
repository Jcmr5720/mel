package com.jcmr5720.mel.ui.controller.viewfinder.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jcmr5720.mel.net.controller.ControllerConnection
import com.jcmr5720.mel.theme.*
import kotlin.math.abs

private fun zoomLabel(value: Float): String =
    if (value == value.toInt().toFloat()) "${value.toInt()}x" else "%.1fx".format(java.util.Locale.US, value)

@Composable
internal fun ZoomControls(connection: ControllerConnection, expanded: Boolean, onToggle: () -> Unit) {
    val bounds by connection.zoomLimits.collectAsState()
    val zoom by connection.currentZoom.collectAsState()
    val presets by connection.zoomPresets.collectAsState()
    var drag by remember { mutableStateOf<Float?>(null) }
    val (min, max) = bounds
    if (max <= min) return
    val levels = (presets + listOf(1f, 2f, 5f)).filter { it in min..max }.distinct().sorted()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (expanded) Slider(value = (drag ?: zoom).coerceIn(min, max),
            onValueChange = { drag = it; connection.setZoom(it) },
            onValueChangeFinished = { connection.setZoom(drag ?: zoom, immediate = true); drag = null },
            valueRange = min..max, modifier = Modifier.background(DarkBg.copy(alpha = .75f), CircleShape)
                .padding(horizontal = 12.dp).semantics { contentDescription = "Nivel de zoom" })
        Row(Modifier.clip(CircleShape).background(DarkBg.copy(alpha = .78f)).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            levels.forEach { preset ->
                val selected = abs(zoom - preset) < 0.05f
                Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(CircleShape)
                    .background(if (selected) NeonCyan else DarkBg.copy(alpha = 0f))
                    .clickable(role = Role.Button) { drag = null; connection.setZoom(preset, immediate = true) },
                    contentAlignment = Alignment.Center) {
                    Text(zoomLabel(preset), color = if (selected) DarkBg else TextPrimary, fontSize = 14.sp)
                }
            }
            TextButton(onClick = onToggle, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (expanded) "−" else if (levels.any { abs(zoom-it) < .05f }) "+" else zoomLabel(zoom), color = TextPrimary)
            }
        }
    }
}
