package com.jcmr5720.mel.ui.gallery

import com.jcmr5720.mel.ui.components.melIcon
import com.jcmr5720.mel.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jcmr5720.mel.net.controller.ControllerConnection
import com.jcmr5720.mel.net.controller.DownloadState
import com.jcmr5720.mel.ui.gallery.components.MediaTile
import com.jcmr5720.mel.ui.components.InstructionsDialog
import com.jcmr5720.mel.ui.components.MelHeader
import com.jcmr5720.mel.theme.*

@Composable
fun GalleryScreen(controllerConnection: ControllerConnection, onBackClick: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val files by controllerConnection.galleryFiles.collectAsState()
    val thumbnails by controllerConnection.galleryThumbnails.collectAsState()
    val download by controllerConnection.downloadState.collectAsState()
    val connection by controllerConnection.connectionStatus.collectAsState()
    val loading by controllerConnection.galleryLoading.collectAsState()
    val error by controllerConnection.galleryError.collectAsState()
    val connected = connection == ControllerConnection.ConnectionState.Connected
    val downloadedFiles = remember { mutableStateMapOf<String, android.net.Uri?>() }
    var showInstructions by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var newestFirst by rememberSaveable { mutableStateOf(true) }
    BackHandler(onBack = onBackClick)
    DisposableEffect(controllerConnection) {
        controllerConnection.requestGallery()
        onDispose { controllerConnection.sendCommand("RESUME_STREAM") }
    }

    LaunchedEffect(download) {
        when (val state = download) {
            is DownloadState.Succeeded -> {
                downloadedFiles[state.name] = state.uri
                android.widget.Toast.makeText(context, "Descarga completada: ${state.name}", android.widget.Toast.LENGTH_SHORT).show()
                controllerConnection.acknowledgeDownload(state)
            }
            is DownloadState.Failed -> {
                android.widget.Toast.makeText(context, "Descarga interrumpida. Puedes volver a intentarlo.", android.widget.Toast.LENGTH_LONG).show()
                controllerConnection.acknowledgeDownload(state)
            }
            else -> Unit
        }
    }
    val filteredFiles = remember(files, selectedTab) {
        when (selectedTab) {
            1 -> files.filter { it.mime.startsWith("image/") }
            2 -> files.filter { it.mime.startsWith("video/") }
            else -> files
        }
    }
    val groups = remember(filteredFiles, newestFirst) { groupGallery(filteredFiles, newestFirst) }

    GalleryContent(filteredFiles, groups, thumbnails, download, downloadedFiles, connected, loading, error,
        selectedTab, newestFirst, onBackClick, { showInstructions = true }, { controllerConnection.requestGallery() },
        { selectedTab = it }, { newestFirst = !newestFirst }, { controllerConnection.requestThumbnail(it) },
        onMedia = { file ->
            val uri = downloadedFiles[file.name]
            if (uri != null) {
                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, file.mime)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching { context.startActivity(intent) }.onFailure {
                    android.widget.Toast.makeText(context, "Abre el original en la galería del teléfono.", android.widget.Toast.LENGTH_SHORT).show()
                }
            } else if (file.name !in downloadedFiles) controllerConnection.requestDownload(file.name)
        }, modifier = modifier)
    if (showInstructions) InstructionsDialog("Galería de Mel", listOf(
        "Toca una miniatura para descargar el original en DCIM/Camera.",
        "El visto verde confirma la descarga; toca de nuevo para abrir el original.", "El visor se reanuda al volver."
    )) { showInstructions = false }
}


/** Stateless presentation, also used by the instrumented visual fixture. */
@Composable
internal fun GalleryContent(
    filteredFiles: List<com.jcmr5720.mel.media.GalleryFile>,
    groups: List<Pair<String, List<com.jcmr5720.mel.media.GalleryFile>>>,
    thumbnails: Map<String, android.graphics.Bitmap>,
    download: DownloadState,
    downloadedFiles: Map<String, android.net.Uri?>,
    connected: Boolean, loading: Boolean, error: Boolean,
    selectedTab: Int, newestFirst: Boolean,
    onBackClick: () -> Unit, onHelp: () -> Unit, onRefresh: () -> Unit,
    onTab: (Int) -> Unit, onSort: () -> Unit, onThumbnail: (String) -> Unit,
    onMedia: (com.jcmr5720.mel.media.GalleryFile) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDownloading = download.activeName != null
    Column(modifier.fillMaxSize().background(DarkBg)) {
        MelHeader("Galería", onBackClick, Modifier.padding(horizontal = 14.dp)) {
            IconButton(onClick = { onHelp() }) { Icon(melIcon(R.drawable.mel_icon_info), "Ayuda", tint = TextPrimary) }
            IconButton(onClick = { onRefresh() }, enabled = connected && !isDownloading && !loading) {
                Icon(melIcon(R.drawable.mel_icon_refresh), "Actualizar", tint = NeonCyan)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
            listOf("Todo", "Fotos", "Videos").forEachIndexed { index, title ->
                val selected = selectedTab == index
                Column(Modifier.weight(1f).heightIn(min = 50.dp)
                    .semantics { this.selected = selected }
                    .clickable(role = Role.Tab) { onTab(index) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, color = if (selected) NeonCyan else TextPrimary, fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 12.dp))
                    Box(Modifier.fillMaxWidth(.6f).height(3.dp).background(if (selected) NeonCyan else DarkBg))
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = GlassBorder)
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${filteredFiles.size} archivos", color = TextSecondary, modifier = Modifier.weight(1f))
            IconButton(onClick = { onSort() }) {
                Icon(melIcon(R.drawable.mel_icon_sort), if (newestFirst) "Ordenar antiguos primero" else "Ordenar recientes primero")
            }
        }
        if (!connected || error) {
            Text(if (!connected) "Cámara desconectada" else "No se pudo actualizar la galería.",
                color = Warning, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
        }
        if (filteredFiles.isEmpty() && loading) {
            LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp), contentPadding = PaddingValues(5.dp)) {
                items(9) { Box(Modifier.aspectRatio(1f).background(GlassBg)) }
            }
        } else if (filteredFiles.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(melIcon(R.drawable.mel_icon_photo_library), null, tint = GlassBorder, modifier = Modifier.size(64.dp))
                    Text(if (!connected) "No hay conexión" else if (error) "Intenta actualizar" else "Sin archivos", color = TextSecondary)
                }
            }
        } else {
            LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp),
                contentPadding = PaddingValues(start = 5.dp, end = 5.dp, bottom = 24.dp)) {
                for ((label, entries) in groups) {
                    item(key = "section:$label", span = { GridItemSpan(maxLineSpan) }) {
                        Text(label, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(start = 13.dp, top = 13.dp, bottom = 10.dp))
                    }
                    items(entries, key = { it.name }) { file ->
                        val thumbnail = thumbnails[file.name]
                        LaunchedEffect(file.name, thumbnail == null, connected) {
                            if (thumbnail == null && connected) onThumbnail(file.name)
                        }
                        MediaTile(file, thumbnail, download.activeName == file.name, file.name in downloadedFiles,
                            (download as? DownloadState.Receiving)?.progress ?: 0f,
                            (connected && !isDownloading) || downloadedFiles[file.name] != null,
                            onDownload = { onMedia(file) })
                    }
                }
            }
        }
    }
}
