package com.hot20s.launcher.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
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
        val display = activity.display ?: return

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

    /** Highest refresh rate the display offers at the current resolution, in Hz. */
    fun maxRefreshRate(activity: Activity): Float {
        val display = activity.display ?: return 60f
        val current = display.mode ?: return 60f
        val best = display.supportedModes
            .filter {
                it.physicalWidth == current.physicalWidth &&
                    it.physicalHeight == current.physicalHeight
            }
            .maxByOrNull { it.refreshRate } ?: return 60f
        return best.refreshRate
    }

    fun configureEdgeToEdge(activity: Activity, lightIcons: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.isAppearanceLightStatusBars = lightIcons
        controller.isAppearanceLightNavigationBars = lightIcons
    }

    fun applyWindowBlur(activity: Activity, radiusPx: Int) {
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

    fun lockPortrait(activity: Activity) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    /**
     * Shows a bottom sheet inside a full-screen edge-to-edge dialog window so it
     * receives real navigation bar and display cutout insets on both 3-button and
     * gesture navigation devices. Tapping outside [content] dismisses the dialog.
     */
    fun showBottomSheetDialog(
        dialog: Dialog,
        content: View,
        palette: LauncherPalette,
        context: Context,
        dimAmount: Float = if (palette.isDark) 0.48f else 0.28f
    ) {
        val side = dp(context, 14f)
        val topBase = dp(context, 14f)
        val bottomBase = dp(context, 14f)
        content.isClickable = true

        val wrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            setPadding(side, topBase, side, bottomBase)
            setOnClickListener { dialog.dismiss() }
            addView(
                content,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val applyInsets: (WindowInsetsCompat) -> Unit = { insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            wrap.setPadding(
                side + maxOf(bars.left, cutout.left),
                topBase + maxOf(bars.top, cutout.top),
                side + maxOf(bars.right, cutout.right),
                bottomBase + maxOf(bars.bottom, cutout.bottom)
            )
        }

        // Seed from the host activity so frame 0 already clears the navigation bar.
        (context as? Activity)?.window?.decorView?.let { host ->
            ViewCompat.getRootWindowInsets(host)?.let(applyInsets)
        }

        ViewCompat.setOnApplyWindowInsetsListener(wrap) { _, insets ->
            applyInsets(insets)
            insets
        }

        dialog.setContentView(wrap)
        dialog.window?.let { window ->
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
            window.setDimAmount(dimAmount)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.isAppearanceLightStatusBars = palette.lightSystemBars
            controller.isAppearanceLightNavigationBars = palette.lightSystemBars
        }
        dialog.show()
        wrap.requestApplyInsets()
    }
}
