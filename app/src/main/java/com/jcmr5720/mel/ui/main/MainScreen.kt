package com.jcmr5720.mel.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import com.jcmr5720.mel.R
import com.jcmr5720.mel.ui.components.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation3.runtime.NavKey
import com.jcmr5720.mel.CameraMode
import com.jcmr5720.mel.ControllerMode
import com.jcmr5720.mel.theme.*

@Composable
fun MainScreen(
    onItemClick: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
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
                    onItemClick(CameraMode)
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
fun DashboardScreen(onItemClick: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    val network = rememberLocalNetwork()
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val artworkAlpha by animateFloatAsState(if (entered) 1f else 0f, tween(350), label = "MEL mark")
    BoxWithConstraints(modifier.fillMaxSize()) {
        val compact = maxHeight < 620.dp
        val artworkHeight = if (compact) 170.dp else (maxHeight * .30f).coerceAtMost(245.dp)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(if (compact) 8.dp else 36.dp))
            OpticalArtwork(R.drawable.mel_mark, Modifier.fillMaxWidth().height(artworkHeight).alpha(artworkAlpha), .60f)
            Text("Mel", fontSize = 50.sp, lineHeight = 54.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text("Cámara remota", fontSize = 18.sp, color = TextSecondary)
            Spacer(Modifier.height(16.dp))
            MelConnectionStatus(network, detailed = true)
            Spacer(Modifier.height(if (compact) 22.dp else 38.dp))
            Column(Modifier.widthIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                MelActionCard("Usar como cámara", "Captura fotos y videos", R.drawable.mel_icon_camera, true) {
                    onItemClick(CameraMode)
                }
                MelActionCard("Controlar cámara", "Maneja otro dispositivo", R.drawable.mel_icon_remote, false) {
                    onItemClick(ControllerMode)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun MelActionCard(title: String, description: String, icon: Int, primary: Boolean, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
        shape = RoundedCornerShape(23.dp),
        colors = CardDefaults.cardColors(containerColor = if (primary) MintSurface else GlassBg, contentColor = TextPrimary),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, if (primary) NeonCyan else GlassBorder)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 23.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(painterResource(icon), null, Modifier.size(42.dp), tint = NeonCyan)
            Box(Modifier.width(1.dp).height(40.dp).background(GlassBorder))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(description, fontSize = 15.sp, color = TextSecondary)
            }
            Icon(melIcon(R.drawable.mel_icon_chevron), null, tint = NeonCyan)
        }
    }
}
