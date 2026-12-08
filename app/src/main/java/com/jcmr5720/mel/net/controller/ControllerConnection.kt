package com.jcmr5720.mel.net.controller

import android.content.Context
import android.util.Log
import com.jcmr5720.mel.camera.CameraControls
import com.jcmr5720.mel.media.DownloadStore
import com.jcmr5720.mel.net.AccessProtocol
import com.jcmr5720.mel.net.PairingStore
import com.jcmr5720.mel.net.security.CertificatePin
import com.jcmr5720.mel.net.security.SecureTransport
import javax.net.ssl.SSLHandshakeException
import com.jcmr5720.mel.net.protocol.Frame
import com.jcmr5720.mel.net.protocol.FrameReader
import com.jcmr5720.mel.net.protocol.WireProtocol
import com.jcmr5720.mel.notification.MelNotifications
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/** Owns the authenticated socket; decoding, remote state and storage live in their own modules. */
class ControllerConnection internal constructor(context: Context, private val remote: RemoteCameraState) {
    constructor(context: Context) : this(context, RemoteCameraState())
    private val context = context.applicationContext
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val downloads = DownloadStore(this.context)
    private val commands = Channel<QueuedCommand>(128)
    private var socket: Socket? = null
    private var generation = 0L
    private var zoomJob: Job? = null
    private var downloadTimeout: Job? = null
    @Volatile private var manualDisconnect = false

    private data class QueuedCommand(val socket: Socket, val generation: Long, val value: String)

    val canAutoReconnect: Boolean get() = !manualDisconnect
    fun enableAutoReconnect() { manualDisconnect = false }

    private val _connectionStatus = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionStatus = _connectionStatus.asStateFlow()
    val viewfinderState = remote.viewfinder.asStateFlow()
    val cameraStatus = remote.cameraStatus.asStateFlow()
    val isRecording = remote.isRecording.asStateFlow()
    val recordingSeconds = remote.recordingSeconds.asStateFlow()
    val aspect = remote.aspect.asStateFlow()
    val previewAspect = remote.previewAspect.asStateFlow()
    val availableCameras = remote.availableCameras.asStateFlow()
    val activeCameraIndex = remote.activeCameraIndex.asStateFlow()
    val zoomLimits = remote.zoomLimits.asStateFlow()
    val currentZoom = remote.currentZoom.asStateFlow()
    val zoomPresets = remote.zoomPresets.asStateFlow()
    val cameraRotation = remote.cameraRotation.asStateFlow()
    val isTorchOn = remote.isTorchOn.asStateFlow()
    val batteryLevel = remote.batteryLevel.asStateFlow()
    val isCharging = remote.isCharging.asStateFlow()
    val diskSpace = remote.diskSpace.asStateFlow()
    val galleryLoading = remote.galleryLoading.asStateFlow()
    val galleryError = remote.galleryError.asStateFlow()
    private var galleryTimeout: Job? = null
    val galleryFiles = remote.galleryFiles.asStateFlow()
    val galleryThumbnails = remote.galleryThumbnails.asStateFlow()
    val exposureRange = remote.exposureRange.asStateFlow()
    val exposureValue = remote.exposureValue.asStateFlow()
    val timerRemaining = remote.timerRemaining.asStateFlow()
    val focusFeedback = remote.focusFeedback.asStateFlow()
    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadState = _downloadState.asStateFlow()

    sealed interface ConnectionState {
        data object Disconnected : ConnectionState
        data object Connecting : ConnectionState
        data object Connected : ConnectionState
        data class Error(val message: String, val retryable: Boolean = true) : ConnectionState
    }

    init {
        // One writer preserves submission order (including pause, gallery, resume).
        scope.launch {
            for (command in commands) {
                if (!isCurrent(command.socket, command.generation)) continue
                try {
                    command.socket.getOutputStream().apply {
                        write((command.value + "\n").toByteArray(Charsets.UTF_8))
                        flush()
                    }
                } catch (e: IOException) {
                    failSession(command.socket, command.generation, "Se perdió la conexión")
                }
            }
        }
    }

