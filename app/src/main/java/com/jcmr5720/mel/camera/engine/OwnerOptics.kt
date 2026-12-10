package com.jcmr5720.mel.camera.engine

/** Confirmed controls of the active lens; null means unavailable. */
internal data class OwnerOptics(
    val zoom: Float?,
    val zoomRange: ClosedFloatingPointRange<Float>?,
    val exposureIndex: Int?,
    val exposureRange: IntRange?,
    val exposureStep: Float?
) {
    companion object {
        fun validZoom(requested: Float, range: ClosedFloatingPointRange<Float>?): Float? {
            if (!requested.isFinite() || range == null || !range.start.isFinite() ||
                !range.endInclusive.isFinite() || range.start <= 0f ||
                range.endInclusive < range.start) return null
            return requested.coerceIn(range.start, range.endInclusive)
        }

        fun validExposure(requested: Int, range: IntRange?): Int? =
            range?.takeUnless { it.isEmpty() }?.let { requested.coerceIn(it.first, it.last) }
    }
}
