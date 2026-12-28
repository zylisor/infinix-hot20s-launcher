package com.hot20s.launcher.ui.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.core.graphics.ColorUtils
import com.hot20s.launcher.data.AppRepository
import com.hot20s.launcher.model.AppEntry
import com.hot20s.launcher.model.HomeItem
import com.hot20s.launcher.ui.DisplayUtils
import com.hot20s.launcher.ui.LauncherPalette

class HomePageView(context: Context) : FrameLayout(context) {

    var pageIndex: Int = 0
    var onAppClick: ((AppEntry) -> Unit)? = null
    var onAppLongPress: ((HomeItem, AppEntry, View) -> Unit)? = null

    private var cols = 5
    private var rows = 5
    private var minAppRow = 0
    private var dropX = -1
    private var dropY = -1
    private var headerBottomPx = 0

    private val highlightFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val highlightStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = DisplayUtils.dpF(context, 2f)
    }
    private val highlightRect = RectF()

    private val cellChildren = mutableListOf<Pair<HomeItem, AppIconView>>()
    var headerView: View? = null
        private set

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
        val sidePad = DisplayUtils.dp(context, 10f)
        setPadding(sidePad, 0, sidePad, 0)
    }

    fun bind(
        page: Int,
        cols: Int,
        rows: Int,
        header: View?,
        items: List<HomeItem>,
        repo: AppRepository,
        palette: LauncherPalette,
        iconScalePercent: Int,
        showLabels: Boolean,
        headerReservedRows: Int
    ) {
        this.pageIndex = page
        this.cols = cols
        this.rows = rows
        this.minAppRow = if (header != null) headerReservedRows.coerceIn(0, rows - 1) else 0

        highlightFill.color = ColorUtils.setAlphaComponent(palette.accent, 42)
        highlightStroke.color = ColorUtils.setAlphaComponent(palette.accent, 210)

        removeAllViews()
        cellChildren.clear()
        headerView = header
        if (header != null) {
            addView(header)
        }

        for (item in items) {
            val app = repo.getApp(item.componentKey) ?: continue
            val iconView = AppIconView(context)
            iconView.bind(
                app = app,
                icon = repo.getCachedIcon(app),
                palette = palette,
                iconScalePercent = iconScalePercent,
                showLabel = showLabels,
                withShadow = true,
                baseIconDp = if (cols >= 5) 52f else 58f
            )
            if (iconView.iconView.drawable == null) {
                repo.loadIconAsync(app) { iconView.updateIconFor(app, it) }
            }
            iconView.setOnClickListener { onAppClick?.invoke(app) }
            iconView.setOnLongClickListener {
                onAppLongPress?.invoke(item, app, iconView)
                true
            }
            cellChildren.add(item to iconView)
            addView(iconView)
        }
        requestLayout()
    }

    fun findViewForItem(itemId: String): View? =
        cellChildren.firstOrNull { it.first.id == itemId }?.second

    fun getCellAtScreenPoint(rawX: Float, rawY: Float): Pair<Int, Int>? {
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val localX = rawX - loc[0] - paddingLeft
        val localY = rawY - loc[1] - paddingTop
        val availW = (width - paddingLeft - paddingRight).coerceAtLeast(1)
        val availH = (height - paddingTop - paddingBottom).coerceAtLeast(1)
        if (localX < 0 || localX > availW || localY < 0 || localY > availH) return null

        val cellW = availW.toFloat() / cols
        val cellH = availH.toFloat() / rows
        val cx = (localX / cellW).toInt().coerceIn(0, cols - 1)
        val cy = (localY / cellH).toInt().coerceIn(0, rows - 1)
        if (cy < minAppRow) return null
        return cx to cy
    }

    fun showDropHighlight(cellX: Int, cellY: Int) {
        if (dropX == cellX && dropY == cellY) return
        dropX = cellX
        dropY = cellY
        invalidate()
    }

    fun clearDropHighlight() {
        if (dropX == -1 && dropY == -1) return
        dropX = -1
        dropY = -1
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)

        val availW = (w - paddingLeft - paddingRight).coerceAtLeast(1)
        val availH = (h - paddingTop - paddingBottom).coerceAtLeast(1)
        val cellW = availW / cols
        val cellH = availH / rows

        headerView?.let { hdr ->
            val maxHeaderH = (minAppRow * cellH).coerceAtLeast(cellH)
            hdr.measure(
                MeasureSpec.makeMeasureSpec(availW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(maxHeaderH, MeasureSpec.AT_MOST)
            )
            headerBottomPx = hdr.measuredHeight
        }

        for ((_, view) in cellChildren) {
            view.measure(
                MeasureSpec.makeMeasureSpec(cellW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(cellH, MeasureSpec.EXACTLY)
            )
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val availW = (width - paddingLeft - paddingRight).coerceAtLeast(1)
        val availH = (height - paddingTop - paddingBottom).coerceAtLeast(1)
        val cellW = availW.toFloat() / cols
        val cellH = availH.toFloat() / rows

        headerView?.let { hdr ->
            val reservedH = minAppRow * cellH
            val topOffset = paddingTop + ((reservedH - hdr.measuredHeight) * 0.45f).toInt().coerceAtLeast(0)
            hdr.layout(
                paddingLeft,
                topOffset,
                paddingLeft + hdr.measuredWidth,
                topOffset + hdr.measuredHeight
            )
        }

        for ((item, view) in cellChildren) {
            val cx = item.cellX.coerceIn(0, cols - 1)
            val cy = item.cellY.coerceIn(minAppRow, rows - 1)
            val x = (paddingLeft + cx * cellW).toInt()
            val y = (paddingTop + cy * cellH).toInt()
            val endX = (paddingLeft + (cx + 1) * cellW).toInt()
            val endY = (paddingTop + (cy + 1) * cellH).toInt()
            view.layout(x, y, endX, endY)
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (dropX in 0 until cols && dropY in minAppRow until rows) {
            val availW = (width - paddingLeft - paddingRight).toFloat()
            val availH = (height - paddingTop - paddingBottom).toFloat()
            val cellW = availW / cols
            val cellH = availH / rows
            val inset = DisplayUtils.dpF(context, 6f)
            highlightRect.set(
                paddingLeft + dropX * cellW + inset,
                paddingTop + dropY * cellH + inset,
                paddingLeft + (dropX + 1) * cellW - inset,
                paddingTop + (dropY + 1) * cellH - inset
            )
            val r = DisplayUtils.dpF(context, 20f)
            canvas.drawRoundRect(highlightRect, r, r, highlightFill)
            canvas.drawRoundRect(highlightRect, r, r, highlightStroke)
        }
        super.dispatchDraw(canvas)
    }
}
