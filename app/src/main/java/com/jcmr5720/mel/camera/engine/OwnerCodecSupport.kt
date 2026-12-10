package com.jcmr5720.mel.camera.engine

/** Device declarations only; this does not open or configure an encoder. */
internal enum class OwnerCodecSupport {
    HARDWARE, SOFTWARE, UNSPECIFIED, UNAVAILABLE, UNKNOWN;

    companion object {
        fun classify(encoders: List<Pair<Boolean, Boolean>>?): OwnerCodecSupport = when {
            encoders == null -> UNKNOWN
            encoders.any { (hardware, software) -> hardware && !software } -> HARDWARE
            encoders.any { (hardware, software) -> hardware == software } -> UNSPECIFIED
            encoders.any { (hardware, software) -> !hardware && software } -> SOFTWARE
            else -> UNAVAILABLE
        }
    }
}
