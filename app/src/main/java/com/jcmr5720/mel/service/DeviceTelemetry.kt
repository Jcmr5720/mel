package com.jcmr5720.mel.service

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.os.PowerManager
import java.util.Locale

internal object DeviceTelemetry {
    fun readOwnerHealth(
        context: Context,
        storageSampler: OwnerStorageSampler,
        recording: Boolean
    ): OwnerDeviceHealth {
        val battery = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val percent = OwnerDeviceHealth.batteryPercent(
            battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1,
            battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        )
        val charging = when (battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_STATUS_FULL -> true
            BatteryManager.BATTERY_STATUS_DISCHARGING, BatteryManager.BATTERY_STATUS_NOT_CHARGING -> false
            else -> null
        }
        val temperature = battery?.takeIf { it.hasExtra(BatteryManager.EXTRA_TEMPERATURE) }
            ?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val freeBytes = storageSampler.read(SystemClock.elapsedRealtime(), recording) {
            runCatching {
                StatFs(Environment.getExternalStorageDirectory().path).availableBytes
            }.getOrNull()
        }
        val power = context.getSystemService(PowerManager::class.java)
        val thermal = runCatching { power?.currentThermalStatus }.getOrNull()?.takeIf { it in 0..6 }
        val saving = runCatching { power?.isPowerSaveMode }.getOrNull()
        return OwnerDeviceHealth(percent, charging, OwnerDeviceHealth.batteryTemperature(temperature),
            freeBytes, thermal, saving)
    }

    fun read(context: Context): String {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100f / scale).toInt().coerceIn(0, 100) else -1
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val disk = runCatching {
            val bytes = StatFs(Environment.getExternalStorageDirectory().path).availableBytes
            String.format(Locale.US, "%.1f GB free", bytes / (1024.0 * 1024 * 1024))
        }.getOrDefault("Unknown space")
        return "TELEMETRY:$percent:$charging:$disk"
    }
}
