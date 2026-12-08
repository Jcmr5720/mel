package com.jcmr5720.mel.media

import android.content.ContentResolver
import android.content.ContentUris
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.util.Base64
import android.util.Size
import com.jcmr5720.mel.net.protocol.WireProtocol
import java.io.ByteArrayOutputStream

internal data class CameraMedia(val name: String, val size: Long, val mime: String, val uri: Uri, val date: Long, val durationMillis: Long?)

internal class CameraGalleryStore(private val resolver: ContentResolver) {
    fun list(): List<CameraMedia> {
        val columns = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.MIME_TYPE)
        val files = mutableListOf<CameraMedia>()
        for (collection in listOf(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)) {
            val isVideo = collection == MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val projection = if (isVideo) columns + MediaStore.Video.VideoColumns.DURATION else columns
            resolver.query(collection, projection,
                "${MediaStore.MediaColumns.RELATIVE_PATH} IN (?, ?) AND ${MediaStore.MediaColumns.IS_PENDING} = 0",
                arrayOf("DCIM/Mel/", "DCIM/Mel"), null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(4) ?: continue
                    val size = cursor.getLong(2)
                    if (WireProtocol.validMediaName(name) && size > 0 &&
                        (mime.startsWith("image/") || mime.startsWith("video/"))) {
                        files.add(CameraMedia(name, size, mime, ContentUris.withAppendedId(collection, cursor.getLong(0)), cursor.getLong(3), if (isVideo && !cursor.isNull(5)) cursor.getLong(5) else null))
                    }
                }
            }
        }
        return files.sortedByDescending { it.date }.distinctBy { it.name }
    }

    fun thumbnail(file: CameraMedia): String? {
        val bitmap = resolver.loadThumbnail(file.uri, Size(160, 160), null)
        val out = ByteArrayOutputStream(12 * 1024)
        try { bitmap.compress(Bitmap.CompressFormat.JPEG, 48, out) } finally { bitmap.recycle() }
        val bytes = out.toByteArray()
        return if (bytes.size in 1..60_000) Base64.encodeToString(bytes, Base64.NO_WRAP) else null
    }

    fun open(file: CameraMedia) = resolver.openInputStream(file.uri)
}
