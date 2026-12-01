package com.jcmr5720.mel.net.security

import java.security.MessageDigest

/** A 128-bit prefix of SHA-256, verified out of band on the camera's physical screen. */
internal object CertificatePin {
    fun normalize(value: String): String? {
        val compact = value.filterNot { it.isWhitespace() || it == '-' }.uppercase(java.util.Locale.ROOT)
        return compact.takeIf { it.matches(Regex("[0-9A-F]{32}")) }
    }

    fun fingerprint(encoded: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(encoded).take(16)
            .joinToString("") { "%02X".format(it.toInt() and 0xff) }

    fun matches(encoded: ByteArray, expected: String): Boolean {
        val pin = normalize(expected) ?: return false
        return MessageDigest.isEqual(fingerprint(encoded).toByteArray(Charsets.US_ASCII), pin.toByteArray(Charsets.US_ASCII))
    }
}
