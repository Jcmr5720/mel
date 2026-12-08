package com.jcmr5720.mel.net.controller

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.jcmr5720.mel.media.GalleryFile
import com.jcmr5720.mel.net.protocol.WireProtocol
import kotlinx.coroutines.flow.MutableStateFlow

/** All remote values belong to a single socket session and are reset together. */
internal class RemoteCameraState {
    val viewfinder = MutableStateFlow<Bitmap?>(null)
    val cameraStatus = MutableStateFlow("Idle")
    val isRecording = MutableStateFlow(false)
    val recordingSeconds = MutableStateFlow(0L)
    val aspect = MutableStateFlow<String?>(null)
    val previewAspect = MutableStateFlow<String?>(null)
    val availableCameras = MutableStateFlow<List<String>>(emptyList())
    val activeCameraIndex = MutableStateFlow(0)
    val zoomLimits = MutableStateFlow(1f to 1f)
    val currentZoom = MutableStateFlow(1f)
    val zoomPresets = MutableStateFlow<List<Float>>(emptyList())
    val cameraRotation = MutableStateFlow(0)
    val isTorchOn = MutableStateFlow(false)
    val batteryLevel = MutableStateFlow(-1)
    val isCharging = MutableStateFlow(false)
    val diskSpace = MutableStateFlow("")
    val galleryLoading = MutableStateFlow(false)
    val galleryError = MutableStateFlow(false)
    val galleryFiles = MutableStateFlow<List<GalleryFile>>(emptyList())
    val galleryThumbnails = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val exposureRange = MutableStateFlow(0 to 0)
    val exposureValue = MutableStateFlow(0)
    val timerRemaining = MutableStateFlow(0)
    val focusFeedback = MutableStateFlow<String?>(null)

    fun reset() {
        viewfinder.value = null
        cameraStatus.value = "Idle"
        isRecording.value = false
        recordingSeconds.value = 0L
        aspect.value = null
        previewAspect.value = null
        availableCameras.value = emptyList()
        activeCameraIndex.value = 0
        zoomLimits.value = 1f to 1f
        currentZoom.value = 1f
        zoomPresets.value = emptyList()
        cameraRotation.value = 0
        isTorchOn.value = false
        batteryLevel.value = -1
        isCharging.value = false
        diskSpace.value = ""
        galleryLoading.value = false
        galleryError.value = false
        galleryFiles.value = emptyList()
        galleryThumbnails.value = emptyMap()
        exposureRange.value = 0 to 0
        exposureValue.value = 0
        timerRemaining.value = 0
        focusFeedback.value = null
    }

