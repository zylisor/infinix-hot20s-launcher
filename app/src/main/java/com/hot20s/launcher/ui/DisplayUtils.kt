package com.hot20s.launcher.ui

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Build
import android.util.TypedValue
import android.view.WindowManager
import androidx.core.view.WindowCompat
import kotlin.math.roundToInt

object DisplayUtils {

    fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        ).roundToInt()

    fun dpF(context: Context, value: Float): Float =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        )

    /**
     * Explicitly requests the highest refresh rate matching the current screen resolution
     * so Infinix Hot 20S (120Hz FHD+) stays locked to silky 120Hz motion.
     */
    fun preferHighestRefreshRate(activity: Activity) {
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay
        } ?: return

        val current = display.mode ?: return
        val best = display.supportedModes
            .filter {
                it.physicalWidth == current.physicalWidth &&
                    it.physicalHeight == current.physicalHeight
            }
            .maxByOrNull { it.refreshRate } ?: return

        val params = activity.window.attributes
        if (params.preferredDisplayModeId != best.modeId) {
            params.preferredDisplayModeId = best.modeId
            activity.window.attributes = params
        }
    }

    fun currentRefreshRate(activity: Activity): Float {
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay
        } ?: return 60f
        return display.mode?.refreshRate ?: 60f
    }

    fun configureEdgeToEdge(activity: Activity, lightIcons: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.isAppearanceLightStatusBars = lightIcons
        controller.isAppearanceLightNavigationBars = lightIcons
    }

    fun applyWindowBlur(activity: Activity, radiusPx: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val wm = activity.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                val canBlur = wm.isCrossWindowBlurEnabled
                val target = if (canBlur) radiusPx.coerceAtLeast(0) else 0
                if (target > 0) {
                    activity.window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                } else {
                    activity.window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                }
                activity.window.setBackgroundBlurRadius(target)
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Avoids IllegalStateException ("Only fullscreen opaque activities can request
     * orientation") on Android 8.0 / 8.1 when using translucent wallpaper themes.
     */
    fun lockPortraitIfSupported(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
}
