package com.jcmr5720.mel.ui.controller

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CropRotate
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwitchCamera
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jcmr5720.mel.net.ControllerConnection
import com.jcmr5720.mel.net.NsdHelper
import com.jcmr5720.mel.net.PairingStore
import com.jcmr5720.mel.net.ReconnectPolicy
import com.jcmr5720.mel.ui.components.InstructionsDialog
import com.jcmr5720.mel.ui.components.MelHeader
import com.jcmr5720.mel.theme.SignalRed
import com.jcmr5720.mel.theme.DarkBg
import com.jcmr5720.mel.theme.GlassBg
import com.jcmr5720.mel.theme.GlassBorder
import com.jcmr5720.mel.theme.NeonCyan
import com.jcmr5720.mel.theme.NeonPurple
import com.jcmr5720.mel.theme.TextPrimary
import com.jcmr5720.mel.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class CaptureMode { PHOTO, VIDEO }

private data class DiscoveredServer(val name: String, val ip: String, val port: Int)

@Composable
fun ControllerModeScreen(
  controllerConnection: ControllerConnection,
  onGalleryClick: () -> Unit,
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val haptic = LocalHapticFeedback.current
  val coroutineScope = rememberCoroutineScope()
  val shutterFlashAlpha = remember { Animatable(0f) }

  // Intercept back button to disconnect socket when leaving
  BackHandler {
    controllerConnection.disconnect()
    onBackClick()
  }

  // 1. Connection states
  val connectionState by controllerConnection.connectionStatus.collectAsState()
  val viewfinderBitmap by controllerConnection.viewfinderState.collectAsState()
  val cameraStatus by controllerConnection.cameraStatus.collectAsState()
  val availableCameras by controllerConnection.availableCameras.collectAsState()
  val activeCameraIndex by controllerConnection.activeCameraIndex.collectAsState()
  val zoomLimits by controllerConnection.zoomLimits.collectAsState()
  val currentZoom by controllerConnection.currentZoom.collectAsState()
  val batteryLevel by controllerConnection.batteryLevel.collectAsState()
  val isCharging by controllerConnection.isCharging.collectAsState()
  val diskSpace by controllerConnection.diskSpace.collectAsState()
  val isTorchOn by controllerConnection.isTorchOn.collectAsState()
  val zoomPresets by controllerConnection.zoomPresets.collectAsState()
  val cameraRotation by controllerConnection.cameraRotation.collectAsState()
  val exposureRange by controllerConnection.exposureRange.collectAsState()
  val exposureValue by controllerConnection.exposureValue.collectAsState()
  val timerRemaining by controllerConnection.timerRemaining.collectAsState()

  var showInstructions by remember { mutableStateOf(false) }
  var captureMode by remember { mutableStateOf(CaptureMode.PHOTO) }
  var pairingPin by remember { mutableStateOf("") }
  var draggedZoom by remember { mutableStateOf<Float?>(null) }
  var autoRetryCount by remember { mutableStateOf(0) }
  var manualMode by remember { mutableStateOf(false) }
  var manualIp by remember { mutableStateOf("") }
  var manualPort by remember { mutableStateOf("") }
  var photoDelay by remember { mutableStateOf(0) }
  var showExposure by remember { mutableStateOf(false) }
  var showZoom by remember { mutableStateOf(false) }
  var draggingExposure by remember { mutableStateOf<Float?>(null) }

  // Trigger instructions dialog when successfully connected
  LaunchedEffect(connectionState) {
    if (connectionState is ControllerConnection.ConnectionState.Connected) {
      pairingPin = ""
      autoRetryCount = 0
    }
  }

  // 2. Discover available Camera Servers via mDNS and let the user pick one,
  // rather than auto-connecting to whichever server answers first — with more
  // than one server/controller active on the network, that could pair the wrong pair.
  var discoveryMessage by remember { mutableStateOf("Buscando cámaras…") }
  val discoveredServers = remember { mutableStateListOf<DiscoveredServer>() }
  var selectedServer by remember { mutableStateOf<DiscoveredServer?>(null) }
  val nsdHelper = remember { NsdHelper(context) }

  DisposableEffect(Unit) {
    controllerConnection.enableAutoReconnect()
    nsdHelper.onDiscoveryStarted = {
      discoveryMessage = "Buscando cámaras…"
    }
    nsdHelper.onServiceResolved = { name, ip, port ->
      discoveredServers.removeAll { it.name == name }
      discoveredServers.add(DiscoveredServer(name, ip, port))
    }
    nsdHelper.onServiceLost = { name ->
      discoveredServers.removeAll { it.name == name }
    }
    nsdHelper.onError = { error ->
      discoveryMessage = "$error. Revisa el Wi-Fi."
    }

    onDispose {
      nsdHelper.stopDiscovery()
    }
  }

  // Pulsing animation for the recording dot / shutter
  val infiniteTransition = rememberInfiniteTransition(label = "pulse")
  val alphaPulse by infiniteTransition.animateFloat(
    initialValue = 0.2f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(800, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "recPulse"
  )

  // Map incoming string status events
  val isRecording = cameraStatus.startsWith("RECORD_STARTED") || cameraStatus.startsWith("STATUS:RECORD_STARTED")

  // Confirm recording actually starting/stopping on the server with a haptic tick,
  // since that can lag slightly behind the tap that triggered it. Skip the very
  // first composition so simply opening/connecting the screen doesn't buzz.
  val isFirstRecordingCheck = remember { mutableStateOf(true) }
  LaunchedEffect(isRecording) {
    // Keep the local mode toggle truthful to the server's actual recording state —
    // otherwise reconnecting (or a slow round-trip right after tapping the shutter)
    // can leave captureMode stuck on PHOTO while the server is really recording,
    // causing the next shutter tap to send TAKE_PHOTO instead of STOP_RECORDING.
    if (isRecording) {
      captureMode = CaptureMode.VIDEO
    }
    if (isFirstRecordingCheck.value) {
      isFirstRecordingCheck.value = false
    } else {
      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
  }

  // A genuinely transient toast: shows briefly on a new status, then clears itself,
  // instead of persisting indefinitely until some other status happens to arrive.
  var transientStatus by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(cameraStatus) {
    val text = when {
      isRecording -> null // already shown via the REC badge, no need for a duplicate chip
      cameraStatus.startsWith("RECORD_FINISHED") -> "Video guardado"
      cameraStatus.startsWith("PHOTO_SUCCESS") -> "Foto guardada"
      cameraStatus.startsWith("PHOTO_ERROR") -> "Error al tomar la foto"
      cameraStatus.startsWith("RECORD_ERROR") -> "Error al grabar"
      else -> null
    }
    transientStatus = text
    if (text != null) {
      delay(2500)
      transientStatus = null
    }
  }

  val isConnected = connectionState is ControllerConnection.ConnectionState.Connected

  // Hasta cuatro reintentos con espera progresiva y respeto a desconexiones manuales.
  LaunchedEffect(discoveredServers.toList(), connectionState) {
    val failed = connectionState as? ControllerConnection.ConnectionState.Error
    if (!controllerConnection.canAutoReconnect ||
        connectionState is ControllerConnection.ConnectionState.Connected ||
        connectionState is ControllerConnection.ConnectionState.Connecting ||
        (failed != null && !failed.retryable)) return@LaunchedEffect

    val preferred = PairingStore.preferredDevice(context)
    val token = preferred?.let { PairingStore.tokenFor(context, it) }
    if (preferred != null && token != null && autoRetryCount < ReconnectPolicy.MAX_AUTOMATIC_ATTEMPTS) {
      val found = discoveredServers.firstOrNull { it.name == preferred }
      val endpoint = PairingStore.endpointFor(context, preferred)
      val target = found ?: endpoint?.let { DiscoveredServer(preferred, it.first, it.second) }
      if (target != null) {
        delay(ReconnectPolicy.nextDelayMillis(autoRetryCount) ?: return@LaunchedEffect)
        if (!controllerConnection.canAutoReconnect) return@LaunchedEffect
        autoRetryCount++
        selectedServer = target
        controllerConnection.connect(target.name, target.ip, target.port)
      }
    }
  }
  val (minZoom, maxZoom) = zoomLimits

  // Only scan while not connected: stop once paired, and resume automatically
  // if the connection later drops so the picker repopulates for a fresh choice.
  LaunchedEffect(isConnected) {
    if (isConnected) {
      nsdHelper.stopDiscovery()
    } else {
      discoveredServers.clear()
      nsdHelper.discoverServices()
      // Algunos routers tardan en anunciar mDNS. Reintentar solo si no hay
      // resultados, sin obligar al usuario a pulsar actualizar continuamente.
      while (true) {
        delay(9000)
        if (discoveredServers.isEmpty()) {
          discoveryMessage = "Buscando de nuevo…"
          nsdHelper.stopDiscovery()
          delay(250)
          nsdHelper.discoverServices()
        }
      }
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(DarkBg)
  ) {
    // Background layer: live feed fit to the screen at its true aspect ratio
    // (letterboxed, not cropped/stretched), or a centered placeholder while scanning/connecting
    if (isConnected && viewfinderBitmap != null) {
      val bitmap = viewfinderBitmap!!
      BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val bitmapAspect = bitmap.width.toFloat() / bitmap.height.toFloat()
        // Prefer filling the width (letterboxed top/bottom) as usual, but if that
        // would make the image taller than the viewport — e.g. a rotated frame whose
        // width/height swapped into a very tall ratio — fit by height instead
        // (pillarboxed) so the feed never overflows off-screen.
        val fitsByWidth = maxWidth / bitmapAspect <= maxHeight
        Image(
          bitmap = bitmap.asImageBitmap(),
          contentDescription = "Vista previa en directo",
          contentScale = ContentScale.Fit,
          modifier = (if (fitsByWidth) {
            Modifier.fillMaxWidth().aspectRatio(bitmapAspect)
          } else {
            Modifier.fillMaxHeight().aspectRatio(bitmapAspect)
          }).pointerInput(isConnected, cameraRotation) {
            detectTapGestures { tap ->
              val x = (tap.x / size.width.toFloat()).coerceIn(0f, 1f)
              val y = (tap.y / size.height.toFloat()).coerceIn(0f, 1f)
              controllerConnection.focusAt(x, y)
              haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
          }
        )
      }
    } else if (isConnected) {
      // A paired camera may need a moment to deliver the first frame.
      // Never show the device picker over an already-connected session.
      Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = NeonCyan, modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
        Spacer(Modifier.height(12.dp))
        Text("Cargando imagen…", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
      }
    } else if (connectionState is ControllerConnection.ConnectionState.Connecting) {
      Column(
        Modifier.align(Alignment.Center).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        CircularProgressIndicator(color = NeonCyan, strokeWidth = 3.dp, modifier = Modifier.size(42.dp))
        Text("Conectando…", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        selectedServer?.let { Text(it.name, style = MaterialTheme.typography.bodyMedium, color = TextSecondary) }
        TextButton(onClick = {
          controllerConnection.disconnect()
          selectedServer = null
        }) { Text("Cancelar") }
      }
      IconButton(
        onClick = { controllerConnection.disconnect(); onBackClick() },
        modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
      ) { Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = TextPrimary) }
    } else {
      // One scrolling column keeps the PIN and manual form reachable with the keyboard up.
      Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        MelHeader("Control remoto", onBack = {
          controllerConnection.disconnect()
          onBackClick()
        }) {
          IconButton(onClick = { showInstructions = true }) {
            Icon(Icons.Default.Info, contentDescription = "Ayuda", tint = TextSecondary)
          }
          IconButton(onClick = {
            discoveredServers.clear()
            nsdHelper.discoverServices()
          }) { Icon(Icons.Default.Refresh, contentDescription = "Buscar nuevamente", tint = NeonCyan) }
        }
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp)
        ) {
          item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Default.Wifi, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
              Text(
                if (connectionState is ControllerConnection.ConnectionState.Error)
                  (connectionState as ControllerConnection.ConnectionState.Error).message
                else if (discoveredServers.isNotEmpty()) "${discoveredServers.size} disponibles" else discoveryMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = if (connectionState is ControllerConnection.ConnectionState.Error) SignalRed else TextSecondary
              )
            }
          }
          if (manualMode || discoveredServers.isEmpty() ||
              discoveredServers.any { PairingStore.tokenFor(context, it.name) == null }) {
            item {
              OutlinedTextField(
                value = pairingPin,
                onValueChange = { pairingPin = it.filter { c -> c.isDigit() }.take(6) },
                label = { Text("PIN de 6 dígitos") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
              )
            }
          }
          if (discoveredServers.isEmpty()) {
            item {
              Column(
                Modifier.fillMaxWidth().padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
              ) {
                Box(
                  Modifier.size(64.dp).background(GlassBg, CircleShape),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(Icons.Default.CameraAlt, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text("Sin cámaras", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text("Activa Mel en el otro teléfono.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
              }
            }
          } else {
            items(discoveredServers, key = { it.name }) { server ->
              val paired = PairingStore.tokenFor(context, server.name) != null
              val canConnect = pairingPin.length == 6 || paired
              Card(
                onClick = {
                  autoRetryCount = ReconnectPolicy.MAX_AUTOMATIC_ATTEMPTS
                  selectedServer = server
                  controllerConnection.connect(server.name, server.ip, server.port, pairingPin)
                },
                enabled = canConnect,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = GlassBg, contentColor = TextPrimary,
                    disabledContainerColor = GlassBg, disabledContentColor = TextSecondary),
                border = BorderStroke(1.dp, GlassBorder)
              ) {
                Row(
                  Modifier.fillMaxWidth().padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                  Box(Modifier.size(44.dp).background(NeonCyan.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(22.dp))
                  }
                  Column(Modifier.weight(1f)) {
                    Text(server.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                      if (paired) "Vinculada · ${server.ip}:${server.port}"
                      else "${server.ip}:${server.port}",
                      style = MaterialTheme.typography.bodySmall, color = TextSecondary
                    )
                  }
                  Icon(Icons.Default.KeyboardArrowRight, contentDescription = null,
                    tint = if (canConnect) NeonCyan else TextSecondary)
                }
              }
            }
          }
          item {
            OutlinedButton(
              onClick = { manualMode = !manualMode },
              modifier = Modifier.fillMaxWidth(),
              border = BorderStroke(1.dp, GlassBorder)
            ) {
              Text("Conectar por IP")
              Spacer(Modifier.width(6.dp))
              Icon(if (manualMode) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (manualMode) "Ocultar acceso manual" else "Mostrar acceso manual")
            }
          }
          if (manualMode) {
            item {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                  value = manualIp,
                  onValueChange = { manualIp = it.filter { c -> c.isDigit() || c == '.' }.take(15) },
                  label = { Text("IP") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                  modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                  value = manualPort,
                  onValueChange = { manualPort = it.filter(Char::isDigit).take(5) },
                  label = { Text("Puerto") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.width(100.dp)
                )
              }
              val validIp = manualIp.split(".").let { parts ->
                parts.size == 4 && parts.all { part ->
                  part.toIntOrNull()?.let { it in 0..255 } == true
                }
              }
              val portNumber = manualPort.toIntOrNull()
              val manualName = "Mel manual ($manualIp)"
              val canConnect = validIp && portNumber != null && portNumber in 1..65535 &&
                  (pairingPin.length == 6 || PairingStore.tokenFor(context, manualName) != null)
              Button(
                enabled = canConnect,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                onClick = {
                  val target = DiscoveredServer(manualName, manualIp, portNumber!!)
                  autoRetryCount = ReconnectPolicy.MAX_AUTOMATIC_ATTEMPTS
                  selectedServer = target
                  controllerConnection.connect(target.name, target.ip, target.port, pairingPin)
                }
              ) { Text("Conectar") }
              }
            }
          }
        }
      }
    }

    if (isConnected) {
    // Top scrim for toolbar legibility over the feed. Remembered since this composable
    // recomposes on every new viewfinder frame (~150-300ms) and these gradients never change.
    val topScrimBrush = remember { Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)) }
    val bottomScrimBrush = remember { Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))) }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(140.dp)
        .align(Alignment.TopStart)
        .background(topScrimBrush)
    )

    // Bottom scrim for control legibility over the feed
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .fillMaxHeight(0.42f)
        .align(Alignment.BottomStart)
        .background(bottomScrimBrush)
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 16.dp)
    ) {
      // Toolbar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        IconButton(onClick = {
          controllerConnection.disconnect()
          onBackClick()
        }) {
          Icon(
            imageVector = Icons.Default.ArrowBack,
            contentDescription = "Volver",
            tint = TextPrimary
          )
        }

        if (isConnected) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            TelemetryChip(
              icon = Icons.Default.Storage,
              text = diskSpace.replace(" free", ""),
              visible = diskSpace.isNotEmpty()
            )
            TelemetryChip(
              icon = if (isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
              text = "$batteryLevel%",
              tint = if (batteryLevel < 20) SignalRed else Color(0xFF00C853)
            )
          }
        }
      }

      // REC indicator + transient status chip, just under the toolbar
      if (isConnected) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          if (isRecording) {
            Row(
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = Icons.Default.FiberManualRecord,
                contentDescription = "Grabando",
                tint = SignalRed,
                modifier = Modifier
                  .size(12.dp)
                  .alpha(alphaPulse)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(text = "REC", color = SignalRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
          } else {
            Spacer(modifier = Modifier.width(1.dp))
          }

          AnimatedVisibility(visible = transientStatus != null || timerRemaining > 0, enter = fadeIn(), exit = fadeOut()) {
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
              Text(text = if (timerRemaining > 0) "${timerRemaining}s" else transientStatus ?: "", color = NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      Spacer(modifier = Modifier.weight(1f))

      // Bottom controls, floating over the feed
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .background(DarkBg.copy(alpha = 0.9f), RoundedCornerShape(24.dp))
          .border(1.dp, GlassBorder, RoundedCornerShape(24.dp))
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        if (isConnected) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (!isRecording && captureMode == CaptureMode.PHOTO) {
                Box(
                  modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    .background(GlassBg)
                    .semantics { contentDescription = "Temporizador: $photoDelay segundos" }
                    .clickable(role = Role.Button) {
                      photoDelay = when (photoDelay) { 0 -> 3; 3 -> 5; 5 -> 10; else -> 0 }
                    }.heightIn(min = 48.dp).padding(horizontal = 8.dp),
                  contentAlignment = Alignment.Center
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(16.dp),
                      tint = if (photoDelay == 0) TextSecondary else NeonCyan)
                    Text("${photoDelay}s", color = if (photoDelay == 0) TextSecondary else NeonCyan, fontSize = 12.sp)
                  }
                }
              }
              if (exposureRange.first < exposureRange.second) {
                Spacer(Modifier.width(7.dp))
                Box(
                  modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    .background(GlassBg)
                    .semantics { contentDescription = "Exposición $exposureValue" }
                    .clickable(role = Role.Button) { showExposure = !showExposure; showZoom = false }
                    .heightIn(min = 48.dp).padding(horizontal = 8.dp),
                  contentAlignment = Alignment.Center
                ) {
                  Text("EV ${if (exposureValue > 0) "+" else ""}$exposureValue",
                    color = NeonCyan, fontSize = 12.sp)
                }
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
            OverlayIconButton(
              icon = Icons.Default.CropRotate,
              contentDescription = "Girar imagen",
              tint = NeonCyan,
              onClick = { controllerConnection.setRotation((cameraRotation + 90) % 360) }
            )
            Spacer(modifier = Modifier.width(8.dp))
            OverlayIconButton(
              icon = if (isTorchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
              contentDescription = "Activar o desactivar flash",
              tint = if (isTorchOn) NeonCyan else TextSecondary,
              onClick = { controllerConnection.sendCommand("TOGGLE_TORCH") }
            )
            }
          }
          if (showExposure && exposureRange.first < exposureRange.second) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Slider(
                value = (draggingExposure ?: exposureValue.toFloat()).coerceIn(
                  exposureRange.first.toFloat(), exposureRange.second.toFloat()
                ),
                onValueChange = { draggingExposure = it },
                onValueChangeFinished = {
                  draggingExposure?.let { controllerConnection.setExposure(it.toInt()) }
                  draggingExposure = null
                },
                valueRange = exposureRange.first.toFloat()..exposureRange.second.toFloat(),
                colors = SliderDefaults.colors(activeTrackColor = NeonCyan, thumbColor = NeonCyan),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Exposición" }
              )
            }
          }
          if (maxZoom > minZoom) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(
                  Modifier.clip(RoundedCornerShape(10.dp)).background(GlassBg)
                    .semantics { contentDescription = "Ajustar zoom" }
                    .clickable(role = Role.Button) { showZoom = !showZoom; showExposure = false }
                    .heightIn(min = 48.dp).padding(horizontal = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Icon(Icons.Default.ZoomIn, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                  Text(String.format("%.1fx", currentZoom), color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                  Icon(if (showZoom) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                }
                Row(
                  modifier = Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()).padding(start = 8.dp),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  zoomPresets.forEach { preset ->
                    if (preset in minZoom..maxZoom) {
                      // Hardware-reported zoom ratios rarely land bit-exact on a
                      // requested preset value, so compare with a small tolerance
                      // instead of exact Float equality.
                      val isSelected = kotlin.math.abs(currentZoom - preset) < 0.05f
                      Box(
                        modifier = Modifier
                          .clip(RoundedCornerShape(8.dp))
                          .background(if (isSelected) NeonCyan else Color.Black.copy(alpha = 0.4f))
                          .border(1.dp, if (isSelected) NeonCyan else GlassBorder, RoundedCornerShape(8.dp))
                          .semantics { selected = isSelected }
                          .clickable(role = Role.Button) { draggedZoom = null; controllerConnection.setZoom(preset, immediate = true) }
                          .heightIn(min = 44.dp).padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                      ) {
                        Text(
                          text = "${preset}x",
                          color = if (isSelected) Color.Black else TextPrimary,
                          fontSize = 11.sp,
                          fontWeight = FontWeight.Bold
                        )
                      }
                    }
                  }
                }
              }

              if (showZoom) Slider(
                value = (draggedZoom ?: currentZoom).coerceIn(minZoom, maxZoom),
                onValueChange = { valZoom ->
                  draggedZoom = valZoom
                  controllerConnection.setZoom(valZoom)
                },
                onValueChangeFinished = {
                  controllerConnection.setZoom(draggedZoom ?: currentZoom, immediate = true)
                  draggedZoom = null
                },
                valueRange = minZoom..maxZoom,
                colors = SliderDefaults.colors(
                  activeTrackColor = NeonCyan,
                  thumbColor = NeonCyan,
                  inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                ),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Nivel de zoom" }
              )
            }
          }

          ModeSwitch(
            mode = captureMode,
            enabled = !isRecording && timerRemaining == 0,
            onModeChange = { captureMode = it },
            modifier = Modifier.align(Alignment.CenterHorizontally)
          )
        }

        // Shutter row: gallery entry / shutter / lens switch
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Box(modifier = Modifier.width(64.dp), contentAlignment = Alignment.Center) {
            Box(
              modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(GlassBg)
                .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                .clickable(enabled = isConnected, role = Role.Button) {
                  controllerConnection.sendCommand("PAUSE_STREAM")
                  onGalleryClick()
                },
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Default.PhotoLibrary,
                contentDescription = "Galería",
                tint = if (isConnected) TextPrimary else TextSecondary,
                modifier = Modifier.size(22.dp)
              )
            }
          }

          Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            ShutterButton(
              mode = captureMode,
              isRecording = isRecording,
              enabled = isConnected,
              pulseAlpha = alphaPulse,
              onClick = {
                // isRecording (the server's confirmed state) always takes priority over
                // the locally-selected mode: a recording in progress must always be
                // stoppable, and must never be able to trigger TAKE_PHOTO underneath it,
                // even if captureMode hasn't caught up yet (e.g. right after tapping
                // "start" but before the server's confirmation round-trips back).
                when {
                  isRecording -> controllerConnection.sendCommand("STOP_RECORDING")
                  captureMode == CaptureMode.PHOTO -> {
                    if (timerRemaining > 0) {
                      controllerConnection.sendCommand("CANCEL_TIMER")
                    } else {
                      controllerConnection.takePhoto(photoDelay)
                      if (photoDelay == 0) coroutineScope.launch {
                        shutterFlashAlpha.snapTo(0.85f)
                        shutterFlashAlpha.animateTo(0f, tween(220))
                      }
                    }
                  }
                  captureMode == CaptureMode.VIDEO -> controllerConnection.sendCommand("START_RECORDING")
                }
              }
            )
          }

          Box(modifier = Modifier.width(64.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              val canSwitchLens = isConnected && availableCameras.size > 1
              Box(
                modifier = Modifier
                  .size(48.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(GlassBg)
                  .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                  .clickable(enabled = canSwitchLens, role = Role.Button) {
                    val nextIndex = (activeCameraIndex + 1) % availableCameras.size
                    controllerConnection.sendCommand("SET_CAMERA:$nextIndex")
                  },
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = Icons.Default.SwitchCamera,
                  contentDescription = "Cambiar cámara",
                  tint = if (canSwitchLens) TextPrimary else TextSecondary,
                  modifier = Modifier.size(22.dp)
                )
              }
              if (isConnected) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = availableCameras.getOrNull(activeCameraIndex)?.substringBefore(" ") ?: "Lente",
                  color = TextSecondary,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }
      }
    }

    }

    // Shutter flash: a brief white flash simulating the physical shutter firing,
    // shown immediately on tap rather than waiting on the server's PHOTO_SUCCESS reply.
    if (shutterFlashAlpha.value > 0f) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.White.copy(alpha = shutterFlashAlpha.value))
      )
    }
  }

  if (showInstructions) {
    InstructionsDialog(
      title = "Guía de control remoto",
      instructions = listOf(
        "Usa la misma red Wi-Fi y enciende Mel en el otro teléfono.",
        "Introduce el PIN de la cámara y selecciónala.",
        "Si no aparece, conecta por IP y puerto.",
        "En el visor: toca para enfocar, cambia de lente o ajusta el zoom."
      ),
      onDismiss = { showInstructions = false }
    )
  }
}

