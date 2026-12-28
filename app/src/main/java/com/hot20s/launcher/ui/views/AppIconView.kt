package com.hot20s.launcher.ui.views

import android.content.Context
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.hot20s.launcher.model.AppEntry
import com.hot20s.launcher.ui.DisplayUtils
import com.hot20s.launcher.ui.LauncherPalette

class AppIconView(context: Context) : LinearLayout(context) {

    val iconView = ImageView(context)
    val labelView = TextView(context)

    var entry: AppEntry? = null
        private set

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        clipChildren = false
        clipToPadding = false
        val padH = DisplayUtils.dp(context, 4f)
        val padV = DisplayUtils.dp(context, 4f)
        setPadding(padH, padV, padH, padV)

        iconView.scaleType = ImageView.ScaleType.FIT_CENTER
        val baseSize = DisplayUtils.dp(context, 54f)
        addView(iconView, LayoutParams(baseSize, baseSize))

        labelView.apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            includeFontPadding = false
            val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            lp.topMargin = DisplayUtils.dp(context, 5f)
            layoutParams = lp
        }
        addView(labelView)
    }

    fun bind(
        app: AppEntry,
        icon: Drawable?,
        palette: LauncherPalette,
        iconScalePercent: Int,
        showLabel: Boolean,
        withShadow: Boolean = true,
        baseIconDp: Float = 54f
    ) {
        entry = app
        iconView.setImageDrawable(icon)
        val sizePx = DisplayUtils.dp(context, baseIconDp * (iconScalePercent / 100f))
        val lp = iconView.layoutParams as LayoutParams
        if (lp.width != sizePx || lp.height != sizePx) {
            lp.width = sizePx
            lp.height = sizePx
            iconView.layoutParams = lp
        }
        labelView.text = app.label
        labelView.visibility = if (showLabel) VISIBLE else GONE
        labelView.setTextColor(palette.textPrimary)
        if (withShadow) {
            labelView.setShadowLayer(
                DisplayUtils.dpF(context, 3f),
                0f,
                DisplayUtils.dpF(context, 1f),
                palette.iconShadowColor
            )
        } else {
            labelView.setShadowLayer(0f, 0f, 0f, 0)
        }
    }

    fun updateIcon(icon: Drawable?) {
        iconView.setImageDrawable(icon)
    }

    /** Updates the icon only if this view is still bound to the same app (safe for recycled views). */
    fun updateIconFor(app: AppEntry, icon: Drawable?) {
        if (entry?.componentKey == app.componentKey) {
            iconView.setImageDrawable(icon)
        }
    }

    fun animatePress(pressed: Boolean) {
        val target = if (pressed) 0.89f else 1f
        animate()
            .scaleX(target)
            .scaleY(target)
            .setDuration(if (pressed) 90L else 190L)
            .setInterpolator(if (pressed) null else OvershootInterpolator(1.3f))
            .start()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> animatePress(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> animatePress(false)
        }
        return super.dispatchTouchEvent(ev)
    }
}
