package com.jcmr5720.mel.net.protocol

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.IOException

class FrameReaderTest {
    @Test fun jpegWithEmbeddedBoundaryAndFragmentedReads() {
        val jpeg = byteArrayOf(-1, -40, 0, 1) + "\r\n--frame\r\n".toByteArray() + byteArrayOf(-1, -39)
        val output = ByteArrayOutputStream()
        WireProtocol.writeStatus(output, "AUTH_OK:example")
        WireProtocol.writeFrame(output, "image/jpeg", jpeg)
        WireProtocol.writeStatus(output, "TIMER:0")
        val fragmented = object : FilterInputStream(ByteArrayInputStream(output.toByteArray())) {
            override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, minOf(len, 3))
        }
        val reader = FrameReader(fragmented)
        assertEquals(Frame.Status("AUTH_OK:example"), reader.next())
        assertArrayEquals(jpeg, (reader.next() as Frame.Jpeg).bytes)
        assertEquals(Frame.Status("TIMER:0"), reader.next())
        assertNull(reader.next())
    }

    @Test fun fileBytesAreSeparateAndUtf8LengthIsCorrect() {
        val content = "\r\n--frame\r\nContent-Type: text/plain\r\n\r\n".toByteArray()
        val wire = ByteArrayOutputStream()
        WireProtocol.writeFileHeader(wire, "fóto.jpg", content.size.toLong())
        wire.write(content)
        WireProtocol.writeStatus(wire, "RECORD_IDLE")
        val reader = FrameReader(ByteArrayInputStream(wire.toByteArray()))
        val file = reader.next() as Frame.File
        assertEquals("fóto.jpg", file.name)
        val stored = ByteArrayOutputStream()
        reader.copyFile(file, stored)
        assertArrayEquals(content, stored.toByteArray())
        assertEquals(Frame.Status("RECORD_IDLE"), reader.next())
    }

    @Test(expected = IOException::class) fun truncatedFileIsRejected() {
        val wire = ByteArrayOutputStream()
        WireProtocol.writeFileHeader(wire, "video.mp4", 100L)
        wire.write(byteArrayOf(1, 2, 3))
        val reader = FrameReader(ByteArrayInputStream(wire.toByteArray()))
        reader.copyFile(reader.next() as Frame.File, ByteArrayOutputStream())
    }

    @Test(expected = IOException::class) fun oversizedLengthIsRejected() {
        FrameReader(ByteArrayInputStream("--frame\r\nContent-Type: image/jpeg\r\nContent-Length: 2147483647\r\n\r\n".toByteArray())).next()
    }

    @Test(expected = IOException::class) fun duplicateLengthIsRejected() {
        FrameReader(ByteArrayInputStream("--frame\r\nContent-Type: image/jpeg\r\nContent-Length: 1\r\nContent-Length: 4\r\n\r\nX\r\n".toByteArray())).next()
    }

    @Test(expected = IOException::class) fun overlongCommandIsRejectedBeforeAllocationGrows() {
        WireProtocol.readLine(ByteArrayInputStream("x".repeat(513).toByteArray()), 512)
    }

    @Test fun filenamesAreValidated() {
        for (invalid in listOf("", ".", "..", "../x.jpg", "a\\b.jpg", "a,b.jpg", "a:b.jpg", "a|b.jpg", "a\n.jpg")) {
            assertFalse(invalid, WireProtocol.validMediaName(invalid))
        }
        assertTrue(WireProtocol.validMediaName("IMG_123.jpg"))
    }
}
