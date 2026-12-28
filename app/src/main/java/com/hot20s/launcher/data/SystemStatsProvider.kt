package com.hot20s.launcher.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import com.hot20s.launcher.model.SystemStats
import java.util.Locale
import kotlin.math.roundToInt

class SystemStatsProvider(private val context: Context) {

    private val appContext = context.applicationContext
    private val activityManager =
        appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

    fun snapshot(): SystemStats {
        val batteryIntent = try {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        }
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10f

        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val totalRam = memInfo.totalMem.coerceAtLeast(0L)
        val availRam = memInfo.availMem.coerceAtLeast(0L)
        val usedRam = (totalRam - availRam).coerceAtLeast(0L)

        var totalStorage = 0L
        var freeStorage = 0L
        try {
            val stat = StatFs(Environment.getDataDirectory().path)
            totalStorage = stat.totalBytes
            freeStorage = stat.availableBytes
        } catch (_: Exception) {
        }
        val usedStorage = (totalStorage - freeStorage).coerceAtLeast(0L)

        return SystemStats(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTempC = tempC,
            ramUsedBytes = usedRam,
            ramTotalBytes = totalRam,
            storageUsedBytes = usedStorage,
            storageTotalBytes = totalStorage
        )
    }

    companion object {
        fun formatGb(bytes: Long): String {
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb >= 100.0) {
                String.format(Locale.US, "%.0fG", gb)
            } else {
                String.format(Locale.US, "%.1fG", gb)
            }
        }
    }
}
