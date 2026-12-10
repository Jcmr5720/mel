package com.jcmr5720.mel.ui.camera

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.service.OwnerDeviceHealth
import com.jcmr5720.mel.theme.SignalRed
import com.jcmr5720.mel.theme.TextSecondary
import com.jcmr5720.mel.theme.TextPrimary
import java.util.Locale

@Composable
internal fun OwnerHealthPanel(health: OwnerDeviceHealth?) {
    var expanded by remember { mutableStateOf(false) }
    Text("Estado del teléfono", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(12.dp))
    val thermal = when (health?.thermalStatus) {
        0 -> "Normal"
        1 -> "Leve"
        2 -> "Moderado"
        3 -> "Severo"
        4 -> "Crítico"
        5 -> "Emergencia"
        6 -> "Apagado inminente"
        else -> "Sin datos"
    }
    val battery = health?.batteryPercent?.let {
        "$it%" + if (health.charging == true) " · Cargando" else ""
    } ?: "Sin datos"
    val storage = health?.freeBytes?.let {
        String.format(Locale.ROOT, "%.2f GiB libres", it / 1073741824.0)
    } ?: "Sin datos"
    val temperature = health?.batteryTemperatureC?.let {
        String.format(Locale.ROOT, "%.1f °C", it)
    } ?: "Sin datos"
    InfoRow("Batería", battery, if (health?.lowBattery == true) SignalRed else TextSecondary)
    Spacer(Modifier.height(8.dp))
    InfoRow("Estado térmico", thermal, if (health?.thermalWarning == true) SignalRed else TextSecondary)
    Spacer(Modifier.height(8.dp))
    InfoRow("Almacenamiento", storage, if (health?.lowStorage == true) SignalRed else TextSecondary)
    if (health?.thermalWarning == true) {
        Spacer(Modifier.height(8.dp))
        Text("El teléfono está bajo presión térmica. Detén la cámara y deja que se enfríe.",
            color = SignalRed, style = MaterialTheme.typography.bodySmall)
    }
    if (health?.lowBattery == true || health?.lowStorage == true) {
        Spacer(Modifier.height(8.dp))
        Text("Revisa la batería y el espacio disponible antes de continuar capturando.",
            color = SignalRed, style = MaterialTheme.typography.bodySmall)
    }
    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
        Text(if (expanded) "Ocultar detalles del teléfono" else "Más detalles del teléfono")
    }
    if (expanded) {
        InfoRow("Temperatura de batería", temperature)
        Spacer(Modifier.height(8.dp))
        InfoRow("Ahorro de energía", when (health?.powerSaving) {
            true -> "Activo"
            false -> "Inactivo"
            null -> "Sin datos"
        })
    }
}
