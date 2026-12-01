package com.jcmr5720.mel.net.protocol

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** The existing MEL wire format: length-prefixed JPEG/text, with raw bytes after FILE_START. */
internal object WireProtocol {
    const val BOUNDARY = "--frame"
    const val MAX_FRAME_BYTES = 2 * 1024 * 1024
    const val MAX_COMMAND_BYTES = 512

    fun validMediaName(name: String): Boolean =
        name.length in 1..120 && name != "." && name != ".." &&
            name.none { it.isISOControl() || it in "/\\|,:" }

    // Unlike BufferedReader.readLine(), this never allocates unbounded input.
    fun readLine(input: InputStream, limit: Int): String? {
        val buffer = ByteArray(limit)
        var count = 0
        while (true) {
            val next = input.read()
            if (next == -1) {
                if (count == 0) return null
                throw EOFException("Línea incompleta")
            }
            if (next == '\n'.code) {
                val end = if (count > 0 && buffer[count - 1] == '\r'.code.toByte()) count - 1 else count
                return String(buffer, 0, end, Charsets.UTF_8)
            }
            if (count == limit) throw IOException("Línea demasiado larga")
            buffer[count++] = next.toByte()
        }
    }

    fun readExactly(input: InputStream, size: Int): ByteArray {
        require(size >= 0)
        val result = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val read = input.read(result, offset, size - offset)
            if (read <= 0) throw EOFException("Datos incompletos")
            offset += read
        }
        return result
    }

    fun copyExactly(input: InputStream, output: OutputStream, size: Long, onProgress: (Long) -> Unit = {}) {
        require(size >= 0)
        val chunk = ByteArray(64 * 1024)
        var remaining = size
        while (remaining > 0) {
            val read = input.read(chunk, 0, minOf(remaining, chunk.size.toLong()).toInt())
            if (read <= 0) throw EOFException("Archivo incompleto")
            output.write(chunk, 0, read)
            remaining -= read
            onProgress(size - remaining)
        }
    }

    fun writeFrame(output: OutputStream, type: String, payload: ByteArray, legacyStatusBoundary: Boolean = false) {
        require(payload.size <= MAX_FRAME_BYTES)
        val header = "$BOUNDARY\r\nContent-Type: $type\r\nContent-Length: ${payload.size}\r\n\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.write(payload)
        output.write("\r\n".toByteArray(Charsets.US_ASCII))
        // The redundant boundary allows older controllers to process statuses with video paused.
        if (legacyStatusBoundary) output.write("$BOUNDARY\r\n".toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    fun writeStatus(output: OutputStream, status: String) =
        writeFrame(output, "text/plain", "STATUS:$status".toByteArray(Charsets.UTF_8), true)

    fun writeFileHeader(output: OutputStream, name: String, size: Long) {
        require(validMediaName(name) && size >= 0)
        writeFrame(output, "text/plain", "FILE_START:$name:$size".toByteArray(Charsets.UTF_8))
    }
}