    @Synchronized
    fun connect(name: String, ip: String, port: Int, pin: String = "", fingerprint: String = "") {
        closeCurrent("Conexión reemplazada")
        manualDisconnect = false
        if (ip.isBlank() || port !in 1..65535) {
            _connectionStatus.value = ConnectionState.Error("Dirección inválida", retryable = false)
            return
        }
        val token = PairingStore.tokenFor(context, name)
        val clientId = PairingStore.clientId(context)
        val explicitFingerprint = CertificatePin.normalize(fingerprint)
        val usingPin = pin.matches(Regex("[0-9]{6}")) && explicitFingerprint != null
        val trustedFingerprint = if (usingPin && explicitFingerprint != null) explicitFingerprint
            else PairingStore.fingerprintFor(context, name)
        if (trustedFingerprint == null) {
            _connectionStatus.value = ConnectionState.Error("Introduce la huella segura de la cámara", retryable = false)
            return
        }
        val auth = when {
            usingPin -> "AUTH_PIN:$clientId:$pin"
            token != null && AccessProtocol.validToken(token) -> "AUTH_TOKEN:$clientId:$token"
            else -> {
                _connectionStatus.value = ConnectionState.Error("Introduce el PIN de la cámara", retryable = false)
                return
            }
        }
        val s = try { SecureTransport.controllerSocket(trustedFingerprint) }
        catch (_: Exception) {
            _connectionStatus.value = ConnectionState.Error("No se pudo iniciar TLS", retryable = false)
            return
        }
        val id = generation
        socket = s // Also close a socket that is still in connect().
        _connectionStatus.value = ConnectionState.Connecting
        scope.launch {
            try {
                s.tcpNoDelay = true
                s.keepAlive = true
                s.soTimeout = 15_000
                s.connect(InetSocketAddress(ip, port), 4_000)
                s.startHandshake() // No PIN, token or other data before the pinned TLS handshake succeeds.
                if (!isCurrent(s, id)) return@launch
                s.getOutputStream().apply { write("$auth\n".toByteArray(Charsets.UTF_8)); flush() }
                readFrames(s, id, name, ip, port, usingPin, trustedFingerprint)
            } catch (_: SSLHandshakeException) {
                if (isCurrent(s, id)) failSession(s, id, "No pudimos verificar la identidad del dispositivo", retryable = false)
            } catch (_: java.net.SocketTimeoutException) {
                if (isCurrent(s, id)) failSession(s, id, "La cámara está tardando en responder")
            } catch (e: Exception) {
                val message = if (_connectionStatus.value == ConnectionState.Connected)
                    "Se perdió la conexión con la cámara" else "No pudimos conectar con la cámara"
                if (isCurrent(s, id)) failSession(s, id, message)
            } finally {
                synchronized(this@ControllerConnection) {
                    if (isCurrent(s, id)) {
                        closeCurrent("La cámara se desconectó")
                        if (_connectionStatus.value !is ConnectionState.Error)
                            _connectionStatus.value = ConnectionState.Disconnected
                    }
                }
                runCatching { s.close() }
            }
        }
    }

