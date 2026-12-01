package com.jcmr5720.mel.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.ArrayDeque

/**
 * Descubrimiento fiable en Wi-Fi/hotspot: bloqueo multicast durante la búsqueda,
 * resoluciones mDNS serializadas y callbacks en el hilo principal.
 */
class NsdHelper(context: Context) {
    private val app = context.applicationContext
    private val nsdManager = app.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var registrationListener: NsdManager.RegistrationListener? = null
    @Volatile private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private val pending = ArrayDeque<NsdServiceInfo>()
    private val resolvingNames = mutableSetOf<String>()
    private var resolving = false

    companion object {
        const val SERVICE_TYPE = "_melcamera-v2._tcp"
        const val SERVICE_NAME = "MelCamera"
        private const val TAG = "NsdHelper"
        private const val PREFS_NAME = "nsd_helper_prefs"
        private const val KEY_INSTANCE_ID = "device_instance_id"
    }

    private fun instanceId(): String {
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_INSTANCE_ID, null) ?: run {
            val value = java.util.UUID.randomUUID().toString().take(6).uppercase()
            prefs.edit().putString(KEY_INSTANCE_ID, value).apply()
            value
        }
    }

    var onServiceResolved: ((serviceName: String, hostIp: String, port: Int) -> Unit)? = null
    var onServiceLost: ((serviceName: String) -> Unit)? = null
    var onDiscoveryStarted: (() -> Unit)? = null
    var onDiscoveryStopped: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    private fun dispatch(action: () -> Unit) = mainHandler.post { action() }

    private fun acquireMulticast() {
        if (multicastLock != null) return
        try {
            multicastLock = wifiManager?.createMulticastLock("mel-nsd")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo activar multicast", e)
        }
    }

    private fun releaseMulticast() {
        try {
            multicastLock?.let { if (it.isHeld) it.release() }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Error liberando multicast", e)
        }
        multicastLock = null
    }

    fun registerService(port: Int) {
        unregisterService()
        acquireMulticast()
        val service = NsdServiceInfo().apply {
            serviceType = SERVICE_TYPE
            serviceName = "$SERVICE_NAME (${Build.MODEL}-${instanceId()})"
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                Log.d(TAG, "Publicada cámara: ${info.serviceName}:${info.port}")
            }
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                dispatch { onError?.invoke("No se pudo anunciar la cámara ($errorCode)") }
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        try {
            nsdManager.registerService(service, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            dispatch { onError?.invoke("No se pudo anunciar la cámara: ${e.localizedMessage}") }
        }
    }

    fun unregisterService() {
        registrationListener?.let {
            try { nsdManager.unregisterService(it) } catch (_: Exception) {}
            registrationListener = null
        }
        if (discoveryListener == null) releaseMulticast()
    }

    fun discoverServices() {
        if (discoveryListener != null) return
        acquireMulticast()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(type: String, error: Int) {
                val source = this
                dispatch {
                    if (discoveryListener === source) {
                        onError?.invoke("No se pudo buscar cámaras ($error)")
                        stopDiscovery()
                    }
                }
            }
            override fun onStopDiscoveryFailed(type: String, error: Int) {
                Log.w(TAG, "No se pudo detener la búsqueda ($error)")
            }
            override fun onDiscoveryStarted(type: String) {
                val source = this
                dispatch { if (discoveryListener === source) onDiscoveryStarted?.invoke() }
            }
            override fun onDiscoveryStopped(type: String) {
                val source = this
                dispatch { if (discoveryListener == null || discoveryListener === source) onDiscoveryStopped?.invoke() }
            }
            override fun onServiceFound(info: NsdServiceInfo) {
                if (discoveryListener === this && info.serviceType.contains(SERVICE_TYPE)) enqueueResolution(info)
            }
            override fun onServiceLost(info: NsdServiceInfo) {
                val source = this
                dispatch { if (discoveryListener === source) onServiceLost?.invoke(info.serviceName) }
            }
        }
        discoveryListener = listener
        try {
            nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            discoveryListener = null
            if (registrationListener == null) releaseMulticast()
            dispatch { onError?.invoke("Error de búsqueda: ${e.localizedMessage}") }
        }
    }

    fun stopDiscovery() {
        val listener = discoveryListener ?: return
        discoveryListener = null
        synchronized(pending) {
            pending.clear()
            resolvingNames.clear()
        }
        try { nsdManager.stopServiceDiscovery(listener) } catch (_: Exception) {}
        if (registrationListener == null) releaseMulticast()
    }

    private fun enqueueResolution(info: NsdServiceInfo) {
        synchronized(pending) {
            if (discoveryListener == null || !resolvingNames.add(info.serviceName)) return
            pending.add(info)
        }
        resolveNext()
    }

    private fun resolveNext() {
        val source = discoveryListener ?: return
        val next: NsdServiceInfo = synchronized(pending) {
            if (resolving || pending.isEmpty() || discoveryListener == null) return
            resolving = true
            pending.removeFirst()
        }
        fun finished() {
            synchronized(pending) {
                resolving = false
                if (discoveryListener === source) resolvingNames.remove(next.serviceName)
            }
            resolveNext()
        }
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, error: Int) {
                Log.w(TAG, "No se pudo resolver ${info.serviceName} ($error)")
                finished()
            }
            override fun onServiceResolved(info: NsdServiceInfo) {
                // Android 14+ entrega todas las IP; preferir IPv4 compatible
                // con la conexión manual y con la mayoría de hotspots.
                val host = if (Build.VERSION.SDK_INT >= 34) {
                    info.hostAddresses.firstOrNull { it is java.net.Inet4Address }
                        ?: info.hostAddresses.firstOrNull()
                } else {
                    @Suppress("DEPRECATION")
                    info.host
                }
                val ip = host?.hostAddress
                if (discoveryListener === source && ip != null && info.port in 1..65535) {
                    dispatch { if (discoveryListener === source) onServiceResolved?.invoke(info.serviceName, ip, info.port) }
                }
                finished()
            }
        }
        try { nsdManager.resolveService(next, listener) }
        catch (e: Exception) {
            Log.w(TAG, "Error resolviendo ${next.serviceName}", e)
            finished()
        }
    }
}
