package com.jcmr5720.mel.media

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import com.jcmr5720.mel.net.protocol.WireProtocol
import java.io.IOException
import java.io.OutputStream

/** Publishes a MediaStore item only after every byte has been received. */
internal class DownloadStore(private val context: Context) {
    fun save(name: String, write: (OutputStream) -> Unit): android.net.Uri {
        require(WireProtocol.validMediaName(name))
        val mime = when (name.substringAfterLast('.', "").lowercase()) {
            "mp4" -> "video/mp4"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            else -> throw IOException("Formato de archivo no soportado")
        }
        val resolver = context.contentResolver
        val collection = if (mime.startsWith("video/")) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                         else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/Camera")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("No se pudo crear el archivo")
        try {
            resolver.openOutputStream(uri)?.use(write) ?: throw IOException("No se pudo abrir el archivo")
            val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            if (resolver.update(uri, ready, null, null) <= 0) throw IOException("No se pudo publicar el archivo")
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        return uri
    }
}
