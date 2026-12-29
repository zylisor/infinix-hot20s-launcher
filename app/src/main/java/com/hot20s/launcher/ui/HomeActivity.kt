package com.hot20s.launcher.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.hot20s.launcher.data.AppRepository
import com.hot20s.launcher.data.AppUpdater
import com.hot20s.launcher.data.DeviceGuard
import com.hot20s.launcher.data.GameBooster
import com.hot20s.launcher.data.LauncherPrefs
import com.hot20s.launcher.data.SystemStatsProvider
import com.hot20s.launcher.data.UpdateCheckResult
import com.hot20s.launcher.model.AppEntry
import com.hot20s.launcher.model.GestureAction
import com.hot20s.launcher.model.HomeGesture
import com.hot20s.launcher.model.HomeItem
import com.hot20s.launcher.ui.views.AppDrawerSheet
import com.hot20s.launcher.ui.views.ClockWidgetView
import com.hot20s.launcher.ui.views.DockView
import com.hot20s.launcher.ui.views.GlassMenus
import com.hot20s.launcher.ui.views.HomePageView
import com.hot20s.launcher.ui.views.HomePagerView
import com.hot20s.launcher.ui.views.PageIndicatorView
import com.hot20s.launcher.ui.views.SystemStatsWidgetView
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.abs

class HomeActivity : Activity() {

    private lateinit var prefs: LauncherPrefs
    private lateinit var repo: AppRepository
    private lateinit var updater: AppUpdater
    private lateinit var statsProvider: SystemStatsProvider
    private lateinit var gameBooster: GameBooster
    private lateinit var wallpaperManager: WallpaperManager
    private lateinit var palette: LauncherPalette

    private lateinit var rootFrame: FrameLayout
    private lateinit var topScrim: View
    private lateinit var bottomScrim: View
    private lateinit var homeContent: LinearLayout
    private lateinit var pager: HomePagerView
    private lateinit var pageIndicator: PageIndicatorView
    private lateinit var dockView: DockView
    private lateinit var drawerSheet: AppDrawerSheet
    private lateinit var dragOverlay: ImageView

    private var clockWidget: ClockWidgetView? = null
    private var statsWidget: SystemStatsWidgetView? = null
    private val pageViews = mutableListOf<HomePageView>()

    private var homeItems: MutableList<HomeItem> = mutableListOf()
    private var dockSlots: MutableList<String?> = mutableListOf()
    private var lastPrefToken: String = ""
    private var lastLayoutRevision: Int = 0

    private var statusBarInset = 0
    private var navBarInset = 0

    // Drawer animation state (0f = closed, 1f = fully open)
    private var drawerProgress = 0f
    private var drawerAnimator: ValueAnimator? = null
    private var isDrawerOpen = false

    // Vertical swipe gesture tracking
    private var touchSlop = 0
    private var gestureDownX = 0f
    private var gestureDownY = 0f
    private var gestureActive = false
    private var gestureMode = GestureMode.NONE
    private var velocityTracker: VelocityTracker? = null
    private var twoFingerGesture = false
    private var doubleTapTimeout = 300
    private var tapTimeout = 100
    private var lastTapUpTime = 0L
    private var lastTapUpX = 0f
    private var lastTapUpY = 0f
    private var tapDownTime = 0L
    private var tapMoved = false

