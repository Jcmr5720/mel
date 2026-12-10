package com.jcmr5720.mel.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.jcmr5720.mel.R
import com.jcmr5720.mel.service.DeviceTelemetry
import com.jcmr5720.mel.ui.components.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.jcmr5720.mel.service.OwnerDeviceHealth
import com.jcmr5720.mel.service.OwnerStorageSampler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jcmr5720.mel.service.CameraService
import com.jcmr5720.mel.theme.*
import com.jcmr5720.mel.ui.components.InstructionsDialog
import com.jcmr5720.mel.ui.components.MelHeader
import com.jcmr5720.mel.ui.components.MelPanel

@Composable
fun CameraModeScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showInstructions by remember { mutableStateOf(false) }
    var confirmRevoke by remember { mutableStateOf(false) }
    var showLocalPreview by remember { mutableStateOf(false) }
    var showPreviewGrid by remember { mutableStateOf(true) }
    var showSensorDetails by remember { mutableStateOf(false) }
    var profile by remember(context) { mutableStateOf(CameraService.readCaptureProfile(context)) }
    var profileError by remember { mutableStateOf(false) }
    val isRunning by CameraService.isRunning.collectAsState()
    val pin by CameraService.pairingCode.collectAsState()
    val fingerprint by CameraService.cameraFingerprint.collectAsState()
    val port by CameraService.serverPort.collectAsState()
    val clientConnected by CameraService.clientConnected.collectAsState()
    val clientIp by CameraService.clientIp.collectAsState()
    val isRecording by CameraService.isRecording.collectAsState()
    val captureFeedback by CameraService.captureFeedback.collectAsState()
    val sensorCapabilities by CameraService.sensorCapabilities.collectAsState()

    val ready by CameraService.cameraReady.collectAsState()
    val serviceError by CameraService.serviceError.collectAsState()
    val network = rememberLocalNetwork()
    var starting by remember { mutableStateOf(false) }
    var stopping by remember { mutableStateOf(false) }
    var permissionError by remember { mutableStateOf(false) }
    val launchService = {
        permissionError = false
        starting = true
        if (runCatching { CameraService.start(context) }.isFailure) {
            starting = false
            permissionError = true
        }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            launchService()
        else permissionError = true
    }
    LaunchedEffect(isRunning, ready, port, serviceError) {
        if (isRunning && ready && port > 0 || serviceError != null) starting = false
        if (!isRunning) {
            stopping = false
            showLocalPreview = false
            showSensorDetails = false
        }
    }
    LaunchedEffect(starting) {
        if (starting) { delay(15000); starting = false }
    }
    val ownerLifecycle = LocalLifecycleOwner.current.lifecycle
    val telemetry by produceState<OwnerDeviceHealth?>(null, isRunning, ownerLifecycle, context, isRecording) {
        value = null
        if (isRunning) ownerLifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val storageSampler = OwnerStorageSampler()
            try {
                while (true) {
                    value = withContext(Dispatchers.IO) {
                        runCatching { DeviceTelemetry.readOwnerHealth(context, storageSampler, isRecording) }.getOrNull()
                    }
                    delay(5000)
                }
            } finally {
                value = null
            }
        }
    }

    Column(modifier.fillMaxSize().background(DarkBg).padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
        MelHeader("Cámara", onBackClick) {
            IconButton(onClick = { showInstructions = true }) {
                Icon(melIcon(R.drawable.mel_icon_info), contentDescription = "Ayuda", tint = TextSecondary)
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val active = isRunning && ready && port > 0
            val label = when {
                stopping -> "Desactivando…"
                serviceError != null -> "Cámara no disponible"
                permissionError -> "Permiso requerido"
                starting || isRunning && !active -> "Preparando sensor…"
                isRecording -> "Grabando"
                clientConnected -> "Controlador conectado"
                active -> "Cámara activa"
                else -> "Apagada"
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                OpticalArtwork(if (isRunning) R.drawable.mel_lens_on else R.drawable.mel_lens_off,
                    Modifier.fillMaxWidth().height(if (isRunning) 170.dp else 280.dp), .65f)
                StatusPill(label, Icons.Default.FiberManualRecord,
                    if (isRecording || serviceError != null || permissionError) SignalRed else if (active) NeonCyan else TextSecondary)
                Spacer(Modifier.height(14.dp))
                Text(when {
                    serviceError != null -> "Cámara interrumpida"
                    active -> "Tu cámara está activa"
                    starting || isRunning -> "Preparando cámara"
                    else -> "Cámara apagada"
                }, color = TextPrimary,
                    fontSize = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(if (isRunning) "Comparte el PIN y la huella con tu controlador."
                    else "Activa la cámara para controlarla desde otro teléfono.",
                    color = TextSecondary, fontSize = 17.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 10.dp, start = 10.dp, end = 10.dp))
                if (permissionError) Text("Permite el acceso a la cámara en los ajustes de Android.", color = SignalRed)
                if (serviceError != null) Text(serviceError.orEmpty(), color = SignalRed)
            }

            if (!isRunning) {
                MelPanel {
                    OwnerCaptureProfilePicker(profile, enabled = !starting && !stopping) { selected ->
                        profileError = !CameraService.setCaptureProfile(context, selected)
                        if (!profileError) profile = selected
                    }
                    if (profileError) Text("Desactiva la cámara antes de cambiar el perfil.", color = SignalRed)
                    OwnerCodecPanel(enabled = !starting && !stopping)
                }
            }
            if (isRunning) {
                if (ready && !stopping) {
                    MelPanel {
                        Text("Captura local", color = TextPrimary,
                            style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        Text("Usa la misma sesión sin salir de MEL.", color = TextSecondary,
                            style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = { showLocalPreview = !showLocalPreview },
                            modifier = Modifier.fillMaxWidth()) {
                            Text(if (showLocalPreview) "Cerrar visor local" else "Abrir visor local")
                        }
                        if (showLocalPreview) {
                            Spacer(Modifier.height(8.dp))
                            OwnerLocalPreview(grid = showPreviewGrid)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Cuadrícula", color = TextSecondary, modifier = Modifier.weight(1f))
                                Switch(checked = showPreviewGrid, onCheckedChange = { showPreviewGrid = it },
                                    modifier = Modifier.semantics { contentDescription = "Cuadrícula del visor" })
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { CameraService.takeLocalPhoto() },
                                enabled = !isRecording,
                                modifier = Modifier.weight(1f)
                            ) { Text("Foto") }
                            Button(
                                onClick = { CameraService.toggleLocalRecording() },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = SignalRed)
                            ) { Text(if (isRecording) "Detener" else "Video", color = Color.White) }
                        }
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { showSensorDetails = !showSensorDetails },
                            modifier = Modifier.fillMaxWidth()) {
                            Text(if (showSensorDetails) "Ocultar capacidades del lente" else "Capacidades del lente")
                        }
                        if (showSensorDetails) OwnerSensorDiagnostics(sensorCapabilities)
                        if (!clientConnected && !isRecording && showLocalPreview) {
                            Spacer(Modifier.height(12.dp))
                            OwnerOpticsPanel()
                        }
                        captureFeedback?.let { message ->
                            Spacer(Modifier.height(8.dp))
                            Text(message, color = TextSecondary,
                                style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                MelPanel {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                        Text("PIN de acceso", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(pin, color = NeonCyan, fontSize = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Huella de cámara · TLS", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Text(if (fingerprint.isBlank()) "Preparando conexión segura…" else fingerprint.chunked(4).joinToString(" "),
                        style = MaterialTheme.typography.bodyMedium, color = NeonCyan, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        modifier = Modifier.fillMaxWidth())
                    HorizontalDivider(Modifier.padding(vertical = 14.dp), color = GlassBorder)
                    InfoRow("IP", network.address ?: getIPAddress(true))
                    Spacer(Modifier.height(8.dp))
                    InfoRow("Puerto", if (port > 0) port.toString() else "—")
                    if (clientConnected && clientIp != null) {
                        Spacer(Modifier.height(8.dp))
                        InfoRow("Controlador", clientIp!!)
                    }
                    Spacer(Modifier.height(8.dp))
                    InfoRow("Grabación", if (isRecording) "Grabando" else "Inactiva",
                        if (isRecording) SignalRed else TextSecondary)
                }
                MelPanel {
                    OwnerHealthPanel(telemetry)
                }
                TextButton(onClick = { confirmRevoke = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Desvincular dispositivos")
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(melIcon(R.drawable.mel_icon_wifi), contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                    Text("Usa la misma red Wi-Fi en ambos teléfonos.", color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        MelPrimaryButton(
            label = if (isRunning) "Desactivar cámara" else if (starting) "Iniciando…" else "Activar cámara",
            icon = melIcon(R.drawable.mel_icon_power),
            modifier = Modifier.heightIn(min = 58.dp),
            enabled = !stopping && (isRunning || !starting),
            accent = if (isRunning) SignalRed else NeonCyan,
            onClick = {
                if (isRunning) { starting = false; stopping = true; showLocalPreview = false; CameraService.stop(context) }
                else {
                    val missing = buildList {
                        add(Manifest.permission.CAMERA)
                        add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                    }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
                    if (missing.isEmpty()) launchService() else permissions.launch(missing.toTypedArray())
                }
            })
        Text("La cámara solo se activa cuando tú lo decides.", color = TextSecondary,
            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
    }

    if (confirmRevoke) {
        AlertDialog(
            onDismissRequest = { confirmRevoke = false },
            title = { Text("Desvincular dispositivos") },
            text = { Text("Se cerrará la conexión actual. Todos los controladores necesitarán un PIN nuevo.") },
            confirmButton = {
                TextButton(onClick = {
                    CameraService.forgetAllControllers(context)
                    confirmRevoke = false
                }) { Text("Desvincular", color = SignalRed) }
            },
            dismissButton = { TextButton(onClick = { confirmRevoke = false }) { Text("Cancelar") } }
        )
    }

    if (showInstructions) {
        InstructionsDialog(
            title = "Conectar dos teléfonos",
            instructions = listOf(
                "Conecta ambos a la misma red Wi-Fi.",
                "Activa la cámara en este teléfono.",
                "En el otro, abre Control remoto e introduce el PIN y la huella que muestra esta pantalla.",
                "Si no aparece, conecta con la IP y el puerto."
            ),
            onDismiss = { showInstructions = false }
        )
    }
}

@Composable
fun InfoRow(label: String, value: String, valueColor: Color = TextPrimary) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 300.dp || fontScale >= 1.3f) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                Text(value, color = valueColor, style = MaterialTheme.typography.titleMedium)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = TextSecondary, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f))
                Text(value, color = valueColor, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            }
        }
    }
}

// Utility to get network IP address offline
fun getIPAddress(useIPv4: Boolean): String {
  try {
    val interfaces = java.net.NetworkInterface.getNetworkInterfaces()
    while (interfaces.hasMoreElements()) {
      val intf = interfaces.nextElement()
      val addrs = intf.inetAddresses
      while (addrs.hasMoreElements()) {
        val addr = addrs.nextElement()
        if (!addr.isLoopbackAddress) {
          val sAddr = addr.hostAddress ?: continue
          val isIPv4 = sAddr.indexOf(':') < 0
          if (useIPv4) {
            if (isIPv4) return sAddr
          } else {
            if (!isIPv4) {
              val delim = sAddr.indexOf('%') // drop ip6 zone suffix
              return if (delim < 0) sAddr.uppercase() else sAddr.substring(0, delim).uppercase()
            }
          }
        }
      }
    }
  } catch (ex: java.lang.Exception) {
    ex.printStackTrace()
  }
  return "Sin conexión"
}
