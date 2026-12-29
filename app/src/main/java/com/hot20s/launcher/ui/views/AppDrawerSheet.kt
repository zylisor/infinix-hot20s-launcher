package com.hot20s.launcher.ui.views

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.hot20s.launcher.R
import com.hot20s.launcher.data.AppRepository
import com.hot20s.launcher.model.AppEntry
import com.hot20s.launcher.ui.DisplayUtils
import com.hot20s.launcher.ui.LauncherPalette
import com.hot20s.launcher.ui.ThemeEngine
import kotlin.math.abs

class AppDrawerSheet(context: Context) : FrameLayout(context) {

    var onAppClick: ((AppEntry) -> Unit)? = null
    var onAppLongPress: ((AppEntry, View) -> Unit)? = null
    var onSettingsClick: (() -> Unit)? = null
    var onDragCloseDelta: ((deltaY: Float) -> Unit)? = null
    var onDragCloseRelease: ((velocityY: Float) -> Unit)? = null

    private val handlePill: View
    private val searchContainer: LinearLayout
    private val searchIcon: ImageView
    private val searchInput: EditText
    private val clearBtn: ImageView
    private val settingsBtn: ImageView

    private val recentHeader: TextView
    private val recentScroll: HorizontalScrollView
    private val recentRow: LinearLayout
    private val allAppsHeader: TextView
    private val emptyView: TextView
    private val recyclerView: RecyclerView
    private val fastScroller: LinearLayout
    private val letterBubble: TextView

    private val adapter = DrawerAdapter()
    private var gridManager = GridLayoutManager(context, 4)

    private var repo: AppRepository? = null
    private var palette: LauncherPalette? = null
    private var allVisibleApps: List<AppEntry> = emptyList()
    private var recentApps: List<AppEntry> = emptyList()
    private var filteredApps: List<AppEntry> = emptyList()
    private var iconScale = 100
    private var gridCols = -1
    private var lastBindSignature: String? = null

    private var activeLetters: List<String> = emptyList()
    private var lastScrubLetter: String? = null

