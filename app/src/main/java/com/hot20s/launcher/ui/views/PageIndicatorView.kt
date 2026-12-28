package com.hot20s.launcher.ui.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import androidx.core.graphics.ColorUtils
import com.hot20s.launcher.ui.DisplayUtils
import com.hot20s.launcher.ui.LauncherPalette

class PageIndicatorView(context: Context) : View(context) {

    private var pageCount = 1
    private var positionOffset = 0f // continuous e.g. 0.0..pageCount-1
    private var activeColor = 0xFFFFFFFF.toInt()
    private var inactiveColor = 0x66FFFFFF

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    fun applyPalette(palette: LauncherPalette) {
        activeColor = palette.accent
        inactiveColor = ColorUtils.setAlphaComponent(palette.textPrimary, if (palette.isDark) 88 else 72)
        invalidate()
    }

    fun setPageCount(count: Int) {
        val newCount = count.coerceAtLeast(1)
        if (newCount == pageCount) return
        pageCount = newCount
        positionOffset = positionOffset.coerceIn(0f, (pageCount - 1).coerceAtLeast(0).toFloat())
        invalidate()
    }

    fun setScrollPosition(position: Float) {
        val clamped = position.coerceIn(0f, (pageCount - 1).coerceAtLeast(0).toFloat())
        if (clamped == positionOffset) return
        positionOffset = clamped
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (pageCount <= 1) return

        val dotSize = DisplayUtils.dpF(context, 6f)
        val activeWidth = DisplayUtils.dpF(context, 20f)
        val gap = DisplayUtils.dpF(context, 7f)

        val totalWidth = (pageCount - 1) * (dotSize + gap) + activeWidth
        var startX = (width - totalWidth) / 2f
        val cy = height / 2f

        for (i in 0 until pageCount) {
            val distance = kotlin.math.abs(positionOffset - i).coerceIn(0f, 1f)
            val t = 1f - distance
            val w = dotSize + (activeWidth - dotSize) * t
            paint.color = ColorUtils.blendARGB(inactiveColor, activeColor, t)
            rect.set(startX, cy - dotSize / 2f, startX + w, cy + dotSize / 2f)
            canvas.drawRoundRect(rect, dotSize / 2f, dotSize / 2f, paint)
            startX += w + gap
        }
    }
}