@Composable
private fun OverlayIconButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  tint: Color,
  onClick: () -> Unit
) {
  Box(
    modifier = Modifier
      .size(48.dp)
      .clip(CircleShape)
      .background(GlassBg)
      .border(1.dp, GlassBorder, CircleShape)
      .clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center
  ) {
    Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(20.dp))
  }
}

@Composable
private fun TelemetryChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  text: String,
  tint: Color = NeonCyan,
  visible: Boolean = true
) {
  if (!visible) return
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .clip(RoundedCornerShape(8.dp))
      .background(GlassBg)
      .border(1.dp, GlassBorder, RoundedCornerShape(8.dp))
      .padding(horizontal = 8.dp, vertical = 6.dp)
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
    Spacer(modifier = Modifier.width(4.dp))
    Text(text = text, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
  }
}

@Composable
private fun ModeSwitch(
  mode: CaptureMode,
  enabled: Boolean,
  onModeChange: (CaptureMode) -> Unit,
  modifier: Modifier = Modifier
) {
  Row(
    modifier = modifier
      .clip(RoundedCornerShape(50))
      .background(GlassBg)
      .border(1.dp, GlassBorder, RoundedCornerShape(50))
      .alpha(if (enabled) 1f else 0.5f)
      .padding(4.dp)
  ) {
    listOf(CaptureMode.PHOTO to "Foto", CaptureMode.VIDEO to "Video").forEach { (segment, label) ->
      val selected = segment == mode
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(50))
          .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent)
          .semantics { this.selected = selected }
          .clickable(enabled = enabled, role = Role.Tab) { onModeChange(segment) }
          .heightIn(min = 44.dp).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = label,
          color = if (selected) (if (segment == CaptureMode.VIDEO) SignalRed else NeonCyan) else TextSecondary,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}

