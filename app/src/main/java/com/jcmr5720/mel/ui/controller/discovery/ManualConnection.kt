package com.jcmr5720.mel.ui.controller.discovery

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

internal fun validIpv4(ip: String): Boolean = ip.split('.').let { parts ->
    parts.size == 4 && parts.all { it.isNotEmpty() && it.all(Char::isDigit) && (it.toIntOrNull()?.let { number -> number in 0..255 } == true) }
}

@Composable
internal fun ManualConnection(validPairing: Boolean, isPaired: (String) -> Boolean, onConnect: (DiscoveredCamera) -> Unit) {
    var ip by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("") }
    val name = "Mel manual ($ip)"
    val number = port.toIntOrNull()
    val enabled = validIpv4(ip) && number != null && number in 1..65535 && (validPairing || isPaired(name))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(ip, { ip = it.filter { c -> c.isDigit() || c == '.' }.take(15) },
                label = { Text("IP") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.weight(1f))
            OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) },
                label = { Text("Puerto") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(100.dp))
        }
        Button(onClick = { if (number != null) onConnect(DiscoveredCamera(name, ip, number)) },
            enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Conectar") }
    }
}
