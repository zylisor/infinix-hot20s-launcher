package com.hot20s.launcher.ui.views

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import com.hot20s.launcher.data.SystemStatsProvider
import com.hot20s.launcher.model.SystemStats
import com.hot20s.launcher.ui.DisplayUtils
import com.hot20s.launcher.ui.LauncherPalette
import com.hot20s.launcher.ui.ThemeEngine
import java.util.Locale
import kotlin.math.min

class SystemStatsWidgetView(context: Context) : LinearLayout(context) {

    var onBatteryClick: (() -> Unit)? = null
    var onRamClick: (() -> Unit)? = null
    var onStorageClick: (() -> Unit)? = null

    private val batteryTile: StatTile
    private val ramTile: StatTile
    private val storageTile: StatTile

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val padH = DisplayUtils.dp(context, 12f)
        val padV = DisplayUtils.dp(context, 12f)
        setPadding(padH, padV, padH, padV)

        batteryTile = StatTile(context, "BATTERY").apply {
            setOnClickListener { onBatteryClick?.invoke() }
        }
        ramTile = StatTile(context, "RAM").apply {
            setOnClickListener { onRamClick?.invoke() }
        }
        storageTile = StatTile(context, "STORAGE").apply {
            setOnClickListener { onStorageClick?.invoke() }
        }

        addView(batteryTile, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(ramTile, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(storageTile, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
    }

    fun applyPalette(palette: LauncherPalette) {
        background = ThemeEngine.glassDrawable(
            fillColor = palette.glassFill,
            borderColor = palette.glassBorder,
            cornerRadiusPx = DisplayUtils.dpF(context, 24f),
            strokeWidthPx = DisplayUtils.dp(context, 1f)
        )
        batteryTile.applyPalette(palette, palette.batteryColor)
        ramTile.applyPalette(palette, palette.ramColor)
        storageTile.applyPalette(palette, palette.storageColor)
    }

    fun updateStats(stats: SystemStats, animate: Boolean = true) {
        val batterySub = when {
            stats.isCharging && stats.batteryTempC > 0f ->
                String.format(Locale.US, "⚡ %.0f°C", stats.batteryTempC)
            stats.isCharging -> "Charging"
            stats.batteryTempC > 0f -> String.format(Locale.US, "%.0f°C", stats.batteryTempC)
            else -> "Ready"
        }
        batteryTile.setData(stats.batteryPercent, "${stats.batteryPercent}%", batterySub, animate)

        val ramSub = "${SystemStatsProvider.formatGb(stats.ramUsedBytes)}/${SystemStatsProvider.formatGb(stats.ramTotalBytes)}"
        ramTile.setData(stats.ramPercent, "${stats.ramPercent}%", ramSub, animate)

        val freeStr = "${SystemStatsProvider.formatGb(stats.storageFreeBytes)} free"
        storageTile.setData(stats.storagePercent, "${stats.storagePercent}%", freeStr, animate)
    }

    private class StatTile(context: Context, title: String) : LinearLayout(context) {
        private val ring = RingGaugeView(context)
        private val valueTv = TextView(context)
        private val titleTv = TextView(context)
        private val subTv = TextView(context)

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = DisplayUtils.dp(context, 4f)
            val padV = DisplayUtils.dp(context, 4f)
            setPadding(padH, padV, padH, padV)

            val ringBox = android.widget.FrameLayout(context)
            val ringSize = DisplayUtils.dp(context, 38f)
            ringBox.addView(ring, android.widget.FrameLayout.LayoutParams(ringSize, ringSize))
            valueTv.apply {
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                fontFeatureSettings = "tnum"
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                includeFontPadding = false
            }
            ringBox.addView(
                valueTv,
                android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            addView(ringBox, LayoutParams(ringSize, ringSize))

            val labels = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER_VERTICAL
            }
            titleTv.apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                letterSpacing = 0.08f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                includeFontPadding = false
            }
            subTv.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                fontFeatureSettings = "tnum"
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 1
                includeFontPadding = false
            }
            labels.addView(titleTv)
            labels.addView(subTv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = DisplayUtils.dp(context, 2f)
            })
            addView(labels, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = DisplayUtils.dp(context, 6f)
            })
        }

        fun applyPalette(palette: LauncherPalette, accentColor: Int) {
            ring.setColors(palette.trackColor, accentColor)
            valueTv.setTextColor(palette.textPrimary)
            titleTv.setTextColor(accentColor)
            subTv.setTextColor(palette.textSecondary)
        }

        fun setData(percent: Int, centerText: String, subtitle: String, animate: Boolean) {
            if (valueTv.text.toString() != centerText) valueTv.text = centerText
            if (subTv.text.toString() != subtitle) subTv.text = subtitle
            ring.setProgress(percent.toFloat(), animate)
        }
    }

    private class RingGaugeView(context: Context) : View(context) {
        private val stroke = DisplayUtils.dpF(context, 3.6f)
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = 0x33FFFFFF
        }
        private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = 0xFF00FFF6.toInt()
        }
        private val oval = RectF()
        private var currentProgress = 0f
        private var targetProgress = 0f
        private var animator: ValueAnimator? = null

        fun setColors(track: Int, progress: Int) {
            trackPaint.color = track
            progressPaint.color = progress
            invalidate()
        }

        fun setProgress(target: Float, animate: Boolean) {
            val clamped = target.coerceIn(0f, 100f)
            if (clamped == targetProgress) return
            targetProgress = clamped
            animator?.cancel()
            if (!animate) {
                currentProgress = clamped
                invalidate()
                return
            }
            animator = ValueAnimator.ofFloat(currentProgress, clamped).apply {
                duration = 380L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    currentProgress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val half = stroke / 2f + DisplayUtils.dpF(context, 1f)
            val size = min(width, height).toFloat()
            val offsetX = (width - size) / 2f
            val offsetY = (height - size) / 2f
            oval.set(offsetX + half, offsetY + half, offsetX + size - half, offsetY + size - half)
            canvas.drawArc(oval, 0f, 360f, false, trackPaint)
            canvas.drawArc(oval, -90f, (currentProgress / 100f) * 360f, false, progressPaint)
        }

        override fun onDetachedFromWindow() {
            animator?.cancel()
            animator = null
            currentProgress = targetProgress
            super.onDetachedFromWindow()
        }
    }
}
