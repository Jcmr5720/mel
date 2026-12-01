package com.jcmr5720.mel.net.protocol

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

internal sealed interface Frame {
    data class Jpeg(val bytes: ByteArray) : Frame
    data class Status(val message: String) : Frame
    data class File(val name: String, val size: Long) : Frame
}

/** Honors Content-Length, so embedded marker bytes and fragmented TCP packets are harmless. */
internal class FrameReader(source: InputStream) {
    private val input = BufferedInputStream(source)
    private var pendingFile: Frame.File? = null

    fun next(): Frame? {
        if (pendingFile != null) throw IOException("Transferencia pendiente")
        var boundaryFound = false
        var contentType: String? = null
        var contentLength: Int? = null
        var lines = 0
        while (true) {
            val line = WireProtocol.readLine(input, 512) ?: run {
                if (contentType != null || contentLength != null) throw IOException("Cabecera incompleta")
                return null
            }
            if (++lines > 16) throw IOException("Demasiadas líneas de cabecera")
            if (line == WireProtocol.BOUNDARY) {
                if (contentType != null || contentLength != null) throw IOException("Cabecera inesperada")
                boundaryFound = true
                continue
            }
            if (line.isEmpty()) {
                if (contentType == null && contentLength == null) continue
                break
            }
            if (!boundaryFound) throw IOException("Separador de fotograma inválido")
            val key = line.substringBefore(':').lowercase()
            val value = line.substringAfter(':', "").trim()
            when (key) {
                "content-type" -> {
                    if (contentType != null) throw IOException("Tipo duplicado")
                    contentType = value
                }
                "content-length" -> {
                    if (contentLength != null) throw IOException("Longitud duplicada")
                    contentLength = value.toIntOrNull() ?: throw IOException("Longitud inválida")
                }
                else -> throw IOException("Cabecera MEL desconocida")
            }
        }
        val length = contentLength?.takeIf { it in 1..WireProtocol.MAX_FRAME_BYTES }
            ?: throw IOException("Tamaño de fotograma inválido")
        val bytes = WireProtocol.readExactly(input, length)
        val ending = WireProtocol.readExactly(input, 2)
        if (!ending.contentEquals(byteArrayOf(13, 10))) throw IOException("Fin de fotograma inválido")
        return when (contentType) {
            "image/jpeg" -> Frame.Jpeg(bytes)
            "text/plain" -> {
                val message = bytes.toString(Charsets.UTF_8)
                when {
                    message.startsWith("STATUS:") -> Frame.Status(message.removePrefix("STATUS:"))
                    message.startsWith("FILE_START:") -> {
                        val meta = message.removePrefix("FILE_START:")
                        val name = meta.substringBeforeLast(':', "")
                        val size = meta.substringAfterLast(':', "").toLongOrNull()
                        if (!WireProtocol.validMediaName(name) || size == null || size < 0)
                            throw IOException("Archivo inválido")
                        Frame.File(name, size).also { pendingFile = it }
                    }
                    else -> throw IOException("Mensaje MEL desconocido")
                }
            }
            else -> throw IOException("Tipo de contenido no soportado")
        }
    }

    fun copyFile(file: Frame.File, output: OutputStream, onProgress: (Long) -> Unit = {}) {
        if (pendingFile != file) throw IOException("Transferencia inesperada")
        WireProtocol.copyExactly(input, output, file.size, onProgress)
        pendingFile = null
    }
}
