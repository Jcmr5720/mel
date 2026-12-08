package com.jcmr5720.mel.net.security

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket

@RunWith(AndroidJUnit4::class)
class SecureTransportTest {
    @Test fun encryptedLoopbackAndRejectWrongCertificate() {
        val identity = SecureTransport.cameraIdentity()
        assertEquals("Camera identity must persist", identity.fingerprint, SecureTransport.cameraIdentity().fingerprint)
        val executor = Executors.newSingleThreadExecutor()
        try {
            identity.listen().use { server ->
                server.soTimeout = 5000
                val accepted = executor.submit<Int> {
                    (server.accept() as SSLSocket).use {
                        it.soTimeout = 5000
                        it.startHandshake()
                        it.inputStream.read()
                    }
                }
                SecureTransport.controllerSocket(identity.fingerprint).use {
                    it.soTimeout = 5000
                    it.connect(InetSocketAddress("127.0.0.1", server.localPort), 3000)
                    try {
                        it.startHandshake()
                    } catch (clientError: SSLHandshakeException) {
                        try {
                            accepted.get(5, TimeUnit.SECONDS)
                        } catch (serverError: java.util.concurrent.ExecutionException) {
                            throw AssertionError("TLS server failed during handshake", serverError.cause)
                        }
                        throw clientError
                    }
                    assertTrue(it.session.protocol in setOf("TLSv1.2", "TLSv1.3"))
                    it.outputStream.write(42)
                    it.outputStream.flush()
                    assertEquals(42, accepted.get(5, TimeUnit.SECONDS))
                }
                val rejected = executor.submit<Boolean> {
                    (server.accept() as SSLSocket).use {
                        it.soTimeout = 5000
                        runCatching { it.startHandshake() }.isFailure
                    }
                }
                val wrong = if (identity.fingerprint.first() == '0') "1" else "0"
                SecureTransport.controllerSocket(wrong + identity.fingerprint.drop(1)).use {
                    it.soTimeout = 5000
                    it.connect(InetSocketAddress("127.0.0.1", server.localPort), 3000)
                    try {
                        it.startHandshake()
                        fail("Wrong certificate accepted")
                    } catch (_: SSLHandshakeException) { }
                }
                assertTrue(rejected.get(5, TimeUnit.SECONDS))
            }
        } finally { executor.shutdownNow() }
    }

    @Test fun vaultBindsAndEncryptsToken() {
        val token = "A".repeat(43)
        val encrypted = TokenVault.encrypt(token, "camera1")
        assertNotEquals(token, encrypted)
        assertEquals(token, TokenVault.decrypt(encrypted, "camera1"))
        assertNull(TokenVault.decrypt(encrypted, "camera2"))
        assertNotEquals(encrypted, TokenVault.encrypt(token, "camera1"))
    }
}
