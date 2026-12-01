package com.jcmr5720.mel.net.security

import org.junit.Assert.*
import org.junit.Test

class CertificatePinTest {
    @Test fun knownSha256PrefixAndNormalization() {
        val bytes = "abc".toByteArray()
        val expected = "BA7816BF8F01CFEA414140DE5DAE2223"
        assertEquals(expected, CertificatePin.fingerprint(bytes))
        assertEquals(expected, CertificatePin.normalize(expected.lowercase().chunked(4).joinToString(" ")))
        assertTrue(CertificatePin.matches(bytes, expected))
    }

    @Test fun rejectsInvalidOrMismatchedFingerprints() {
        assertNull(CertificatePin.normalize("123456"))
        assertNull(CertificatePin.normalize("Z".repeat(32)))
        assertFalse(CertificatePin.matches("abc".toByteArray(), "0".repeat(32)))
        assertFalse(CertificatePin.matches("xyz".toByteArray(), CertificatePin.fingerprint("abc".toByteArray())))
    }
}
