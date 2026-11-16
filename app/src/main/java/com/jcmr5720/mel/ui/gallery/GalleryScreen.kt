package com.jcmr5720.mel.ui.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import com.jcmr5720.mel.net.ControllerConnection
import com.jcmr5720.mel.net.GalleryFile
import com.jcmr5720.mel.ui.components.InstructionsDialog
import com.jcmr5720.mel.ui.main.DarkBg
import com.jcmr5720.mel.ui.main.GlassBg
import com.jcmr5720.mel.ui.main.GlassBorder
import com.jcmr5720.mel.ui.main.NeonCyan
import com.jcmr5720.mel.ui.main.NeonPurple
import com.jcmr5720.mel.ui.main.TextPrimary
import com.jcmr5720.mel.ui.main.TextSecondary

@Composable
fun GalleryScreen(
    controllerConnection: ControllerConnection,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val files by controllerConnection.galleryFiles.collectAsState()
    val thumbnails by controllerConnection.galleryThumbnails.collectAsState()
    val isDownloading by controllerConnection.isDownloading.collectAsState()
    val downloadProgress by controllerConnection.downloadProgress.collectAsState()
    val downloadError by controllerConnection.downloadError.collectAsState()

    var downloadingFileName by remember { mutableStateOf<String?>(null) }
    val downloadedFiles = remember { mutableStateListOf<String>() }
    val requestedThumbnails = remember { mutableStateListOf<String>() }
    var showInstructions by remember { mutableStateOf(false) }

    // Tab state: 0 = All, 1 = Photos, 2 = Videos
    var selectedTab by remember { mutableStateOf(0) }

    val handleBack = {
        controllerConnection.sendCommand("RESUME_STREAM")
        onBackClick()
    }

    // Intercept back actions
    BackHandler {
        handleBack()
    }

    LaunchedEffect(Unit) {
        controllerConnection.sendCommand("GET_GALLERY")
    }

    LaunchedEffect(isDownloading) {
        if (!isDownloading && downloadingFileName != null) {
            if (downloadError != null) {
                android.widget.Toast.makeText(context, "No se pudo descargar: $downloadError", android.widget.Toast.LENGTH_LONG).show()
            } else {
                android.widget.Toast.makeText(context, "Descargado: $downloadingFileName", android.widget.Toast.LENGTH_SHORT).show()
                downloadedFiles.add(downloadingFileName!!)
            }
            downloadingFileName = null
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
        // Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = handleBack) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Volver",
                        tint = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Galería",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Fotos y videos de la cámara",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            IconButton(
                onClick = { requestedThumbnails.clear(); controllerConnection.sendCommand("GET_GALLERY") },
                enabled = !isDownloading
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Actualizar",
                    tint = if (isDownloading) TextSecondary else NeonCyan
                )
            }
        }

        // Tabs
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.Transparent,
            contentColor = NeonCyan,
            divider = {},
            indicator = { tabPositions ->
                if (selectedTab < tabPositions.size) {
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = NeonCyan
                    )
                }
            },
            modifier = Modifier.padding(vertical = 12.dp)
        ) {
            val tabs = listOf("Todo", "Fotos", "Videos")
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = title,
                            fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 14.sp
                        )
                    },
                    selectedContentColor = NeonCyan,
                    unselectedContentColor = TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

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
                        contentDescription = "No Media",
                        tint = GlassBorder,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Aún no hay fotos ni videos",
                        color = TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filteredFiles) { file ->
                    val isCurrentDownloading = downloadingFileName == file.name && isDownloading
                    val isCurrentDownloaded = downloadedFiles.contains(file.name)
                    val isVideo = file.mime.startsWith("video/")
                    val thumbnail = thumbnails[file.name]
                    LaunchedEffect(file.name, thumbnail == null) {
                        if (thumbnail == null && !requestedThumbnails.contains(file.name)) {
                            requestedThumbnails.add(file.name)
                            controllerConnection.requestThumbnail(file.name)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .border(BorderStroke(1.dp, GlassBorder), RoundedCornerShape(16.dp))
                            .background(if (isVideo) NeonPurple.copy(alpha = 0.12f) else NeonCyan.copy(alpha = 0.12f))
                            .clickable(enabled = !isDownloading && !isCurrentDownloaded) {
                                downloadingFileName = file.name
                                controllerConnection.sendCommand("DOWNLOAD_FILE:${file.name}")
                            }
                    ) {
                        if (thumbnail != null) {
                            Image(
                                bitmap = thumbnail.asImageBitmap(),
                                contentDescription = file.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Image,
                                contentDescription = "Miniatura pendiente",
                                tint = if (isVideo) NeonPurple else NeonCyan,
                                modifier = Modifier.align(Alignment.Center).size(36.dp)
                            )
                        }

                        // Metadata caption
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = formatFileSize(file.size),
                                color = TextSecondary,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }

                        // Status badge
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(24.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isCurrentDownloading -> {
                                    CircularProgressIndicator(
                                        progress = { downloadProgress },
                                        color = NeonCyan,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                isCurrentDownloaded -> {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Downloaded",
                                        tint = Color(0xFF00C853),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                else -> {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = "Download File",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInstructions) {
        InstructionsDialog(
            title = "Galería de Mel",
            instructions = listOf(
                "Viewfinder streaming is paused to optimize file download transfer rates.",
                "Browse through all photos and videos captured on the remote camera server.",
                "Tap any tile to save that file directly to your device's local Downloads folder.",
                "Downloaded files display a green checkmark indicating successful local transfer."
            ),
            prefKey = "never_show_gallery_instructions",
            onDismiss = { showInstructions = false }
        )
    }
}

fun formatFileSize(size: Long): String {
    if (size <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt()
    return String.format("%.1f %s", size / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
}
