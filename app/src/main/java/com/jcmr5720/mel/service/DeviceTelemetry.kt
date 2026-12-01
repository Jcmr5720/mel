package com.jcmr5720.mel.service

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import java.util.Locale

internal object DeviceTelemetry {
    fun read(context: Context): String {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100f / scale).toInt().coerceIn(0, 100) else 100
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val disk = runCatching {
            val bytes = StatFs(Environment.getExternalStorageDirectory().path).availableBytes
            String.format(Locale.US, "%.1f GB free", bytes / (1024.0 * 1024 * 1024))
        }.getOrDefault("Unknown space")
        return "TELEMETRY:$percent:$charging:$disk"
    }
}