    fun applyStatus(message: String) {
        val key = message.substringBefore(':')
        val value = message.substringAfter(':', "")
        when (key) {
            "EXPOSURE_RANGE" -> {
                val numbers = value.split(':').map { it.toIntOrNull() }
                if (numbers.size == 3 && numbers.all { it != null }) {
                    val (min, max, index) = numbers.map { it!! }
                    if (min <= max) {
                        exposureRange.value = min to max
                        exposureValue.value = index.coerceIn(min, max)
                    }
                }
            }
            "EXPOSURE_VAL" -> value.toIntOrNull()?.let {
                val (min, max) = exposureRange.value
                exposureValue.value = it.coerceIn(min, max)
            }
            "TIMER" -> value.toIntOrNull()?.let { timerRemaining.value = it.coerceIn(0, 10) }
            "FOCUS" -> focusFeedback.value = value
            "THUMB" -> {
                val name = value.substringBefore('|')
                val data = value.substringAfter('|', "")
                if (WireProtocol.validMediaName(name) && data.length in 20..120000 &&
                    galleryFiles.value.any { it.name == name }) {
                    runCatching {
                        val bytes = Base64.decode(data, Base64.DEFAULT)
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                        if (options.outWidth in 1..640 && options.outHeight in 1..640) {
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bitmap ->
                                galleryThumbnails.value = (galleryThumbnails.value + (name to bitmap))
                                    .entries.toList().takeLast(80).associate { it.key to it.value }
                            }
                        }
                    }
                }
            }
            "CAMERA_LIST" -> availableCameras.value = value.split(',').filter { it.isNotEmpty() }
            "CAMERA_INDEX" -> value.toIntOrNull()?.takeIf { it >= 0 }?.let { activeCameraIndex.value = it }
            "CAMERA_ROTATION" -> value.toIntOrNull()?.let { cameraRotation.value = ((it % 360) + 360) % 360 }
            "ZOOM_LIMITS" -> {
                val parts = value.split(':').map { it.toFloatOrNull() }
                if (parts.size == 2) {
                    val min = parts[0]; val max = parts[1]
                    if (min != null && max != null && min.isFinite() && max.isFinite() && min > 0f && max >= min) {
                        zoomLimits.value = min to max
                        currentZoom.value = currentZoom.value.coerceIn(min, max)
                    }
                }
            }
            "ZOOM_VAL" -> value.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }?.let { currentZoom.value = it.coerceIn(zoomLimits.value.first, zoomLimits.value.second) }
            "ZOOM_PRESETS" -> zoomPresets.value = value.split(',')
                .mapNotNull { it.toFloatOrNull()?.takeIf { n -> n.isFinite() && n > 0f } }.distinct().sorted()
            "TORCH_STATE" -> isTorchOn.value = value == "true"
            "TELEMETRY" -> {
                val parts = value.split(':', limit = 3)
                batteryLevel.value = (parts.getOrNull(0)?.toIntOrNull() ?: -1).coerceIn(-1, 100)
                isCharging.value = parts.getOrNull(1) == "true"
                diskSpace.value = parts.getOrNull(2) ?: ""
            }
            "GALLERY_LIST" -> {
                galleryLoading.value = false
                galleryError.value = false
                galleryFiles.value = value.split(',').mapNotNull { raw ->
                    val parts = raw.split('|')
                    if (parts.size != 3) return@mapNotNull null
                    val name = parts[0]; val size = parts[1].toLongOrNull(); val mime = parts[2]
                    if (WireProtocol.validMediaName(name) && size != null && size >= 0 &&
                        (mime.startsWith("image/") || mime.startsWith("video/")))
                        GalleryFile(name, size, mime) else null
                }.distinctBy { it.name }
                val names = galleryFiles.value.mapTo(hashSetOf()) { it.name }
                galleryThumbnails.value = galleryThumbnails.value.filterKeys { it in names }
            }
            "GALLERY_META" -> {
                val metadata = value.split(',').mapNotNull { entry ->
                    val parts = entry.split('|')
                    if (parts.size != 3 || !WireProtocol.validMediaName(parts[0])) return@mapNotNull null
                    val date = parts[1].toLongOrNull()?.takeIf { it in 0..4102444800000L }
                    val duration = parts[2].toLongOrNull()?.takeIf { it >= 0 }
                    parts[0] to (date to duration)
                }.toMap()
                galleryFiles.value = galleryFiles.value.map { file ->
                    metadata[file.name]?.let { file.copy(dateMillis = it.first, durationMillis = it.second) } ?: file
                }
            }
            "GALLERY_ERROR" -> { galleryLoading.value = false; galleryError.value = true }
            "ASPECT" -> if (value in listOf("4:3", "16:9")) aspect.value = value else Unit
            "RECORD_SECONDS" -> value.toLongOrNull()?.takeIf { it >= 0 }?.let { recordingSeconds.value = it }
            "RECORD_STARTED" -> { isRecording.value = true; cameraStatus.value = message }
            "RECORD_FINISHED", "RECORD_ERROR", "RECORD_IDLE" -> {
                isRecording.value = false; recordingSeconds.value = 0; cameraStatus.value = message
            }
            else -> cameraStatus.value = message
        }
    }

    fun decodePreview(bytes: ByteArray): Bitmap? {
        // A malformed or absurdly large JPEG must not exhaust the decoder.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..4096 || bounds.outHeight !in 1..4096) return null
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
        return try {
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
            val angle = cameraRotation.value
            if (angle == 0) raw else {
                val matrix = android.graphics.Matrix().apply { postRotate(angle.toFloat()) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also { if (it !== raw) raw.recycle() }
            }
        } catch (_: OutOfMemoryError) { null }
    }
}
