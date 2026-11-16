package com.jcmr5720.mel.camera

/** Traduce coordenadas de toque en el visor girado al fotograma de origen. */
object CameraControls {
    fun sensorPoint(x: Float, y: Float, rotationDegrees: Int): Pair<Float, Float> {
        val u = x.coerceIn(0f, 1f)
        val v = y.coerceIn(0f, 1f)
        return when (((rotationDegrees % 360) + 360) % 360) {
            90 -> v to (1f - u)
            180 -> (1f - u) to (1f - v)
            270 -> (1f - v) to u
            else -> u to v
        }
    }

    fun safeTimer(seconds: Int): Int? = seconds.takeIf { it in setOf(0, 3, 5, 10) }
    fun safeExposure(value: Int, min: Int, max: Int): Int? =
        value.takeIf { min <= max && it in min..max }
}
