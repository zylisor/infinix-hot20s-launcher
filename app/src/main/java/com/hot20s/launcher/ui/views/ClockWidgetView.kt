package com.hot20s.launcher.ui.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.hot20s.launcher.model.ClockStyle
import com.hot20s.launcher.ui.DisplayUtils
import com.hot20s.launcher.ui.LauncherPalette
import com.hot20s.launcher.ui.ThemeEngine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class ClockWidgetView(context: Context) : LinearLayout(context) {

    var onClockClick: (() -> Unit)? = null
    var onDateClick: (() -> Unit)? = null

    private var clockStyle: ClockStyle = ClockStyle.MINIMAL_STACK
    private var palette: LauncherPalette? = null
    private var isTicking = false

    private val handler = Handler(Looper.getMainLooper())
    private val secondTick = object : Runnable {
        override fun run() {
            if (!isTicking) return
            analogDial?.invalidate()
            handler.postDelayed(this, 1000L)
        }
    }

    private var analogDial: AnalogDialView? = null
    private var timeViews = mutableListOf<TextView>()
    private var dateViews = mutableListOf<TextView>()

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }

    fun applyStyle(style: ClockStyle, newPalette: LauncherPalette) {
        clockStyle = style
        palette = newPalette
        rebuild()
        refreshTime()
    }

    fun startTicking() {
        isTicking = true
        refreshTime()
        handler.removeCallbacks(secondTick)
        if (clockStyle == ClockStyle.ANALOG_GLASS) {
            handler.postDelayed(secondTick, 1000L)
        }
    }

    fun stopTicking() {
        isTicking = false
        handler.removeCallbacks(secondTick)
    }

    fun refreshTime() {
        val cal = Calendar.getInstance()
        val is24 = DateFormat.is24HourFormat(context)
        val hourFmt = if (is24) "HH" else "hh"
        val timeFmt = if (is24) "HH:mm" else "h:mm"
        val amPmFmt = SimpleDateFormat("a", Locale.getDefault()).format(cal.time)
        val hours = SimpleDateFormat(hourFmt, Locale.getDefault()).format(cal.time)
        val mins = SimpleDateFormat("mm", Locale.getDefault()).format(cal.time)
        val fullTime = SimpleDateFormat(timeFmt, Locale.getDefault()).format(cal.time)
        val dayDate = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(cal.time)
        val fullDay = SimpleDateFormat("EEEE • MMM d", Locale.getDefault()).format(cal.time)

        when (clockStyle) {
            ClockStyle.MINIMAL_STACK -> {
                timeViews.getOrNull(0)?.text = "$hours:$mins"
                dateViews.getOrNull(0)?.text = fullDay.uppercase(Locale.getDefault())
            }
            ClockStyle.BOLD_HERO -> {
                timeViews.getOrNull(0)?.text = fullTime
                timeViews.getOrNull(1)?.apply {
                    text = if (is24) "24H" else amPmFmt.uppercase(Locale.getDefault())
                }
                dateViews.getOrNull(0)?.text = dayDate
            }
            ClockStyle.ANALOG_GLASS -> {
                timeViews.getOrNull(0)?.text = if (is24) fullTime else "$fullTime $amPmFmt"
                dateViews.getOrNull(0)?.text = SimpleDateFormat("EEEE", Locale.getDefault()).format(cal.time)
                dateViews.getOrNull(1)?.text = SimpleDateFormat("MMMM d", Locale.getDefault()).format(cal.time)
                analogDial?.invalidate()
            }
            ClockStyle.COMPACT_LEFT -> {
                timeViews.getOrNull(0)?.text = fullTime
                dateViews.getOrNull(0)?.text = dayDate
                dateViews.getOrNull(1)?.text = if (is24) "Infinix Hot 20S" else amPmFmt.uppercase(Locale.getDefault())
            }
        }
    }

    private fun rebuild() {
        removeAllViews()
        timeViews.clear()
        dateViews.clear()
        analogDial = null
        handler.removeCallbacks(secondTick)
        background = null

        val p = palette ?: return
        val shadow = p.iconShadowColor
        val shadowRadius = DisplayUtils.dpF(context, 6f)

        when (clockStyle) {
            ClockStyle.MINIMAL_STACK -> {
                orientation = VERTICAL
                gravity = Gravity.START
                setPadding(
                    DisplayUtils.dp(context, 22f),
                    DisplayUtils.dp(context, 8f),
                    DisplayUtils.dp(context, 22f),
                    DisplayUtils.dp(context, 6f)
                )
                val dateTv = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    letterSpacing = 0.14f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(p.accent)
                    setShadowLayer(shadowRadius, 0f, 2f, shadow)
                    setOnClickListener { onDateClick?.invoke() }
                }
                val timeTv = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 68f)
                    typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                    fontFeatureSettings = "tnum"
                    includeFontPadding = false
                    letterSpacing = -0.03f
                    setTextColor(p.textPrimary)
                    setShadowLayer(shadowRadius, 0f, 3f, shadow)
                    setOnClickListener { onClockClick?.invoke() }
                }
                addView(dateTv)
                addView(timeTv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = DisplayUtils.dp(context, 2f)
                })
                dateViews.add(dateTv)
                timeViews.add(timeTv)
            }

            ClockStyle.BOLD_HERO -> {
                orientation = VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(
                    DisplayUtils.dp(context, 20f),
                    DisplayUtils.dp(context, 10f),
                    DisplayUtils.dp(context, 20f),
                    DisplayUtils.dp(context, 6f)
                )
                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    setOnClickListener { onClockClick?.invoke() }
                }
                val timeTv = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 72f)
                    typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
                    fontFeatureSettings = "tnum"
                    includeFontPadding = false
                    letterSpacing = -0.04f
                    setTextColor(p.textPrimary)
                    setShadowLayer(shadowRadius, 0f, 3f, shadow)
                }
                val amPmTv = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(p.textOnAccent)
                    background = ThemeEngine.glassDrawable(p.accent, 0, DisplayUtils.dpF(context, 10f), 0)
                    setPadding(
                        DisplayUtils.dp(context, 8f),
                        DisplayUtils.dp(context, 3f),
                        DisplayUtils.dp(context, 8f),
                        DisplayUtils.dp(context, 3f)
                    )
                }
                row.addView(timeTv)
                row.addView(amPmTv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    leftMargin = DisplayUtils.dp(context, 10f)
                    bottomMargin = DisplayUtils.dp(context, 14f)
                })
                val dateTv = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    letterSpacing = 0.04f
                    setTextColor(p.textSecondary)
                    setShadowLayer(shadowRadius, 0f, 2f, shadow)
                    setOnClickListener { onDateClick?.invoke() }
                }
                addView(row)
                addView(dateTv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = DisplayUtils.dp(context, 4f)
                })
                timeViews.add(timeTv)
                timeViews.add(amPmTv)
                dateViews.add(dateTv)
            }

            ClockStyle.ANALOG_GLASS -> {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    DisplayUtils.dp(context, 22f),
                    DisplayUtils.dp(context, 10f),
                    DisplayUtils.dp(context, 22f),
                    DisplayUtils.dp(context, 8f)
                )
                val dial = AnalogDialView(context, p).apply {
                    setOnClickListener { onClockClick?.invoke() }
                }
                val dialSize = DisplayUtils.dp(context, 112f)
                addView(dial, LayoutParams(dialSize, dialSize))
                analogDial = dial

                val infoCol = LinearLayout(context).apply {
                    orientation = VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    setOnClickListener { onDateClick?.invoke() }
                }
                val dayTv = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(p.textPrimary)
                    setShadowLayer(shadowRadius, 0f, 2f, shadow)
                }
                val dateTv = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTextColor(p.textSecondary)
                    setShadowLayer(shadowRadius, 0f, 2f, shadow)
                }
                val digitalChip = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    fontFeatureSettings = "tnum"
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(p.textPrimary)
                    background = ThemeEngine.glassDrawable(p.glassFill, p.glassBorder, DisplayUtils.dpF(context, 14f))
                    setPadding(
                        DisplayUtils.dp(context, 12f),
                        DisplayUtils.dp(context, 5f),
                        DisplayUtils.dp(context, 12f),
                        DisplayUtils.dp(context, 5f)
                    )
                    setOnClickListener { onClockClick?.invoke() }
                }
                infoCol.addView(dayTv)
                infoCol.addView(dateTv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = DisplayUtils.dp(context, 2f)
                })
                infoCol.addView(digitalChip, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = DisplayUtils.dp(context, 10f)
                })
                addView(infoCol, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = DisplayUtils.dp(context, 18f)
                })
                dateViews.add(dayTv)
                dateViews.add(dateTv)
                timeViews.add(digitalChip)
                if (isTicking) {
                    handler.postDelayed(secondTick, 1000L)
                }
            }

            ClockStyle.COMPACT_LEFT -> {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    DisplayUtils.dp(context, 16f),
                    DisplayUtils.dp(context, 8f),
                    DisplayUtils.dp(context, 16f),
                    DisplayUtils.dp(context, 8f)
                )
                val bar = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = ThemeEngine.glassDrawable(
                        p.glassFill,
                        p.glassBorder,
                        DisplayUtils.dpF(context, 24f),
                        DisplayUtils.dp(context, 1f)
                    )
                    setPadding(
                        DisplayUtils.dp(context, 20f),
                        DisplayUtils.dp(context, 14f),
                        DisplayUtils.dp(context, 20f),
                        DisplayUtils.dp(context, 14f)
                    )
                }
                val timeTv = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 36f)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    fontFeatureSettings = "tnum"
                    includeFontPadding = false
                    setTextColor(p.textPrimary)
                    setOnClickListener { onClockClick?.invoke() }
                }
                val rightCol = LinearLayout(context).apply {
                    orientation = VERTICAL
                    gravity = Gravity.END
                    setOnClickListener { onDateClick?.invoke() }
                }
                val dateTv = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(p.textPrimary)
                }
                val subTv = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    letterSpacing = 0.08f
                    setTextColor(p.accent)
                }
                rightCol.addView(dateTv)
                rightCol.addView(subTv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = DisplayUtils.dp(context, 2f)
                })
                bar.addView(timeTv)
                bar.addView(rightCol, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = DisplayUtils.dp(context, 14f)
                })
                addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                timeViews.add(timeTv)
                dateViews.add(dateTv)
                dateViews.add(subTv)
            }
        }
    }

    override fun onDetachedFromWindow() {
        stopTicking()
        super.onDetachedFromWindow()
    }

    private class AnalogDialView(context: Context, private val palette: LauncherPalette) : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.glassFill }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = DisplayUtils.dpF(context, 1.5f)
            color = palette.glassBorder
        }
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            color = ColorUtils.setAlphaComponent(palette.textPrimary, 150)
        }
        private val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeWidth = DisplayUtils.dpF(context, 4.5f)
            color = palette.textPrimary
        }
        private val minPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeWidth = DisplayUtils.dpF(context, 3f)
            color = palette.textPrimary
        }
        private val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeWidth = DisplayUtils.dpF(context, 1.8f)
            color = palette.accent
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = min(cx, cy) - DisplayUtils.dpF(context, 2f)

            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r, rimPaint)

            for (i in 0 until 12) {
                val angle = Math.toRadians((i * 30 - 90).toDouble())
                val isMajor = i % 3 == 0
                tickPaint.strokeWidth = DisplayUtils.dpF(context, if (isMajor) 2.6f else 1.2f)
                val inner = r * if (isMajor) 0.78f else 0.85f
                val outer = r * 0.91f
                canvas.drawLine(
                    (cx + cos(angle) * inner).toFloat(),
                    (cy + sin(angle) * inner).toFloat(),
                    (cx + cos(angle) * outer).toFloat(),
                    (cy + sin(angle) * outer).toFloat(),
                    tickPaint
                )
            }

            val cal = Calendar.getInstance()
            val sec = cal.get(Calendar.SECOND)
            val min = cal.get(Calendar.MINUTE) + sec / 60f
            val hour = (cal.get(Calendar.HOUR) % 12) + min / 60f

            val hAngle = Math.toRadians((hour * 30f - 90f).toDouble())
            val mAngle = Math.toRadians((min * 6f - 90f).toDouble())
            val sAngle = Math.toRadians((sec * 6f - 90f).toDouble())

            canvas.drawLine(
                cx, cy,
                (cx + cos(hAngle) * r * 0.48f).toFloat(),
                (cy + sin(hAngle) * r * 0.48f).toFloat(),
                hourPaint
            )
            canvas.drawLine(
                cx, cy,
                (cx + cos(mAngle) * r * 0.68f).toFloat(),
                (cy + sin(mAngle) * r * 0.68f).toFloat(),
                minPaint
            )
            canvas.drawLine(
                (cx - cos(sAngle) * r * 0.14f).toFloat(),
                (cy - sin(sAngle) * r * 0.14f).toFloat(),
                (cx + cos(sAngle) * r * 0.76f).toFloat(),
                (cy + sin(sAngle) * r * 0.76f).toFloat(),
                secPaint
            )
            canvas.drawCircle(cx, cy, DisplayUtils.dpF(context, 4f), dotPaint)
        }
    }
}