    init {
        isClickable = true
        isFocusable = true

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        // Top drag handle bar
        val handleWrap = FrameLayout(context).apply {
            setPadding(0, DisplayUtils.dp(context, 10f), 0, DisplayUtils.dp(context, 10f))
        }
        handlePill = View(context)
        handleWrap.addView(
            handlePill,
            LayoutParams(DisplayUtils.dp(context, 42f), DisplayUtils.dp(context, 4.5f), Gravity.CENTER)
        )
        content.addView(handleWrap, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Search bar row
        searchContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                DisplayUtils.dp(context, 16f),
                DisplayUtils.dp(context, 4f),
                DisplayUtils.dp(context, 8f),
                DisplayUtils.dp(context, 4f)
            )
        }
        searchIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_search)
        }
        searchInput = EditText(context).apply {
            hint = "Search apps"
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            setPadding(
                DisplayUtils.dp(context, 12f),
                DisplayUtils.dp(context, 12f),
                DisplayUtils.dp(context, 8f),
                DisplayUtils.dp(context, 12f)
            )
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    applyFilter(s?.toString()?.trim().orEmpty())
                }
            })
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH && filteredApps.isNotEmpty()) {
                    hideKeyboard()
                    onAppClick?.invoke(filteredApps.first())
                    true
                } else {
                    false
                }
            }
        }
        clearBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_close)
            val pad = DisplayUtils.dp(context, 8f)
            setPadding(pad, pad, pad, pad)
            visibility = GONE
            setOnClickListener {
                searchInput.setText("")
            }
        }
        settingsBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_settings)
            val pad = DisplayUtils.dp(context, 8f)
            setPadding(pad, pad, pad, pad)
            setOnClickListener {
                hideKeyboard()
                onSettingsClick?.invoke()
            }
        }

        val iconSz = DisplayUtils.dp(context, 20f)
        val btnSz = DisplayUtils.dp(context, 36f)
        searchContainer.addView(searchIcon, LinearLayout.LayoutParams(iconSz, iconSz))
        searchContainer.addView(searchInput, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        searchContainer.addView(clearBtn, LinearLayout.LayoutParams(btnSz, btnSz))
        searchContainer.addView(settingsBtn, LinearLayout.LayoutParams(btnSz, btnSz))

        content.addView(
            searchContainer,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                leftMargin = DisplayUtils.dp(context, 16f)
                rightMargin = DisplayUtils.dp(context, 16f)
                bottomMargin = DisplayUtils.dp(context, 10f)
            }
        )

        // Recent apps row
        recentHeader = TextView(context).apply {
            text = "RECENT"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            letterSpacing = 0.14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(
                DisplayUtils.dp(context, 22f),
                DisplayUtils.dp(context, 4f),
                DisplayUtils.dp(context, 22f),
                DisplayUtils.dp(context, 4f)
            )
        }
        recentRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(
                DisplayUtils.dp(context, 14f),
                0,
                DisplayUtils.dp(context, 14f),
                DisplayUtils.dp(context, 8f)
            )
        }
        recentScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(recentRow)
        }
        content.addView(recentHeader)
        content.addView(recentScroll)

        // All apps header
        allAppsHeader = TextView(context).apply {
            text = "ALL APPS"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            letterSpacing = 0.14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(
                DisplayUtils.dp(context, 22f),
                DisplayUtils.dp(context, 6f),
                DisplayUtils.dp(context, 22f),
                DisplayUtils.dp(context, 4f)
            )
        }
        content.addView(allAppsHeader)

        // Grid + fast scroller container
        val listHost = FrameLayout(context)
        recyclerView = RecyclerView(context).apply {
            layoutManager = gridManager
            adapter = this@AppDrawerSheet.adapter
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setPadding(
                DisplayUtils.dp(context, 10f),
                DisplayUtils.dp(context, 4f),
                DisplayUtils.dp(context, 26f),
                DisplayUtils.dp(context, 36f)
            )
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                    if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                        hideKeyboard()
                    }
                }
            })
        }
        emptyView = TextView(context).apply {
            text = "No matching apps"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            visibility = GONE
        }
        fastScroller = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(
                DisplayUtils.dp(context, 4f),
                DisplayUtils.dp(context, 8f),
                DisplayUtils.dp(context, 4f),
                DisplayUtils.dp(context, 8f)
            )
        }
        setupFastScrollerTouch()

        letterBubble = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            visibility = GONE
        }

        listHost.addView(recyclerView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        listHost.addView(emptyView, LayoutParams(LayoutParams.MATCH_PARENT, DisplayUtils.dp(context, 140f)))
        listHost.addView(
            fastScroller,
            LayoutParams(DisplayUtils.dp(context, 24f), LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL).apply {
                rightMargin = DisplayUtils.dp(context, 2f)
            }
        )
        val bubbleSz = DisplayUtils.dp(context, 62f)
        listHost.addView(
            letterBubble,
            LayoutParams(bubbleSz, bubbleSz, Gravity.CENTER)
        )

        content.addView(listHost, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun applyInsets(topPx: Int, bottomPx: Int) {
        setPadding(0, topPx, 0, 0)
        recyclerView.setPadding(
            DisplayUtils.dp(context, 10f),
            DisplayUtils.dp(context, 4f),
            DisplayUtils.dp(context, 26f),
            bottomPx + DisplayUtils.dp(context, 28f)
        )
    }

    fun bindData(
        apps: List<AppEntry>,
        recents: List<AppEntry>,
        repository: AppRepository,
        newPalette: LauncherPalette,
        columns: Int,
        iconScalePercent: Int
    ) {
        // Skip the full rebuild when nothing the drawer shows has changed (for example
        // when returning from an app). This keeps resume snappy at 120 Hz.
        val signature = buildString {
            append(newPalette.hashCode()).append('|')
                .append(columns).append('|')
                .append(iconScalePercent).append('|')
            for (app in apps) append(app.componentKey).append(':').append(app.label).append(',')
            append('|')
            for (app in recents) append(app.componentKey).append(',')
        }
        if (signature == lastBindSignature) return
        lastBindSignature = signature
        repo = repository
        palette = newPalette
        allVisibleApps = apps
        recentApps = recents
        iconScale = iconScalePercent
        if (gridCols != columns) {
            gridCols = columns
            gridManager = GridLayoutManager(context, columns)
            recyclerView.layoutManager = gridManager
        }

        // Glass sheet background with top rounded corners
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(
                DisplayUtils.dpF(context, 30f), DisplayUtils.dpF(context, 30f),
                DisplayUtils.dpF(context, 30f), DisplayUtils.dpF(context, 30f),
                0f, 0f, 0f, 0f
            )
            setColor(newPalette.drawerScrim)
            setStroke(DisplayUtils.dp(context, 1f), newPalette.glassBorder)
        }
        background = bg

        handlePill.background = ThemeEngine.glassDrawable(
            ColorUtils.setAlphaComponent(newPalette.textPrimary, 76),
            0,
            DisplayUtils.dpF(context, 3f),
            0
        )
        searchContainer.background = ThemeEngine.glassDrawable(
            newPalette.glassFillStrong,
            newPalette.glassBorder,
            DisplayUtils.dpF(context, 26f),
            DisplayUtils.dp(context, 1f)
        )
        searchIcon.setColorFilter(newPalette.accent)
        searchInput.setTextColor(newPalette.textPrimary)
        searchInput.setHintTextColor(newPalette.textSecondary)
        clearBtn.setColorFilter(newPalette.textSecondary)
        settingsBtn.setColorFilter(newPalette.textPrimary)
        recentHeader.setTextColor(newPalette.textSecondary)
        allAppsHeader.setTextColor(newPalette.textSecondary)
        emptyView.setTextColor(newPalette.textSecondary)

        letterBubble.background = ThemeEngine.glassDrawable(
            newPalette.accent,
            newPalette.glassBorder,
            DisplayUtils.dpF(context, 31f),
            DisplayUtils.dp(context, 1f)
        )
        letterBubble.setTextColor(newPalette.textOnAccent)

        rebuildRecents()
        applyFilter(searchInput.text?.toString()?.trim().orEmpty())
    }

    private fun rebuildRecents() {
        val repository = repo ?: return
        val p = palette ?: return
        recentRow.removeAllViews()
        val cellWidth = DisplayUtils.dp(context, 78f)
        for (app in recentApps.take(6)) {
            val view = AppIconView(context)
            view.bind(
                app = app,
                icon = repository.getCachedIcon(app),
                palette = p,
                iconScalePercent = iconScale,
                showLabel = true,
                withShadow = false,
                baseIconDp = 50f
            )
            if (view.iconView.drawable == null) {
                repository.loadIconAsync(app) { view.updateIconFor(app, it) }
            }
            view.setOnClickListener {
                hideKeyboard()
                onAppClick?.invoke(app)
            }
            view.setOnLongClickListener {
                hideKeyboard()
                onAppLongPress?.invoke(app, view)
                true
            }
            recentRow.addView(view, LinearLayout.LayoutParams(cellWidth, LayoutParams.WRAP_CONTENT))
        }
    }

    private fun applyFilter(query: String) {
        clearBtn.visibility = if (query.isEmpty()) GONE else VISIBLE
        val q = query.lowercase()
        filteredApps = if (q.isEmpty()) {
            allVisibleApps
        } else {
            allVisibleApps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
        val showRecents = q.isEmpty() && recentApps.isNotEmpty()
        recentHeader.visibility = if (showRecents) VISIBLE else GONE
        recentScroll.visibility = if (showRecents) VISIBLE else GONE
        allAppsHeader.text = if (q.isEmpty()) "ALL APPS (${filteredApps.size})" else "RESULTS (${filteredApps.size})"
        emptyView.visibility = if (filteredApps.isEmpty()) VISIBLE else GONE
        adapter.notifyDataSetChanged()
        rebuildFastScroller(show = q.isEmpty() && filteredApps.size >= 16)
    }

    private fun rebuildFastScroller(show: Boolean) {
        fastScroller.removeAllViews()
        if (!show) {
            fastScroller.visibility = GONE
            activeLetters = emptyList()
            return
        }
        val letters = filteredApps.map { firstLetter(it.label) }.distinct()
        activeLetters = letters
        if (letters.size < 4) {
            fastScroller.visibility = GONE
            return
        }
        val p = palette ?: return
        fastScroller.visibility = VISIBLE
        for (letter in letters) {
            val tv = TextView(context).apply {
                text = letter
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(ColorUtils.setAlphaComponent(p.textPrimary, 175))
                includeFontPadding = false
            }
            fastScroller.addView(
                tv,
                LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, DisplayUtils.dp(context, 15f))
            )
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFastScrollerTouch() {
        fastScroller.setOnTouchListener { v, ev ->
            if (activeLetters.isEmpty() || v.height <= 0) return@setOnTouchListener false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    val ratio = (ev.y / v.height).coerceIn(0f, 0.999f)
                    val idx = (ratio * activeLetters.size).toInt().coerceIn(0, activeLetters.size - 1)
                    val letter = activeLetters[idx]
                    if (letter != lastScrubLetter) {
                        lastScrubLetter = letter
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        val targetPos = filteredApps.indexOfFirst { firstLetter(it.label) == letter }
                        if (targetPos >= 0) {
                            gridManager.scrollToPositionWithOffset(targetPos, 0)
                        }
                    }
                    letterBubble.text = letter
                    letterBubble.visibility = VISIBLE
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    lastScrubLetter = null
                    letterBubble.visibility = GONE
                    true
                }
                else -> false
            }
        }
    }

    private fun firstLetter(label: String): String {
        val ch = label.firstOrNull()?.uppercaseChar() ?: '#'
        return if (ch in 'A'..'Z') ch.toString() else "#"
    }

    private val dragSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var sheetDownRawY = 0f
    private var sheetDownRawX = 0f
    private var sheetLastRawY = 0f
    private var sheetLastTime = 0L
    private var sheetVelocityY = 0f
    private var sheetDragging = false
    private var sheetStartedOnList = false

    private fun isInsideList(rawX: Float, rawY: Float): Boolean {
        val loc = IntArray(2)
        recyclerView.getLocationOnScreen(loc)
        return rawX >= loc[0] && rawX <= loc[0] + recyclerView.width &&
            rawY >= loc[1] && rawY <= loc[1] + recyclerView.height
    }

    /**
     * Swipe down anywhere in the drawer (header, search bar, recents, or the app grid
     * when it is scrolled to the top) to close it.
     */
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sheetDownRawY = ev.rawY
                sheetDownRawX = ev.rawX
                sheetLastRawY = ev.rawY
                sheetLastTime = ev.eventTime
                sheetVelocityY = 0f
                sheetDragging = false
                sheetStartedOnList = isInsideList(ev.rawX, ev.rawY)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!sheetDragging) {
                    val dy = ev.rawY - sheetDownRawY
                    val dx = abs(ev.rawX - sheetDownRawX)
                    val listCanScrollUp = sheetStartedOnList && recyclerView.canScrollVertically(-1)
                    if (dy > dragSlop && dy > dx * 1.2f && !listCanScrollUp) {
                        sheetDragging = true
                        hideKeyboard()
                        sheetLastRawY = ev.rawY
                        sheetLastTime = ev.eventTime
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                sheetDragging = false
            }
        }
        return sheetDragging
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sheetDownRawY = ev.rawY
                sheetDownRawX = ev.rawX
                sheetLastRawY = ev.rawY
                sheetLastTime = ev.eventTime
                sheetVelocityY = 0f
                sheetDragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val totalDy = ev.rawY - sheetDownRawY
                if (!sheetDragging && totalDy > dragSlop) {
                    sheetDragging = true
                    hideKeyboard()
                    sheetLastRawY = ev.rawY
                    sheetLastTime = ev.eventTime
                }
                if (sheetDragging) {
                    val dt = (ev.eventTime - sheetLastTime).coerceAtLeast(1L)
                    sheetVelocityY = ((ev.rawY - sheetLastRawY) / dt) * 1000f
                    sheetLastRawY = ev.rawY
                    sheetLastTime = ev.eventTime
                    onDragCloseDelta?.invoke(totalDy.coerceAtLeast(0f))
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (sheetDragging) {
                    sheetDragging = false
                    onDragCloseRelease?.invoke(sheetVelocityY)
                }
                sheetDragging = false
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    fun focusSearch() {
        searchInput.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        postDelayed({
            if (isAttachedToWindow && visibility == VISIBLE) {
                imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
            }
        }, 120L)
    }

    fun clearSearchAndReset() {
        hideKeyboard()
        if (!searchInput.text.isNullOrEmpty()) {
            searchInput.setText("")
        }
        recyclerView.scrollToPosition(0)
    }

    fun hasSearchText(): Boolean = !searchInput.text.isNullOrEmpty()

    fun hideKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchInput.windowToken, 0)
        searchInput.clearFocus()
    }

    private inner class DrawerAdapter : RecyclerView.Adapter<DrawerAdapter.VH>() {

        inner class VH(val iconView: AppIconView) : RecyclerView.ViewHolder(iconView)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = AppIconView(parent.context)
            val lp = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT,
                DisplayUtils.dp(parent.context, 92f)
            )
            view.layoutParams = lp
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = filteredApps[position]
            val repository = repo ?: return
            val p = palette ?: return
            holder.iconView.bind(
                app = app,
                icon = repository.getCachedIcon(app),
                palette = p,
                iconScalePercent = iconScale,
                showLabel = true,
                withShadow = false,
                baseIconDp = if (gridCols >= 5) 50f else 56f
            )
            if (holder.iconView.iconView.drawable == null) {
                repository.loadIconAsync(app) { holder.iconView.updateIconFor(app, it) }
            }
            holder.iconView.setOnClickListener {
                hideKeyboard()
                onAppClick?.invoke(app)
            }
            holder.iconView.setOnLongClickListener {
                hideKeyboard()
                onAppLongPress?.invoke(app, holder.iconView)
                true
            }
        }

        override fun getItemCount(): Int = filteredApps.size
    }
}
