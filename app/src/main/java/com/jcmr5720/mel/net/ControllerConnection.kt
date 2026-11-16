package com.jcmr5720.mel.net

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.Base64
import com.jcmr5720.mel.camera.CameraControls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.jcmr5720.mel.notification.MelNotifications
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

class ControllerConnection(private val context: Context) {
    private var socket: Socket? = null
    private val connectionJob = SupervisorJob()
    private val connectionScope = CoroutineScope(Dispatchers.IO + connectionJob)
    private val commandMutex = Mutex()
    private var zoomJob: Job? = null
    private val connectionGeneration = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var connectedDeviceName: String? = null
    @Volatile private var connectedEndpoint: Pair<String, Int>? = null
    @Volatile private var manualDisconnect = false

    val canAutoReconnect: Boolean get() = !manualDisconnect

    fun enableAutoReconnect() { manualDisconnect = false }

    private val _viewfinderState = MutableStateFlow<Bitmap?>(null)
    val viewfinderState = _viewfinderState.asStateFlow()

    private val _connectionStatus = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionStatus = _connectionStatus.asStateFlow()

    private val _cameraStatus = MutableStateFlow<String>("Idle")
    val cameraStatus = _cameraStatus.asStateFlow()

    private val _availableCameras = MutableStateFlow<List<String>>(emptyList())
    val availableCameras = _availableCameras.asStateFlow()

    private val _activeCameraIndex = MutableStateFlow<Int>(0)
    val activeCameraIndex = _activeCameraIndex.asStateFlow()

    private val _zoomLimits = MutableStateFlow<Pair<Float, Float>>(1.0f to 1.0f)
    val zoomLimits = _zoomLimits.asStateFlow()

    private val _currentZoom = MutableStateFlow<Float>(1.0f)
    val currentZoom = _currentZoom.asStateFlow()

    private val _zoomPresets = MutableStateFlow<List<Float>>(listOf(0.5f, 1.0f, 2.0f, 5.0f))
    val zoomPresets = _zoomPresets.asStateFlow()

    private val _cameraRotation = MutableStateFlow<Int>(0)
    val cameraRotation = _cameraRotation.asStateFlow()

    private val _isTorchOn = MutableStateFlow<Boolean>(false)
    val isTorchOn = _isTorchOn.asStateFlow()

    private val _batteryLevel = MutableStateFlow<Int>(100)
    val batteryLevel = _batteryLevel.asStateFlow()

    private val _isCharging = MutableStateFlow<Boolean>(false)
    val isCharging = _isCharging.asStateFlow()

    private val _diskSpace = MutableStateFlow<String>("")
    val diskSpace = _diskSpace.asStateFlow()

    private val _galleryFiles = MutableStateFlow<List<GalleryFile>>(emptyList())
    val galleryFiles = _galleryFiles.asStateFlow()
    private val _galleryThumbnails = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val galleryThumbnails = _galleryThumbnails.asStateFlow()
    private val _exposureRange = MutableStateFlow(0 to 0)
    val exposureRange = _exposureRange.asStateFlow()
    private val _exposureValue = MutableStateFlow(0)
    val exposureValue = _exposureValue.asStateFlow()
    private val _timerRemaining = MutableStateFlow(0)
    val timerRemaining = _timerRemaining.asStateFlow()
    private val _focusFeedback = MutableStateFlow<String?>(null)
    val focusFeedback = _focusFeedback.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Float>(0f)
    val downloadProgress = _downloadProgress.asStateFlow()

    private val _isDownloading = MutableStateFlow<Boolean>(false)
    val isDownloading = _isDownloading.asStateFlow()

    private val _downloadError = MutableStateFlow<String?>(null)
    val downloadError = _downloadError.asStateFlow()

    sealed interface ConnectionState {
        object Disconnected : ConnectionState
        object Connecting : ConnectionState
        object Connected : ConnectionState
        data class Error(val message: String, val retryable: Boolean = true) : ConnectionState
    }

    companion object {
        private const val TAG = "ControllerConnection"
    }

