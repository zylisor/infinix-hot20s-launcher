package com.hot20s.launcher.ui.views

import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.OverScroller
import kotlin.math.abs

class HomePagerView(context: Context) : ViewGroup(context) {

    var currentPage: Int = 0
        private set

    var onScrollProgress: ((Float) -> Unit)? = null
    var onPageChanged: ((Int) -> Unit)? = null
    var onEmptyLongPress: (() -> Unit)? = null

    private val scroller = OverScroller(context, DecelerateInterpolator(1.8f))
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val maxFlingVelocity = ViewConfiguration.get(context).scaledMaximumFlingVelocity
    private var velocityTracker: VelocityTracker? = null

    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastLayoutWidth = 0
    private var isDraggingH = false
    private var longPressPending = false
    private var longPressTriggered = false

    private val longPressRunnable = Runnable {
        if (longPressPending && !isDraggingH && !pagingLocked && isShown && hasWindowFocus()) {
            longPressPending = false
            longPressTriggered = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onEmptyLongPress?.invoke()
        }
    }

    var pagingLocked: Boolean = false
        set(value) {
            field = value
            if (value) {
                cancelEmptyLongPress()
                isDraggingH = false
                velocityTracker?.recycle()
                velocityTracker = null
                if (!scroller.isFinished) scroller.abortAnimation()
            }
        }

    init {
        clipChildren = false
        clipToPadding = false
    }

    val pageCount: Int get() = childCount

    fun snapToPage(page: Int, smooth: Boolean = true) {
        if (childCount == 0) return
        val target = page.coerceIn(0, childCount - 1)
        val changed = target != currentPage
        currentPage = target
        val targetX = target * width
        if (smooth && width > 0) {
            scroller.abortAnimation()
            scroller.startScroll(scrollX, 0, targetX - scrollX, 0, 280)
            postInvalidateOnAnimation()
        } else {
            scroller.abortAnimation()
            scrollTo(targetX, 0)
            notifyScrollProgress()
        }
        if (changed) onPageChanged?.invoke(target)
    }

    private fun scheduleLongPress() {
        cancelEmptyLongPress()
        longPressTriggered = false
        longPressPending = true
        postDelayed(longPressRunnable, longPressTimeout)
    }

    private fun cancelEmptyLongPress() {
        longPressPending = false
        removeCallbacks(longPressRunnable)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        for (i in 0 until childCount) {
            getChildAt(i).measure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
            )
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val h = b - t
        for (i in 0 until childCount) {
            getChildAt(i).layout(i * w, 0, (i + 1) * w, h)
        }
        if (childCount > 0) {
            val clamped = currentPage.coerceIn(0, childCount - 1)
            currentPage = clamped
            if (w != lastLayoutWidth) {
                lastLayoutWidth = w
                scroller.abortAnimation()
            }
            if (scroller.isFinished) {
                scrollTo(clamped * w, 0)
                notifyScrollProgress()
            }
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (pagingLocked || childCount <= 1) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                lastX = ev.x
                isDraggingH = false
                longPressTriggered = false
                if (!scroller.isFinished) {
                    scroller.abortAnimation()
                    isDraggingH = true
                }
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelEmptyLongPress()
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(ev)
                val dx = abs(ev.x - downX)
                val dy = abs(ev.y - downY)
                if (dx > touchSlop && dx > dy * 1.05f) {
                    isDraggingH = true
                    lastX = ev.x
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDraggingH = false
                velocityTracker?.recycle()
                velocityTracker = null
            }
        }
        return isDraggingH
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (pagingLocked || childCount == 0) {
            cancelEmptyLongPress()
            return false
        }
        if (childCount > 1) {
            if (velocityTracker == null) velocityTracker = VelocityTracker.obtain()
            velocityTracker?.addMovement(ev)
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                lastX = ev.x
                if (childCount > 1) scroller.abortAnimation()
                if (!isDraggingH && onEmptyLongPress != null) {
                    scheduleLongPress()
                    return true
                }
                return childCount > 1
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelEmptyLongPress()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(ev.x - downX) > touchSlop || abs(ev.y - downY) > touchSlop) {
                    cancelEmptyLongPress()
                }
                if (childCount <= 1 || longPressTriggered) return true
                val dx = lastX - ev.x
                lastX = ev.x
                val maxScroll = (childCount - 1) * width
                val next = scrollX + dx.toInt()
                val rubber = when {
                    next < 0 -> (scrollX + dx * 0.25f).toInt()
                    next > maxScroll -> (scrollX + dx * 0.25f).toInt()
                    else -> next
                }
                scrollTo(rubber.coerceIn(-width / 6, maxScroll + width / 6), 0)
                notifyScrollProgress()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cancelEmptyLongPress()
                val wasLongPress = longPressTriggered
                longPressTriggered = false
                if (!wasLongPress && childCount > 1) {
                    if (ev.actionMasked == MotionEvent.ACTION_UP) {
                        val vt = velocityTracker
                        vt?.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
                        val vx = vt?.xVelocity ?: 0f
                        val target = when {
                            vx < -minFlingVelocity * 2f -> currentPage + 1
                            vx > minFlingVelocity * 2f -> currentPage - 1
                            width > 0 -> ((scrollX + width * 0.5f) / width).toInt()
                            else -> currentPage
                        }
                        snapToPage(target, true)
                    } else if (scrollX != currentPage * width) {
                        snapToPage(currentPage, true)
                    }
                }
                isDraggingH = false
                velocityTracker?.recycle()
                velocityTracker = null
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.currX, scroller.currY)
            notifyScrollProgress()
            postInvalidateOnAnimation()
        }
    }

    override fun onDetachedFromWindow() {
        cancelEmptyLongPress()
        velocityTracker?.recycle()
        velocityTracker = null
        super.onDetachedFromWindow()
    }

    private fun notifyScrollProgress() {
        if (width <= 0 || childCount <= 1) {
            onScrollProgress?.invoke(0f)
            return
        }
        val pos = (scrollX.toFloat() / width).coerceIn(0f, (childCount - 1).toFloat())
        onScrollProgress?.invoke(pos)
    }
}