    private suspend fun readFrames(s: Socket, id: Long, name: String, ip: String, port: Int, usingPin: Boolean, fingerprint: String) {
        val reader = FrameReader(s.getInputStream())
        while (isCurrent(s, id) && !s.isClosed) {
            val frame = reader.next() ?: break
            if (!isCurrent(s, id)) break
            when (frame) {
                is Frame.Status -> {
                    val message = frame.message
                    val accepted = synchronized(this) {
                        if (!isCurrent(s, id)) return@synchronized false
                        when {
                            _connectionStatus.value == ConnectionState.Connecting -> {
                                when {
                                    message.startsWith("AUTH_OK:") && AccessProtocol.validToken(message.removePrefix("AUTH_OK:")) -> {
                                        PairingStore.remember(context, name, message.removePrefix("AUTH_OK:"), fingerprint)
                                        PairingStore.rememberEndpoint(context, name, ip, port)
                                        _connectionStatus.value = ConnectionState.Connected
                                        MelNotifications.showController(context, true)
                                        true
                                    }
                                    message == "AUTH_FAILED" || message == "AUTH_LOCKED" || message == "AUTH_REQUIRED" -> {
                                        if (message == "AUTH_FAILED" && !usingPin) PairingStore.forget(context, name)
                                        val reason = when (message) {
                                            "AUTH_LOCKED" -> "Demasiados intentos. Espera un minuto."
                                            "AUTH_REQUIRED" -> "La cámara requiere autorización."
                                            else -> if (usingPin) "El código ingresado no es correcto" else "Vuelve a vincular la cámara."
                                        }
                                        failSession(s, id, reason, retryable = false)
                                        false
                                    }
                                    else -> {
                                        failSession(s, id, "Respuesta de autorización inválida", retryable = false)
                                        false
                                    }
                                }
                            }
                            _connectionStatus.value == ConnectionState.Connected -> {
                                if (message.startsWith("DOWNLOAD_ERROR:")) {
                                    failDownload(message.removePrefix("DOWNLOAD_ERROR:"))
                                } else if (!message.startsWith("AUTH_")) {
                                    remote.applyStatus(message)
                                }
                                true
                            }
                            else -> false
                        }
                    }
                    if (!accepted) break
                }
                is Frame.Jpeg -> {
                    if (_connectionStatus.value != ConnectionState.Connected) throw IOException("Imagen sin autorización")
                    val bitmap = withContext(Dispatchers.Default) { remote.decodePreview(frame.bytes) }
                    synchronized(this) {
                        if (isCurrent(s, id) && bitmap != null) {
                            val width = maxOf(bitmap.width, bitmap.height)
                            val height = minOf(bitmap.width, bitmap.height)
                            val ratio = width.toFloat() / height
                            remote.previewAspect.value = when {
                                kotlin.math.abs(ratio - 4f / 3f) < .035f -> "4:3"
                                kotlin.math.abs(ratio - 16f / 9f) < .035f -> "16:9"
                                kotlin.math.abs(ratio - 1f) < .035f -> "1:1"
                                else -> "Visor"
                            }
                            remote.viewfinder.value = bitmap
                        }
                        else bitmap?.recycle()
                    }
                }
                is Frame.File -> {
                    synchronized(this) {
                        if (!isCurrent(s, id) || _connectionStatus.value != ConnectionState.Connected ||
                            (_downloadState.value as? DownloadState.Pending)?.name != frame.name)
                            throw IOException("Archivo no solicitado")
                        downloadTimeout?.cancel()
                        _downloadState.value = DownloadState.Receiving(frame.name, 0f)
                    }
                    // If saving fails, close the stream — the unread bytes must not be parsed as headers.
                    val savedUri = downloads.save(frame.name) { output ->
                        reader.copyFile(frame, output) { received ->
                            synchronized(this) {
                                if (!isCurrent(s, id)) throw IOException("Descarga cancelada")
                                val progress = if (frame.size == 0L) 1f else received.toDouble().div(frame.size).toFloat()
                                _downloadState.value = DownloadState.Receiving(frame.name, progress.coerceIn(0f, 1f))
                            }
                        }
                    }
                    synchronized(this) {
                        if (isCurrent(s, id)) _downloadState.value = DownloadState.Succeeded(frame.name, savedUri)
                    }
                }
            }
        }
    }

    @Synchronized private fun isCurrent(s: Socket, id: Long) = socket === s && generation == id

    @Synchronized private fun failSession(s: Socket, id: Long, reason: String, retryable: Boolean = true) {
        if (!isCurrent(s, id)) return
        closeCurrent(reason)
        _connectionStatus.value = ConnectionState.Error(reason, retryable)
    }

    /** Only invoked under this object's monitor. */
    private fun closeCurrent(reason: String) {
        generation++
        zoomJob?.cancel()
        downloadTimeout?.cancel()
        galleryTimeout?.cancel()
        failDownload(reason)
        val old = socket
        socket = null
        runCatching { old?.close() }
        remote.reset()
        MelNotifications.showController(context, false)
    }