    // Drag & drop state
    private var armedDrag: DragPayload? = null
    private var isDraggingIcon = false
    private var lastDownRawX = 0f
    private var lastDownRawY = 0f
    private var lastDownPointerId = MotionEvent.INVALID_POINTER_ID
    private var dragPointerId = MotionEvent.INVALID_POINTER_ID
    private var dragDownX = 0f
    private var dragDownY = 0f
    private var lastDragRawX = 0f
    private var lastDragRawY = 0f
    private var dragOffsetX = 0f
    private var dragOffsetY = 0f
    private var lastEdgeFlipTime = 0L
    private var lastDropTarget: String? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val statsExecutor = Executors.newSingleThreadExecutor()
    private val statsRefreshRunnable = object : Runnable {
        override fun run() {
            refreshStatsAsync(animate = true)
            mainHandler.postDelayed(this, 3000L)
        }
    }
    private var isResumedState = false
    private var blockedDevice = false
    private var lastBlurRadius = -1
    private var lastParallaxFraction = -1f
    private var lastAutoUpdateAttemptMs = 0L
    private var freeFireLaunching = false
    private var pendingBoostFreedBytes = 0L
    private var pendingBoostGameName = "Free Fire MAX"

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_TIME_TICK,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED -> clockWidget?.refreshTime()
                Intent.ACTION_BATTERY_CHANGED -> refreshStatsAsync(animate = false)
            }
        }
    }

    private var wallpaperColorsListener: WallpaperManager.OnColorsChangedListener? = null

    private enum class GestureMode { NONE, DRAWER_UP, CONSUMED }

    private data class DragPayload(
        val app: AppEntry,
        val sourceView: View,
        val fromHomeItem: HomeItem? = null,
        val fromDockSlot: Int = -1
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!DeviceGuard.isAllowedDevice()) {
            blockedDevice = true
            Toast.makeText(this, "Hot20S Launcher is only for the Infinix Hot 20S (Android 12)", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        DisplayUtils.lockPortrait(this)
        prefs = LauncherPrefs(this)
        repo = AppRepository(this)
        updater = AppUpdater(this)
        statsProvider = SystemStatsProvider(this)
        gameBooster = GameBooster(this)
        wallpaperManager = WallpaperManager.getInstance(this)
        touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        doubleTapTimeout = ViewConfiguration.getDoubleTapTimeout()
        tapTimeout = ViewConfiguration.getTapTimeout()
        palette = ThemeEngine.compute(this, prefs.themeMode)

        DisplayUtils.preferHighestRefreshRate(this)
        DisplayUtils.configureEdgeToEdge(this, palette.lightSystemBars)

        buildViewHierarchy()
        setContentView(rootFrame)
        applyThemeToChrome()
        setupInsets()

        lastPrefToken = prefs.getChangeToken()
        lastLayoutRevision = prefs.layoutRevision
        repo.startListening {
            if (!isFinishing && !isDestroyed) refreshAllViews(preservePage = true)
        }
        repo.reload { apps ->
            if (isFinishing || isDestroyed) return@reload
            if (!prefs.isLayoutSeeded && apps.isNotEmpty()) {
                prefs.seedDefaultLayout(apps)
            }
            homeItems = prefs.getHomeItems()
            dockSlots = prefs.getDockApps(prefs.gridColumns)
            refreshAllViews(preservePage = false)
        }
    }

    private fun buildViewHierarchy() {
        rootFrame = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }

        // Subtle wallpaper gradient scrims for crisp readability on any wallpaper
        topScrim = View(this)
        bottomScrim = View(this)
        rootFrame.addView(topScrim, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            DisplayUtils.dp(this, 190f),
            Gravity.TOP
        ))
        rootFrame.addView(bottomScrim, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            DisplayUtils.dp(this, 240f),
            Gravity.BOTTOM
        ))

        // Main Home workspace (pages + indicator + dock)
        homeContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        pager = HomePagerView(this).apply {
            onScrollProgress = { pos ->
                pageIndicator.setScrollPosition(pos)
                updateWallpaperParallax(pos)
            }
            onPageChanged = {
                // no-op; indicator tracks continuously
            }
            onEmptyLongPress = { triggerHomeLongPress() }
        }
        homeContent.addView(pager, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))

        pageIndicator = PageIndicatorView(this)
        homeContent.addView(pageIndicator, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            DisplayUtils.dp(this, 22f)
        ).apply {
            bottomMargin = DisplayUtils.dp(this@HomeActivity, 4f)
        })

        dockView = DockView(this).apply {
            onAppClick = { app -> launchApp(app) }
            onAppLongPress = { slotIdx, app, view ->
                beginArmedDrag(DragPayload(app = app, sourceView = view, fromDockSlot = slotIdx))
            }
            onSearchClick = { openDrawer(focusSearch = true) }
            onSettingsClick = { openSettings() }
        }
        homeContent.addView(dockView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = DisplayUtils.dp(this@HomeActivity, 10f)
        })

        rootFrame.addView(homeContent, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Long-press on empty home wallpaper space opens glass Home menu
        rootFrame.setOnLongClickListener {
            if (!isDrawerOpen && !isDraggingIcon && armedDrag == null) {
                it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                triggerHomeLongPress()
                true
            } else {
                false
            }
        }

        // Swipe-up App Drawer Sheet
        drawerSheet = AppDrawerSheet(this).apply {
            visibility = View.INVISIBLE
            onAppClick = { app ->
                // Stop any open animation first so it cannot pull the drawer back up.
                drawerAnimator?.let { old ->
                    drawerAnimator = null
                    old.cancel()
                }
                setDrawerProgress(0f)
                isDrawerOpen = false
                clearSearchAndReset()
                launchApp(app)
            }
            onAppLongPress = { app, _ ->
                showAppActionMenu(app, fromHomeItem = null, fromDockSlot = -1)
            }
            onSettingsClick = { openSettings() }
            onDragCloseDelta = { deltaY ->
                val h = rootFrame.height.coerceAtLeast(1).toFloat()
                val p = (1f - (deltaY / h)).coerceIn(0f, 1f)
                setDrawerProgress(p)
            }
            onDragCloseRelease = { velY ->
                val shouldClose = drawerProgress < 0.82f || velY > 700f
                animateDrawerTo(if (shouldClose) 0f else 1f)
            }
        }
        rootFrame.addView(drawerSheet, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Floating dragged icon overlay
        dragOverlay = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            visibility = View.GONE
            elevation = DisplayUtils.dpF(this@HomeActivity, 14f)
        }
        rootFrame.addView(dragOverlay, FrameLayout.LayoutParams(
            DisplayUtils.dp(this, 60f),
            DisplayUtils.dp(this, 60f)
        ))
    }

    private fun setupInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(rootFrame) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            statusBarInset = maxOf(bars.top, cutout.top)
            navBarInset = bars.bottom
            homeContent.setPadding(
                bars.left,
                statusBarInset + DisplayUtils.dp(this, 8f),
                bars.right,
                navBarInset
            )
            drawerSheet.applyInsets(statusBarInset + DisplayUtils.dp(this, 6f), navBarInset)
            insets
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            isDrawerOpen && drawerSheet.hasSearchText() -> drawerSheet.clearSearchAndReset()
            isDrawerOpen -> animateDrawerTo(0f)
            drawerProgress > 0.01f -> animateDrawerTo(0f)
            pager.currentPage > 0 -> pager.snapToPage(0, smooth = true)
            else -> {
                // Home launcher ignores back on main home screen
            }
        }
    }

    private fun registerWallpaperListener() {
        val listener = WallpaperManager.OnColorsChangedListener { _, which ->
            if ((which and WallpaperManager.FLAG_SYSTEM) != 0) {
                runOnUiThread {
                    palette = ThemeEngine.compute(this, prefs.themeMode)
                    DisplayUtils.configureEdgeToEdge(this, palette.lightSystemBars)
                    applyThemeToChrome()
                    refreshAllViews(preservePage = true)
                }
            }
        }
        wallpaperColorsListener = listener
        try {
            wallpaperManager.addOnColorsChangedListener(listener, mainHandler)
        } catch (_: Exception) {
        }
    }

    private fun unregisterWallpaperListener() {
        wallpaperColorsListener?.let {
            try {
                wallpaperManager.removeOnColorsChangedListener(it)
            } catch (_: Exception) {
            }
        }
        wallpaperColorsListener = null
    }

    private fun applyThemeToChrome() {
        topScrim.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(palette.homeTopScrim, Color.TRANSPARENT)
        )
        bottomScrim.background = GradientDrawable(
            GradientDrawable.Orientation.BOTTOM_TOP,
            intArrayOf(palette.homeBottomScrim, Color.TRANSPARENT)
        )
        pageIndicator.applyPalette(palette)
        updateBlurForProgress(drawerProgress)
    }

    private fun buildPage0Header(): LinearLayout {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val clock = ClockWidgetView(this).apply {
            onClockClick = { openClockApp() }
            onDateClick = { openCalendarApp() }
        }
        clock.applyStyle(prefs.clockStyle, palette)
        if (isResumedState) clock.startTicking()
        clockWidget = clock
        header.addView(clock, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        if (prefs.showStatsWidget) {
            val stats = SystemStatsWidgetView(this).apply {
                onBatteryClick = { safeStartSettings(Intent.ACTION_POWER_USAGE_SUMMARY) }
                onRamClick = {
                    val snap = statsProvider.snapshot()
                    Toast.makeText(
                        this@HomeActivity,
                        "RAM ${SystemStatsProvider.formatGb(snap.ramUsedBytes)} / ${SystemStatsProvider.formatGb(snap.ramTotalBytes)} used",
                        Toast.LENGTH_SHORT
                    ).show()
                    safeStartSettings(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS)
                }
                onStorageClick = { safeStartSettings(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) }
            }
            stats.applyPalette(palette)
            stats.updateStats(statsProvider.snapshot(), animate = false)
            statsWidget = stats
            header.addView(stats, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = DisplayUtils.dp(this@HomeActivity, 14f)
                rightMargin = DisplayUtils.dp(this@HomeActivity, 14f)
                topMargin = DisplayUtils.dp(this@HomeActivity, 10f)
            })
        } else {
            statsWidget = null
        }

        return header
    }

    private fun refreshAllViews(preservePage: Boolean) {
        val prevPage = if (preservePage) pager.currentPage else 0
        val cols = prefs.gridColumns
        val rows = prefs.gridRows
        val hidden = prefs.hiddenApps

        // Remove items whose apps were uninstalled or hidden
        val allApps = repo.getCachedApps()
        val validKeys = allApps.map { it.componentKey }.toSet()
        val storedItems = prefs.getHomeItems()
        val visibleItems = storedItems.filter {
            it.componentKey in validKeys && it.componentKey !in hidden
        }
        dockSlots = prefs.getDockApps(cols).map { key ->
            if (key != null && key in validKeys && key !in hidden) key else null
        }.toMutableList()

        // Reserve top rows on Page 0 for Clock + optional Stats widget
        val reservedRows = when {
            prefs.showStatsWidget && rows >= 5 -> 3
            prefs.showStatsWidget -> 2
            else -> 2
        }

        // Clamp items into the grid and move any overlapping item to the next free cell
        homeItems = normalizeHomeItems(visibleItems, cols, rows, reservedRows).toMutableList()
        if (allApps.isNotEmpty() && homeItems != storedItems) {
            prefs.saveHomeItems(homeItems)
        }

        // Determine how many pages to render
        val maxItemPage = homeItems.maxOfOrNull { it.page } ?: 0
        val totalPages = (maxItemPage + 1).coerceAtLeast(1)

        // Rebuild pages
        lastParallaxFraction = -1f
        pager.removeAllViews()
        pageViews.clear()
        for (p in 0 until totalPages) {
            val pageView = HomePageView(this).apply {
                onAppClick = { app -> launchApp(app) }
                onAppLongPress = { item, app, view ->
                    beginArmedDrag(DragPayload(app = app, sourceView = view, fromHomeItem = item))
                }
            }
            val header = if (p == 0) buildPage0Header() else null
            val pageItems = homeItems.filter { it.page == p }
            pageView.bind(
                page = p,
                cols = cols,
                rows = rows,
                header = header,
                items = pageItems,
                repo = repo,
                palette = palette,
                iconScalePercent = prefs.iconScalePercent,
                showLabels = prefs.showHomeLabels,
                headerReservedRows = reservedRows
            )
            pager.addView(pageView)
            pageViews.add(pageView)
        }

        pageIndicator.setPageCount(totalPages)
        pager.snapToPage(prevPage.coerceIn(0, totalPages - 1), smooth = false)
        pageIndicator.setScrollPosition(pager.currentPage.toFloat())

        dockView.bind(
            slots = dockSlots,
            repo = repo,
            palette = palette,
            iconScalePercent = prefs.iconScalePercent,
            showDockLabels = prefs.showDockLabels,
            showSearchPill = prefs.showSearchPill
        )
        dockView.setUpdateAvailable(prefs.availableUpdateTag != null)

        val visibleDrawerApps = allApps.filter { it.componentKey !in hidden }
        val recents = prefs.getRecentApps()
            .mapNotNull { key -> repo.getApp(key) }
            .filter { it.componentKey !in hidden }
        drawerSheet.bindData(
            apps = visibleDrawerApps,
            recents = recents,
            repository = repo,
            newPalette = palette,
            columns = cols,
            iconScalePercent = prefs.iconScalePercent
        )
    }

    /**
     * Places every home item in a valid cell. If a grid change or header change makes two
     * items share a cell, the later item moves to the next free cell on this or a later page.
     */
    private fun normalizeHomeItems(
        items: List<HomeItem>,
        cols: Int,
        rows: Int,
        reservedRows: Int
    ): List<HomeItem> {
        val occupied = HashSet<String>(items.size * 2)
        val result = ArrayList<HomeItem>(items.size)
        for (item in items) {
            val startPage = item.page.coerceAtLeast(0)
            val minY = if (startPage == 0) reservedRows.coerceIn(0, rows - 1) else 0
            val x = item.cellX.coerceIn(0, cols - 1)
            val y = item.cellY.coerceIn(minY, rows - 1)
            if (occupied.add("$startPage:$x:$y")) {
                result.add(
                    if (x == item.cellX && y == item.cellY && startPage == item.page) item
                    else item.copy(cellX = x, cellY = y)
                )
                continue
            }
            var page = startPage
            var placed = false
            while (!placed) {
                val firstRow = if (page == 0) reservedRows.coerceIn(0, rows - 1) else 0
                for (yy in firstRow until rows) {
                    for (xx in 0 until cols) {
                        if (occupied.add("$page:$xx:$yy")) {
                            result.add(item.copy(page = page, cellX = xx, cellY = yy))
                            placed = true
                            break
                        }
                    }
                    if (placed) break
                }
                if (!placed) page++
            }
        }
        return result
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            if (armedDrag != null) cancelActiveDrag()
            lastDownRawX = ev.rawX
            lastDownRawY = ev.rawY
            lastDownPointerId = ev.getPointerId(0)
        }

        // 1. Active long-press drag / menu logic runs first
        val drag = armedDrag
        if (drag != null) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val idx = ev.findPointerIndex(dragPointerId)
                    if (idx < 0) return true
                    val curRawX = ev.getX(idx) + (ev.rawX - ev.x)
                    val curRawY = ev.getY(idx) + (ev.rawY - ev.y)
                    lastDragRawX = curRawX
                    lastDragRawY = curRawY
                    val dist = abs(curRawX - dragDownX) + abs(curRawY - dragDownY)
                    if (!isDraggingIcon && dist > touchSlop * 1.4f) {
                        startDraggingOverlay(drag, curRawX, curRawY)
                    }
                    if (isDraggingIcon) {
                        updateDraggingOverlay(curRawX, curRawY)
                    }
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    if (ev.getPointerId(ev.actionIndex) == dragPointerId) {
                        if (isDraggingIcon) {
                            finishDraggingOverlay(drag, lastDragRawX, lastDragRawY)
                        } else {
                            restoreDraggedSource(drag)
                            showAppActionMenu(drag.app, drag.fromHomeItem, drag.fromDockSlot)
                        }
                        clearDragState()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val idx = ev.findPointerIndex(dragPointerId)
                    val endRawX = if (idx >= 0) ev.getX(idx) + (ev.rawX - ev.x) else lastDragRawX
                    val endRawY = if (idx >= 0) ev.getY(idx) + (ev.rawY - ev.y) else lastDragRawY
                    if (isDraggingIcon) {
                        finishDraggingOverlay(drag, endRawX, endRawY)
                    } else {
                        restoreDraggedSource(drag)
                        showAppActionMenu(drag.app, drag.fromHomeItem, drag.fromDockSlot)
                    }
                    clearDragState()
                }
                MotionEvent.ACTION_CANCEL -> {
                    cancelActiveDrag()
                }
            }
            return true
        }

        // 2. Double tap on home (only when an action is set)
        val doubleTapAction = prefs.gestureAction(HomeGesture.DOUBLE_TAP)
        if (doubleTapAction != GestureAction.NONE && gestureMode != GestureMode.CONSUMED &&
            !isDrawerOpen && drawerProgress == 0f
        ) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (ev.pointerCount == 1) {
                        val now = ev.eventTime
                        if (lastTapUpTime > 0L && now - lastTapUpTime <= doubleTapTimeout &&
                            abs(ev.rawX - lastTapUpX) <= touchSlop * 2f &&
                            abs(ev.rawY - lastTapUpY) <= touchSlop * 2f
                        ) {
                            lastTapUpTime = 0L
                            gestureMode = GestureMode.CONSUMED
                            gestureActive = false
                            runGestureAction(doubleTapAction)
                            return true
                        }
                        tapDownTime = now
                        tapMoved = false
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!tapMoved && (abs(ev.rawX - lastDownRawX) > touchSlop || abs(ev.rawY - lastDownRawY) > touchSlop)) {
                        tapMoved = true
                        lastTapUpTime = 0L
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val isTap = !tapMoved && ev.pointerCount == 1 &&
                        ev.eventTime - tapDownTime <= tapTimeout + 80L
                    if (isTap) {
                        lastTapUpTime = ev.eventTime
                        lastTapUpX = ev.rawX
                        lastTapUpY = ev.rawY
                    } else {
                        lastTapUpTime = 0L
                    }
                }
                MotionEvent.ACTION_CANCEL -> lastTapUpTime = 0L
            }
        }

        // 3. Home swipe gestures: 1 or 2 fingers up/down, each with its own action
        if (!isDrawerOpen && (drawerProgress == 0f || gestureMode == GestureMode.DRAWER_UP)) {
            if (gestureMode == GestureMode.CONSUMED) {
                if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                    gestureMode = GestureMode.NONE
                }
                return true
            }
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    gestureDownX = ev.rawX
                    gestureDownY = ev.rawY
                    gestureActive = true
                    twoFingerGesture = false
                    gestureMode = GestureMode.NONE
                    velocityTracker?.recycle()
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (gestureActive && ev.pointerCount == 2) {
                        twoFingerGesture = true
                        gestureDownX = (ev.getX(0) + ev.getX(1)) / 2f + (ev.rawX - ev.x)
                        gestureDownY = (ev.getY(0) + ev.getY(1)) / 2f + (ev.rawY - ev.y)
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (gestureActive) {
                        velocityTracker?.addMovement(ev)
                        val dx = ev.rawX - gestureDownX
                        val dy = ev.rawY - gestureDownY
                        if (gestureMode == GestureMode.NONE && abs(dy) > touchSlop && abs(dy) > abs(dx) * 1.1f) {
                            val up = dy < 0f
                            val gesture = when {
                                twoFingerGesture && up -> HomeGesture.TWO_FINGER_UP
                                twoFingerGesture -> HomeGesture.TWO_FINGER_DOWN
                                up -> HomeGesture.SWIPE_UP
                                else -> HomeGesture.SWIPE_DOWN
                            }
                            val action = prefs.gestureAction(gesture)
                            // Stop icons and pages from handling this swipe.
                            val cancelEvent = MotionEvent.obtain(ev)
                            cancelEvent.action = MotionEvent.ACTION_CANCEL
                            super.dispatchTouchEvent(cancelEvent)
                            cancelEvent.recycle()
                            if (gesture == HomeGesture.SWIPE_UP && action == GestureAction.DRAWER) {
                                gestureMode = GestureMode.DRAWER_UP
                            } else {
                                gestureMode = GestureMode.CONSUMED
                                gestureActive = false
                                velocityTracker?.recycle()
                                velocityTracker = null
                                if (action != GestureAction.NONE) {
                                    runGestureAction(action)
                                }
                                return true
                            }
                        }
                        if (gestureMode == GestureMode.DRAWER_UP) {
                            val span = (rootFrame.height * 0.62f).coerceAtLeast(300f)
                            val progress = ((gestureDownY - ev.rawY) / span).coerceIn(0f, 1f)
                            setDrawerProgress(progress)
                            return true
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (gestureMode == GestureMode.DRAWER_UP) {
                        val vt = velocityTracker
                        vt?.computeCurrentVelocity(1000)
                        val vy = vt?.yVelocity ?: 0f
                        val shouldOpen = drawerProgress > 0.18f || vy < -650f
                        animateDrawerTo(if (shouldOpen) 1f else 0f)
                        gestureMode = GestureMode.NONE
                        gestureActive = false
                        vt?.recycle()
                        velocityTracker = null
                        return true
                    }
                    gestureActive = false
                    gestureMode = GestureMode.NONE
                    velocityTracker?.recycle()
                    velocityTracker = null
                }
            }
        }

        return super.dispatchTouchEvent(ev)
    }

    private fun restoreDraggedSource(drag: DragPayload) {
        drag.sourceView.alpha = 1f
        drag.sourceView.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
    }

    private fun clearDragState() {
        armedDrag = null
        isDraggingIcon = false
        dragPointerId = MotionEvent.INVALID_POINTER_ID
        pager.pagingLocked = false
    }

    private fun cancelActiveDrag() {
        val drag = armedDrag ?: return
        dragOverlay.visibility = View.GONE
        pageViews.forEach { it.clearDropHighlight() }
        dockView.clearDropHighlight()
        lastDropTarget = null
        restoreDraggedSource(drag)
        clearDragState()
    }

    private fun beginArmedDrag(payload: DragPayload) {
        if (isDrawerOpen) return
        armedDrag = payload
        isDraggingIcon = false
        dragPointerId = lastDownPointerId
        pager.pagingLocked = true
        dragDownX = lastDownRawX
        dragDownY = lastDownRawY
        lastDragRawX = lastDownRawX
        lastDragRawY = lastDownRawY
        val loc = IntArray(2)
        payload.sourceView.getLocationOnScreen(loc)
        dragOffsetX = (loc[0] + (payload.sourceView.width * payload.sourceView.scaleX) / 2f) - dragDownX
        dragOffsetY = (loc[1] + (payload.sourceView.height * payload.sourceView.scaleY) / 2f) - dragDownY
        payload.sourceView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        payload.sourceView.animate().scaleX(1.08f).scaleY(1.08f).setDuration(110L).start()
    }

    private fun startDraggingOverlay(payload: DragPayload, rawX: Float, rawY: Float) {
        isDraggingIcon = true
        payload.sourceView.alpha = 0.25f
        val size = DisplayUtils.dp(this, 62f * (prefs.iconScalePercent / 100f))
        dragOverlay.layoutParams = FrameLayout.LayoutParams(size, size)
        val cachedIcon = repo.getCachedIcon(payload.app)
        if (cachedIcon != null) {
            dragOverlay.setImageDrawable(cachedIcon)
        } else {
            dragOverlay.setImageDrawable(null)
            repo.loadIconAsync(payload.app) { icon ->
                if (isDraggingIcon && armedDrag?.app?.componentKey == payload.app.componentKey) {
                    dragOverlay.setImageDrawable(icon)
                }
            }
        }
        dragOverlay.visibility = View.VISIBLE
        dragOverlay.x = rawX + dragOffsetX - size / 2f
        dragOverlay.y = rawY + dragOffsetY - size / 2f
        dragOverlay.scaleX = 1.14f
        dragOverlay.scaleY = 1.14f
        dragOverlay.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun updateDraggingOverlay(rawX: Float, rawY: Float) {
        val size = if (dragOverlay.width > 0) dragOverlay.width else dragOverlay.layoutParams.width.coerceAtLeast(1)
        dragOverlay.x = rawX + dragOffsetX - size / 2f
        dragOverlay.y = rawY + dragOffsetY - size / 2f

        val curPage = pageViews.getOrNull(pager.currentPage)
        val dockSlot = dockView.getSlotIndexAtScreenPoint(rawX, rawY)

        if (dockSlot >= 0) {
            curPage?.clearDropHighlight()
            dockView.showDropHighlight(dockSlot)
            val key = "D:$dockSlot"
            if (lastDropTarget != key) {
                lastDropTarget = key
                dragOverlay.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        } else {
            dockView.clearDropHighlight()
            val cell = curPage?.getCellAtScreenPoint(rawX, rawY)
            if (cell != null) {
                curPage.showDropHighlight(cell.first, cell.second)
                val key = "H:${pager.currentPage}:${cell.first}:${cell.second}"
                if (lastDropTarget != key) {
                    lastDropTarget = key
                    dragOverlay.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            } else {
                curPage?.clearDropHighlight()
                lastDropTarget = null
            }
        }

        // Auto page switch when dragged close to left/right edge
        val now = System.currentTimeMillis()
        val edge = DisplayUtils.dp(this, 36f)
        if (now - lastEdgeFlipTime > 650L) {
            if (rawX < edge && pager.currentPage > 0) {
                lastEdgeFlipTime = now
                curPage?.clearDropHighlight()
                pager.snapToPage(pager.currentPage - 1, smooth = true)
            } else if (rawX > rootFrame.width - edge) {
                lastEdgeFlipTime = now
                curPage?.clearDropHighlight()
                if (pager.currentPage < pager.pageCount - 1) {
                    pager.snapToPage(pager.currentPage + 1, smooth = true)
                } else if (pager.pageCount < 6) {
                    addBlankPage()
                    pager.snapToPage(pager.pageCount - 1, smooth = true)
                }
            }
        }
    }

    private fun finishDraggingOverlay(payload: DragPayload, rawX: Float, rawY: Float) {
        dragOverlay.visibility = View.GONE
        pageViews.forEach { it.clearDropHighlight() }
        dockView.clearDropHighlight()
        lastDropTarget = null
        payload.sourceView.alpha = 1f
        payload.sourceView.scaleX = 1f
        payload.sourceView.scaleY = 1f

        val targetDockSlot = dockView.getSlotIndexAtScreenPoint(rawX, rawY)
        val curPageIdx = pager.currentPage
        val curPage = pageViews.getOrNull(curPageIdx)
        val targetCell = if (targetDockSlot < 0) curPage?.getCellAtScreenPoint(rawX, rawY) else null

        if (targetDockSlot >= 0) {
            handleDropOnDock(payload, targetDockSlot)
        } else if (targetCell != null) {
            handleDropOnHome(payload, curPageIdx, targetCell.first, targetCell.second)
        }
    }

    private fun handleDropOnDock(payload: DragPayload, targetSlot: Int) {
        val currentTargetKey = dockSlots.getOrNull(targetSlot)
        if (payload.fromDockSlot >= 0) {
            if (payload.fromDockSlot == targetSlot) return
            dockSlots[payload.fromDockSlot] = currentTargetKey
            dockSlots[targetSlot] = payload.app.componentKey
        } else if (payload.fromHomeItem != null) {
            val idx = homeItems.indexOfFirst { it.id == payload.fromHomeItem.id }
            if (idx >= 0) {
                if (currentTargetKey != null) {
                    homeItems[idx] = payload.fromHomeItem.copy(componentKey = currentTargetKey)
                } else {
                    homeItems.removeAt(idx)
                }
            }
            dockSlots[targetSlot] = payload.app.componentKey
        }
        prefs.saveHomeItems(homeItems)
        prefs.saveDockApps(dockSlots)
        refreshAllViews(preservePage = true)
    }

    private fun handleDropOnHome(payload: DragPayload, page: Int, cellX: Int, cellY: Int) {
        val occupiedIdx = homeItems.indexOfFirst { it.page == page && it.cellX == cellX && it.cellY == cellY }
        if (payload.fromHomeItem != null) {
            val srcIdx = homeItems.indexOfFirst { it.id == payload.fromHomeItem.id }
            if (srcIdx < 0) return
            if (occupiedIdx == srcIdx) return
            if (occupiedIdx >= 0) {
                val displaced = homeItems[occupiedIdx]
                homeItems[occupiedIdx] = displaced.copy(
                    page = payload.fromHomeItem.page,
                    cellX = payload.fromHomeItem.cellX,
                    cellY = payload.fromHomeItem.cellY
                )
            }
            homeItems[srcIdx] = payload.fromHomeItem.copy(page = page, cellX = cellX, cellY = cellY)
        } else if (payload.fromDockSlot >= 0) {
            if (occupiedIdx >= 0) {
                val displaced = homeItems[occupiedIdx]
                dockSlots[payload.fromDockSlot] = displaced.componentKey
                homeItems[occupiedIdx] = displaced.copy(componentKey = payload.app.componentKey)
            } else {
                dockSlots[payload.fromDockSlot] = null
                homeItems.add(
                    HomeItem(
                        id = UUID.randomUUID().toString(),
                        componentKey = payload.app.componentKey,
                        page = page,
                        cellX = cellX,
                        cellY = cellY
                    )
                )
            }
        }
        prefs.saveHomeItems(homeItems)
        prefs.saveDockApps(dockSlots)
        refreshAllViews(preservePage = true)
    }

    private fun addBlankPage() {
        val newIndex = pager.pageCount
        val pageView = HomePageView(this).apply {
            onAppClick = { app -> launchApp(app) }
            onAppLongPress = { item, app, view ->
                beginArmedDrag(DragPayload(app = app, sourceView = view, fromHomeItem = item))
            }
        }
        pageView.bind(
            page = newIndex,
            cols = prefs.gridColumns,
            rows = prefs.gridRows,
            header = null,
            items = emptyList(),
            repo = repo,
            palette = palette,
            iconScalePercent = prefs.iconScalePercent,
            showLabels = prefs.showHomeLabels,
            headerReservedRows = 0
        )
        pager.addView(pageView)
        pageViews.add(pageView)
        pageIndicator.setPageCount(pager.pageCount)
    }

    private fun addAppToFirstEmptyCell(app: AppEntry) {
        val cols = prefs.gridColumns
        val rows = prefs.gridRows
        val reservedRows = when {
            prefs.showStatsWidget && rows >= 5 -> 3
            prefs.showStatsWidget -> 2
            else -> 2
        }
        val maxPage = (homeItems.maxOfOrNull { it.page } ?: 0) + 1
        for (p in 0..maxPage) {
            val startRow = if (p == 0) reservedRows else 0
            for (y in startRow until rows) {
                for (x in 0 until cols) {
                    val occupied = homeItems.any { it.page == p && it.cellX == x && it.cellY == y }
                    if (!occupied) {
                        homeItems.add(
                            HomeItem(
                                id = UUID.randomUUID().toString(),
                                componentKey = app.componentKey,
                                page = p,
                                cellX = x,
                                cellY = y
                            )
                        )
                        prefs.saveHomeItems(homeItems)
                        refreshAllViews(preservePage = true)
                        Toast.makeText(this, "Added ${app.label} to Page ${p + 1}", Toast.LENGTH_SHORT).show()
                        return
                    }
                }
            }
        }
    }

    private fun showAppActionMenu(app: AppEntry, fromHomeItem: HomeItem?, fromDockSlot: Int) {
        val isOnHome = fromHomeItem != null || fromDockSlot >= 0
        GlassMenus.showAppMenu(
            context = this,
            app = app,
            repo = repo,
            palette = palette,
            isOnHome = isOnHome,
            onAddToHome = if (!isOnHome) {
                {
                    animateDrawerTo(0f)
                    addAppToFirstEmptyCell(app)
                }
            } else null,
            onRemoveFromHome = if (isOnHome) {
                {
                    if (fromHomeItem != null) {
                        homeItems.removeAll { it.id == fromHomeItem.id }
                        prefs.saveHomeItems(homeItems)
                    } else if (fromDockSlot >= 0 && fromDockSlot < dockSlots.size) {
                        dockSlots[fromDockSlot] = null
                        prefs.saveDockApps(dockSlots)
                    }
                    refreshAllViews(preservePage = true)
                }
            } else null,
            onHide = {
                prefs.hideApp(app.componentKey)
                homeItems.removeAll { it.componentKey == app.componentKey }
                dockSlots = dockSlots.map { if (it == app.componentKey) null else it }.toMutableList()
                prefs.saveHomeItems(homeItems)
                prefs.saveDockApps(dockSlots)
                refreshAllViews(preservePage = true)
                Toast.makeText(this, "Hidden ${app.label} (restore in Settings)", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun showWallpaperMenu() {
        GlassMenus.showWallpaperMenu(
            context = this,
            palette = palette,
            onSettings = { openSettings() },
            onWallpaper = {
                try {
                    val intent = Intent(Intent.ACTION_SET_WALLPAPER)
                    startActivity(Intent.createChooser(intent, "Choose wallpaper"))
                } catch (_: Exception) {
                    Toast.makeText(this, "Unable to open wallpaper picker", Toast.LENGTH_SHORT).show()
                }
            },
            onRefresh = {
                repo.reload {
                    if (!isFinishing && !isDestroyed) {
                        refreshAllViews(preservePage = true)
                        Toast.makeText(this, "Apps refreshed", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onResetLayout = {
                prefs.resetLayoutFlag()
                prefs.seedDefaultLayout(repo.getCachedApps())
                homeItems = prefs.getHomeItems()
                dockSlots = prefs.getDockApps(prefs.gridColumns)
                lastPrefToken = prefs.getChangeToken()
                lastLayoutRevision = prefs.layoutRevision
                refreshAllViews(preservePage = false)
                Toast.makeText(this, "Home layout reset", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun triggerHomeLongPress() {
        if (isDrawerOpen || isDraggingIcon || armedDrag != null) return
        val action = prefs.gestureAction(HomeGesture.LONG_PRESS)
        if (action != GestureAction.NONE) runGestureAction(action)
    }

    private fun runGestureAction(action: GestureAction) {
        when (action) {
            GestureAction.NONE -> return
            GestureAction.DRAWER -> openDrawer(focusSearch = false)
            GestureAction.SEARCH -> openDrawer(focusSearch = true)
            GestureAction.NOTIFICATIONS -> expandNotificationShade()
            GestureAction.SETTINGS -> openSettings()
            GestureAction.MENU -> showWallpaperMenu()
        }
        try {
            rootFrame.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } catch (_: Exception) {
        }
    }

    private fun openDrawer(focusSearch: Boolean) {
        animateDrawerTo(1f) {
            if (focusSearch) drawerSheet.focusSearch()
        }
    }

    private fun setDrawerProgress(progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        drawerProgress = p
        val h = rootFrame.height.coerceAtLeast(1).toFloat()
        if (p <= 0.001f) {
            drawerSheet.visibility = View.INVISIBLE
            drawerSheet.translationY = h
            // Drop the hardware layer once the transition is done.
            if (homeContent.layerType != View.LAYER_TYPE_NONE) {
                homeContent.setLayerType(View.LAYER_TYPE_NONE, null)
            }
        } else {
            drawerSheet.visibility = View.VISIBLE
            drawerSheet.translationY = h * (1f - p)
            // Render the scaled/faded home to one texture during the transition.
            if (homeContent.layerType != View.LAYER_TYPE_HARDWARE) {
                homeContent.setLayerType(View.LAYER_TYPE_HARDWARE, null)
            }
        }
        homeContent.alpha = (1f - p * 0.85f).coerceIn(0.15f, 1f)
        val scale = 1f - p * 0.055f
        homeContent.scaleX = scale
        homeContent.scaleY = scale
        updateBlurForProgress(p)
    }

    private fun updateBlurForProgress(progress: Float) {
        // Change the blur only when the drawer crosses half open. Updating the radius
        // every frame sent a WindowManager call per touch move, which made drags heavy.
        val target = if (prefs.glassBlurEnabled && progress > 0.5f) {
            DisplayUtils.dp(this, 20f)
        } else {
            0
        }
        if (target == lastBlurRadius) return
        lastBlurRadius = target
        DisplayUtils.applyWindowBlur(this, target)
    }

    private fun animateDrawerTo(target: Float, onEnd: (() -> Unit)? = null) {
        // Detach the old animator before cancelling so its end listener does not run.
        drawerAnimator?.let { old ->
            drawerAnimator = null
            old.cancel()
        }
        val start = drawerProgress
        val animator = ValueAnimator.ofFloat(start, target.coerceIn(0f, 1f)).apply {
            duration = (240L * abs(target - start).coerceAtLeast(0.35f)).toLong().coerceIn(120L, 260L)
            interpolator = DecelerateInterpolator(2.0f)
            addUpdateListener {
                setDrawerProgress(it.animatedValue as Float)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (animation !== drawerAnimator) return
                    drawerAnimator = null
                    isDrawerOpen = target >= 0.99f
                    if (!isDrawerOpen) {
                        drawerSheet.clearSearchAndReset()
                    }
                    onEnd?.invoke()
                }
            })
        }
        drawerAnimator = animator
        animator.start()
    }

    private fun updateWallpaperParallax(pagePos: Float) {
        val count = pager.pageCount
        if (count <= 1) return
        val fraction = (pagePos / (count - 1)).coerceIn(0f, 1f)
        if (abs(fraction - lastParallaxFraction) < 0.002f) return
        val token = rootFrame.windowToken ?: return
        lastParallaxFraction = fraction
        try {
            wallpaperManager.setWallpaperOffsets(token, fraction, 0.5f)
        } catch (_: Exception) {
        }
    }

    private fun refreshStatsAsync(animate: Boolean) {
        if (!isResumedState || !prefs.showStatsWidget) return
        statsExecutor.execute {
            val snap = statsProvider.snapshot()
            mainHandler.post {
                if (isResumedState && !isFinishing && !isDestroyed && prefs.showStatsWidget) {
                    statsWidget?.updateStats(snap, animate = animate)
                }
            }
        }
    }

    @SuppressLint("WrongConstant")
    private fun expandNotificationShade() {
        try {
            val sb = getSystemService("statusbar") ?: return
            val cls = Class.forName("android.app.StatusBarManager")
            val method = cls.getMethod("expandNotificationsPanel")
            method.invoke(sb)
        } catch (_: Exception) {
        }
    }

    private fun launchApp(app: AppEntry) {
        if (GameBooster.isFreeFire(app)) {
            val gameName = if (GameBooster.isFreeFireMax(app)) {
                "Free Fire MAX"
            } else {
                app.label.ifBlank { "Free Fire" }
            }
            freeFireLaunching = true
            pendingBoostFreedBytes = 0L
            pendingBoostGameName = gameName
            if (prefs.freeFireBoost) {
                // Clear background apps once, before the game opens. No work runs while
                // Free Fire MAX is in front, so the game gets steady frames and stable aim.
                gameBooster.boost { result ->
                    pendingBoostFreedBytes += result.freedBytes
                    Toast.makeText(
                        applicationContext,
                        "$gameName Boost: ${GameBooster.freedText(result.freedBytes)}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            // Skip the open animation so Free Fire MAX starts faster.
            val opts = try {
                ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
            } catch (_: Exception) {
                null
            }
            repo.launchApp(app, prefs, opts)
        } else {
            repo.launchApp(app, prefs)
        }
    }

    /** Lets Free Fire MAX take CPU time while the launcher is in the background. */
    private fun lowerLauncherPriority() {
        try {
            android.os.Process.setThreadPriority(
                android.os.Process.myTid(),
                android.os.Process.THREAD_PRIORITY_BACKGROUND
            )
        } catch (_: Exception) {
        }
    }

    private fun restoreLauncherPriority() {
        try {
            android.os.Process.setThreadPriority(
                android.os.Process.myTid(),
                android.os.Process.THREAD_PRIORITY_DEFAULT
            )
        } catch (_: Exception) {
        }
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun openClockApp() {
        try {
            startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            repo.findByKeywords("deskclock", "clock", "alarm")?.let { launchApp(it) }
        }
    }

    private fun openCalendarApp() {
        try {
            val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
            startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            repo.findByKeywords("calendar")?.let { launchApp(it) }
        }
    }

    private fun safeStartSettings(action: String) {
        try {
            startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (blockedDevice) return
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            if (isDrawerOpen || drawerProgress > 0f) {
                animateDrawerTo(0f)
            } else if (pager.currentPage > 0) {
                pager.snapToPage(0, smooth = true)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (blockedDevice) return
        isResumedState = true
        restoreLauncherPriority()
        if (freeFireLaunching) {
            freeFireLaunching = false
            val freed = pendingBoostFreedBytes
            pendingBoostFreedBytes = 0L
            // Android can block toasts while the game is in front, so report here too.
            if (prefs.freeFireBoost && freed > 0L) {
                Toast.makeText(
                    this,
                    "${pendingBoostGameName} Boost: ${GameBooster.freedText(freed)}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        repo.setRefreshPaused(false)
        registerWallpaperListener()
        DisplayUtils.preferHighestRefreshRate(this)
        lastBlurRadius = -1
        updateBlurForProgress(drawerProgress)
        lastParallaxFraction = -1f
        updateWallpaperParallax(pager.currentPage.toFloat())

        val currentRev = prefs.layoutRevision
        val layoutReset = currentRev != lastLayoutRevision
        if (!prefs.isLayoutSeeded && repo.getCachedApps().isNotEmpty()) {
            prefs.seedDefaultLayout(repo.getCachedApps())
        }
        val currentToken = prefs.getChangeToken()
        val newPalette = ThemeEngine.compute(this, prefs.themeMode)
        if (currentToken != lastPrefToken || layoutReset || newPalette != palette) {
            lastPrefToken = currentToken
            lastLayoutRevision = currentRev
            palette = newPalette
            DisplayUtils.configureEdgeToEdge(this, palette.lightSystemBars)
            applyThemeToChrome()
            refreshAllViews(preservePage = !layoutReset)
        } else {
            // Still refresh recent apps strip in drawer on return from an app
            val hidden = prefs.hiddenApps
            val recents = prefs.getRecentApps()
                .mapNotNull { repo.getApp(it) }
                .filter { it.componentKey !in hidden }
            drawerSheet.bindData(
                apps = repo.getCachedApps().filter { it.componentKey !in hidden },
                recents = recents,
                repository = repo,
                newPalette = palette,
                columns = prefs.gridColumns,
                iconScalePercent = prefs.iconScalePercent
            )
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        registerReceiver(systemReceiver, filter)

        clockWidget?.startTicking()
        mainHandler.removeCallbacks(statsRefreshRunnable)
        mainHandler.post(statsRefreshRunnable)
        dockView.setUpdateAvailable(prefs.availableUpdateTag != null)
        maybeAutoCheckForUpdates()
    }

    private fun maybeAutoCheckForUpdates() {
        if (!prefs.autoCheckUpdates) return
        val now = System.currentTimeMillis()
        val oneDayMs = 24L * 60L * 60L * 1000L
        if (now - prefs.lastUpdateCheckMs < oneDayMs) return
        // Throttle retries after a failed check (for example, when offline).
        if (now - lastAutoUpdateAttemptMs < 10L * 60L * 1000L) return
        lastAutoUpdateAttemptMs = now
        updater.checkForUpdate { result ->
            if (isFinishing || isDestroyed) return@checkForUpdate
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    prefs.lastUpdateCheckMs = now
                    prefs.availableUpdateTag = result.release.tagName
                    dockView.setUpdateAvailable(true)
                }
                is UpdateCheckResult.UpToDate -> {
                    prefs.lastUpdateCheckMs = now
                    prefs.availableUpdateTag = null
                    dockView.setUpdateAvailable(false)
                }
                is UpdateCheckResult.Error -> {
                    // Stay silent on background checks; retry on a later resume.
                }
            }
        }
    }

    override fun onPause() {
        if (blockedDevice) {
            super.onPause()
            return
        }
        isResumedState = false
        if (freeFireLaunching) lowerLauncherPriority()
        repo.setRefreshPaused(true)
        unregisterWallpaperListener()
        cancelActiveDrag()
        clockWidget?.stopTicking()
        mainHandler.removeCallbacks(statsRefreshRunnable)
        try {
            unregisterReceiver(systemReceiver)
        } catch (_: Exception) {
        }
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        if (blockedDevice) return
        // Android resets the main thread priority when the activity stops, so apply it again.
        if (freeFireLaunching) lowerLauncherPriority()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        statsExecutor.shutdownNow()
        if (!blockedDevice) {
            drawerAnimator?.let { old ->
                drawerAnimator = null
                old.cancel()
            }
            unregisterWallpaperListener()
            velocityTracker?.recycle()
            velocityTracker = null
            repo.shutdown()
            updater.shutdown()
            gameBooster.shutdown()
        }
        super.onDestroy()
    }
}
