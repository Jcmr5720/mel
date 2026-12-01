package com.jcmr5720.mel.ui.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
    val isRunning by CameraService.isRunning.collectAsState()
    val pin by CameraService.pairingCode.collectAsState()
    val fingerprint by CameraService.cameraFingerprint.collectAsState()
    val port by CameraService.serverPort.collectAsState()
    val clientConnected by CameraService.clientConnected.collectAsState()
    val clientIp by CameraService.clientIp.collectAsState()
    val isRecording by CameraService.isRecording.collectAsState()

    Column(modifier.fillMaxSize().background(DarkBg).padding(horizontal = 16.dp)) {
        MelHeader("Cámara", onBackClick) {
            IconButton(onClick = { showInstructions = true }) {
                Icon(Icons.Default.Info, contentDescription = "Ayuda", tint = TextSecondary)
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            MelPanel {
                val accent = if (isRunning) NeonCyan else TextSecondary
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier.size(60.dp).background(accent.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PowerSettingsNew, contentDescription = null, tint = accent,
                            modifier = Modifier.size(28.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(if (isRunning) "Activa" else "Apagada", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        if (isRunning) {
                            Text(if (clientConnected) "Control conectado" else "En espera",
                                style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }
                    if (isRecording) {
                        Icon(Icons.Default.FiberManualRecord, contentDescription = "Grabando", tint = SignalRed)
                    }
                }

            }

            if (isRunning) {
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
                        style = MaterialTheme.typography.bodyMedium, color = NeonCyan, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                    HorizontalDivider(Modifier.padding(vertical = 14.dp), color = GlassBorder)
                    InfoRow("IP", getIPAddress(true))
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
                TextButton(onClick = { confirmRevoke = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Desvincular dispositivos")
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Wifi, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                    Text("Usa la misma red Wi-Fi en ambos teléfonos.", color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        Button(
            onClick = {
                if (isRunning) CameraService.stop(context)
                else CameraService.start(context)
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isRunning) SignalRed else NeonCyan,
                contentColor = DarkBg
            )
        ) {
            Icon(Icons.Default.PowerSettingsNew, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (isRunning) "Desconectar cámara" else "Activar cámara", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(12.dp))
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, color = valueColor, style = MaterialTheme.typography.titleMedium)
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