    private fun failDownload(reason: String) {
        downloadTimeout?.cancel()
        _downloadState.value.activeName?.let { _downloadState.value = DownloadState.Failed(it, reason) }
    }

    @Synchronized fun sendCommand(command: String): Boolean {
        if (!command.startsWith("SET_ZOOM:")) zoomJob?.cancel()
        val s = socket ?: return false
        if (_connectionStatus.value != ConnectionState.Connected || command.length > WireProtocol.MAX_COMMAND_BYTES ||
            command.any { it == '\r' || it == '\n' }) return false
        return commands.trySend(QueuedCommand(s, generation, command)).isSuccess
    }

    @Synchronized fun disconnect() {
        manualDisconnect = true
        closeCurrent("Descarga interrumpida")
        _connectionStatus.value = ConnectionState.Disconnected
    }

    @Synchronized fun setZoom(value: Float, immediate: Boolean = false) {
        val (min, max) = remote.zoomLimits.value
        if (!value.isFinite() || value !in min..max) return
        zoomJob?.cancel()
        val id = generation
        zoomJob = scope.launch {
            if (!immediate) delay(45)
            synchronized(this@ControllerConnection) {
                if (generation == id) sendCommand("SET_ZOOM:$value")
            }
        }
    }

    fun focusAt(x: Float, y: Float) {
        if (!x.isFinite() || !y.isFinite()) return
        val (sx, sy) = CameraControls.sensorPoint(x, y, remote.cameraRotation.value)
        sendCommand("FOCUS:$sx:$sy")
    }

    fun setExposure(index: Int) {
        val (min, max) = remote.exposureRange.value
        CameraControls.safeExposure(index, min, max)?.let { sendCommand("SET_EXPOSURE:$it") }
    }

    fun takePhoto(seconds: Int) {
        CameraControls.safeTimer(seconds)?.let {
            sendCommand(if (it == 0) "TAKE_PHOTO" else "TAKE_PHOTO_DELAY:$it")
        }
    }

    @Synchronized fun requestGallery() {
        if (remote.galleryLoading.value) return
        remote.galleryError.value = false
        remote.galleryLoading.value = true
        if (!sendCommand("GET_GALLERY")) {
            remote.galleryLoading.value = false
            remote.galleryError.value = true
            return
        }
        galleryTimeout?.cancel()
        val id = generation
        galleryTimeout = scope.launch {
            delay(12_000)
            synchronized(this@ControllerConnection) {
                if (generation == id && remote.galleryLoading.value) {
                    remote.galleryLoading.value = false
                    remote.galleryError.value = true
                }
            }
        }
    }

    fun requestThumbnail(name: String) {
        if (WireProtocol.validMediaName(name)) sendCommand("GET_THUMB:$name")
    }

    @Synchronized fun requestDownload(name: String): Boolean {
        if (_downloadState.value.activeName != null || _connectionStatus.value != ConnectionState.Connected ||
            !WireProtocol.validMediaName(name) || remote.galleryFiles.value.none { it.name == name }) return false
        val s = socket ?: return false
        val id = generation
        _downloadState.value = DownloadState.Pending(name)
        if (!sendCommand("DOWNLOAD_FILE:$name")) {
            failDownload("No se pudo solicitar el archivo")
            return false
        }
        downloadTimeout = scope.launch {
            delay(20_000)
            synchronized(this@ControllerConnection) {
                if (isCurrent(s, id) && _downloadState.value == DownloadState.Pending(name))
                    failSession(s, id, "La cámara no respondió a la descarga")
            }
        }
        return true
    }

    @Synchronized fun acknowledgeDownload(state: DownloadState) {
        if (_downloadState.value == state && (state is DownloadState.Succeeded || state is DownloadState.Failed))
            _downloadState.value = DownloadState.Idle
    }

    fun setRotation(rotation: Int) { remote.cameraRotation.value = ((rotation % 360) + 360) % 360 }
}
