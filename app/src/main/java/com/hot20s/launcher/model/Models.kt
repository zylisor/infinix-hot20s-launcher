package com.hot20s.launcher.model

import android.content.ComponentName
import android.os.UserHandle

enum class ThemeMode(val key: String, val label: String) {
    AUTO("auto", "Auto"),
    DARK("dark", "Mint Glass Dark"),
    LIGHT("light", "Mint Glass Light"),
    AMOLED("amoled", "Mint AMOLED");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: AUTO
    }
}

enum class ClockStyle(val key: String, val label: String) {
    MINIMAL_STACK("stack", "Stacked"),
    BOLD_HERO("hero", "Hero"),
    ANALOG_GLASS("analog", "Analog"),
    COMPACT_LEFT("compact", "Compact");

    companion object {
        fun fromKey(key: String?): ClockStyle =
            entries.firstOrNull { it.key == key } ?: MINIMAL_STACK
    }
}

data class AppEntry(
    val label: String,
    val componentName: ComponentName,
    val userHandle: UserHandle,
    val isSystemApp: Boolean
) {
    val packageName: String get() = componentName.packageName
    val componentKey: String get() = "${componentName.packageName}/${componentName.className}"
}

data class HomeItem(
    val id: String,
    val componentKey: String,
    val page: Int,
    val cellX: Int,
    val cellY: Int
)

data class SystemStats(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val batteryTempC: Float,
    val ramUsedBytes: Long,
    val ramTotalBytes: Long,
    val storageUsedBytes: Long,
    val storageTotalBytes: Long
) {
    val ramPercent: Int
        get() = if (ramTotalBytes > 0L) ((ramUsedBytes * 100L) / ramTotalBytes).toInt().coerceIn(0, 100) else 0

    val storagePercent: Int
        get() = if (storageTotalBytes > 0L) ((storageUsedBytes * 100L) / storageTotalBytes).toInt().coerceIn(0, 100) else 0

    val storageFreeBytes: Long
        get() = (storageTotalBytes - storageUsedBytes).coerceAtLeast(0L)
}