@Composable
private fun ShutterButton(
  mode: CaptureMode,
  isRecording: Boolean,
  enabled: Boolean,
  pulseAlpha: Float,
  onClick: () -> Unit
) {
  val haptic = LocalHapticFeedback.current
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressScale by animateFloatAsState(
    targetValue = if (isPressed) 0.88f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMedium),
    label = "shutterPressScale"
  )
  val ringColor = if (mode == CaptureMode.VIDEO) SignalRed else NeonCyan
  Box(
    modifier = Modifier
      .size(78.dp)
      .scale(pressScale)
      .clip(CircleShape)
      .background(Color.Black.copy(alpha = 0.3f))
      .border(4.dp, if (enabled) ringColor else TextSecondary, CircleShape)
      .semantics { contentDescription = if (isRecording) "Detener grabación" else if (mode == CaptureMode.VIDEO) "Grabar video" else "Tomar foto o cancelar temporizador" }
      .clickable(
        enabled = enabled,
        role = Role.Button,
        interactionSource = interactionSource,
        indication = null
      ) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onClick()
      },
    contentAlignment = Alignment.Center
  ) {
    if (isRecording) {
      Box(
        modifier = Modifier
          .size(28.dp)
          .alpha(pulseAlpha)
          .clip(RoundedCornerShape(6.dp))
          .background(SignalRed)
      )
    } else {
      Box(
        modifier = Modifier
          .size(60.dp)
          .clip(CircleShape)
          .background(if (mode == CaptureMode.VIDEO) SignalRed else Color.White)
      )
    }
  }
}
