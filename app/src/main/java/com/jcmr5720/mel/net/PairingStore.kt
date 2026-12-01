package com.jcmr5720.mel.net

import android.content.Context
import android.util.Base64
import com.jcmr5720.mel.net.security.CertificatePin
import com.jcmr5720.mel.net.security.TokenVault
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/** Independent tokens; the camera stores only a digest, the controller encrypts its token. */
object PairingStore {
    private const val FILE = "mel_pairings_tls_v2"
    private const val CLIENT_ID = "client_id"
    private const val PREFERRED_DEVICE = "preferred_device"
    private const val SERVER_PREFIX = "server_"
    private const val DEVICE_PREFIX = "device_"
    private val random = SecureRandom()

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun hashedKey(prefix: String, id: String): String =
        prefix + MessageDigest.getInstance("SHA-256")
            .digest(id.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    @Synchronized
    fun clientId(context: Context): String {
        val prefs = preferences(context)
        prefs.getString(CLIENT_ID, null)?.let { return it }
        val id = UUID.randomUUID().toString()
        prefs.edit().putString(CLIENT_ID, id).commit()
        return id
    }

    fun fingerprintFor(context: Context, serviceName: String): String? =
        preferences(context).getString(hashedKey("fingerprint_", serviceName), null)?.let(CertificatePin::normalize)

    fun tokenFor(context: Context, serviceName: String): String? {
        val fingerprint = fingerprintFor(context, serviceName) ?: return null
        val stored = preferences(context).getString(hashedKey(DEVICE_PREFIX, serviceName), null) ?: return null
        return TokenVault.decrypt(stored, "$serviceName:$fingerprint")?.takeIf(AccessProtocol::validToken)
    }

    fun preferredDevice(context: Context): String? =
        preferences(context).getString(PREFERRED_DEVICE, null)

    /** Dirección previa para reintentar si el descubrimiento mDNS es lento. */
    fun rememberEndpoint(context: Context, serviceName: String, ip: String, port: Int) {
        if (port !in 1..65535 || ip.isBlank()) return
        val key = hashedKey("endpoint_", serviceName)
        preferences(context).edit().putString(key, "$ip:$port").apply()
    }

    fun endpointFor(context: Context, serviceName: String): Pair<String, Int>? {
        val value = preferences(context).getString(hashedKey("endpoint_", serviceName), null)
            ?: return null
        val ip = value.substringBeforeLast(':')
        val port = value.substringAfterLast(':').toIntOrNull() ?: return null
        return if (ip.isNotBlank() && port in 1..65535) ip to port else null
    }

    fun remember(context: Context, serviceName: String, token: String, fingerprint: String) {
        if (!AccessProtocol.validToken(token)) return
        val pin = CertificatePin.normalize(fingerprint) ?: return
        val encrypted = runCatching { TokenVault.encrypt(token, "$serviceName:$pin") }.getOrNull() ?: return
        preferences(context).edit()
            .putString(hashedKey(DEVICE_PREFIX, serviceName), encrypted)
            .putString(hashedKey("fingerprint_", serviceName), pin)
            .putString(PREFERRED_DEVICE, serviceName)
            .apply()
    }

    fun forget(context: Context, serviceName: String) {
        val prefs = preferences(context)
        val editor = prefs.edit().remove(hashedKey(DEVICE_PREFIX, serviceName))
            .remove(hashedKey("endpoint_", serviceName))
            .remove(hashedKey("fingerprint_", serviceName))
        if (prefs.getString(PREFERRED_DEVICE, null) == serviceName) editor.remove(PREFERRED_DEVICE)
        editor.apply()
    }

    @Synchronized
    fun authorizeClient(context: Context, clientId: String): String? {
        if (!AccessProtocol.validClientId(clientId)) return null
        val prefs = preferences(context)
        val key = hashedKey(SERVER_PREFIX, clientId)
        val raw = ByteArray(32)
        random.nextBytes(raw)
        val token = Base64.encodeToString(
            raw, Base64.NO_PADDING or Base64.NO_WRAP or Base64.URL_SAFE
        )
        if (!prefs.edit().putString(key, tokenDigest(token)).commit()) return null
        return token
    }

    private fun tokenDigest(token: String): String =
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.US_ASCII))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    fun isAuthorized(context: Context, clientId: String, token: String): Boolean {
        if (!AccessProtocol.validClientId(clientId) || !AccessProtocol.validToken(token)) return false
        val trusted = preferences(context)
            .getString(hashedKey(SERVER_PREFIX, clientId), null) ?: return false
        return MessageDigest.isEqual(
            trusted.toByteArray(Charsets.US_ASCII), tokenDigest(token).toByteArray(Charsets.US_ASCII)
        )
    }

    @Synchronized
    fun revokeAllControllers(context: Context) {
        val prefs = preferences(context)
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(SERVER_PREFIX) }.forEach(editor::remove)
        editor.commit()
    }
}
