package com.jcmr5720.mel.ui.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatFileSizeTest {
    @Test
    fun emptyFileHasZeroBytes() {
        assertEquals("0 B", formatFileSize(0))
    }

    @Test
    fun largeFileStillHasAValidUnit() {
        assertTrue(formatFileSize(1024L * 1024 * 1024 * 1024).endsWith(" GB"))
    }
}
