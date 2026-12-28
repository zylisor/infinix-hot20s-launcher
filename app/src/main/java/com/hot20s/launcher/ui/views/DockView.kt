package com.hot20s.launcher.ui.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.hot20s.launcher.R
import com.hot20s.launcher.data.AppRepository
import com.hot20s.launcher.model.AppEntry
import com.hot20s.launcher.ui.DisplayUtils
import com.hot20s.launcher.ui.LauncherPalette
import com.hot20s.launcher.ui.ThemeEngine

class DockView(context: Context) : LinearLayout(context) {

    var onAppClick: ((AppEntry) -> Unit)? = null
    var onAppLongPress: ((slotIndex: Int, AppEntry, View) -> Unit)? = null
    var onSearchClick: (() -> Unit)? = null
    var onSettingsClick: (() -> Unit)? = null

    private val dockContainer: FrameLayout
    private val slotRow: LinearLayout
    private val searchPill: LinearLayout
    private val highlightView: HighlightSlotView

    private var slotCount = 5
    private var currentPalette: LauncherPalette? = null

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        val sidePad = DisplayUtils.dp(context, 14f)
        setPadding(sidePad, 0, sidePad, 0)

        dockContainer = DockContainer(context).apply {
            clipChildren = false
            clipToPadding = false
        }
        highlightView = HighlightSlotView(context)
        dockContainer.addView(
            highlightView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        slotRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(
                DisplayUtils.dp(context, 6f),
                DisplayUtils.dp(context, 8f),
                DisplayUtils.dp(context, 6f),
                DisplayUtils.dp(context, 8f)
            )
        }
        dockContainer.addView(
            slotRow,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        )
        addView(dockContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Pixel-style frosted search pill below dock
        searchPill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                DisplayUtils.dp(context, 18f),
                DisplayUtils.dp(context, 11f),
                DisplayUtils.dp(context, 12f),
                DisplayUtils.dp(context, 11f)
            )
            setOnClickListener { onSearchClick?.invoke() }
        }
        val searchIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_search)
            tag = "search_icon"
        }
        val searchText = TextView(context).apply {
            text = "Search apps"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            tag = "search_text"
        }
        val settingsWrap = FrameLayout(context).apply {
            setOnClickListener { onSettingsClick?.invoke() }
        }
        val settingsBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_settings)
            val pad = DisplayUtils.dp(context, 6f)
            setPadding(pad, pad, pad, pad)
            tag = "settings_btn"
        }
        val updateDot = View(context).apply {
            tag = "update_dot"
            visibility = View.GONE
        }
        val iconSz = DisplayUtils.dp(context, 20f)
        searchPill.addView(searchIcon, LayoutParams(iconSz, iconSz))
        searchPill.addView(searchText, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = DisplayUtils.dp(context, 12f)
        })
        val btnSz = DisplayUtils.dp(context, 32f)
        settingsWrap.addView(settingsBtn, FrameLayout.LayoutParams(btnSz, btnSz, Gravity.CENTER))
        val dotSz = DisplayUtils.dp(context, 8f)
        settingsWrap.addView(updateDot, FrameLayout.LayoutParams(dotSz, dotSz, Gravity.TOP or Gravity.END).apply {
            topMargin = DisplayUtils.dp(context, 3f)
            rightMargin = DisplayUtils.dp(context, 3f)
        })
        searchPill.addView(settingsWrap, LayoutParams(btnSz, btnSz))

        addView(searchPill, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = DisplayUtils.dp(context, 10f)
        })
    }

    fun bind(
        slots: List<String?>,
        repo: AppRepository,
        palette: LauncherPalette,
        iconScalePercent: Int,
        showDockLabels: Boolean,
        showSearchPill: Boolean
    ) {
        currentPalette = palette
        slotCount = slots.size.coerceAtLeast(1)

        dockContainer.background = ThemeEngine.glassDrawable(
            fillColor = palette.glassFill,
            borderColor = palette.glassBorder,
            cornerRadiusPx = DisplayUtils.dpF(context, 28f),
            strokeWidthPx = DisplayUtils.dp(context, 1f)
        )
        highlightView.setColor(palette.accent)

        searchPill.visibility = if (showSearchPill) VISIBLE else GONE
        searchPill.background = ThemeEngine.glassDrawable(
            fillColor = palette.glassFillStrong,
            borderColor = palette.glassBorder,
            cornerRadiusPx = DisplayUtils.dpF(context, 28f),
            strokeWidthPx = DisplayUtils.dp(context, 1f)
        )
        searchPill.findViewWithTag<ImageView>("search_icon")?.setColorFilter(palette.accent)
        searchPill.findViewWithTag<TextView>("search_text")?.setTextColor(palette.textSecondary)
        searchPill.findViewWithTag<ImageView>("settings_btn")?.setColorFilter(palette.textPrimary)
        searchPill.findViewWithTag<View>("update_dot")?.background = ThemeEngine.glassDrawable(
            palette.accent,
            palette.glassFillStrong,
            DisplayUtils.dpF(context, 4f),
            DisplayUtils.dp(context, 1f)
        )

        slotRow.removeAllViews()
        for (i in 0 until slotCount) {
            val key = slots.getOrNull(i)
            val app = key?.let { repo.getApp(it) }
            val cell = FrameLayout(context).apply {
                clipChildren = false
                clipToPadding = false
            }
            if (app != null) {
                val iconView = AppIconView(context)
                iconView.bind(
                    app = app,
                    icon = repo.getCachedIcon(app),
                    palette = palette,
                    iconScalePercent = iconScalePercent,
                    showLabel = showDockLabels,
                    withShadow = showDockLabels,
                    baseIconDp = 52f
                )
                if (iconView.iconView.drawable == null) {
                    repo.loadIconAsync(app) { iconView.updateIconFor(app, it) }
                }
                iconView.setOnClickListener { onAppClick?.invoke(app) }
                iconView.setOnLongClickListener {
                    onAppLongPress?.invoke(i, app, iconView)
                    true
                }
                cell.addView(iconView, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                ))
            }
            slotRow.addView(cell, LayoutParams(0, DisplayUtils.dp(context, if (showDockLabels) 74f else 62f), 1f))
        }
    }

    fun setUpdateAvailable(available: Boolean) {
        searchPill.findViewWithTag<View>("update_dot")?.visibility = if (available) VISIBLE else GONE
    }

    fun getSlotIndexAtScreenPoint(rawX: Float, rawY: Float): Int {
        val loc = IntArray(2)
        dockContainer.getLocationOnScreen(loc)
        val insideY = rawY >= loc[1] - DisplayUtils.dp(context, 16f) &&
            rawY <= loc[1] + dockContainer.height + DisplayUtils.dp(context, 16f)
        val insideX = rawX >= loc[0] && rawX <= loc[0] + dockContainer.width
        if (!insideX || !insideY) return -1
        val relX = (rawX - loc[0] - slotRow.paddingLeft).coerceAtLeast(0f)
        val rowW = (dockContainer.width - slotRow.paddingLeft - slotRow.paddingRight).coerceAtLeast(1)
        return ((relX / rowW) * slotCount).toInt().coerceIn(0, slotCount - 1)
    }

    fun showDropHighlight(slotIndex: Int) {
        highlightView.setHighlightedSlot(slotIndex, slotCount, slotRow.paddingLeft)
    }

    fun clearDropHighlight() {
        highlightView.setHighlightedSlot(-1, slotCount, slotRow.paddingLeft)
    }

    fun getSlotView(index: Int): View? {
        val cell = slotRow.getChildAt(index) as? FrameLayout ?: return null
        return cell.getChildAt(0)
    }

    private class HighlightSlotView(context: Context) : View(context) {
        private var slot = -1
        private var count = 5
        private var padX = 0
        private var accentColor = 0xFF38BDF8.toInt()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = DisplayUtils.dpF(context, 2f)
        }
        private val rect = RectF()

        fun setColor(color: Int) {
            accentColor = color
            fillPaint.color = ColorUtils.setAlphaComponent(color, 44)
            strokePaint.color = ColorUtils.setAlphaComponent(color, 210)
        }

        fun setHighlightedSlot(slotIndex: Int, total: Int, paddingLeft: Int) {
            if (slot == slotIndex && count == total) return
            slot = slotIndex
            count = total.coerceAtLeast(1)
            padX = paddingLeft
            invalidate()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            // Never let this MATCH_PARENT overlay inflate the wrap-content dock when the
            // parent measures us with AT_MOST; DockContainer sizes it afterwards.
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
                MeasureSpec.getSize(heightMeasureSpec)
            } else {
                0
            }
            setMeasuredDimension(w, h)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (slot < 0) return
            val w = (width - padX * 2f) / count
            val inset = DisplayUtils.dpF(context, 6f)
            rect.set(
                padX + slot * w + inset,
                inset,
                padX + (slot + 1) * w - inset,
                height - inset
            )
            val r = DisplayUtils.dpF(context, 20f)
            canvas.drawRoundRect(rect, r, r, fillPaint)
            canvas.drawRoundRect(rect, r, r, strokePaint)
        }
    }

    /**
     * Keeps the wrap-content dock at its real height: a MATCH_PARENT child (the drop
     * highlight) is remeasured to the final dock bounds instead of expanding the dock
     * to all remaining space in the home column.
     */
    private class DockContainer(context: Context) : FrameLayout(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            val exactW = MeasureSpec.makeMeasureSpec(measuredWidth, MeasureSpec.EXACTLY)
            val exactH = MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY)
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                val lp = child.layoutParams as LayoutParams
                if (lp.width == LayoutParams.MATCH_PARENT && lp.height == LayoutParams.MATCH_PARENT) {
                    child.measure(exactW, exactH)
                }
            }
        }
    }
}
