package com.hot20s.launcher.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import androidx.core.graphics.ColorUtils
import com.hot20s.launcher.model.ThemeMode

data class LauncherPalette(
    val isDark: Boolean,
    val isAmoled: Boolean,
    val accent: Int,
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

    // Mint glass palette. #00FFF6 is the main accent on dark glass.
    private const val MINT_ACCENT = 0xFF00FFF6.toInt()
    // Deeper mint for light glass so text and icons keep contrast.
    private const val MINT_LIGHT_ACCENT = 0xFF00A9A0.toInt()

    fun compute(context: Context, mode: ThemeMode): LauncherPalette {
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        return when (mode) {
            ThemeMode.AMOLED -> amoledPalette()
            ThemeMode.DARK -> darkMintPalette()
            ThemeMode.LIGHT -> lightMintPalette()
            ThemeMode.AUTO -> if (systemDark) darkMintPalette() else lightMintPalette()
        }
    }

    // Mint Glass Dark: deep teal glass with a bright #00FFF6 rim and accent.
    private fun darkMintPalette(): LauncherPalette {
        val accent = MINT_ACCENT
        return LauncherPalette(
            isDark = true,
            isAmoled = false,
            accent = accent,
            textPrimary = 0xFFEFFEFB.toInt(),
            textSecondary = 0xB8D3F2EE.toInt(),
            textOnAccent = 0xFF031614.toInt(),
            glassFill = ColorUtils.setAlphaComponent(0xFF0A1F1E.toInt(), 148),
            glassFillStrong = ColorUtils.setAlphaComponent(0xFF123C3A.toInt(), 205),
            glassBorder = ColorUtils.setAlphaComponent(accent, 64),
            drawerScrim = ColorUtils.setAlphaComponent(0xFF061412.toInt(), 222),
            homeTopScrim = 0x52000000,
            homeBottomScrim = 0x6B000000,
            iconShadowColor = 0xCC000000.toInt(),
            trackColor = 0x2EFFFFFF,
            batteryColor = 0xFF4ADE80.toInt(),
            ramColor = accent,
            storageColor = 0xFFFB923C.toInt(),
            lightSystemBars = false
        )
    }

    // Mint Glass Light: frosty mint-white glass with a deeper mint accent.
    private fun lightMintPalette(): LauncherPalette {
        val accent = MINT_LIGHT_ACCENT
        return LauncherPalette(
            isDark = false,
            isAmoled = false,
            accent = accent,
            textPrimary = 0xFF06201E.toInt(),
            textSecondary = 0xA8043B37.toInt(),
            textOnAccent = 0xFFFFFFFF.toInt(),
            glassFill = ColorUtils.setAlphaComponent(0xFFD8FBF6.toInt(), 186),
            glassFillStrong = ColorUtils.setAlphaComponent(0xFFF2FFFD.toInt(), 224),
            glassBorder = ColorUtils.setAlphaComponent(0xFF9FFFF7.toInt(), 180),
            drawerScrim = ColorUtils.setAlphaComponent(0xFFE6FBF8.toInt(), 228),
            homeTopScrim = 0x1A000000,
            homeBottomScrim = 0x22000000,
            iconShadowColor = 0x55FFFFFF,
            trackColor = 0x22043B37,
            batteryColor = 0xFF16A34A.toInt(),
            ramColor = accent,
            storageColor = 0xFFEA580C.toInt(),
            lightSystemBars = true
        )
    }

    // Mint AMOLED: true black panels with a thin mint rim and #00FFF6 accent.
    private fun amoledPalette(): LauncherPalette {
        val accent = MINT_ACCENT
        return LauncherPalette(
            isDark = true,
            isAmoled = true,
            accent = accent,
            textPrimary = 0xFFF0FFFD.toInt(),
            textSecondary = 0xB8C9F2EE.toInt(),
            textOnAccent = 0xFF021210.toInt(),
            glassFill = ColorUtils.setAlphaComponent(0xFF02100F.toInt(), 216),
            glassFillStrong = ColorUtils.setAlphaComponent(0xFF041A18.toInt(), 238),
            glassBorder = ColorUtils.setAlphaComponent(accent, 51),
            drawerScrim = 0xF2000000.toInt(),
            homeTopScrim = 0x52000000,
            homeBottomScrim = 0x6B000000,
            iconShadowColor = 0xCC000000.toInt(),
            trackColor = 0x2E00FFF6,
            batteryColor = 0xFF4ADE80.toInt(),
            ramColor = accent,
            storageColor = 0xFFFB923C.toInt(),
            lightSystemBars = false
        )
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
