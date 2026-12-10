package com.jcmr5720.mel.camera.engine

import android.hardware.camera2.CameraCharacteristics
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo

/** Read-only description of the current lens. Hardware support is not a promise
 * that a particular CameraX use-case combination can use the feature. */
internal data class SensorCapabilities(
    val flashAvailable: Boolean,
    val zoomLimits: ClosedFloatingPointRange<Float>?,
    val exposureIndices: IntRange?,
    val exposureStep: Float?,
    val isoRange: IntRange?,
    val shutterNanos: LongRange?,
    val manualFocus: Boolean?,
    val whiteBalanceModes: Int?,
    val rawAvailable: Boolean?,
    val videoStabilization: Boolean?
)

@OptIn(ExperimentalCamera2Interop::class)
internal fun readSensorCapabilities(info: CameraInfo): SensorCapabilities {
    val zoom = info.zoomState.value
    val exposure = info.exposureState
    val zoomLimits = zoom?.let {
        if (it.minZoomRatio.isFinite() && it.maxZoomRatio.isFinite() &&
            it.minZoomRatio > 0f && it.maxZoomRatio >= it.minZoomRatio)
            it.minZoomRatio..it.maxZoomRatio else null
    }
    val evRange = exposure.exposureCompensationRange
    val ev = if (exposure.isExposureCompensationSupported && evRange.lower < evRange.upper)
        evRange.lower..evRange.upper else null
    val step = exposure.exposureCompensationStep.toFloat().takeIf { it.isFinite() && it > 0f }
    val camera2 = runCatching { Camera2CameraInfo.from(info) }.getOrNull()
    fun <T> read(key: CameraCharacteristics.Key<T>): T? =
        runCatching { camera2?.getCameraCharacteristic(key) }.getOrNull()
    val capabilities = read(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
    val manual = capabilities?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true
    val iso = if (manual) read(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)?.let {
        if (it.lower > 0 && it.lower <= it.upper) it.lower..it.upper else null
    } else null
    val shutter = if (manual) read(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)?.let {
        if (it.lower > 0L && it.lower <= it.upper) it.lower..it.upper else null
    } else null
    val focus = read(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
    val awb = read(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
    val stabilization = read(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
    return SensorCapabilities(
        flashAvailable = info.hasFlashUnit(),
        zoomLimits = zoomLimits,
        exposureIndices = ev,
        exposureStep = step,
        isoRange = iso,
        shutterNanos = shutter,
        manualFocus = focus?.let { it.isFinite() && it > 0f },
        whiteBalanceModes = awb?.distinct()?.size,
        rawAvailable = capabilities?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW),
        videoStabilization = stabilization?.any {
            it != CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_OFF
        }
    )
}
