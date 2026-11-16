package com.jcmr5720.mel.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.MediaStore
import android.util.Log
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.jcmr5720.mel.MainActivity
import com.jcmr5720.mel.camera.YuvToJpegConverter
import com.jcmr5720.mel.camera.CameraControls
import com.jcmr5720.mel.net.NsdHelper
import com.jcmr5720.mel.net.PairingStore
import com.jcmr5720.mel.net.AccessProtocol
import com.jcmr5720.mel.net.AuthRateLimiter
import com.jcmr5720.mel.notification.MelNotifications
import com.jcmr5720.mel.notification.MelCameraTile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import java.util.concurrent.TimeUnit
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

class CameraService : Service(), LifecycleOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    private lateinit var nsdHelper: NsdHelper
    private var serverSocket: ServerSocket? = null
    private var activeClientSocket: Socket? = null

    // CameraX use cases
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var camera: androidx.camera.core.Camera? = null
    private var activeCameraIndex = 0
    @Volatile
    private var isStreamingEnabled = true
    private var telemetryJob: kotlinx.coroutines.Job? = null
    private var isFlashEnabled = false
    private var pendingPhoto: Job? = null
    @Volatile private var gallerySnapshot: Map<String, GalleryFile> = emptyMap()

    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val writeLock = Any()
    @Volatile private var activeClientAuthorized = false
    private val authLimiter = AuthRateLimiter()
    private val pendingCount = java.util.concurrent.atomic.AtomicInteger(0)

    @Volatile
    private var isWritingFrame = false
    private var lastFrameEncodeMs = 0L

    companion object {
        private const val TAG = "CameraService"
        private const val NOTIFICATION_ID = 2001
        private const val CHANNEL_ID = "camera_service_channel"

        // Exposing service state to Local UI
        val isRunning = MutableStateFlow(false)
        val serverPort = MutableStateFlow(0)
        val clientConnected = MutableStateFlow(false)
        val pairingCode = MutableStateFlow("------")
        val clientIp = MutableStateFlow<String?>(null)
        val isRecording = MutableStateFlow(false)
        val systemMessage = MutableStateFlow<String?>(null)
        @Volatile private var instance: CameraService? = null

        fun forgetAllControllers(context: Context) {
            PairingStore.revokeAllControllers(context)
            instance?.closeActiveClient()
            pairingCode.value = java.security.SecureRandom().nextInt(1_000_000).toString().padStart(6, '0')
        }

        fun start(context: Context) {
            val intent = Intent(context, CameraService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, CameraService::class.java)
            context.stopService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        nsdHelper = NsdHelper(this)
        instance = this
        pairingCode.value = java.security.SecureRandom().nextInt(1_000_000).toString().padStart(6, '0')
        isRunning.value = true
        MelCameraTile.notifyStateChanged(this)
        systemMessage.value = "Starting service..."

        startForegroundServiceWithNotification()

        startServerSocket()
        setupCamera()
        startTelemetryUpdates()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundServiceWithNotification() {
        MelNotifications.markCameraStarted(this)
        val notification = MelNotifications.cameraForeground(this, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                MelNotifications.CAMERA_FOREGROUND_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            )
        } else {
            startForeground(MelNotifications.CAMERA_FOREGROUND_ID, notification)
        }
    }

    private fun updateCameraNotification() {
        if (isRunning.value) {
            getSystemService(NotificationManager::class.java).notify(
                MelNotifications.CAMERA_FOREGROUND_ID,
                MelNotifications.cameraForeground(this, clientConnected.value)
            )
        }
    }

    private fun startServerSocket() {
        serviceScope.launch {
            try {
                val server = ServerSocket(0) // ephemeral port
                serverSocket = server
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
                Log.e(TAG, "Server socket error or closed", e)
                systemMessage.value = "Server error: ${e.localizedMessage}"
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
        serviceScope.launch(Dispatchers.IO) {
            var pending = true
            var authorized = false
            var failures = 0
            val address = socket.inetAddress.hostAddress ?: "unknown"
            try {
                socket.tcpNoDelay = true
                socket.soTimeout = 7000
                val reader = socket.getInputStream().bufferedReader()
                while (isActive && !socket.isClosed) {
                    val line = reader.readLine() ?: break
                    if (line.length > 512) break
                    if (!authorized) {
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (authLimiter.isBlocked(address, now)) {
                            sendStatusToSocket(socket, "AUTH_LOCKED")
                            break
                        }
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
                            val blocked = authLimiter.recordFailure(address, now)
                            sendStatusToSocket(socket, if (blocked) "AUTH_LOCKED" else "AUTH_FAILED")
                            if (blocked || failures >= 3) break
                            continue
                        }
                        synchronized(writeLock) {
                            closeActiveClient()
                            sendStatusToSocket(socket, "AUTH_OK:$token")
                            activeClientSocket = socket
                            activeClientAuthorized = true
                            isStreamingEnabled = true
                            clientConnected.value = true
                            clientIp.value = address
                        }
                        socket.soTimeout = 0
                        authorized = true
                        pendingCount.decrementAndGet()
                        pending = false
                        authLimiter.clear(address)
                        systemMessage.value = "Controlador conectado"
                        updateCameraNotification()
                        sendCameraDetails()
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
                if (pending) pendingCount.decrementAndGet()
                closeActiveClient(socket)
                try { socket.close() } catch (_: IOException) {}
            }
        }
    }

    private fun closeActiveClient(expectedSocket: Socket? = null) {
        synchronized(writeLock) {
            if (expectedSocket != null && activeClientSocket !== expectedSocket) return
            activeClientSocket?.let {
                try { it.close() } catch (_: IOException) {}
            }
            activeClientSocket = null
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
            val payload = "STATUS:$status".toByteArray(Charsets.UTF_8)
            val header = "--frame\r\nContent-Type: text/plain\r\nContent-Length: ${payload.size}\r\n\r\n"
            val output = client.getOutputStream()
            output.write(header.toByteArray(Charsets.UTF_8))
            output.write(payload)
            // El límite adicional permite procesar la respuesta sin esperar video.
            output.write("\r\n--frame\r\n".toByteArray(Charsets.UTF_8))
            output.flush()
        }
    }

    private fun handleCommand(socket: Socket, command: String) {
        if (activeClientSocket !== socket || !activeClientAuthorized) return
        when {
            command == "TAKE_PHOTO" -> schedulePhoto(0)
            command.startsWith("TAKE_PHOTO_DELAY:") -> {
                command.substringAfter("TAKE_PHOTO_DELAY:").toIntOrNull()
                    ?.let { CameraControls.safeTimer(it) }
                    ?.let { schedulePhoto(it) }
            }
            command == "CANCEL_TIMER" -> {
                pendingPhoto?.cancel()
                pendingPhoto = null
                sendFeedbackToClient("TIMER:0")
            }
            command.startsWith("FOCUS:") -> {
                val values = command.substringAfter("FOCUS:").split(":")
                val x = values.getOrNull(0)?.toFloatOrNull()
                val y = values.getOrNull(1)?.toFloatOrNull()
                if (x != null && y != null && x.isFinite() && y.isFinite() &&
                    x in 0f..1f && y in 0f..1f) {
                    ContextCompat.getMainExecutor(this).execute { focusAt(x, y) }
                }
            }
            command.startsWith("SET_EXPOSURE:") -> {
                val value = command.substringAfter("SET_EXPOSURE:").toIntOrNull()
                if (value != null) {
                    ContextCompat.getMainExecutor(this).execute { setExposure(value) }
                }
            }
            command == "START_RECORDING" -> startRecording()
            command == "STOP_RECORDING" -> stopRecording()
            command == "PAUSE_STREAM" -> {
                isStreamingEnabled = false
                Log.d(TAG, "Viewfinder streaming paused")
            }
            command == "RESUME_STREAM" -> {
                isStreamingEnabled = true
                Log.d(TAG, "Viewfinder streaming resumed")
            }
            command == "TOGGLE_TORCH" -> {
                isFlashEnabled = !isFlashEnabled
                sendFeedbackToClient("TORCH_STATE:$isFlashEnabled")
                // For photos, flash fires only at the moment of capture (see
                // takePhoto()'s ImageCapture.flashMode) rather than staying lit as a
                // torch. A continuous torch is only correct while actively recording,
                // since a video can't use a discrete per-frame flash pulse.
                if (activeRecording != null) {
                    ContextCompat.getMainExecutor(this).execute {
                        camera?.cameraControl?.enableTorch(isFlashEnabled)
                    }
                }
            }
            command == "GET_GALLERY" -> {
                serviceScope.launch(Dispatchers.IO) {
                    val files = getGalleryFiles()
                    gallerySnapshot = files.associateBy { it.name }
                    val listStr = files.map { "${it.name}|${it.size}|${it.mime}" }.joinToString(",")
                    sendFeedbackToClient("GALLERY_LIST:$listStr")
                }
            }
            command.startsWith("GET_THUMB:") -> {
                val name = command.removePrefix("GET_THUMB:")
                if (name.length in 1..120 && !name.contains('/') && !name.contains('\\')) {
                    sendThumbnail(name)
                }
            }
            command.startsWith("DOWNLOAD_FILE:") -> {
                val fileName = command.removePrefix("DOWNLOAD_FILE:")
                downloadFile(fileName)
            }
            command.startsWith("SET_CAMERA:") -> {
                val index = command.substringAfter("SET_CAMERA:").toIntOrNull()
                if (index != null) {
                    activeCameraIndex = index
                    ContextCompat.getMainExecutor(this).execute {
                        setupCamera()
                    }
                }
            }
            command.startsWith("SET_ZOOM:") -> {
                val zoomVal = command.substringAfter("SET_ZOOM:").toFloatOrNull()
                if (zoomVal != null) {
                    ContextCompat.getMainExecutor(this).execute {
                        camera?.cameraControl?.setZoomRatio(zoomVal)
                    }
                }
            }
            else -> Log.w(TAG, "Unknown command: $command")
        }
    }

    private fun focusAt(x: Float, y: Float) {
        val cam = camera ?: return
        try {
            val analysis = imageAnalysis ?: return
            val point = SurfaceOrientedMeteringPointFactory(1f, 1f, analysis).createPoint(x, y)
            val action = FocusMeteringAction.Builder(
                point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
            ).setAutoCancelDuration(5, TimeUnit.SECONDS).build()
            val future = cam.cameraControl.startFocusAndMetering(action)
            future.addListener({
                try {
                    sendFeedbackToClient(if (future.get().isFocusSuccessful) "FOCUS:OK" else "FOCUS:UNCONFIRMED")
                } catch (_: Exception) {
                    sendFeedbackToClient("FOCUS:UNAVAILABLE")
                }
            }, ContextCompat.getMainExecutor(this))
        } catch (e: Exception) {
            Log.w(TAG, "Enfoque no disponible", e)
            sendFeedbackToClient("FOCUS:UNAVAILABLE")
        }
    }

    private fun setExposure(requested: Int) {
        val cam = camera ?: return
        val state = cam.cameraInfo.exposureState
        if (!state.isExposureCompensationSupported) return
        val range = state.exposureCompensationRange
        val index = CameraControls.safeExposure(requested, range.lower, range.upper) ?: return
        try {
            val future = cam.cameraControl.setExposureCompensationIndex(index)
            future.addListener({
                try {
                    sendFeedbackToClient("EXPOSURE_VAL:${future.get()}")
                } catch (e: Exception) {
                    Log.w(TAG, "Exposición no disponible", e)
                }
            }, ContextCompat.getMainExecutor(this))
        } catch (e: Exception) {
            Log.w(TAG, "Error ajustando exposición", e)
        }
    }

    private fun schedulePhoto(seconds: Int) {
        if (activeRecording != null || pendingPhoto?.isActive == true) return
        if (seconds == 0) {
            ContextCompat.getMainExecutor(this).execute { takePhoto() }
            return
        }
        pendingPhoto = serviceScope.launch {
            try {
                for (remaining in seconds downTo 1) {
                    sendFeedbackToClient("TIMER:$remaining")
                    delay(1000)
                }
                sendFeedbackToClient("TIMER:0")
                ContextCompat.getMainExecutor(this@CameraService).execute { takePhoto() }
            } finally {
                pendingPhoto = null
            }
        }
    }

    private fun writeFrameToClient(jpegBytes: ByteArray) {
        if (!activeClientAuthorized || !isStreamingEnabled) return
        if (isWritingFrame) return
        val client = activeClientSocket ?: return
        if (client.isClosed) return

        isWritingFrame = true
        serviceScope.launch(Dispatchers.IO) {
            try {
                synchronized(writeLock) {
                    if (client !== activeClientSocket || !activeClientAuthorized) return@synchronized
                    val outputStream = client.getOutputStream()
                    val header = "--frame\r\nContent-Type: image/jpeg\r\nContent-Length: ${jpegBytes.size}\r\n\r\n"
                    outputStream.write(header.toByteArray(Charsets.UTF_8))
                    outputStream.write(jpegBytes)
                    outputStream.write("\r\n".toByteArray(Charsets.UTF_8))
                    outputStream.flush()
                }
            } catch (e: IOException) {
                Log.e(TAG, "Error writing frame to client, disconnecting", e)
                closeActiveClient(client)
            } finally {
                isWritingFrame = false
            }
        }
    }

    @OptIn(ExperimentalGetImage::class)
    private fun setupCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                val provider = cameraProviderFuture.get()
                cameraProvider = provider

                val available = provider.availableCameraInfos
                if (activeCameraIndex < 0 || activeCameraIndex >= available.size) {
                    activeCameraIndex = 0
                }
                val targetInfo = available.getOrNull(activeCameraIndex)
                val cameraSelector = if (targetInfo != null) {
                    CameraSelector.Builder()
                        .addCameraFilter { cameraInfos ->
                            cameraInfos.filter { it == targetInfo }
                        }
                        .build()
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                // 1. Viewfinder stream (low latency analysis)
                // setTargetResolution is only a hint CameraX can ignore entirely; on some
                // devices/hardware levels it was falling back to a square (1:1) analysis
                // stream instead of 4:3. ResolutionSelector's AspectRatioStrategy actually
                // constrains the aspect ratio of the stream CameraX picks.
                val resolutionSelector = androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                    .setAspectRatioStrategy(androidx.camera.core.resolutionselector.AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        androidx.camera.core.resolutionselector.ResolutionStrategy(
                            android.util.Size(960, 720),
                            androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        )
                    )
                    .build()
                imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                imageAnalysis!!.setAnalyzer(cameraExecutor) { imageProxy ->
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (!activeClientAuthorized || !isStreamingEnabled ||
                        isWritingFrame || now - lastFrameEncodeMs < 42L) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    lastFrameEncodeMs = now
                    try {
                        // Preview optimizada: 24 fps como máximo; los originales
                        // siguen usando ImageCapture en máxima calidad.
                        YuvToJpegConverter.convertYuvToJpeg(imageProxy, 65)
                            ?.let { writeFrameToClient(it) }
                    } finally {
                        imageProxy.close()
                    }
                }

                // 2. High-res snapshots
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .build()

                // 3. Local recording engine
                val recorder = Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(Quality.UHD, FallbackStrategy.higherQualityOrLowerThan(Quality.HIGHEST)))
                    .build()
                videoCapture = VideoCapture.withOutput(recorder)

                provider.unbindAll()
                val boundCamera = provider.bindToLifecycle(
                    this,
                    cameraSelector,
                    imageAnalysis,
                    imageCapture,
                    videoCapture
                )
                camera = boundCamera

                sendCameraDetails()

                boundCamera.cameraInfo.zoomState.observe(this) { state ->
                    sendFeedbackToClient("ZOOM_VAL:${state.zoomRatio}")
                }

                // Unified flash/torch state is managed via isFlashEnabled setting

                systemMessage.value = "Camera bound and ready"
                Log.d(TAG, "Camera setup successfully bound")
            } catch (e: Exception) {
                Log.e(TAG, "Error setting up camera", e)
                systemMessage.value = "Camera bind error: ${e.localizedMessage}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @OptIn(androidx.camera.camera2.interop.ExperimentalCamera2Interop::class)
    private fun getPhysicalZoomPresets(cameraInfo: androidx.camera.core.CameraInfo): List<Float> {
        val presets = mutableListOf<Float>()
        try {
            val camera2Info = Camera2CameraInfo.from(cameraInfo)
            val logicalCameraId = camera2Info.cameraId
            val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val characteristics = cameraManager.getCameraCharacteristics(logicalCameraId)

            // Track (focalLength, sensorWidthMm) pairs rather than bare focal lengths.
            // A longer focal length on a physically smaller sensor crops further, so raw
            // focal-length ratios alone understate zoom for lenses with a different sensor
            // size (e.g. a telephoto lens marketed as "5x" can have a focal length only
            // ~2.6x the main lens's, with its smaller sensor accounting for the rest).
            val lensSpecs = mutableListOf<Pair<Float, Float>>()

            fun collectLensSpecs(specs: CameraCharacteristics) {
                val lengths = specs.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                val sensorWidth = specs.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)?.width
                if (lengths != null && sensorWidth != null && sensorWidth > 0f) {
                    lengths.forEach { lensSpecs.add(it to sensorWidth) }
                }
            }

            collectLensSpecs(characteristics)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                for (physicalId in characteristics.physicalCameraIds) {
                    collectLensSpecs(cameraManager.getCameraCharacteristics(physicalId))
                }
            }

            // Keep one sensor width per distinct focal length (the first/primary physical
            // id for that lens — some devices expose extra binned-resolution variants of
            // the same lens under separate physical ids with identical focal lengths).
            val uniqueLensSpecs = lensSpecs.distinctBy { it.first }
            if (uniqueLensSpecs.isNotEmpty()) {
                val focalLengths = uniqueLensSpecs.map { it.first }
                // Baseline standard focal length (normally between 3.5mm and 6.0mm)
                val baselineFocal = focalLengths.firstOrNull { it in 3.5f..6.0f }
                    ?: focalLengths.firstOrNull { it >= 3.0f }
                    ?: focalLengths.first()
                val baselineSpec = uniqueLensSpecs.first { it.first == baselineFocal }
                val baselineCropRatio = baselineSpec.first / baselineSpec.second

                for ((focal, sensorWidth) in uniqueLensSpecs) {
                    val ratio = (focal / sensorWidth) / baselineCropRatio
                    // Round to one decimal place, e.g. 0.5, 1.0
                    val roundedRatio = Math.round(ratio * 10f) / 10f
                    // Trust this corrected ratio for the main lens and any wider-angle
                    // lens (ultra-wide), where it's reliably accurate. A longer lens's
                    // true marketed zoom factor depends on vendor tuning beyond simple
                    // crop math, so leave that to the digital zoom fallback below,
                    // which supplies clean round numbers (2x, 5x) instead.
                    if (roundedRatio in 0.2f..1.05f && !presets.contains(roundedRatio)) {
                        presets.add(roundedRatio)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error calculating physical zoom presets", e)
        }

        // Ensure 1.0f is always present
        if (!presets.contains(1.0f)) {
            presets.add(1.0f)
        }

        // Add helpful digital/telephoto zoom levels (e.g., 2.0x, 5.0x) if they fit inside bounds and are not covered
        cameraInfo.zoomState.value?.let { state ->
            val maxZoom = state.maxZoomRatio
            if (maxZoom >= 2.0f && presets.none { Math.abs(it - 2.0f) < 0.2f }) {
                presets.add(2.0f)
            }
            if (maxZoom >= 5.0f && presets.none { Math.abs(it - 5.0f) < 0.2f }) {
                presets.add(5.0f)
            }
        }
        
        return presets.sorted()
    }

    private fun sendCameraDetails() {
        if (!activeClientAuthorized) return
        val provider = cameraProvider ?: return
        val available = provider.availableCameraInfos
        val cameraNames = available.mapIndexed { index, info ->
            val lensFacing = info.lensFacing
            val facingName = when (lensFacing) {
                CameraSelector.LENS_FACING_BACK -> "Back Camera"
                CameraSelector.LENS_FACING_FRONT -> "Front Camera"
                CameraSelector.LENS_FACING_EXTERNAL -> "External Camera"
                else -> "Camera"
            }
            "$facingName $index"
        }.joinToString(",")

        sendFeedbackToClient("CAMERA_LIST:$cameraNames")
        sendFeedbackToClient("CAMERA_INDEX:$activeCameraIndex")
        sendFeedbackToClient("TORCH_STATE:$isFlashEnabled")

        camera?.let { cam ->
            sendFeedbackToClient("CAMERA_ROTATION:${cam.cameraInfo.sensorRotationDegrees}")
            cam.cameraInfo.zoomState.value?.let { state ->
                sendFeedbackToClient("ZOOM_LIMITS:${state.minZoomRatio}:${state.maxZoomRatio}")
                sendFeedbackToClient("ZOOM_VAL:${state.zoomRatio}")
            }
            val presets = getPhysicalZoomPresets(cam.cameraInfo)
            sendFeedbackToClient("ZOOM_PRESETS:${presets.joinToString(",")}")
            val exposure = cam.cameraInfo.exposureState
            if (exposure.isExposureCompensationSupported) {
                val range = exposure.exposureCompensationRange
                sendFeedbackToClient("EXPOSURE_RANGE:${range.lower}:${range.upper}:${exposure.exposureCompensationIndex}")
            }
        }
    }

    private fun takePhoto() {
        // Reject a stray photo request that arrives while a recording is already
        // active — mirrors the same guard startRecording() uses, closing the race
        // where a client's TAKE_PHOTO can cross in-flight with a just-started recording.
        if (activeRecording != null) return
        val capture = imageCapture ?: return
        capture.flashMode = if (isFlashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "IMG_${System.currentTimeMillis()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Mel")
        }

        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        ).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    systemMessage.value = "Photo captured successfully"
                    sendFeedbackToClient("PHOTO_SUCCESS: ${outputFileResults.savedUri}")
                    Log.d(TAG, "Photo saved to ${outputFileResults.savedUri}")
                }

                override fun onError(exception: ImageCaptureException) {
                    systemMessage.value = "Photo capture failed"
                    sendFeedbackToClient("PHOTO_ERROR: ${exception.localizedMessage}")
                    Log.e(TAG, "Photo error", exception)
                }
            }
        )
    }

    private fun startRecording() {
        val capture = videoCapture ?: return
        if (activeRecording != null) return

        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "REC_${System.currentTimeMillis()}.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/Mel")
        }

        val mediaStoreOutput = MediaStoreOutputOptions.Builder(
            contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(contentValues).build()

        val recordingBuilder = capture.output.prepareRecording(this, mediaStoreOutput)

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            recordingBuilder.withAudioEnabled()
        }

        activeRecording = recordingBuilder.start(ContextCompat.getMainExecutor(this)) { recordEvent ->
            when (recordEvent) {
                is VideoRecordEvent.Start -> {
                    isRecording.value = true
                    systemMessage.value = "Recording video..."
                    sendFeedbackToClient("RECORD_STARTED")
                    if (isFlashEnabled) {
                        camera?.cameraControl?.enableTorch(true)
                    }
                }
                is VideoRecordEvent.Finalize -> {
                    isRecording.value = false
                    activeRecording = null
                    camera?.cameraControl?.enableTorch(false)
                    // The torch was only ever turned on here because flash was enabled
                    // for this recording; clear that preference and tell the client so
                    // neither side thinks flash is still armed (which would otherwise
                    // fire an unexpected flash pulse on the next photo capture).
                    if (isFlashEnabled) {
                        isFlashEnabled = false
                        sendFeedbackToClient("TORCH_STATE:$isFlashEnabled")
                    }
                    if (recordEvent.hasError()) {
                        systemMessage.value = "Recording failed: ${recordEvent.error}"
                        sendFeedbackToClient("RECORD_ERROR: ${recordEvent.error}")
                        Log.e(TAG, "Video recording error: ${recordEvent.error}")
                    } else {
                        systemMessage.value = "Video saved successfully"
                        sendFeedbackToClient("RECORD_FINISHED: ${recordEvent.outputResults.outputUri}")
                        Log.d(TAG, "Video saved to ${recordEvent.outputResults.outputUri}")
                    }
                }
            }
        }
    }

    private fun stopRecording() {
        activeRecording?.let {
            it.stop()
            activeRecording = null
        }
    }

    private fun sendFeedbackToClient(message: String) {
        if (!activeClientAuthorized) return
        val client = activeClientSocket ?: return
        serviceScope.launch(Dispatchers.IO) {
            try {
                if (activeClientSocket === client && activeClientAuthorized) {
                    sendStatusToSocket(client, message)
                }
            } catch (e: IOException) {
                Log.w(TAG, "No se pudo enviar el estado al controlador", e)
                closeActiveClient(client)
            }
        }
    }

    override fun onDestroy() {
        isRunning.value = false
        instance = null
        MelCameraTile.notifyStateChanged(this)
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED

        // Cleanup telemetry
        telemetryJob?.cancel()

        // Cleanup networking
        nsdHelper.unregisterService()
        closeActiveClient()
        serverSocket?.let {
            try {
                it.close()
            } catch (e: Exception) {
                Log.e(TAG, "Error closing server socket", e)
            }
        }

        // Cleanup CameraX
        cameraProvider?.unbindAll()
        cameraExecutor.shutdown()
        serviceJob.cancel()
        super.onDestroy()
        MelNotifications.showCameraIdle(this)
    }

    private fun startTelemetryUpdates() {
        telemetryJob = serviceScope.launch {
            while (isActive) {
                if (clientConnected.value) {
                    val battery = getBatteryPercentage()
                    val charging = isBatteryCharging()
                    val disk = getAvailableDiskSpace()
                    sendFeedbackToClient("TELEMETRY:$battery:$charging:$disk")
                }
                kotlinx.coroutines.delay(5000)
            }
        }
    }

    private fun getBatteryPercentage(): Int {
        val batteryIntent = registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level == -1 || scale == -1) return 100
        return ((level.toFloat() / scale.toFloat()) * 100.0f).toInt()
    }

    private fun isBatteryCharging(): Boolean {
        val batteryIntent = registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val status = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == android.os.BatteryManager.BATTERY_STATUS_CHARGING || status == android.os.BatteryManager.BATTERY_STATUS_FULL
    }

    private fun getAvailableDiskSpace(): String {
        return try {
            val path = android.os.Environment.getExternalStorageDirectory()
            val stat = android.os.StatFs(path.path)
            val bytesAvailable = stat.blockSizeLong * stat.availableBlocksLong
            val gb = bytesAvailable.toFloat() / (1024f * 1024f * 1024f)
            String.format("%.1f GB free", gb)
        } catch (e: Exception) {
            "Unknown space"
        }
    }

    private fun getGalleryFiles(): List<GalleryFile> {
        val files = mutableListOf<GalleryFile>()
        val projection = arrayOf(
            android.provider.MediaStore.MediaColumns._ID,
            android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
            android.provider.MediaStore.MediaColumns.SIZE,
            android.provider.MediaStore.MediaColumns.DATE_ADDED,
            android.provider.MediaStore.MediaColumns.MIME_TYPE
        )

        // Query Images
        contentResolver.query(
            android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            "${android.provider.MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf("%DCIM/Mel%"),
            "${android.provider.MediaStore.MediaColumns.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.MediaColumns.SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.MediaColumns.MIME_TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol)
                val size = cursor.getLong(sizeCol)
                val mime = cursor.getString(mimeCol)
                val uri = android.content.ContentUris.withAppendedId(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                files.add(GalleryFile(name, size, mime, uri.toString()))
            }
        }

        // Query Videos
        contentResolver.query(
            android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection,
            "${android.provider.MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf("%DCIM/Mel%"),
            "${android.provider.MediaStore.MediaColumns.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.MediaColumns.SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.MediaColumns.MIME_TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol)
                val size = cursor.getLong(sizeCol)
                val mime = cursor.getString(mimeCol)
                val uri = android.content.ContentUris.withAppendedId(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                files.add(GalleryFile(name, size, mime, uri.toString()))
            }
        }

        return files
    }

    private fun sendThumbnail(fileName: String) {
        serviceScope.launch(Dispatchers.IO) {
            try {
                val target = gallerySnapshot[fileName] ?: return@launch
                val uri = android.net.Uri.parse(target.uriString)
                val bitmap = contentResolver.loadThumbnail(uri, android.util.Size(160, 160), null)
                val out = java.io.ByteArrayOutputStream(12 * 1024)
                try {
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 48, out)
                } finally {
                    bitmap.recycle()
                }
                val bytes = out.toByteArray()
                if (bytes.size in 1..60_000 && activeClientAuthorized) {
                    val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                    sendFeedbackToClient("THUMB:$fileName|$b64")
                }
            } catch (e: Exception) {
                Log.d(TAG, "Miniatura no disponible: $fileName", e)
            }
        }
    }

    private fun downloadFile(fileName: String) {
        val files = getGalleryFiles()
        val target = files.find { it.name == fileName }
        if (target == null) {
            sendFeedbackToClient("DOWNLOAD_ERROR:File not found")
            return
        }

        serviceScope.launch(Dispatchers.IO) {
            try {
                val uri = android.net.Uri.parse(target.uriString)
                val inputStream = contentResolver.openInputStream(uri)
                if (inputStream == null) {
                    sendFeedbackToClient("DOWNLOAD_ERROR:Cannot open stream")
                    return@launch
                }

                synchronized(writeLock) {
                    val outputStream = activeClientSocket?.getOutputStream() ?: return@synchronized
                    val payload = "FILE_START:${target.name}:${target.size}"
                    val header = "--frame\r\nContent-Type: text/plain\r\nContent-Length: ${payload.length}\r\n\r\n"
                    outputStream.write(header.toByteArray(Charsets.UTF_8))
                    outputStream.write(payload.toByteArray(Charsets.UTF_8))
                    outputStream.write("\r\n".toByteArray(Charsets.UTF_8))
                    outputStream.flush()

                    // Stream raw binary file block directly
                    inputStream.use { input ->
                        input.copyTo(outputStream)
                    }
                    outputStream.flush()
                }
                Log.d(TAG, "File sent successfully: $fileName")
            } catch (e: Exception) {
                Log.e(TAG, "File send error", e)
                sendFeedbackToClient("DOWNLOAD_ERROR:${e.localizedMessage}")
            }
        }
    }
}

data class GalleryFile(
    val name: String,
    val size: Long,
    val mime: String,
    val uriString: String
)