    /** El PIN solo se solicita al emparejar por primera vez. */
    fun connect(name: String, ip: String, port: Int, pin: String = "") {
        disconnect()
        manualDisconnect = false
        val token = PairingStore.tokenFor(context, name)
        val clientId = PairingStore.clientId(context)
        val generation = connectionGeneration.get()
        val auth = when {
            pin.matches(Regex("[0-9]{6}")) -> "AUTH_PIN:$clientId:$pin"
            !token.isNullOrEmpty() -> "AUTH_TOKEN:$clientId:$token"
            else -> {
                _connectionStatus.value = ConnectionState.Error(
                    "Introduce el PIN del teléfono cámara para emparejar.", retryable = false
                )
                return
            }
        }

        connectedDeviceName = name
        connectedEndpoint = ip to port
        _connectionStatus.value = ConnectionState.Connecting
        connectionScope.launch {
            val s = Socket()
            try {
                s.tcpNoDelay = true
                s.keepAlive = true
                s.soTimeout = 15000
                s.connect(InetSocketAddress(ip, port), 4000)
                if (connectionGeneration.get() != generation) {
                    s.close()
                    return@launch
                }
                socket = s
                s.getOutputStream().write("$auth\n".toByteArray(Charsets.UTF_8))
                s.getOutputStream().flush()
                readMjpegStream(s)
            } catch (e: Exception) {
                if (socket === s || socket == null) {
                    _connectionStatus.value = ConnectionState.Error(
                        e.localizedMessage ?: "No se pudo conectar"
                    )
                    MelNotifications.showController(context, false)
                }
                Log.e(TAG, "Connection failed", e)
            } finally {
                if (socket === s) {
                    socket = null
                    if (_connectionStatus.value !is ConnectionState.Error) {
                        _connectionStatus.value = ConnectionState.Disconnected
                    }
                    MelNotifications.showController(context, false)
                }
                try { s.close() } catch (_: IOException) { }
            }
        }
    }

