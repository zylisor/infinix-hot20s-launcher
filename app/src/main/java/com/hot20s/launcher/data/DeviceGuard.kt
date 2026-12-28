package com.hot20s.launcher.data

import android.os.Build

/**
 * Hot20S Launcher is built only for the Infinix Hot 20S (model X6827) on Android 12.
 * Emulators are allowed so the app can be tested.
 */
object DeviceGuard {

    fun isHot20S(): Boolean {
        val text = listOf(
            Build.MANUFACTURER,
            Build.BRAND,
            Build.MODEL,
            Build.DEVICE,
            Build.PRODUCT,
            Build.FINGERPRINT
        ).joinToString(" ").lowercase()
        return text.contains("x6827") ||
            text.contains("hot 20s") ||
            text.contains("hot20s") ||
            text.contains("hot 20 s")
    }

    fun isEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.lowercase()
        val hardware = Build.HARDWARE.lowercase()
        val product = Build.PRODUCT.lowercase()
        return fingerprint.startsWith("generic") ||
            fingerprint.contains("emulator") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            product.contains("sdk_gphone") ||
            product.contains("emulator")
    }

    fun isAllowedDevice(): Boolean = isHot20S() || isEmulator()
}
