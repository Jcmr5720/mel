package com.jcmr5720.mel.ui.controller.discovery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.jcmr5720.mel.R
import com.jcmr5720.mel.ui.components.*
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
    modifier: Modifier = Modifier,
    discoveryEnabled: Boolean = true
) {
    val context = LocalContext.current
    val network = rememberLocalNetwork()
    val nsd = remember { NsdHelper(context.applicationContext) }
    val cameras = remember { mutableStateListOf<DiscoveredCamera>() }
    var selected by remember { mutableStateOf<DiscoveredCamera?>(null) }
    var searching by remember { mutableStateOf(true) }
    var pin by remember { mutableStateOf("") }
    var fingerprint by remember { mutableStateOf("") }
    val validPairing = pin.matches(Regex("[0-9]{6}")) && CertificatePin.normalize(fingerprint) != null
    var manual by remember { mutableStateOf(false) }
    var retries by remember { mutableIntStateOf(0) }
    var help by remember { mutableStateOf(false) }
    var searchRevision by remember { mutableIntStateOf(0) }

    DisposableEffect(nsd) {
        nsd.onDiscoveryStarted = { searching = true }
        nsd.onServiceResolved = { name, ip, port ->
            cameras.removeAll { it.name == name }
            cameras.add(DiscoveredCamera(name, ip, port))
        }
        nsd.onServiceLost = { name -> cameras.removeAll { it.name == name } }
        nsd.onError = { searching = false }
        onDispose {
            nsd.stopDiscovery()
            nsd.onDiscoveryStarted = null
            nsd.onServiceResolved = null
            nsd.onServiceLost = null
            nsd.onError = null
        }
    }

    LaunchedEffect(nsd, searchRevision, network.wifi, network.address, discoveryEnabled) {
        if (!discoveryEnabled) { searching = false; return@LaunchedEffect }
        searching = true
        nsd.stopDiscovery()
        cameras.clear()
        delay(250)
        nsd.discoverServices()
        while (true) {
            delay(3500)
            searching = false
            delay(5500)
            if (cameras.isEmpty()) {
                searching = true
                nsd.stopDiscovery()
                delay(250)
                nsd.discoverServices()
            }
        }
    }
    LaunchedEffect(cameras.toList(), state) {
        if (!discoveryEnabled || !connection.canAutoReconnect || state == ControllerConnection.ConnectionState.Connecting ||
            (state as? ControllerConnection.ConnectionState.Error)?.retryable == false ||
            retries >= ReconnectPolicy.MAX_AUTOMATIC_ATTEMPTS) return@LaunchedEffect
        val preferred = PairingStore.preferredDevice(context) ?: return@LaunchedEffect
        if (PairingStore.tokenFor(context, preferred) == null) return@LaunchedEffect
        val target = cameras.firstOrNull { it.name == preferred }
            ?: (if (preferred.startsWith("Mel manual (")) PairingStore.endpointFor(context, preferred)?.let { DiscoveredCamera(preferred, it.first, it.second) } else null)
            ?: return@LaunchedEffect
        delay(ReconnectPolicy.nextDelayMillis(retries) ?: return@LaunchedEffect)
        if (!connection.canAutoReconnect) return@LaunchedEffect
        retries++
        selected = target
        connection.connect(target.name, target.ip, target.port)
    }

    LaunchedEffect(state) {
        if (discoveryEnabled && (state as? ControllerConnection.ConnectionState.Error)?.retryable == true &&
            selected?.name?.startsWith("Mel manual (") != true) searchRevision++
    }

    val connect: (DiscoveredCamera) -> Unit = { target ->
        // Retry an established pairing on a manual choice, with the same bounded policy.
        retries = 0
        selected = target
        connection.connect(target.name, target.ip, target.port, pin, fingerprint)
    }

    Column(modifier.fillMaxSize().background(DarkBg).padding(horizontal = 16.dp)) {
        MelHeader("Control remoto", onBack) {
            IconButton(onClick = { help = true }) { Icon(melIcon(R.drawable.mel_icon_info), "Ayuda", tint = TextSecondary) }
            IconButton(onClick = { searchRevision++ }) { Icon(melIcon(R.drawable.mel_icon_refresh), "Buscar nuevamente", tint = NeonCyan) }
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 20.dp)
            ) {
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        MelConnectionStatus(network)
                        HorizontalDivider(Modifier.padding(vertical = 14.dp), color = GlassBorder)
                        Text("Conecta tu cámara", fontWeight = FontWeight.Bold, fontSize = 28.sp, textAlign = TextAlign.Center)
                        Text("Abre Mel en el otro teléfono y selecciona Usar como cámara.",
                            fontSize = 16.sp, color = TextSecondary, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 7.dp, start = 22.dp, end = 22.dp))
                        OpticalArtwork(R.drawable.mel_pairing, Modifier.fillMaxWidth().height(178.dp), .95f)
                    }
                }
                item {
                    val error = state as? ControllerConnection.ConnectionState.Error
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(if (error != null || cameras.isEmpty()) melIcon(R.drawable.mel_icon_warning) else Icons.Default.CheckCircle,
                            null, tint = if (error != null || cameras.isEmpty()) Warning else NeonCyan, modifier = Modifier.padding(top = 3.dp).size(25.dp))
                        Column(Modifier.weight(1f)) {
                            Text(error?.message ?: when {
                                cameras.isNotEmpty() -> "${cameras.size} cámaras disponibles"
                                searching -> "Buscando cámaras…"
                                else -> "No encontramos cámaras"
                            }, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(if (!network.wifi) "Conecta ambos teléfonos a la misma red."
                                else "Comprueba que ambos teléfonos estén en la misma red Wi-Fi.",
                                color = TextSecondary, fontSize = 15.sp)
                        }
                    }
                }
                item {
                    MelPrimaryButton("Buscar cámaras",
                        melIcon(R.drawable.mel_icon_refresh), onClick = { searchRevision++ })
                }
                // Retain fresh PIN + physical certificate verification; a stored token never
                // bypasses the pinned TLS handshake.
                if (manual || cameras.isEmpty() || cameras.any { PairingStore.tokenFor(context, it.name) == null } ||
                    state is ControllerConnection.ConnectionState.Error) {
                    item {
                        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = GlassBorder)
                        Text("PIN de conexión", fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 8.dp))
                        Text("Escribe el código de 6 dígitos del otro teléfono.", color = TextSecondary,
                            fontSize = 14.sp, modifier = Modifier.padding(top = 5.dp, bottom = 12.dp))
                        MelPinInput(pin) { pin = it }
                        if (pin.length == 6) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(fingerprint, { fingerprint = it.filter { c -> c.isWhitespace() || c == '-' || c.uppercaseChar() in "0123456789ABCDEF" }.take(42) },
                                label = { Text("Huella segura TLS") },
                                supportingText = { Text("Comprueba los 32 caracteres en la pantalla de la cámara.") },
                                leadingIcon = { Icon(Icons.Default.VerifiedUser, null) },
                                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                items(cameras, key = { it.name }) { camera ->
                    val paired = PairingStore.tokenFor(context, camera.name) != null
                    CameraRow(camera, paired, validPairing || paired) { connect(camera) }
                }
                item {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = GlassBorder)
                    OutlinedButton(onClick = { manual = !manual }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, GlassBorder)) {
                        Icon(melIcon(R.drawable.mel_icon_manual), null, tint = TextSecondary)
                        Spacer(Modifier.width(12.dp))
                        Text("Conectar por IP", color = TextPrimary, modifier = Modifier.weight(1f))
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
            Icon(melIcon(R.drawable.mel_icon_chevron), null, tint = if (enabled) NeonCyan else TextSecondary)
        }
    }
}
