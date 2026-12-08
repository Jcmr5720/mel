package com.jcmr5720.mel.ui.gallery.components

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jcmr5720.mel.media.GalleryFile
import com.jcmr5720.mel.theme.*
import com.jcmr5720.mel.ui.gallery.durationLabel

@Composable
internal fun MediaTile(
    file: GalleryFile, thumbnail: Bitmap?, downloading: Boolean, downloaded: Boolean, progress: Float,
    enabled: Boolean, onDownload: () -> Unit
) {
    val isVideo = file.mime.startsWith("video/")
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)

            .background(GlassBg)
            .clickable(enabled = enabled, onClick = onDownload)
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
                contentDescription = if (isVideo) "Video: ${file.name}" else "Foto: ${file.name}",
                tint = if (isVideo) NeonPurple else NeonCyan,
                modifier = Modifier.align(Alignment.Center).size(36.dp)
            )
        }

        if (isVideo) Row(
            Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(16.dp))
                .background(Color.Black.copy(alpha = .75f)).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(Icons.Default.PlayArrow, "Video", tint = Color.White, modifier = Modifier.size(14.dp))
            Text(file.durationMillis?.let(::durationLabel) ?: "Video", color = TextPrimary, fontSize = 11.sp)
        }

        // Status badge
        if (downloading || downloaded) Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center
        ) {
            when {
                downloading -> {
                    CircularProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        color = NeonCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                }
                downloaded -> {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Descargado",
                        tint = Color(0xFF00C853),
                        modifier = Modifier.size(16.dp)
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Descargar archivo",
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
