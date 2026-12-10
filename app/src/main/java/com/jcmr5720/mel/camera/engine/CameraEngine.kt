package com.jcmr5720.mel.camera.engine

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.jcmr5720.mel.camera.CameraControls
import com.jcmr5720.mel.camera.YuvToJpegConverter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** CameraX lifecycle and capture controls; all control operations run on the main thread. */
internal class CameraEngine(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val canStream: () -> Boolean,
    private val writeFrameToClient: (ByteArray) -> Unit,
    private val sendFeedbackToClient: (String) -> Unit,
    private val onMessage: (String) -> Unit,
    private val onRecording: (Boolean) -> Unit,
    private val onAvailabilityChanged: (Boolean) -> Unit,
    private val onCameraInterrupted: () -> Unit,
    private val localPreviewToken: () -> Any?,
    private val onLocalPreview: (Any, ByteArray, Int) -> Unit,
    private val onSensorCapabilities: (SensorCapabilities?) -> Unit,
    private val captureProfile: CaptureProfile
) {
    private val TAG = "CameraEngine"
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var camera: Camera? = null
    private var activeRecording: Recording? = null
    private var recordingStarted = false
    private var lastRecordingSecond = -1L
    private var stopping = false
    private var activeCameraIndex = 0
    private var isFlashEnabled = false
    @Volatile private var closed = false
    @Volatile private var currentReadiness: CameraReadiness? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var readinessTimeout: Runnable? = null
    private var lastFrameEncodeMs = 0L
    private var lastLocalPreviewMs = 0L
    private var capturingPhoto = false
    private var binding = false
    private var wideFrame = false
    private var lastWorkingWideFrame = false
    private var lastWorkingCameraIndex = 0
    val isBusy: Boolean get() = activeRecording != null || capturingPhoto || binding
    private val aspectStrategy get() = if (wideFrame)
        androidx.camera.core.resolutionselector.AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
    else androidx.camera.core.resolutionselector.AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY

    fun setAspect(wide: Boolean) {
        if (isBusy || wide == wideFrame) return
        wideFrame = wide
        setupCamera()
    }

    fun selectCamera(index: Int) {
        if (isBusy || index !in (cameraProvider?.availableCameraInfos?.indices ?: IntRange.EMPTY)) return
        if (index == activeCameraIndex) return
        activeCameraIndex = index
        setupCamera()
    }

    /** Local UI only. Called on main, against the currently bound lens. */
    fun ownerOptics(): OwnerOptics? {
        val cam = camera ?: return null
        if (closed || currentReadiness?.state != CameraReadiness.State.READY) return null
        val zoom = cam.cameraInfo.zoomState.value
        val zoomRange = zoom?.let { it.minZoomRatio..it.maxZoomRatio }
            ?.takeIf { OwnerOptics.validZoom(1f, it) != null }
        val exposure = cam.cameraInfo.exposureState
        val exposureRange = exposure.exposureCompensationRange.let {
            if (exposure.isExposureCompensationSupported && it.lower < it.upper)
                it.lower..it.upper else null
        }
        return OwnerOptics(
            zoom?.zoomRatio?.takeIf { it.isFinite() && zoomRange != null },
            zoomRange,
            exposure.exposureCompensationIndex.takeIf { exposureRange != null },
            exposureRange,
            exposure.exposureCompensationStep.toFloat().takeIf { it.isFinite() && it > 0f }
        )
    }

    fun ownerSetZoom(requested: Float, done: (Boolean) -> Unit) {
        val cam = camera ?: return done(false)
        val target = OwnerOptics.validZoom(requested, ownerOptics()?.zoomRange) ?: return done(false)
        try {
            val future = cam.cameraControl.setZoomRatio(target)
            future.addListener({
                val applied = runCatching { future.get() }.isSuccess
                done(applied && !closed && camera === cam && ownerOptics() != null)
            }, ContextCompat.getMainExecutor(context))
        } catch (_: Exception) {
            done(false)
        }
    }

    fun ownerSetExposure(requested: Int, done: (Boolean) -> Unit) {
        val cam = camera ?: return done(false)
        val target = OwnerOptics.validExposure(requested, ownerOptics()?.exposureRange) ?: return done(false)
        try {
            val future = cam.cameraControl.setExposureCompensationIndex(target)
            future.addListener({
                val applied = runCatching { future.get() == target }.getOrDefault(false)
                done(applied && !closed && camera === cam && ownerOptics() != null)
            }, ContextCompat.getMainExecutor(context))
        } catch (_: Exception) {
            done(false)
        }
    }

    fun ownerFocusCenter(done: (Boolean) -> Unit) {
        val cam = camera ?: return done(false)
        val analysis = imageAnalysis ?: return done(false)
        if (ownerOptics() == null) return done(false)
        try {
            val point = SurfaceOrientedMeteringPointFactory(1f, 1f, analysis).createPoint(.5f, .5f)
            val action = FocusMeteringAction.Builder(point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                .setAutoCancelDuration(5, TimeUnit.SECONDS).build()
            if (!cam.cameraInfo.isFocusMeteringSupported(action)) return done(false)
            val future = cam.cameraControl.startFocusAndMetering(action)
            future.addListener({
                val applied = runCatching { future.get().isFocusSuccessful }.getOrDefault(false)
                done(applied && !closed && camera === cam && ownerOptics() != null)
            }, ContextCompat.getMainExecutor(context))
        } catch (_: Exception) {
            done(false)
        }
    }

    fun setZoom(value: Float) {
        if (!value.isFinite()) return
        val cam = camera ?: return
        val zoom = cam.cameraInfo.zoomState.value ?: return
        cam.cameraControl.setZoomRatio(value.coerceIn(zoom.minZoomRatio, zoom.maxZoomRatio))
    }

    fun toggleTorch() {
        if (camera?.cameraInfo?.hasFlashUnit() != true) {
            sendFeedbackToClient("TORCH_STATE:false")
            return
        }
        isFlashEnabled = !isFlashEnabled
        sendFeedbackToClient("TORCH_STATE:$isFlashEnabled")
        if (activeRecording != null) camera?.cameraControl?.enableTorch(isFlashEnabled)
    }

    fun close() {
        closed = true
        currentReadiness = null
        cancelReadinessTimeout()
        onSensorCapabilities(null)
        onAvailabilityChanged(false)
        camera?.cameraInfo?.cameraState?.removeObservers(lifecycleOwner)
        camera?.cameraInfo?.zoomState?.removeObservers(lifecycleOwner)
        stopRecording()
        cameraProvider?.unbindAll()
        cameraExecutor.shutdown()
    }

    fun focusAt(x: Float, y: Float) {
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
            }, ContextCompat.getMainExecutor(context))
        } catch (e: Exception) {
            Log.w(TAG, "Enfoque no disponible", e)
            sendFeedbackToClient("FOCUS:UNAVAILABLE")
        }
    }

    fun setExposure(requested: Int) {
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
            }, ContextCompat.getMainExecutor(context))
        } catch (e: Exception) {
            Log.w(TAG, "Error ajustando exposición", e)
        }
    }

    private fun cancelReadinessTimeout() {
        readinessTimeout?.let { mainHandler.removeCallbacks(it) }
        readinessTimeout = null
    }

    private fun publishReadiness(readiness: CameraReadiness) {
        if (closed || currentReadiness !== readiness) return
        when (readiness.state) {
            CameraReadiness.State.WAITING -> onAvailabilityChanged(false)
            CameraReadiness.State.READY -> {
                cancelReadinessTimeout()
                lastWorkingWideFrame = wideFrame
                lastWorkingCameraIndex = activeCameraIndex
                onAvailabilityChanged(true)
                val capabilities = camera?.cameraInfo?.let { info ->
                    runCatching { readSensorCapabilities(info) }.getOrNull()
                }
                onSensorCapabilities(capabilities)
            }
            CameraReadiness.State.INTERRUPTED -> {
                cancelReadinessTimeout()
                currentReadiness = null
                binding = false
                onSensorCapabilities(null)
                onAvailabilityChanged(false)
                stopRecording()
                onCameraInterrupted()
            }
        }
    }

    @OptIn(ExperimentalGetImage::class)
    fun setupCamera() {
        if (closed || binding) return
        binding = true
        cancelReadinessTimeout()
        val readiness = CameraReadiness()
        currentReadiness = readiness
        onSensorCapabilities(null)
        onAvailabilityChanged(false)
        val timeout = Runnable {
            if (!closed && currentReadiness === readiness) {
                readiness.onTimeout()
                publishReadiness(readiness)
            }
        }
        readinessTimeout = timeout
        mainHandler.postDelayed(timeout, 15_000L)
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                if (closed || currentReadiness !== readiness) return@addListener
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
                    .setAspectRatioStrategy(aspectStrategy)
                    .setResolutionStrategy(
                        androidx.camera.core.resolutionselector.ResolutionStrategy(
                            if (wideFrame) android.util.Size(960, 540) else android.util.Size(960, 720),
                            androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        )
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                imageAnalysis = analysis
                // Session readiness requires both an open sensor and a real analysis frame.
                // The analyzer runs off-main; all readiness transitions run on main.
                val firstFrame = java.util.concurrent.atomic.AtomicBoolean(false)
                val mainExecutor = ContextCompat.getMainExecutor(context)
                analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    if (firstFrame.compareAndSet(false, true)) {
                        mainExecutor.execute {
                            if (!closed && currentReadiness === readiness) {
                                readiness.onFrame()
                                publishReadiness(readiness)
                            }
                        }
                    }
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (closed || currentReadiness !== readiness) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    val remoteDue = canStream() && now - lastFrameEncodeMs >= 42L
                    val localToken = if (now - lastLocalPreviewMs >= 125L) localPreviewToken() else null
                    if (!remoteDue && localToken == null) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    if (remoteDue) lastFrameEncodeMs = now
                    if (localToken != null) lastLocalPreviewMs = now
                    try {
                        // One encoding per frame even when both previews are visible.
                        val rotation = imageProxy.imageInfo.rotationDegrees
                        YuvToJpegConverter.convertYuvToJpeg(imageProxy, 65)?.let { jpeg ->
                            if (!closed && currentReadiness === readiness) {
                                if (localToken != null) onLocalPreview(localToken, jpeg, rotation)
                                if (remoteDue) writeFrameToClient(jpeg)
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Preview frame unavailable", e)
                    } finally {
                        imageProxy.close()
                    }
                }

                // 2. High-res snapshots
                imageCapture = ImageCapture.Builder()
                    .setResolutionSelector(androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                        .setAspectRatioStrategy(aspectStrategy).build())
                    .setCaptureMode(if (captureProfile.prioritizePhotoQuality)
                        ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                // 3. Local recording engine
                val preferredQualities = captureProfile.videoHeights.map { height ->
                    when (height) {
                        2160 -> Quality.UHD
                        1080 -> Quality.FHD
                        720 -> Quality.HD
                        else -> Quality.SD
                    }
                }
                val recorder = Recorder.Builder()
                    .setQualitySelector(QualitySelector.fromOrderedList(preferredQualities))
                    .build()
                videoCapture = VideoCapture.withOutput(recorder)

                camera?.cameraInfo?.zoomState?.removeObservers(lifecycleOwner)
                camera?.cameraInfo?.cameraState?.removeObservers(lifecycleOwner)
                camera = null
                provider.unbindAll()
                val boundCamera = provider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    analysis,
                    imageCapture,
                    videoCapture
                )
                camera = boundCamera
                if (!boundCamera.cameraInfo.hasFlashUnit()) isFlashEnabled = false

                binding = false
                sendCameraDetails()

                boundCamera.cameraInfo.zoomState.observe(lifecycleOwner) { state ->
                    sendFeedbackToClient("ZOOM_VAL:${state.zoomRatio}")
                }

                boundCamera.cameraInfo.cameraState.observe(lifecycleOwner) { state ->
                    if (closed || currentReadiness !== readiness || camera !== boundCamera) return@observe
                    readiness.onSensor(state.type == CameraState.Type.OPEN, state.error != null)
                    publishReadiness(readiness)
                }

                onMessage("Camera bound; waiting for sensor and frame")
                Log.d(TAG, "Camera setup successfully bound")
            } catch (e: Exception) {
                Log.e(TAG, "Error setting up camera", e)
                if (currentReadiness !== readiness || closed) return@addListener
                currentReadiness = null
                cancelReadinessTimeout()
                binding = false
                if (wideFrame != lastWorkingWideFrame) {
                    wideFrame = lastWorkingWideFrame
                    sendFeedbackToClient("ASPECT_ERROR")
                    setupCamera()
                } else if (activeCameraIndex != lastWorkingCameraIndex) {
                    activeCameraIndex = lastWorkingCameraIndex
                    sendFeedbackToClient("CAMERA_SWITCH_ERROR")
                    setupCamera()
                } else {
                    onAvailabilityChanged(false)
                    onMessage("Camera bind error: ${e.localizedMessage}")
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    @OptIn(ExperimentalLensFacing::class)
    fun sendCameraDetails() {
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
        sendFeedbackToClient("ASPECT:${if (wideFrame) "16:9" else "4:3"}")
        sendFeedbackToClient(if (recordingStarted) "RECORD_STARTED" else "RECORD_IDLE")
        if (recordingStarted) sendFeedbackToClient("RECORD_SECONDS:${lastRecordingSecond.coerceAtLeast(0)}")

        camera?.let { cam ->
            sendFeedbackToClient("CAMERA_ROTATION:${cam.cameraInfo.sensorRotationDegrees}")
            cam.cameraInfo.zoomState.value?.let { state ->
                sendFeedbackToClient("ZOOM_LIMITS:${state.minZoomRatio}:${state.maxZoomRatio}")
                sendFeedbackToClient("ZOOM_VAL:${state.zoomRatio}")
            }
            val presets = getPhysicalZoomPresets(context, cam.cameraInfo)
            sendFeedbackToClient("ZOOM_PRESETS:${presets.joinToString(",")}")
            val exposure = cam.cameraInfo.exposureState
            if (exposure.isExposureCompensationSupported) {
                val range = exposure.exposureCompensationRange
                sendFeedbackToClient("EXPOSURE_RANGE:${range.lower}:${range.upper}:${exposure.exposureCompensationIndex}")
            } else sendFeedbackToClient("EXPOSURE_RANGE:0:0:0")
        }
    }

    fun takePhoto() {
        // Reject a stray photo request that arrives while a recording is already
        // active — mirrors the same guard startRecording() uses, closing the race
        // where a client's TAKE_PHOTO can cross in-flight with a just-started recording.
        if (isBusy || closed) return
        val capture = imageCapture ?: run {
            onMessage("Photo capture failed")
            sendFeedbackToClient("PHOTO_ERROR:Camera unavailable")
            return
        }
        capture.flashMode = if (isFlashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "IMG_${System.currentTimeMillis()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Mel")
        }

        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        ).build()

        capturingPhoto = true
        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    capturingPhoto = false
                    onMessage("Photo captured successfully")
                    sendFeedbackToClient("PHOTO_SUCCESS: ${outputFileResults.savedUri}")
                    Log.d(TAG, "Photo saved to ${outputFileResults.savedUri}")
                }

                override fun onError(exception: ImageCaptureException) {
                    capturingPhoto = false
                    onMessage("Photo capture failed")
                    sendFeedbackToClient("PHOTO_ERROR: ${exception.localizedMessage}")
                    Log.e(TAG, "Photo error", exception)
                }
            }
        )
    }

    fun startRecording() {
        if (closed || isBusy) return
        val capture = videoCapture ?: run {
            onMessage("Recording failed: Camera unavailable")
            sendFeedbackToClient("RECORD_ERROR:Camera unavailable")
            return
        }
        if (activeRecording != null) return

        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "REC_${System.currentTimeMillis()}.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/Mel")
        }

        val mediaStoreOutput = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(contentValues).build()

        try {
            val recordingBuilder = capture.output.prepareRecording(context, mediaStoreOutput)

            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                recordingBuilder.withAudioEnabled()
            }

            activeRecording = recordingBuilder.start(ContextCompat.getMainExecutor(context)) { recordEvent ->
                when (recordEvent) {
                    is VideoRecordEvent.Start -> {
                        recordingStarted = true
                        lastRecordingSecond = -1L
                        onRecording(true)
                        onMessage("Recording video...")
                        sendFeedbackToClient("RECORD_STARTED")
                        if (isFlashEnabled) {
                            camera?.cameraControl?.enableTorch(true)
                        }
                    }
                    is VideoRecordEvent.Status -> {
                        val seconds = recordEvent.recordingStats.recordedDurationNanos / 1_000_000_000L
                        if (seconds != lastRecordingSecond) {
                            lastRecordingSecond = seconds
                            sendFeedbackToClient("RECORD_SECONDS:$seconds")
                        }
                    }
                    is VideoRecordEvent.Finalize -> {
                        recordingStarted = false
                        onRecording(false)
                        activeRecording = null
                        stopping = false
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
                            onMessage("Recording failed: ${recordEvent.error}")
                            sendFeedbackToClient("RECORD_ERROR: ${recordEvent.error}")
                            Log.e(TAG, "Video recording error: ${recordEvent.error}")
                        } else {
                            onMessage("Video saved successfully")
                            sendFeedbackToClient("RECORD_FINISHED: ${recordEvent.outputResults.outputUri}")
                            Log.d(TAG, "Video saved to ${recordEvent.outputResults.outputUri}")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            activeRecording = null
            stopping = false
            recordingStarted = false
            onRecording(false)
            onMessage("Recording failed: ${e.localizedMessage}")
            sendFeedbackToClient("RECORD_ERROR:${e.localizedMessage}")
        }
    }

    fun stopRecording() {
        if (stopping) return
        activeRecording?.let {
            stopping = true
            it.stop()
        }
    }

}
