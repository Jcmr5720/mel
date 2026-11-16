package com.jcmr5720.mel.net

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Emparejamiento persistente por instalación.
 * Se utiliza solamente en redes privadas: el transporte TCP de Mel no está cifrado.
 */
object PairingStore {
    private const val FILE = "mel_pairings"
    private const val SERVER_TOKEN = "server_token"
    private const val PREFERRED_DEVICE = "preferred_device"

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun deviceKey(name: String): String =
        "device_" + MessageDigest.getInstance("SHA-256")
            .digest(name.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    @Synchronized
    fun serverToken(context: Context): String {
        val prefs = preferences(context)
        prefs.getString(SERVER_TOKEN, null)?.let { return it }
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val token = Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
        prefs.edit().putString(SERVER_TOKEN, token).commit()
        return token
    }

    fun tokenFor(context: Context, name: String): String? =
        preferences(context).getString(deviceKey(name), null)

    fun preferredDevice(context: Context): String? =
        preferences(context).getString(PREFERRED_DEVICE, null)

    fun remember(context: Context, name: String, token: String) {
        if (!token.matches(Regex("[A-Za-z0-9_-]{43}"))) return
        preferences(context).edit()
            .putString(deviceKey(name), token)
            .putString(PREFERRED_DEVICE, name)
            .apply()
    }

    fun forget(context: Context, name: String) {
        val prefs = preferences(context)
        val editor = prefs.edit().remove(deviceKey(name))
        if (prefs.getString(PREFERRED_DEVICE, null) == name) {
            editor.remove(PREFERRED_DEVICE)
        }
        editor.apply()
    }
}
