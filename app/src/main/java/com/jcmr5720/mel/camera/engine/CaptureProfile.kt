package com.jcmr5720.mel.camera.engine

/** Owner-selected preference, applied only when starting a new session.
 * These heights are ordered preferences, not certified output resolutions. */
internal enum class CaptureProfile(
    val label: String,
    val videoHeights: List<Int>,
    val prioritizePhotoQuality: Boolean
) {
    MAXIMUM("Máxima calidad", listOf(2160, 1080, 720, 480), true),
    BALANCED("Equilibrado", listOf(1080, 720, 480), true),
    LIGHT("Ligero", listOf(720, 480), false);

    companion object {
        fun fromStored(value: String?): CaptureProfile =
            entries.firstOrNull { it.name == value } ?: MAXIMUM
    }
}
