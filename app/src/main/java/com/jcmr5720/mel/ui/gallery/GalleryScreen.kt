package com.jcmr5720.mel.ui.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jcmr5720.mel.net.controller.ControllerConnection
import com.jcmr5720.mel.net.controller.DownloadState
import com.jcmr5720.mel.ui.gallery.components.MediaTile
import com.jcmr5720.mel.ui.components.InstructionsDialog
import com.jcmr5720.mel.ui.components.MelHeader
import com.jcmr5720.mel.theme.DarkBg
import com.jcmr5720.mel.theme.GlassBg
import com.jcmr5720.mel.theme.GlassBorder
import com.jcmr5720.mel.theme.NeonCyan
import com.jcmr5720.mel.theme.NeonPurple
import com.jcmr5720.mel.theme.TextPrimary
import com.jcmr5720.mel.theme.TextSecondary

@Composable
fun GalleryScreen(
    controllerConnection: ControllerConnection,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val files by controllerConnection.galleryFiles.collectAsState()
    val thumbnails by controllerConnection.galleryThumbnails.collectAsState()
    val download by controllerConnection.downloadState.collectAsState()
    val connection by controllerConnection.connectionStatus.collectAsState()
    val isDownloading = download.activeName != null
    val connected = connection == ControllerConnection.ConnectionState.Connected
    val downloadedFiles = remember { mutableStateListOf<String>() }
    var showInstructions by remember { mutableStateOf(false) }

    // Tab state: 0 = All, 1 = Photos, 2 = Videos
    var selectedTab by remember { mutableStateOf(0) }

    val handleBack = onBackClick

    // Intercept back actions
    BackHandler {
        handleBack()
    }

    DisposableEffect(controllerConnection) {
        controllerConnection.sendCommand("GET_GALLERY")
        onDispose { controllerConnection.sendCommand("RESUME_STREAM") }
    }

    LaunchedEffect(download) {
        when (val state = download) {
            is DownloadState.Succeeded -> {
                downloadedFiles.add(state.name)
                android.widget.Toast.makeText(context, "Descargado: ${state.name}", android.widget.Toast.LENGTH_SHORT).show()
                controllerConnection.acknowledgeDownload(state)
            }
            is DownloadState.Failed -> {
                android.widget.Toast.makeText(context, "No se pudo descargar: ${state.reason}", android.widget.Toast.LENGTH_LONG).show()
                controllerConnection.acknowledgeDownload(state)
            }
            else -> Unit
        }
    }

    // Filter files
    val filteredFiles = remember(files, selectedTab) {
        when (selectedTab) {
            1 -> files.filter { it.mime.startsWith("image/") }
            2 -> files.filter { it.mime.startsWith("video/") }
            else -> files
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBg)
            .padding(16.dp)
    ) {
        MelHeader("Galería", handleBack) {
            IconButton(onClick = { showInstructions = true }) {
                Icon(Icons.Default.Info, contentDescription = "Ayuda", tint = TextSecondary)
            }
            IconButton(
                onClick = { controllerConnection.sendCommand("GET_GALLERY") },
                enabled = connected && !isDownloading
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Actualizar", tint = NeonCyan)
            }
        }

        // Compact filters leave more vertical space for thumbnails.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tabs = listOf("Todo", "Fotos", "Videos")
            tabs.forEachIndexed { index, title ->
                FilterChip(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    label = { Text(title, maxLines = 1) },
                    modifier = Modifier.widthIn(min = 80.dp)
                )
            }
        }
        Text("${filteredFiles.size} archivos", style = MaterialTheme.typography.labelMedium,
            color = TextSecondary, modifier = Modifier.padding(bottom = 10.dp))

        // Files Grid
        if (filteredFiles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        tint = GlassBorder,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (connected) "Sin archivos" else "Cámara desconectada",
                        color = TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 100.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filteredFiles, key = { it.name }) { file ->
                    val thumbnail = thumbnails[file.name]
                    LaunchedEffect(file.name, thumbnail == null, connected) {
                        if (thumbnail == null && connected) controllerConnection.requestThumbnail(file.name)
                    }
                    MediaTile(
                        file = file,
                        thumbnail = thumbnail,
                        downloading = download.activeName == file.name,
                        downloaded = file.name in downloadedFiles,
                        progress = (download as? DownloadState.Receiving)?.progress ?: 0f,
                        enabled = connected && !isDownloading && file.name !in downloadedFiles,
                        onDownload = { controllerConnection.requestDownload(file.name) }
                    )
                }
            }
        }
    }

    if (showInstructions) {
        InstructionsDialog(
            title = "Galería de Mel",
            instructions = listOf(
                "Toca una miniatura para guardar el archivo en DCIM/Camera.",
                "El visto verde confirma la descarga.",
                "El visor se reanuda al volver."
            ),
            onDismiss = { showInstructions = false }
        )
    }
}
