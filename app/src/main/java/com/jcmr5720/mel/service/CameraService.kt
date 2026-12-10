package com.jcmr5720.mel.service

import android.Manifest
import android.content.pm.PackageManager
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.jcmr5720.mel.camera.CameraControls
import com.jcmr5720.mel.camera.engine.CameraEngine
import com.jcmr5720.mel.camera.engine.CaptureProfile
import com.jcmr5720.mel.camera.engine.SensorCapabilities
import com.jcmr5720.mel.camera.engine.OwnerOptics
import com.jcmr5720.mel.media.CameraGalleryStore
import com.jcmr5720.mel.media.CameraMedia
import com.jcmr5720.mel.net.NsdHelper
import com.jcmr5720.mel.net.PairingStore
import com.jcmr5720.mel.net.AccessProtocol
import com.jcmr5720.mel.net.AuthRateLimiter
import com.jcmr5720.mel.net.protocol.WireProtocol
import com.jcmr5720.mel.net.security.SecureTransport
import javax.net.ssl.SSLSocket
import com.jcmr5720.mel.notification.MelNotifications
import com.jcmr5720.mel.notification.MelCameraTile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.channels.Channel
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket

class CameraService : Service(), LifecycleOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    private lateinit var nsdHelper: NsdHelper
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var activeClientSocket: Socket? = null
    private val clientLock = Any()
    private val sockets = java.util.Collections.synchronizedSet(mutableSetOf<Socket>())

    private lateinit var engine: CameraEngine
    private lateinit var gallery: CameraGalleryStore
    @Volatile
    private var isStreamingEnabled = true
    private var telemetryJob: kotlinx.coroutines.Job? = null
    @Volatile private var pendingPhoto: Job? = null
    @Volatile private var gallerySnapshot: Map<String, CameraMedia> = emptyMap()

    private val writeLock = Any()
    private data class StatusPacket(val client: Socket, val message: String)
    private val statuses = Channel<StatusPacket>(128)
    @Volatile private var activeClientAuthorized = false
    private val authLimiter = AuthRateLimiter()
    private val pendingCount = java.util.concurrent.atomic.AtomicInteger(0)

    @Volatile
    private var isWritingFrame = false

    companion object {
        private const val TAG = "CameraService"

        // Exposing service state to Local UI
        val isRunning = MutableStateFlow(false)
        val cameraReady = MutableStateFlow(false)
        val serviceError = MutableStateFlow<String?>(null)
        val serverPort = MutableStateFlow(0)
        val clientConnected = MutableStateFlow(false)
        val pairingCode = MutableStateFlow("------")
        val cameraFingerprint = MutableStateFlow("")
        val clientIp = MutableStateFlow<String?>(null)
        val isRecording = MutableStateFlow(false)
        val systemMessage = MutableStateFlow<String?>(null)
        val captureFeedback = MutableStateFlow<String?>(null)
        private val mutableSensorCapabilities = MutableStateFlow<SensorCapabilities?>(null)
        internal val sensorCapabilities = mutableSensorCapabilities.asStateFlow()
        internal data class LocalPreviewFrame(val jpeg: ByteArray, val rotation: Int)
        private val localPreviewLock = Any()
        private var ownerPreviewToken: Any? = null
        private val mutableLocalPreview = MutableStateFlow<LocalPreviewFrame?>(null)
        internal val localPreview = mutableLocalPreview.asStateFlow()

        internal fun setOwnerPreviewVisible(visible: Boolean) {
            synchronized(localPreviewLock) {
                ownerPreviewToken = if (visible && isRunning.value && cameraReady.value) Any() else null
                mutableLocalPreview.value = null
            }
        }
        @Volatile private var instance: CameraService? = null

        fun forgetAllControllers(context: Context) {
            val service = instance
            if (service != null) synchronized(service.clientLock) {
                PairingStore.revokeAllControllers(context)
                pairingCode.value = java.security.SecureRandom().nextInt(1_000_000).toString().padStart(6, '0')
                service.closeActiveClient()
            } else PairingStore.revokeAllControllers(context)
        }

        // Called only by the visible owner UI. Never starts a service or a camera session.
        internal fun takeLocalPhoto() {
            instance?.runOwnerCapture(record = false)
        }

        internal fun toggleLocalRecording() {
            instance?.runOwnerCapture(record = true)
        }

        // These controls are invoked exclusively from the owner's visible local UI.
        // Do not expose them through the remote command dispatcher.
        internal fun readOwnerOptics(): OwnerOptics? =
            instance?.takeIf { it.canUseOwnerOptics() }?.engine?.ownerOptics()

        internal fun setOwnerZoom(value: Float, done: (Boolean) -> Unit) =
            applyOwnerOptics(done) { engine, callback -> engine.ownerSetZoom(value, callback) }

        internal fun setOwnerExposure(value: Int, done: (Boolean) -> Unit) =
            applyOwnerOptics(done) { engine, callback -> engine.ownerSetExposure(value, callback) }

        internal fun focusOwnerCenter(done: (Boolean) -> Unit) =
            applyOwnerOptics(done) { engine, callback -> engine.ownerFocusCenter(callback) }

        private fun applyOwnerOptics(
            done: (Boolean) -> Unit,
            action: (CameraEngine, (Boolean) -> Unit) -> Unit
        ) {
            val service = instance ?: return done(false)
            ContextCompat.getMainExecutor(service).execute {
                if (!service.canUseOwnerOptics()) {
                    done(false)
                    return@execute
                }
                action(service.engine) { applied ->
                    done(applied && service.canUseOwnerOptics())
                }
            }
        }

        internal fun readCaptureProfile(context: Context): CaptureProfile =
            CaptureProfile.fromStored(context.getSharedPreferences("owner_capture", Context.MODE_PRIVATE)
                .getString("quality_profile", null))

        internal fun setCaptureProfile(context: Context, profile: CaptureProfile): Boolean {
            if (instance != null || isRunning.value) return false
            context.getSharedPreferences("owner_capture", Context.MODE_PRIVATE)
                .edit().putString("quality_profile", profile.name).apply()
            return true
        }

        fun start(context: Context) {
            val intent = Intent(context, CameraService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            setOwnerPreviewVisible(false)
            val intent = Intent(context, CameraService::class.java)
            context.stopService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        nsdHelper = NsdHelper(this)
        gallery = CameraGalleryStore(contentResolver)
        cameraReady.value = false
        serviceError.value = null
        captureFeedback.value = null
        mutableSensorCapabilities.value = null
        setOwnerPreviewVisible(false)
        engine = CameraEngine(this, this,
            { cameraReady.value && activeClientAuthorized && isStreamingEnabled && !isWritingFrame },
            ::writeFrameToClient, { sendFeedbackToClient(it) },
            messageCallback@{ message ->
                if (instance !== this) return@messageCallback
                systemMessage.value = message
                when {
                    message == "Photo captured successfully" -> captureFeedback.value = "Foto guardada en DCIM/Mel"
                    message == "Photo capture failed" -> captureFeedback.value = "No se pudo guardar la foto"
                    message == "Recording video..." -> captureFeedback.value = "Grabación en curso"
                    message == "Video saved successfully" -> captureFeedback.value = "Video guardado en DCIM/Mel"
                    message.startsWith("Recording failed") -> captureFeedback.value = "La grabación terminó con un error"
                }
                if (message.startsWith("Camera bind error")) {
                    cameraReady.value = false
                    serviceError.value = "No se pudo iniciar la cámara. Revisa los permisos e inténtalo nuevamente."
                    isRunning.value = false
                    closeActiveClient()
                    stopSelf()
                }
            }, { if (instance === this) isRecording.value = it },
            { available ->
                if (instance === this) {
                    cameraReady.value = available && isRunning.value
                    if (!cameraReady.value) setOwnerPreviewVisible(false)
                }
            },
            interruptedCallback@{
                if (instance !== this) return@interruptedCallback
                cameraReady.value = false
                serviceError.value = "Cámara no disponible. Revisa permisos y otras aplicaciones; vuelve a activar MEL desde este teléfono."
                isRunning.value = false
                closeActiveClient()
                stopSelf()
            },
            { synchronized(localPreviewLock) {
                if (instance === this && isRunning.value && cameraReady.value) ownerPreviewToken else null
            } },
            { token, jpeg, rotation ->
                synchronized(localPreviewLock) {
                    if (instance === this && isRunning.value && cameraReady.value && ownerPreviewToken === token) {
                        mutableLocalPreview.value = LocalPreviewFrame(jpeg, rotation)
                    }
                }
            },
            { capabilities ->
                if (instance === this) mutableSensorCapabilities.value =
                    capabilities.takeIf { isRunning.value && cameraReady.value }
            }, readCaptureProfile(this))
        instance = this
        pairingCode.value = java.security.SecureRandom().nextInt(1_000_000).toString().padStart(6, '0')
        isRunning.value = true
        MelCameraTile.notifyStateChanged(this)
        systemMessage.value = "Starting service..."

        startForegroundServiceWithNotification()

        serviceScope.launch {
            for (packet in statuses) {
                if (packet.client !== activeClientSocket || !activeClientAuthorized) continue
                try { sendStatusToSocket(packet.client, packet.message) }
                catch (e: IOException) { closeActiveClient(packet.client) }
            }
        }
        startServerSocket()
        engine.setupCamera()
        startTelemetryUpdates()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun canUseOwnerOptics(): Boolean =
        instance === this && isRunning.value && cameraReady.value &&
            !activeClientAuthorized && !clientConnected.value &&
            !engine.isBusy && pendingPhoto?.isActive != true

    private fun runOwnerCapture(record: Boolean) {
        ContextCompat.getMainExecutor(this).execute {
            if (instance !== this || !isRunning.value || !cameraReady.value) return@execute
            if (record && isRecording.value) {
                runCatching { engine.stopRecording() }.onFailure {
                    captureFeedback.value = "No se pudo detener la grabación"
                }
                return@execute
            }
            if (engine.isBusy || pendingPhoto?.isActive == true) {
                captureFeedback.value = "Espera a que termine la captura actual"
                return@execute
            }
            captureFeedback.value = if (record) "Preparando video…" else "Capturando foto…"
            runCatching {
                if (record) engine.startRecording() else engine.takePhoto()
            }.onFailure {
                captureFeedback.value = "No se pudo iniciar la captura"
            }
        }
    }

    private fun startForegroundServiceWithNotification() {
        MelNotifications.markCameraStarted(this)
        val notification = MelNotifications.cameraForeground(this, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                MelNotifications.CAMERA_FOREGROUND_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
            )
        } else {
            startForeground(MelNotifications.CAMERA_FOREGROUND_ID, notification)
        }
    }

    private fun updateCameraNotification() {
        if (isRunning.value) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED) return
            getSystemService(NotificationManager::class.java).notify(
                MelNotifications.CAMERA_FOREGROUND_ID,
                MelNotifications.cameraForeground(this, clientConnected.value)
            )
        }
    }

    private fun startServerSocket() {
        serviceScope.launch {
            try {
                val identity = SecureTransport.cameraIdentity()
                val server = identity.listen()
                cameraFingerprint.value = identity.fingerprint
                serverSocket = server
                if (!isActive || !isRunning.value) { server.close(); return@launch }
                val port = server.localPort
                serverPort.value = port
                Log.d(TAG, "Server socket listening on port $port")
                systemMessage.value = "Server listening on port $port"

                nsdHelper.registerService(port)

                while (isActive) {
                    val socket = server.accept()
                    handleClient(socket)
                }
            } catch (e: Exception) {
                if (isActive && isRunning.value) {
                    Log.e(TAG, "Server socket error", e)
                    systemMessage.value = "No se pudo iniciar el servidor seguro"
                    serviceError.value = "No se pudo iniciar la conexión segura."
                    stopSelf()
                }
            }
        }
    }

    private fun handleClient(socket: Socket) {
        // Un cliente sin autenticar no interrumpe nunca el visor autorizado.
        if (pendingCount.incrementAndGet() > 3) {
            pendingCount.decrementAndGet()
            socket.close()
            return
        }
        if (!isRunning.value) { socket.close(); pendingCount.decrementAndGet(); return }
        sockets.add(socket)
        serviceScope.launch(Dispatchers.IO) {
            val handshakeDeadline = launch {
                delay(20_000)
                runCatching { socket.close() }
            }
            var pending = true
            var authorized = false
            var failures = 0
            val address = socket.inetAddress.hostAddress ?: "unknown"
            try {
                socket.tcpNoDelay = true
                socket.soTimeout = 7000
                (socket as SSLSocket).startHandshake()
                val authDeadline = android.os.SystemClock.elapsedRealtime() + 20_000L
                val reader = socket.getInputStream().buffered()
                while (isActive && !socket.isClosed) {
                    val line = WireProtocol.readLine(reader, WireProtocol.MAX_COMMAND_BYTES) ?: break
                    if (!authorized) {
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now > authDeadline) break
                        var reject = ""
                        synchronized(clientLock) {
                            if (!isRunning.value) return@synchronized
                            if (authLimiter.isBlocked(address, now)) {
                                reject = "AUTH_LOCKED"
                            } else {
                                val attempt = AccessProtocol.parse(line.trim())
                                val token = when (attempt) {
                                    is AccessProtocol.Attempt.Pin ->
                                        if (attempt.pin == pairingCode.value)
                                            PairingStore.authorizeClient(this@CameraService, attempt.clientId)
                                        else null
                                    is AccessProtocol.Attempt.Token ->
                                        if (PairingStore.isAuthorized(this@CameraService, attempt.clientId, attempt.token))
                                            attempt.token
                                        else null
                                    null -> null
                                }
                                if (token == null) {
                                    failures++
                                    reject = if (authLimiter.recordFailure(address, now)) "AUTH_LOCKED" else "AUTH_FAILED"
                                } else {
                                    closeActiveClient()
                                    // No other writer can access the new socket until it is promoted.
                                    WireProtocol.writeStatus(socket.getOutputStream(), "AUTH_OK:$token")
                                    activeClientSocket = socket
                                    activeClientAuthorized = true
                                    isStreamingEnabled = true
                                    clientConnected.value = true
                                    clientIp.value = address
                                }
                            }
                        }
                        if (!isRunning.value) break
                        if (reject.isNotEmpty()) {
                            WireProtocol.writeStatus(socket.getOutputStream(), reject)
                            if (reject == "AUTH_LOCKED" || failures >= 3) break
                            continue
                        }
                        handshakeDeadline.cancel()
                        socket.soTimeout = 0
                        authorized = true
                        pendingCount.decrementAndGet()
                        pending = false
                        authLimiter.clear(address)
                        systemMessage.value = "Controlador conectado"
                        updateCameraNotification()
                        onCameraThread(socket, requireReady = false) { engine.sendCameraDetails() }
                    } else {
                        if (activeClientSocket !== socket) break
                        handleCommand(socket, line.trim())
                    }
                }
            } catch (e: java.net.SocketTimeoutException) {
                Log.d(TAG, "Autorización expirada: $address")
            } catch (e: IOException) {
                Log.d(TAG, "Cliente desconectado: $address")
            } finally {
                handshakeDeadline.cancel()
                sockets.remove(socket)
                if (pending) pendingCount.decrementAndGet()
                closeActiveClient(socket)
                try { socket.close() } catch (_: IOException) {}
            }
        }
    }

    private fun closeActiveClient(expectedSocket: Socket? = null) {
        synchronized(clientLock) {
            if (expectedSocket != null && activeClientSocket !== expectedSocket) return
            activeClientSocket?.let {
                try { it.close() } catch (_: IOException) {}
            }
            activeClientSocket = null
            gallerySnapshot = emptyMap()
            pendingPhoto?.cancel()
            pendingPhoto = null
            activeClientAuthorized = false
            clientConnected.value = false
            clientIp.value = null
            systemMessage.value = "Controlador desconectado"
            updateCameraNotification()
        }
    }

    private fun sendStatusToSocket(client: Socket, status: String) {
        synchronized(writeLock) {
            if (client.isClosed) return
            WireProtocol.writeStatus(client.getOutputStream(), status)
        }
    }

    private fun onCameraThread(socket: Socket, requireReady: Boolean = true, action: () -> Unit) {
        ContextCompat.getMainExecutor(this).execute {
            if (activeClientSocket === socket && activeClientAuthorized && isRunning.value && (!requireReady || cameraReady.value)) {
                runCatching(action).onFailure { Log.w(TAG, "Camera command failed", it) }
            }
        }
    }

    private fun handleCommand(socket: Socket, command: String) {
        if (!isRunning.value || activeClientSocket !== socket || !activeClientAuthorized) return
        when {
            command == "TAKE_PHOTO" -> onCameraThread(socket) { schedulePhoto(socket, 0) }
            command.startsWith("TAKE_PHOTO_DELAY:") -> command.substringAfter(':').toIntOrNull()
                ?.let(CameraControls::safeTimer)?.let { seconds -> onCameraThread(socket) { schedulePhoto(socket, seconds) } }
            command == "CANCEL_TIMER" -> onCameraThread(socket) {
                pendingPhoto?.cancel()
                pendingPhoto = null
                sendFeedbackToClient("TIMER:0", socket)
            }
            command.startsWith("FOCUS:") -> {
                val parts = command.substringAfter(':').split(':')
                val x = parts.getOrNull(0)?.toFloatOrNull()
                val y = parts.getOrNull(1)?.toFloatOrNull()
                if (x != null && y != null && x.isFinite() && y.isFinite() && x in 0f..1f && y in 0f..1f)
                    onCameraThread(socket) { engine.focusAt(x, y) }
            }
            command.startsWith("SET_EXPOSURE:") -> command.substringAfter(':').toIntOrNull()
                ?.let { value -> onCameraThread(socket) { engine.setExposure(value) } }
            command == "START_RECORDING" -> onCameraThread(socket) {
                if (pendingPhoto?.isActive != true) engine.startRecording()
            }
            command == "STOP_RECORDING" -> onCameraThread(socket) { engine.stopRecording() }
            command == "PAUSE_STREAM" -> isStreamingEnabled = false
            command == "RESUME_STREAM" -> isStreamingEnabled = true
            command == "SET_ASPECT:4:3" || command == "SET_ASPECT:16:9" -> onCameraThread(socket) {
                if (pendingPhoto?.isActive != true) engine.setAspect(command.endsWith("16:9"))
            }
            command == "TOGGLE_TORCH" -> onCameraThread(socket) { engine.toggleTorch() }
            command == "GET_GALLERY" -> {
                try {
                    val files = gallery.list()
                    gallerySnapshot = files.associateBy { it.name }
                    val message = "GALLERY_LIST:" + files.joinToString(",") { "${it.name}|${it.size}|${it.mime}" }
                    if (message.toByteArray(Charsets.UTF_8).size <= WireProtocol.MAX_FRAME_BYTES - 7) {
                        sendFeedbackToClient(message, socket)
                        // Separate additive status preserves 1.4 list compatibility.
                        val meta = "GALLERY_META:" + files.joinToString(",") {
                            "${it.name}|${it.date * 1000}|${it.durationMillis ?: -1}"
                        }
                        if (meta.toByteArray(Charsets.UTF_8).size <= WireProtocol.MAX_FRAME_BYTES - 7)
                            sendFeedbackToClient(meta, socket)
                    } else sendFeedbackToClient("GALLERY_ERROR", socket)
                } catch (e: Exception) {
                    Log.w(TAG, "Gallery unavailable", e)
                    sendFeedbackToClient("GALLERY_ERROR", socket)
                }
            }
            command.startsWith("GET_THUMB:") -> {
                val name = command.substringAfter(':')
                if (WireProtocol.validMediaName(name)) sendThumbnail(socket, name)
            }
            command.startsWith("DOWNLOAD_FILE:") -> downloadFile(socket, command.substringAfter(':'))
            command.startsWith("SET_CAMERA:") -> command.substringAfter(':').toIntOrNull()
                ?.let { index -> onCameraThread(socket) { engine.selectCamera(index) } }
            command.startsWith("SET_ZOOM:") -> command.substringAfter(':').toFloatOrNull()
                ?.let { value -> onCameraThread(socket) { engine.setZoom(value) } }
            else -> Log.w(TAG, "Unknown command")
        }
    }

    private fun schedulePhoto(socket: Socket, seconds: Int) {
        if (engine.isBusy || pendingPhoto?.isActive == true) return
        if (seconds == 0) { engine.takePhoto(); return }
        pendingPhoto = serviceScope.launch(Dispatchers.Main) {
            for (remaining in seconds downTo 1) {
                if (activeClientSocket !== socket) return@launch
                sendFeedbackToClient("TIMER:$remaining", socket)
                delay(1000)
            }
            if (activeClientSocket === socket) {
                sendFeedbackToClient("TIMER:0", socket)
                if (cameraReady.value && isRunning.value) engine.takePhoto()
            }
        }
    }

    private fun writeFrameToClient(jpegBytes: ByteArray) {
        if (!cameraReady.value || !isRunning.value || !activeClientAuthorized || !isStreamingEnabled) return
        if (isWritingFrame) return
        val client = activeClientSocket ?: return
        if (client.isClosed) return

        isWritingFrame = true
        serviceScope.launch(Dispatchers.IO) {
            try {
                synchronized(writeLock) {
                    if (!cameraReady.value || !isRunning.value || client !== activeClientSocket || !activeClientAuthorized) return@synchronized
                    WireProtocol.writeFrame(client.getOutputStream(), "image/jpeg", jpegBytes)
                }
            } catch (e: IOException) {
                Log.e(TAG, "Error writing frame to client, disconnecting", e)
                closeActiveClient(client)
            } finally {
                isWritingFrame = false
            }
        }
    }

    private fun sendFeedbackToClient(message: String, expectedSocket: Socket? = null) {
        if (!activeClientAuthorized) return
        val client = expectedSocket ?: activeClientSocket ?: return
        if (client !== activeClientSocket) return
        if (message.toByteArray(Charsets.UTF_8).size > WireProtocol.MAX_FRAME_BYTES - 7) {
            Log.w(TAG, "Status exceeds protocol limit")
            return
        }
        // Bounded FIFO: controls retain their order even while a file is being sent.
        if (!statuses.trySend(StatusPacket(client, message)).isSuccess) {
            serviceScope.launch { closeActiveClient(client) }
        }
    }

    override fun onDestroy() {
        isRunning.value = false
        cameraReady.value = false
        setOwnerPreviewVisible(false)
        instance = null
        MelCameraTile.notifyStateChanged(this)
        runCatching { engine.close() }.onFailure { Log.w(TAG, "Camera cleanup failed", it) }
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED

        // Cleanup telemetry
        telemetryJob?.cancel()

        // Cleanup networking
        nsdHelper.unregisterService()
        closeActiveClient()
        synchronized(sockets) { sockets.forEach { runCatching { it.close() } }; sockets.clear() }
        serverSocket?.let {
            try {
                it.close()
            } catch (e: Exception) {
                Log.e(TAG, "Error closing server socket", e)
            }
        }

        // Cleanup CameraX
        statuses.close()
        serviceJob.cancel()
        isRecording.value = false
        captureFeedback.value = null
        mutableSensorCapabilities.value = null
        serverPort.value = 0
        cameraFingerprint.value = ""
        super.onDestroy()
        MelNotifications.showCameraIdle(this)
    }

    private fun startTelemetryUpdates() {
        telemetryJob = serviceScope.launch {
            while (isActive) {
                if (clientConnected.value) {
                    runCatching { DeviceTelemetry.read(this@CameraService) }
                        .onSuccess { sendFeedbackToClient(it) }
                }
                kotlinx.coroutines.delay(5000)
            }
        }
    }

    private fun sendThumbnail(socket: Socket, name: String) {
        // The command loop bounds outstanding requests, avoiding an unbounded thumbnail queue.
        try {
            val target = gallerySnapshot[name] ?: return
            gallery.thumbnail(target)?.let { sendFeedbackToClient("THUMB:$name|$it", socket) }
        } catch (e: Exception) {
            Log.d(TAG, "Thumbnail unavailable", e)
        }
    }

    private fun downloadFile(socket: Socket, name: String) {
        var headerSent = false
        try {
            val target = if (WireProtocol.validMediaName(name)) gallery.list().find { it.name == name } else null
            if (target == null) { sendFeedbackToClient("DOWNLOAD_ERROR:File not found", socket); return }
            val input = gallery.open(target)
            if (input == null) { sendFeedbackToClient("DOWNLOAD_ERROR:Cannot open stream", socket); return }
            input.use {
                synchronized(writeLock) {
                    if (activeClientSocket !== socket || !activeClientAuthorized) return
                    val output = socket.getOutputStream()
                    headerSent = true
                    WireProtocol.writeFileHeader(output, target.name, target.size)
                    WireProtocol.copyExactly(it, output, target.size)
                    output.flush()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "File transfer failed", e)
            // After FILE_START, only file bytes are legal until Content-Length is reached.
            if (headerSent) closeActiveClient(socket)
            else sendFeedbackToClient("DOWNLOAD_ERROR:Transfer failed", socket)
        }
    }
}
