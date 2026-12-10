package com.jcmr5720.mel.service

/** Local-only health information. Unknown readings must not appear as normal. */
internal data class OwnerDeviceHealth(
    val batteryPercent: Int?,
    val charging: Boolean?,
    val batteryTemperatureC: Float?,
    val freeBytes: Long?,
    val thermalStatus: Int?,
    val powerSaving: Boolean?
) {
    val lowBattery: Boolean get() =
        batteryPercent?.let { it <= 15 && charging == false } ?: false
    val lowStorage: Boolean get() =
        freeBytes?.let { it < 512L * 1024 * 1024 } ?: false
    val thermalWarning: Boolean get() = thermalStatus?.let { it >= 3 } ?: false

    companion object {
        fun batteryPercent(level: Int, scale: Int): Int? {
            if (level < 0 || scale <= 0 || level > scale) return null
            return ((level.toLong() * 100) / scale).toInt()
        }

        fun batteryTemperature(rawTenths: Int?): Float? =
            rawTenths?.takeIf { it in -400..1000 }?.div(10f)
    }
}
