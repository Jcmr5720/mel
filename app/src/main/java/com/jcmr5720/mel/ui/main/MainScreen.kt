package com.jcmr5720.mel.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation3.runtime.NavKey
import com.jcmr5720.mel.CameraMode
import com.jcmr5720.mel.ControllerMode
import com.jcmr5720.mel.theme.*
import com.jcmr5720.mel.ui.components.StatusPill

@Composable
fun MainScreen(
    onItemClick: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cameraPermissions = remember {
        buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // Solo la cámara es obligatoria para las fotografías.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED) {
            onItemClick(CameraMode)
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // El modo controlador funciona aunque el usuario rechace las notificaciones.
        onItemClick(ControllerMode)
    }
    Box(modifier.fillMaxSize().background(DarkBg)) {
        DashboardScreen(onItemClick = { destination ->
            when {
                destination == CameraMode -> {
                    val missing = cameraPermissions.filter {
                        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                    }
                    if (missing.isEmpty()) onItemClick(CameraMode)
                    else cameraPermissionLauncher.launch(missing.toTypedArray())
                }
                destination == ControllerMode &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED ->
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> onItemClick(destination)
            }
        })
    }
}

@Composable
fun PermissionRequiredScreen(
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text("Permiso de cámara", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
        Text("Permite el acceso para capturar y transmitir.", style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRequestPermissions, shape = RoundedCornerShape(16.dp)) {
            Text("Permitir acceso")
        }
    }
}

@Composable
fun DashboardScreen(
    onItemClick: (NavKey) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 440.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LensMark()
                Spacer(Modifier.height(16.dp))
                Text("Mel", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                Text("Cámara remota", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(12.dp))
                StatusPill("Wi-Fi local · Sin internet", Icons.Default.Wifi, NeonCyan)
                Spacer(Modifier.height(32.dp))
                RoleCard(
                    title = "Usar como cámara",
                    description = "Captura",
                    icon = Icons.Default.CameraAlt,
                    accentColor = NeonCyan,
                    onClick = { onItemClick(CameraMode) }
                )
                Spacer(Modifier.height(12.dp))
                RoleCard(
                    title = "Controlar cámara",
                    description = "Control remoto",
                    icon = Icons.Default.SettingsRemote,
                    accentColor = NeonPurple,
                    onClick = { onItemClick(ControllerMode) }
                )
            }
        }
    }
}

@Composable
private fun LensMark() {
    Canvas(Modifier.size(104.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        val unit = size.minDimension
        drawRoundRect(
            brush = Brush.linearGradient(listOf(GlassBg, DarkBg)),
            cornerRadius = CornerRadius(unit * 0.26f)
        )
        drawRoundRect(
            color = GlassBorder,
            topLeft = Offset(1f, 1f),
            size = Size(size.width - 2f, size.height - 2f),
            cornerRadius = CornerRadius(unit * 0.26f),
            style = Stroke(1.dp.toPx())
        )
        drawCircle(NeonCyan.copy(alpha = 0.16f), unit * 0.33f, center)
        drawCircle(NeonCyan, unit * 0.29f, center, style = Stroke(2.dp.toPx()))
        drawCircle(NeonCyan.copy(alpha = 0.32f), unit * 0.19f, center, style = Stroke(5.dp.toPx()))
        drawCircle(DarkBg, unit * 0.13f, center)
        drawCircle(TextPrimary.copy(alpha = 0.75f), unit * 0.045f, center - Offset(unit * .06f, unit * .06f))
        drawCircle(NeonPurple, unit * 0.043f, Offset(unit * 0.81f, unit * 0.19f))
    }
}

@Composable
fun RoleCard(
    title: String,
    description: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 92.dp),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = GlassBg, contentColor = TextPrimary),
        border = androidx.compose.foundation.BorderStroke(1.dp, GlassBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier.size(56.dp).background(accentColor.copy(alpha = 0.14f), RoundedCornerShape(17.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(28.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = accentColor)
        }
    }
}
