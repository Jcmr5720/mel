package com.jcmr5720.mel.ui.controller.discovery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.net.NsdHelper
import com.jcmr5720.mel.net.PairingStore
import com.jcmr5720.mel.net.ReconnectPolicy
import com.jcmr5720.mel.net.controller.ControllerConnection
import com.jcmr5720.mel.net.security.CertificatePin
import com.jcmr5720.mel.theme.*
import com.jcmr5720.mel.ui.components.InstructionsDialog
import com.jcmr5720.mel.ui.components.MelHeader
import kotlinx.coroutines.delay

internal data class DiscoveredCamera(val name: String, val ip: String, val port: Int)

@Composable
internal fun CameraPicker(
    connection: ControllerConnection,
    state: ControllerConnection.ConnectionState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val nsd = remember { NsdHelper(context) }
    val cameras = remember { mutableStateListOf<DiscoveredCamera>() }
    var selected by remember { mutableStateOf<DiscoveredCamera?>(null) }
    var message by remember { mutableStateOf("Buscando cámaras…") }
    var pin by remember { mutableStateOf("") }
    var fingerprint by remember { mutableStateOf("") }
    val validPairing = pin.matches(Regex("[0-9]{6}")) && CertificatePin.normalize(fingerprint) != null
    var manual by remember { mutableStateOf(false) }
    var retries by remember { mutableIntStateOf(0) }
    var help by remember { mutableStateOf(false) }
    var searchRevision by remember { mutableIntStateOf(0) }

    DisposableEffect(nsd) {
        nsd.onDiscoveryStarted = { message = "Buscando cámaras…" }
        nsd.onServiceResolved = { name, ip, port ->
            cameras.removeAll { it.name == name }
            cameras.add(DiscoveredCamera(name, ip, port))
        }
        nsd.onServiceLost = { name -> cameras.removeAll { it.name == name } }
        nsd.onError = { message = "$it. Revisa el Wi-Fi." }
        onDispose {
            nsd.stopDiscovery()
            nsd.onDiscoveryStarted = null
            nsd.onServiceResolved = null
            nsd.onServiceLost = null
            nsd.onError = null
        }
    }

    LaunchedEffect(nsd, searchRevision) {
        nsd.stopDiscovery()
        cameras.clear()
        delay(250)
        nsd.discoverServices()
        while (true) {
            delay(9000)
            if (cameras.isEmpty()) {
                message = "Buscando de nuevo…"
                nsd.stopDiscovery()
                delay(250)
                nsd.discoverServices()
            }
        }
    }
    LaunchedEffect(cameras.toList(), state) {
        if (!connection.canAutoReconnect || state == ControllerConnection.ConnectionState.Connecting ||
            (state as? ControllerConnection.ConnectionState.Error)?.retryable == false ||
            retries >= ReconnectPolicy.MAX_AUTOMATIC_ATTEMPTS) return@LaunchedEffect
        val preferred = PairingStore.preferredDevice(context) ?: return@LaunchedEffect
        if (PairingStore.tokenFor(context, preferred) == null) return@LaunchedEffect
        val target = cameras.firstOrNull { it.name == preferred }
            ?: PairingStore.endpointFor(context, preferred)?.let { DiscoveredCamera(preferred, it.first, it.second) }
            ?: return@LaunchedEffect
        delay(ReconnectPolicy.nextDelayMillis(retries) ?: return@LaunchedEffect)
        if (!connection.canAutoReconnect) return@LaunchedEffect
        retries++
        selected = target
        connection.connect(target.name, target.ip, target.port)
    }

    val connect: (DiscoveredCamera) -> Unit = { target ->
        // Retry an established pairing on a manual choice, with the same bounded policy.
        retries = 0
        selected = target
        connection.connect(target.name, target.ip, target.port, pin, fingerprint)
    }

    Column(modifier.fillMaxSize().background(DarkBg).padding(horizontal = 16.dp)) {
        MelHeader("Control remoto", onBack) {
            IconButton(onClick = { help = true }) { Icon(Icons.Default.Info, "Ayuda", tint = TextSecondary) }
            IconButton(onClick = { searchRevision++ }) { Icon(Icons.Default.Refresh, "Buscar nuevamente", tint = NeonCyan) }
        }
        if (state == ControllerConnection.ConnectionState.Connecting) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(color = NeonCyan, modifier = Modifier.size(42.dp), strokeWidth = 3.dp)
                    Text("Conectando…", style = MaterialTheme.typography.titleLarge)
                    selected?.let { Text(it.name, color = TextSecondary, style = MaterialTheme.typography.bodyMedium) }
                    TextButton(onClick = { connection.disconnect(); selected = null }) { Text("Cancelar") }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Wifi, null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                        Text((state as? ControllerConnection.ConnectionState.Error)?.message
                            ?: if (cameras.isEmpty()) message else "${cameras.size} disponibles",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state is ControllerConnection.ConnectionState.Error) SignalRed else TextSecondary)
                    }
                }
                // Always let a user re-enter a PIN if a stored pairing was revoked.
                if (manual || cameras.isEmpty() || cameras.any { PairingStore.tokenFor(context, it.name) == null } ||
                    state is ControllerConnection.ConnectionState.Error) {
                    item {
                        OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(6) },
                            label = { Text("PIN de 6 dígitos") },
                            leadingIcon = { Icon(Icons.Default.Lock, null) },
                            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(fingerprint, { fingerprint = it.filter { c -> c.isWhitespace() || c == '-' || c.uppercaseChar() in "0123456789ABCDEF" }.take(42) },
                            label = { Text("Huella segura (32 caracteres)") },
                            supportingText = { Text("Cópiala de la pantalla de la cámara.") },
                            leadingIcon = { Icon(Icons.Default.VerifiedUser, null) },
                            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                            modifier = Modifier.fillMaxWidth())
                    }
                }
                if (cameras.isEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(64.dp).background(GlassBg, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CameraAlt, null, tint = NeonCyan, modifier = Modifier.size(28.dp))
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("Sin cámaras", style = MaterialTheme.typography.titleMedium)
                            Text("Activa Mel en el otro teléfono.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
                items(cameras, key = { it.name }) { camera ->
                    val paired = PairingStore.tokenFor(context, camera.name) != null
                    CameraRow(camera, paired, validPairing || paired) { connect(camera) }
                }
                item {
                    OutlinedButton(onClick = { manual = !manual }, modifier = Modifier.fillMaxWidth(), border = BorderStroke(1.dp, GlassBorder)) {
                        Text("Conectar por IP")
                        Spacer(Modifier.width(6.dp))
                        Icon(if (manual) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            if (manual) "Ocultar acceso manual" else "Mostrar acceso manual")
                    }
                }
                if (manual) item {
                    ManualConnection(validPairing = validPairing, isPaired = { PairingStore.tokenFor(context, it) != null }, onConnect = connect)
                }
            }
        }
    }

    if (help) InstructionsDialog("Guía de control remoto", listOf(
        "Conecta ambos teléfonos a la misma Wi-Fi.",
        "Introduce el PIN y la huella TLS que muestra físicamente la cámara.",
        "Si no aparece, usa su IP y puerto."
    )) { help = false }
}

@Composable
private fun CameraRow(camera: DiscoveredCamera, paired: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Card(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, GlassBorder),
        colors = CardDefaults.cardColors(containerColor = GlassBg, contentColor = TextPrimary,
            disabledContainerColor = GlassBg, disabledContentColor = TextSecondary)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).background(NeonCyan.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Default.CameraAlt, null, tint = NeonCyan, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(camera.name, style = MaterialTheme.typography.titleMedium)
                Text((if (paired) "Vinculada · " else "") + "${camera.ip}:${camera.port}",
                    style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Icon(Icons.Default.KeyboardArrowRight, null, tint = if (enabled) NeonCyan else TextSecondary)
        }
    }
}
