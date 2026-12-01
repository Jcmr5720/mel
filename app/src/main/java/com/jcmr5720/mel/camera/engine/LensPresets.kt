package com.jcmr5720.mel.camera.engine
import android.content.Context
import android.os.Build
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.annotation.OptIn
import android.util.Log
    @OptIn(androidx.camera.camera2.interop.ExperimentalCamera2Interop::class)
internal fun getPhysicalZoomPresets(context: Context, cameraInfo: androidx.camera.core.CameraInfo): List<Float> {
        val presets = mutableListOf<Float>()
        try {
            val camera2Info = Camera2CameraInfo.from(cameraInfo)
            val logicalCameraId = camera2Info.cameraId
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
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
            Log.e("LensPresets", "Error calculating physical zoom presets", e)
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
