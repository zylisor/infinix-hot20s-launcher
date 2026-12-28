package com.hot20s.launcher.ui

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import androidx.core.graphics.ColorUtils
import com.hot20s.launcher.model.ThemeMode

data class LauncherPalette(
    val isDark: Boolean,
    val isAmoled: Boolean,
    val accent: Int,
    val accentSoft: Int,
    val accentSecondary: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textOnAccent: Int,
    val glassFill: Int,
    val glassFillStrong: Int,
    val glassBorder: Int,
    val drawerScrim: Int,
    val homeTopScrim: Int,
    val homeBottomScrim: Int,
    val iconShadowColor: Int,
    val trackColor: Int,
    val batteryColor: Int,
    val ramColor: Int,
    val storageColor: Int,
    val lightSystemBars: Boolean
)

object ThemeEngine {

    fun compute(context: Context, mode: ThemeMode): LauncherPalette {
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        val wallColors: WallpaperColors? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            try {
                WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        val isAmoled = mode == ThemeMode.AMOLED
        val isDark = when (mode) {
            ThemeMode.AUTO -> systemDark
            ThemeMode.DARK, ThemeMode.AMOLED -> true
            ThemeMode.LIGHT -> false
        }

        val rawPrimary = wallColors?.primaryColor?.toArgb() ?: 0xFF38BDF8.toInt()
        val rawSecondary = wallColors?.secondaryColor?.toArgb() ?: 0xFF5EEAD4.toInt()

        val accent = tuneAccent(rawPrimary, isDark)
        val accentSecondary = tuneAccent(rawSecondary, isDark)
        val accentSoft = ColorUtils.setAlphaComponent(accent, if (isDark) 58 else 42)
        val textOnAccent = if (ColorUtils.calculateLuminance(accent) > 0.45) {
            0xFF0A1018.toInt()
        } else {
            0xFFFFFFFF.toInt()
        }

        val baseHue = ColorUtils.blendARGB(
            if (isDark) 0xFF0F1722.toInt() else 0xFFF4F7FB.toInt(),
            rawPrimary,
            if (isAmoled) 0.04f else if (isDark) 0.16f else 0.10f
        )

        val glassFill = when {
            isAmoled -> ColorUtils.setAlphaComponent(0xFF05070A.toInt(), 216)
            isDark -> ColorUtils.setAlphaComponent(baseHue, 148)
            else -> ColorUtils.setAlphaComponent(baseHue, 186)
        }
        val glassFillStrong = when {
            isAmoled -> ColorUtils.setAlphaComponent(0xFF0A0D12.toInt(), 238)
            isDark -> ColorUtils.setAlphaComponent(ColorUtils.blendARGB(baseHue, 0xFF1E293B.toInt(), 0.25f), 205)
            else -> ColorUtils.setAlphaComponent(ColorUtils.blendARGB(baseHue, 0xFFFFFFFF.toInt(), 0.45f), 224)
        }
        val glassBorder = when {
            isAmoled -> 0x26FFFFFF
            isDark -> ColorUtils.setAlphaComponent(ColorUtils.blendARGB(0xFFFFFFFF.toInt(), accent, 0.18f), 46)
            else -> ColorUtils.setAlphaComponent(0xFFFFFFFF.toInt(), 165)
        }
        val drawerScrim = when {
            isAmoled -> 0xF2000000.toInt()
            isDark -> ColorUtils.setAlphaComponent(ColorUtils.blendARGB(0xFF080D14.toInt(), rawPrimary, 0.12f), 222)
            else -> ColorUtils.setAlphaComponent(ColorUtils.blendARGB(0xFFF3F6FB.toInt(), rawPrimary, 0.09f), 228)
        }

        val textPrimary = if (isDark) 0xFFF8FAFC.toInt() else 0xFF0F172A.toInt()
        val textSecondary = if (isDark) 0xB8E2E8F0.toInt() else 0xA81E293B.toInt()

        val batteryColor = if (isDark) 0xFF4ADE80.toInt() else 0xFF16A34A.toInt()
        val ramColor = accent
        val storageColor = if (isDark) 0xFFFB923C.toInt() else 0xFFEA580C.toInt()

        return LauncherPalette(
            isDark = isDark,
            isAmoled = isAmoled,
            accent = accent,
            accentSoft = accentSoft,
            accentSecondary = accentSecondary,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            textOnAccent = textOnAccent,
            glassFill = glassFill,
            glassFillStrong = glassFillStrong,
            glassBorder = glassBorder,
            drawerScrim = drawerScrim,
            homeTopScrim = if (isDark) 0x52000000 else 0x1A000000,
            homeBottomScrim = if (isDark) 0x6B000000 else 0x22000000,
            iconShadowColor = if (isDark) 0xCC000000.toInt() else 0x55FFFFFF,
            trackColor = if (isDark) 0x2EFFFFFF else 0x220F172A,
            batteryColor = batteryColor,
            ramColor = ramColor,
            storageColor = storageColor,
            lightSystemBars = !isDark
        )
    }

    private fun tuneAccent(color: Int, isDark: Boolean): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color, hsl)
        // Ensure lively yet tasteful saturation and crisp contrast against glass
        hsl[1] = hsl[1].coerceIn(0.45f, 0.85f)
        hsl[2] = if (isDark) hsl[2].coerceIn(0.62f, 0.78f) else hsl[2].coerceIn(0.36f, 0.50f)
        val tuned = ColorUtils.HSLToColor(hsl)
        return if (Color.alpha(tuned) == 0) 0xFF38BDF8.toInt() else tuned
    }

    fun glassDrawable(
        fillColor: Int,
        borderColor: Int,
        cornerRadiusPx: Float,
        strokeWidthPx: Int = 2
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = cornerRadiusPx
        setColor(fillColor)
        if (strokeWidthPx > 0) {
            setStroke(strokeWidthPx, borderColor)
        }
    }
}