    private suspend fun readMjpegStream(s: Socket) {
        val inputStream = BufferedInputStream(s.getInputStream())
        val boundary = "--frame".toByteArray(Charsets.UTF_8)
        
        fun findSequence(data: ByteArray, sequence: ByteArray, start: Int, end: Int): Int {
            if (end - start < sequence.size) return -1
            for (i in start..end - sequence.size) {
                var found = true
                for (j in sequence.indices) {
                    if (data[i + j] != sequence[j]) {
                        found = false
                        break
                    }
                }
                if (found) return i
            }
            return -1
        }

        val buffer = ByteArray(2 * 1024 * 1024) // 2MB buffer
        var bufferLength = 0
        val temp = ByteArray(4096)

        try {
            while (connectionScope.isActive && !s.isClosed) {
                val read = inputStream.read(temp)
                if (read == -1) break

                if (bufferLength + read > buffer.size) {
                    Log.w(TAG, "Buffer overflow: resetting bufferLength")
                    bufferLength = 0 // safeguard against overflow
                }
                System.arraycopy(temp, 0, buffer, bufferLength, read)
                bufferLength += read

                var processedIndex = 0
                while (true) {
                    val firstBoundaryIndex = findSequence(buffer, boundary, processedIndex, bufferLength)
                    if (firstBoundaryIndex == -1) break

                    // Check for FILE_START marker right after firstBoundaryIndex (within 150 bytes)
                    val fileStartBytes = "FILE_START:".toByteArray(Charsets.UTF_8)
                    val markerIndex = findSequence(buffer, fileStartBytes, firstBoundaryIndex, minOf(firstBoundaryIndex + 150, bufferLength))
                    if (markerIndex != -1) {
                        val crlf = "\r\n".toByteArray(Charsets.UTF_8)
                        val lineEndIndex = findSequence(buffer, crlf, markerIndex, bufferLength)
                        if (lineEndIndex == -1) {
                            // We don't have the full FILE_START line yet, wait for more data
                            break
                        }

                        val metaStr = String(buffer, markerIndex, lineEndIndex - markerIndex, Charsets.UTF_8)
                        val nameEnd = metaStr.lastIndexOf(':')
                        if (nameEnd != -1 && nameEnd > "FILE_START:".length) {
                            val fileName = metaStr.substring("FILE_START:".length, nameEnd)
                            val fileSize = metaStr.substring(nameEnd + 1).toLongOrNull() ?: 0L

                            val fileDataStart = lineEndIndex + 2
                            val bytesAlreadyRead = bufferLength - fileDataStart
                            val bytesToWriteFromBuffer = minOf(bytesAlreadyRead.toLong(), fileSize).toInt()

                            _isDownloading.value = true
                            _downloadError.value = null
                            _downloadProgress.value = 0f

                            try {
                                val resolver = context.contentResolver
                                val contentValues = android.content.ContentValues().apply {
                                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                                    val mimeType = when {
                                        fileName.endsWith(".mp4", ignoreCase = true) -> "video/mp4"
                                        fileName.endsWith(".jpg", ignoreCase = true) || fileName.endsWith(".jpeg", ignoreCase = true) -> "image/jpeg"
                                        fileName.endsWith(".png", ignoreCase = true) -> "image/png"
                                        else -> "image/jpeg"
                                    }
                                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mimeType)
                                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/Camera")
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                        put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                                    }
                                }

                                val collectionUri = if (fileName.endsWith(".mp4", ignoreCase = true)) {
                                    android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                                } else {
                                    android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                                }

                                val uri = resolver.insert(collectionUri, contentValues)
                                if (uri == null) {
                                    throw IOException("Failed to create MediaStore entry")
                                }

                                try {
                                    resolver.openOutputStream(uri)?.use { fos ->
                                        if (bytesToWriteFromBuffer > 0) {
                                            fos.write(buffer, fileDataStart, bytesToWriteFromBuffer)
                                        }

                                        var remaining = fileSize - bytesToWriteFromBuffer
                                        val downloadBuffer = ByteArray(64 * 1024)
                                        while (remaining > 0) {
                                            val toRead = minOf(remaining, downloadBuffer.size.toLong()).toInt()
                                            val readBytes = inputStream.read(downloadBuffer, 0, toRead)
                                            if (readBytes == -1) {
                                                throw IOException("Socket closed during file transfer")
                                            }
                                            fos.write(downloadBuffer, 0, readBytes)
                                            remaining -= readBytes
                                            _downloadProgress.value = (fileSize - remaining).toFloat() / fileSize
                                        }
                                    } ?: throw IOException("Failed to open output stream")

                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                        contentValues.clear()
                                        contentValues.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                                        resolver.update(uri, contentValues, null, null)
                                    }
                                } catch (e: Exception) {
                                    resolver.delete(uri, null, null)
                                    throw e
                                }

                                _downloadProgress.value = 1.0f
                                Log.d(TAG, "File downloaded successfully via MediaStore to DCIM/Camera: $fileName")
                            } catch (e: Exception) {
                                Log.e(TAG, "Error downloading file", e)
                                _downloadError.value = e.localizedMessage ?: "Failed to save file"
                            } finally {
                                _isDownloading.value = false
                            }

                            processedIndex = fileDataStart + bytesToWriteFromBuffer
                            continue
                        }
                    }

                    val nextBoundaryIndex = findSequence(buffer, boundary, firstBoundaryIndex + boundary.size, bufferLength)
                    if (nextBoundaryIndex == -1) break

                    // Decodificar directamente desde el búfer de red: sin copias JPEG.
                    val jpegStartIndex = findSequence(
                        buffer, byteArrayOf(0xFF.toByte(), 0xD8.toByte()),
                        firstBoundaryIndex, nextBoundaryIndex
                    )
                    if (jpegStartIndex != -1) {
                        val bitmap = withContext(Dispatchers.Default) {
                            try {
                                val options = BitmapFactory.Options().apply {
                                    inPreferredConfig = Bitmap.Config.RGB_565
                                }
                                val raw = BitmapFactory.decodeByteArray(
                                    buffer, jpegStartIndex, nextBoundaryIndex - jpegStartIndex, options
                                )
                                if (raw == null) null
                                else {
                                    val angle = ((_cameraRotation.value % 360) + 360) % 360
                                    if (angle == 0) raw
                                    else {
                                        val matrix = android.graphics.Matrix().apply {
                                            postRotate(angle.toFloat())
                                        }
                                        val rotated = Bitmap.createBitmap(
                                            raw, 0, 0, raw.width, raw.height, matrix, true
                                        )
                                        if (rotated !== raw) raw.recycle()
                                        rotated
                                    }
                                }
                            } catch (_: OutOfMemoryError) { null }
                        }
                        if (bitmap != null) _viewfinderState.value = bitmap
                    } else {
                        // Check for inline status feedback
                        try {
                            val text = String(buffer, firstBoundaryIndex, nextBoundaryIndex - firstBoundaryIndex, Charsets.UTF_8)
                            if (text.contains("STATUS:")) {
                                val statusMessage = text.substringAfter("STATUS:").substringBefore("\r").substringBefore("\n").trim()
                                Log.d(TAG, "Parsed inline status message: $statusMessage")
                                when {
                                    statusMessage.startsWith("AUTH_OK:") -> {
                                        val issuedToken = statusMessage.removePrefix("AUTH_OK:")
                                        connectedDeviceName?.let { name ->
                                            PairingStore.remember(context, name, issuedToken)
                                            connectedEndpoint?.let { endpoint ->
                                                PairingStore.rememberEndpoint(context, name, endpoint.first, endpoint.second)
                                            }
                                        }
                                        _connectionStatus.value = ConnectionState.Connected
                                        MelNotifications.showController(context, true)
                                    }
                                    statusMessage == "AUTH_FAILED" -> {
                                        connectedDeviceName?.let { PairingStore.forget(context, it) }
                                        _connectionStatus.value = ConnectionState.Error(
                                            "Autorización rechazada. Comprueba el PIN en la cámara.",
                                            retryable = false
                                        )
                                        MelNotifications.showController(context, false)
                                    }
                                    statusMessage == "AUTH_LOCKED" -> {
                                        _connectionStatus.value = ConnectionState.Error("Demasiados intentos. Espera un minuto.", retryable = false)
                                    }
                                    statusMessage == "AUTH_REQUIRED" -> {
                                        _connectionStatus.value = ConnectionState.Error("La cámara requiere autorización.", retryable = false)
                                    }
                                    statusMessage.startsWith("EXPOSURE_RANGE:") -> {
                                        val numbers = statusMessage.removePrefix("EXPOSURE_RANGE:").split(":").mapNotNull { it.toIntOrNull() }
                                        if (numbers.size == 3 && numbers[0] <= numbers[1]) {
                                            _exposureRange.value = numbers[0] to numbers[1]
                                            _exposureValue.value = numbers[2].coerceIn(numbers[0], numbers[1])
                                        }
                                    }
                                    statusMessage.startsWith("EXPOSURE_VAL:") -> {
                                        statusMessage.removePrefix("EXPOSURE_VAL:").toIntOrNull()?.let { _exposureValue.value = it }
                                    }
                                    statusMessage.startsWith("TIMER:") -> {
                                        statusMessage.removePrefix("TIMER:").toIntOrNull()?.let { _timerRemaining.value = it.coerceIn(0, 10) }
                                    }
                                    statusMessage.startsWith("FOCUS:") -> {
                                        _focusFeedback.value = statusMessage.removePrefix("FOCUS:")
                                    }
                                    statusMessage.startsWith("THUMB:") -> {
                                        val value = statusMessage.removePrefix("THUMB:")
                                        val name = value.substringBefore('|')
                                        val b64 = value.substringAfter('|', "")
                                        if (name.isNotBlank() && b64.length in 20..120000) {
                                            try {
                                                val bytes = Base64.decode(b64, Base64.DEFAULT)
                                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bitmap ->
                                                    _galleryThumbnails.value = (_galleryThumbnails.value + (name to bitmap))
                                                        .entries.toList().takeLast(80).associate { it.key to it.value }
                                                }
                                            } catch (e: Exception) {
                                                Log.w(TAG, "Miniatura no válida", e)
                                            }
                                        }
                                    }
                                    statusMessage.startsWith("CAMERA_LIST:") -> {
                                        val listStr = statusMessage.removePrefix("CAMERA_LIST:")
                                        _availableCameras.value = listStr.split(",").filter { it.isNotEmpty() }
                                    }
                                    statusMessage.startsWith("CAMERA_INDEX:") -> {
                                        val idx = statusMessage.removePrefix("CAMERA_INDEX:").toIntOrNull()
                                        if (idx != null) {
                                            _activeCameraIndex.value = idx
                                        }
                                    }
                                    statusMessage.startsWith("CAMERA_ROTATION:") -> {
                                        val rot = statusMessage.removePrefix("CAMERA_ROTATION:").toIntOrNull()
                                        if (rot != null) {
                                            _cameraRotation.value = rot
                                        }
                                    }
                                    statusMessage.startsWith("ZOOM_LIMITS:") -> {
                                        val parts = statusMessage.removePrefix("ZOOM_LIMITS:").split(":")
                                        val min = parts.getOrNull(0)?.toFloatOrNull() ?: 1.0f
                                        val max = parts.getOrNull(1)?.toFloatOrNull() ?: 1.0f
                                        _zoomLimits.value = min to max
                                    }
                                    statusMessage.startsWith("ZOOM_VAL:") -> {
                                        val zoomVal = statusMessage.removePrefix("ZOOM_VAL:").toFloatOrNull()
                                        if (zoomVal != null) {
                                            _currentZoom.value = zoomVal
                                        }
                                    }
                                    statusMessage.startsWith("ZOOM_PRESETS:") -> {
                                        val listStr = statusMessage.removePrefix("ZOOM_PRESETS:")
                                        val presets = listStr.split(",")
                                            .mapNotNull { it.toFloatOrNull() }
                                        if (presets.isNotEmpty()) {
                                            _zoomPresets.value = presets
                                        }
                                    }
                                    statusMessage.startsWith("TORCH_STATE:") -> {
                                        val isOn = statusMessage.removePrefix("TORCH_STATE:").toBoolean()
                                        _isTorchOn.value = isOn
                                    }
                                    statusMessage.startsWith("TELEMETRY:") -> {
                                        val parts = statusMessage.removePrefix("TELEMETRY:").split(":")
                                        _batteryLevel.value = parts.getOrNull(0)?.toIntOrNull() ?: 100
                                        _isCharging.value = parts.getOrNull(1)?.toBoolean() ?: false
                                        _diskSpace.value = parts.getOrNull(2) ?: ""
                                    }
                                    statusMessage.startsWith("GALLERY_LIST:") -> {
                                        val listStr = statusMessage.removePrefix("GALLERY_LIST:")
                                        _galleryThumbnails.value = emptyMap()
                                        _galleryFiles.value = if (listStr.isEmpty()) emptyList() else {
                                            listStr.split(",").filter { it.isNotEmpty() }.map { fileStr ->
                                                val fileParts = fileStr.split("|")
                                                val name = fileParts.getOrNull(0) ?: ""
                                                val size = fileParts.getOrNull(1)?.toLongOrNull() ?: 0L
                                                val mime = fileParts.getOrNull(2) ?: ""
                                                GalleryFile(name, size, mime)
                                            }
                                        }
                                    }
                                    statusMessage.startsWith("DOWNLOAD_ERROR:") -> {
                                        val errorMsg = statusMessage.removePrefix("DOWNLOAD_ERROR:")
                                        _downloadError.value = errorMsg
                                        _isDownloading.value = false
                                    }
                                    else -> {
                                        _cameraStatus.value = statusMessage
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to parse inline text message", e)
                        }
                    }

                    processedIndex = nextBoundaryIndex
                }

                // Shift remaining unprocessed data to the start of the buffer
                if (processedIndex > 0) {
                    val remaining = bufferLength - processedIndex
                    if (remaining > 0) {
                        System.arraycopy(buffer, processedIndex, buffer, 0, remaining)
                    }
                    bufferLength = remaining
                }
            }
        } catch (e: IOException) {
            Log.e(TAG, "MJPEG stream read error", e)
        }
    }

    /** Mantiene orden de comandos y evita escribir concurrentemente en el socket. */
    private suspend fun writeCommand(command: String) {
        commandMutex.withLock {
            val s = socket ?: return@withLock
            if (s.isClosed || _connectionStatus.value !is ConnectionState.Connected) return@withLock
            try {
                s.getOutputStream().write((command + "\n").toByteArray(Charsets.UTF_8))
                s.getOutputStream().flush()
            } catch (e: IOException) {
                Log.e(TAG, "Command failed", e)
                _connectionStatus.value = ConnectionState.Error("Se perdió la conexión")
                MelNotifications.showController(context, false)
            }
        }
    }

    fun sendCommand(command: String) {
        // El disparo y la grabación tienen prioridad sobre el zoom pendiente.
        if (!command.startsWith("SET_ZOOM:")) zoomJob?.cancel()
        connectionScope.launch { writeCommand(command) }
    }

    fun setZoom(value: Float, immediate: Boolean = false) {
        zoomJob?.cancel()
        zoomJob = connectionScope.launch {
            if (!immediate) delay(45)
            writeCommand("SET_ZOOM:$value")
        }
    }

    fun disconnect() {
        connectionGeneration.incrementAndGet()
        manualDisconnect = true
        zoomJob?.cancel()
        val old = socket
        socket = null
        try { old?.close() } catch (_: IOException) { }
        _viewfinderState.value = null
        _connectionStatus.value = ConnectionState.Disconnected
        _cameraStatus.value = "Idle"
        MelNotifications.showController(context, false)
    }

    /** Coordenadas relativas al visor, incluidas las rotaciones aplicadas al JPEG. */
    fun focusAt(x: Float, y: Float) {
        val (sx, sy) = CameraControls.sensorPoint(x, y, _cameraRotation.value)
        sendCommand("FOCUS:$sx:$sy")
    }

    fun setExposure(index: Int) {
        val (low, high) = _exposureRange.value
        CameraControls.safeExposure(index, low, high)?.let { sendCommand("SET_EXPOSURE:$it") }
    }

    fun takePhoto(seconds: Int) {
        CameraControls.safeTimer(seconds)?.let {
            sendCommand(if (it == 0) "TAKE_PHOTO" else "TAKE_PHOTO_DELAY:$it")
        }
    }

    fun requestThumbnail(name: String) {
        if (name.isNotBlank() && name.length < 120 && !name.contains("\\n"))
            sendCommand("GET_THUMB:$name")
    }

    fun setRotation(rotation: Int) {
        _cameraRotation.value = rotation
    }
}

data class GalleryFile(
    val name: String,
    val size: Long,
    val mime: String
)
