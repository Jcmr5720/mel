package com.jcmr5720.mel.net.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import javax.net.ssl.*

/** TLS only. The server key never leaves AndroidKeyStore; the controller pins the certificate. */
internal object SecureTransport {
    // Keystore key authorizations cannot be amended. Keep the old entry intact;
    // the new pin must be verified explicitly by the controller after upgrade.
    private const val ALIAS = "mel_camera_tls_v2"
    data class Identity(val fingerprint: String, val context: SSLContext) {
        fun listen(): SSLServerSocket = (context.serverSocketFactory.createServerSocket(0) as SSLServerSocket).apply {
            enabledProtocols = supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }.toTypedArray()
            needClientAuth = false
        }
    }

    @Synchronized
    fun cameraIdentity(): Identity {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!store.containsAlias(ALIAS)) {
            val now = System.currentTimeMillis()
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
                initialize(
                    KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                        .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                        // Conscrypt computes the TLS transcript digest itself and invokes
                        // NONEwithECDSA through AndroidKeyStore. No plaintext transport,
                        // SHA-1, MD5, or change to the pinned-certificate check.
                        .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256,
                            KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                        .setCertificateSubject(javax.security.auth.x500.X500Principal("CN=MEL Camera"))
                        .setCertificateSerialNumber(BigInteger(128, SecureRandom()).abs().add(BigInteger.ONE))
                        .setCertificateNotBefore(Date(now - 86_400_000L))
                        .setCertificateNotAfter(Date(now + 315_360_000_000L))
                        .build()
                )
                generateKeyPair()
            }
        }
        val certificate = store.getCertificate(ALIAS) as X509Certificate
        val key = store.getKey(ALIAS, null) as PrivateKey
        val manager = object : X509ExtendedKeyManager() {
            private fun available(type: String?) = type?.startsWith("EC", ignoreCase = true) == true
            override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?) = null
            override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = null
            override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?) =
                if (available(keyType)) arrayOf(ALIAS) else null
            override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?) =
                if (available(keyType)) ALIAS else null
            override fun chooseEngineServerAlias(keyType: String?, issuers: Array<out Principal>?, engine: SSLEngine?) =
                if (available(keyType)) ALIAS else null
            override fun getCertificateChain(alias: String?) = if (alias == ALIAS) arrayOf(certificate) else null
            override fun getPrivateKey(alias: String?) = if (alias == ALIAS) key else null
        }
        val context = SSLContext.getInstance("TLS").apply { init(arrayOf(manager), null, SecureRandom()) }
        return Identity(CertificatePin.fingerprint(certificate.encoded), context)
    }

    fun controllerSocket(expected: String): SSLSocket {
        val pin = CertificatePin.normalize(expected) ?: throw IllegalArgumentException("Huella inválida")
        val context = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(PinnedCertificateTrust(pin)), SecureRandom())
        }
        return (context.socketFactory.createSocket() as SSLSocket).apply {
            enabledProtocols = supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }.toTypedArray()
        }
    }
}

/** No trust-on-first-use, hostname-based bypass or plaintext fallback. */
internal class PinnedCertificateTrust(private val pin: String) : X509TrustManager {
    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val certificate = chain?.firstOrNull() ?: throw CertificateException("Falta certificado")
        certificate.checkValidity()
        if (!CertificatePin.matches(certificate.encoded, pin)) throw CertificateException("Identidad de cámara incorrecta")
    }
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        throw CertificateException("No se aceptan certificados de cliente")
    }
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}
