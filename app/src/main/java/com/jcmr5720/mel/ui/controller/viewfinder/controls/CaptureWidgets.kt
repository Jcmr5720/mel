package com.jcmr5720.mel.ui.controller.viewfinder.controls

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.jcmr5720.mel.theme.*

internal enum class CaptureMode { PHOTO, VIDEO }

@Composable
internal fun OverlayIconButton(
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
internal fun TelemetryChip(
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
internal fun ModeSwitch(
  mode: CaptureMode,
  enabled: Boolean,
  onModeChange: (CaptureMode) -> Unit,
  modifier: Modifier = Modifier
) {
  Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(30.dp)) {
    listOf(CaptureMode.PHOTO to "FOTO", CaptureMode.VIDEO to "VIDEO").forEach { (segment, label) ->
      val selected = segment == mode
      Column(Modifier.semantics { this.selected = selected }
        .clickable(enabled = enabled, role = Role.Tab) { onModeChange(segment) }
        .heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = if (selected) NeonCyan else TextSecondary,
          fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.width(20.dp).height(3.dp).clip(CircleShape)
          .background(if (selected) NeonCyan else Color.Transparent))
      }
    }
  }
}

@Composable
internal fun ShutterButton(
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
      .size(82.dp)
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
          .size(66.dp)
          .clip(CircleShape)
          .background(if (mode == CaptureMode.VIDEO) SignalRed else Color.White)
      )
    }
  }
}
