package com.hot20s.launcher.ui

import android.app.Activity
import android.app.ActivityOptions
import android.app.Dialog
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.hot20s.launcher.BuildConfig
import com.hot20s.launcher.R
import com.hot20s.launcher.data.AppRepository
import com.hot20s.launcher.data.AppUpdater
import com.hot20s.launcher.data.DeviceGuard
import com.hot20s.launcher.data.FreeFireTune
import com.hot20s.launcher.data.GameBooster
import com.hot20s.launcher.data.LauncherPrefs
import com.hot20s.launcher.data.SystemStatsProvider
import com.hot20s.launcher.data.UpdateCheckResult
import com.hot20s.launcher.data.UpdateRelease
import com.hot20s.launcher.model.ClockStyle
import com.hot20s.launcher.model.GestureAction
import com.hot20s.launcher.model.HomeGesture
import com.hot20s.launcher.model.ThemeMode
import com.hot20s.launcher.ui.views.ClockWidgetView
import com.hot20s.launcher.ui.views.SystemStatsWidgetView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class SettingsActivity : Activity() {

    private companion object {
        const val REQUEST_ROLE = 1001
    }

    private lateinit var prefs: LauncherPrefs
    private lateinit var repo: AppRepository
    private lateinit var updater: AppUpdater
    private lateinit var statsProvider: SystemStatsProvider
    private lateinit var gameBooster: GameBooster
    private lateinit var palette: LauncherPalette

    private lateinit var rootFrame: FrameLayout
    private lateinit var contentScroll: ScrollView
    private lateinit var contentContainer: LinearLayout

    private var blockedDevice = false
    private var updateStatusText: String = ""
    private var isCheckingUpdate: Boolean = false
    private var discoveredRelease: UpdateRelease? = null
    private var pendingInstallApk: File? = null
    private var activeUpdateDialog: Dialog? = null
    private var activeSheetDialog: Dialog? = null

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

        DisplayUtils.preferHighestRefreshRate(this)
        rootFrame = FrameLayout(this)
        contentScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = true
        }
        contentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val side = DisplayUtils.dp(this@SettingsActivity, 16f)
            setPadding(side, DisplayUtils.dp(this@SettingsActivity, 12f), side, DisplayUtils.dp(this@SettingsActivity, 32f))
        }
        contentScroll.addView(contentContainer)
        rootFrame.addView(contentScroll)
        setContentView(rootFrame)

        ViewCompat.setOnApplyWindowInsetsListener(rootFrame) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val top = maxOf(bars.top, cutout.top)
            contentScroll.setPadding(bars.left, top, bars.right, bars.bottom)
            insets
        }

        repo.reload { if (!isFinishing && !isDestroyed) render() }
        render()
    }

    private fun render() {
        palette = ThemeEngine.compute(this, prefs.themeMode)
        DisplayUtils.configureEdgeToEdge(this, palette.lightSystemBars)
        rootFrame.setBackgroundColor(palette.drawerScrim)
        DisplayUtils.applyWindowBlur(
            this,
            if (prefs.glassBlurEnabled) DisplayUtils.dp(this, 26f) else 0
        )

        val savedScrollY = contentScroll.scrollY
        contentContainer.removeAllViews()

        // Top Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 6f), 0, DisplayUtils.dp(this@SettingsActivity, 16f))
        }
        val backBtn = ImageView(this).apply {
            setImageResource(R.drawable.ic_back)
            setColorFilter(palette.textPrimary)
            val pad = DisplayUtils.dp(this@SettingsActivity, 10f)
            setPadding(pad, pad, pad, pad)
            background = ThemeEngine.glassDrawable(palette.glassFill, palette.glassBorder, DisplayUtils.dpF(this@SettingsActivity, 20f))
            setOnClickListener { finish() }
        }
        val btnSz = DisplayUtils.dp(this, 40f)
        topBar.addView(backBtn, LinearLayout.LayoutParams(btnSz, btnSz))
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(TextView(this).apply {
            text = "Launcher Settings"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(palette.textPrimary)
        })
        titleCol.addView(TextView(this).apply {
            text = "Android 12 launcher for Infinix Hot 20S"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(palette.textSecondary)
        })
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = DisplayUtils.dp(this@SettingsActivity, 14f)
        })
        contentContainer.addView(topBar)

        // Live preview card
        contentContainer.addView(buildPreviewCard())

        // APPEARANCE
        addSectionTitle("APPEARANCE")
        val themeCard = createCard()
        themeCard.addView(rowLabel("Glass Theme", "Mint glass palette with a #00FFF6 accent"))
        themeCard.addView(chipRow(
            options = ThemeMode.entries.map { it.key to it.label },
            selectedKey = prefs.themeMode.key
        ) { key ->
            prefs.themeMode = ThemeMode.fromKey(key)
            render()
        })
        themeCard.addView(divider())
        themeCard.addView(switchRow(
            title = "Frosted Wallpaper Blur",
            subtitle = "Real-time Android 12 glass blur",
            checked = prefs.glassBlurEnabled
        ) { checked ->
            prefs.glassBlurEnabled = checked
            render()
        })
        contentContainer.addView(themeCard)

        // CLOCK & WIDGETS
        addSectionTitle("CLOCK & WIDGETS")
        val clockCard = createCard()
        clockCard.addView(rowLabel("Clock Style", "Tap clock for Alarms, date for Calendar"))
        clockCard.addView(chipRow(
            options = ClockStyle.entries.map { it.key to it.label },
            selectedKey = prefs.clockStyle.key
        ) { key ->
            prefs.clockStyle = ClockStyle.fromKey(key)
            render()
        })
        clockCard.addView(divider())
        clockCard.addView(switchRow(
            title = "Live System Stats Widget",
            subtitle = "Battery %, RAM usage, and free storage rings",
            checked = prefs.showStatsWidget
        ) { checked ->
            prefs.showStatsWidget = checked
            render()
        })
        contentContainer.addView(clockCard)

        // GRID & ICONS
        addSectionTitle("HOME & GRID")
        val gridCard = createCard()
        gridCard.addView(rowLabel("Grid Columns", "Also controls dock slots & app drawer columns"))
        gridCard.addView(chipRow(
            options = listOf("4" to "4 Columns", "5" to "5 Columns"),
            selectedKey = prefs.gridColumns.toString()
        ) { key ->
            prefs.gridColumns = key.toInt()
            render()
        })
        gridCard.addView(divider())
        gridCard.addView(rowLabel("Home Rows", "Total rows per page"))
        gridCard.addView(chipRow(
            options = listOf("4" to "4 Rows", "5" to "5 Rows", "6" to "6 Rows"),
            selectedKey = prefs.gridRows.toString()
        ) { key ->
            prefs.gridRows = key.toInt()
            render()
        })
        gridCard.addView(divider())
        gridCard.addView(iconScaleSlider())
        gridCard.addView(divider())
        gridCard.addView(switchRow("Show Home Labels", "Display app names under home icons", prefs.showHomeLabels) {
            prefs.showHomeLabels = it
        })
        gridCard.addView(divider())
        gridCard.addView(switchRow("Show Dock Labels", "Display app names inside bottom dock", prefs.showDockLabels) {
            prefs.showDockLabels = it
        })
        gridCard.addView(divider())
        gridCard.addView(switchRow("Show Bottom Search Pill", "Quick search bar with settings shortcut", prefs.showSearchPill) {
            prefs.showSearchPill = it
        })
        contentContainer.addView(gridCard)

        // HOME GESTURES
        addSectionTitle("HOME GESTURES")
        val gestureCard = createCard()
        gestureCard.addView(rowLabel("Home Gestures", "Choose what each gesture on the home screen does"))
        HomeGesture.entries.forEach { gesture ->
            gestureCard.addView(divider())
            gestureCard.addView(rowLabel(gesture.label, "Opens: ${prefs.gestureAction(gesture).label}"))
            gestureCard.addView(chipGrid(
                options = GestureAction.entries.map { it.key to it.label },
                selectedKey = prefs.gestureAction(gesture).key
            ) { key ->
                prefs.setGestureAction(gesture, GestureAction.fromKey(key))
                render()
            })
        }
        contentContainer.addView(gestureCard)

        // APPS & SYSTEM
        addSectionTitle("APPS & SYSTEM")
        val sysCard = createCard()
        sysCard.addView(navRow(
            iconRes = R.drawable.ic_home,
            title = "Set as Default Home App",
            subtitle = "Switch from XOS Launcher to Hot20S Launcher"
        ) { requestDefaultHomeRole() })
        sysCard.addView(divider())
        val hiddenCount = prefs.hiddenApps.size
        sysCard.addView(navRow(
            iconRes = R.drawable.ic_hide,
            title = "Hidden Apps",
            subtitle = if (hiddenCount == 0) "No hidden apps" else "$hiddenCount hidden — tap to restore"
        ) { showHiddenAppsDialog() })
        sysCard.addView(divider())
        sysCard.addView(navRow(
            iconRes = R.drawable.ic_refresh,
            title = "Reset Home Layout",
            subtitle = "Rebuild default Pixel-style pages & dock"
        ) {
            prefs.resetLayoutFlag()
            val apps = repo.getCachedApps()
            if (apps.isNotEmpty()) prefs.seedDefaultLayout(apps)
            Toast.makeText(this, "Home layout will reset on return", Toast.LENGTH_SHORT).show()
        })
        contentContainer.addView(sysCard)

        // GAME BOOST
        addSectionTitle("GAME BOOST")
        val boostCard = createCard()
        boostCard.addView(switchRow(
            title = "Free Fire MAX Priority Boost",
            subtitle = "Frees RAM once before Free Fire MAX starts, then leaves the game alone",
            checked = prefs.freeFireBoost
        ) { checked ->
            prefs.freeFireBoost = checked
        })
        boostCard.addView(divider())
        boostCard.addView(switchRow(
            title = "Guide Only: Aim & Touch Sliders",
            subtitle = "Set the numbers shown in the Free Fire MAX guide only. Does not change the game.",
            checked = prefs.freeFireTuneEnabled
        ) { checked ->
            prefs.freeFireTuneEnabled = checked
            render()
        })
        if (prefs.freeFireTuneEnabled) {
            boostCard.addView(divider())
            val tuneText = TextView(this).apply {
                text = tunedSummary(prefs.freeFireAimShake, prefs.freeFireTouchResponse)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(palette.accent)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(0, DisplayUtils.dp(this@SettingsActivity, 6f), 0, DisplayUtils.dp(this@SettingsActivity, 2f))
            }
            boostCard.addView(tuneSlider(
                title = "Aim Shake",
                subtitle = "Left = steadier aim (less shake). Right = faster scope movement.",
                value = prefs.freeFireAimShake
            ) { v ->
                prefs.freeFireAimShake = v
                tuneText.text = tunedSummary(prefs.freeFireAimShake, prefs.freeFireTouchResponse)
            })
            boostCard.addView(divider())
            boostCard.addView(tuneSlider(
                title = "Touch Response",
                subtitle = "Left = slower touch. Right = faster touch.",
                value = prefs.freeFireTouchResponse
            ) { v ->
                prefs.freeFireTouchResponse = v
                tuneText.text = tunedSummary(prefs.freeFireAimShake, prefs.freeFireTouchResponse)
            })
            boostCard.addView(tuneText)
            boostCard.addView(TextView(this).apply {
                text = "These sliders only set the numbers shown in the Free Fire MAX guide. They do not change Free Fire MAX or control touch and aim in the game."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(palette.textSecondary)
                setPadding(0, DisplayUtils.dp(this@SettingsActivity, 4f), 0, DisplayUtils.dp(this@SettingsActivity, 4f))
            })
        }
        boostCard.addView(divider())
        boostCard.addView(navRow(
            iconRes = R.drawable.ic_bolt,
            title = "Boost now",
            subtitle = "Clear background apps now to free RAM for Free Fire MAX"
        ) { runBoostNow() })
        contentContainer.addView(boostCard)

        // GAME SMOOTHNESS
        addSectionTitle("GAME SMOOTHNESS")
        val smoothCard = createCard()
        smoothCard.addView(rowLabel("Free Fire MAX Helper", "Shortcuts for Free Fire MAX battery and in-game settings"))
        smoothCard.addView(navRow(
            iconRes = R.drawable.ic_settings,
            title = "Free Fire MAX Battery Setting",
            subtitle = "Open Free Fire MAX app info, then tap Battery and choose Unrestricted"
        ) { openFreeFireBatterySetting() })
        smoothCard.addView(divider())
        smoothCard.addView(navRow(
            iconRes = R.drawable.ic_bolt,
            title = "Free Fire MAX In-Game Settings",
            subtitle = "Balanced steps for fast touch and steady aim"
        ) { showFreeFireGuideDialog() })
        contentContainer.addView(smoothCard)

        // UPDATES
        addSectionTitle("UPDATES")
        val updateCard = createCard()
        val statusSubtitle = when {
            isCheckingUpdate -> "Checking GitHub Releases…"
            discoveredRelease != null -> "Update ready: ${discoveredRelease!!.tagName} (current v${BuildConfig.VERSION_NAME})"
            prefs.availableUpdateTag != null -> "Update available: ${prefs.availableUpdateTag} — tap to check"
            updateStatusText.isNotEmpty() -> updateStatusText
            else -> {
                val last = prefs.lastUpdateCheckMs
                val lastLabel = if (last > 0L) {
                    val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(last))
                    " • Checked $fmt"
                } else ""
                "Current v${BuildConfig.VERSION_NAME}$lastLabel"
            }
        }
        updateCard.addView(navRow(
            iconRes = R.drawable.ic_download,
            title = if (discoveredRelease != null) "Install ${discoveredRelease!!.tagName}" else "Check for Updates",
            subtitle = statusSubtitle
        ) {
            val rel = discoveredRelease
            if (rel != null) {
                showUpdateDialog(rel)
            } else {
                triggerUpdateCheck()
            }
        })
        updateCard.addView(divider())
        updateCard.addView(switchRow(
            title = "Auto-check Daily",
            subtitle = "Quietly checks GitHub Releases once every 24h",
            checked = prefs.autoCheckUpdates
        ) { enabled ->
            prefs.autoCheckUpdates = enabled
        })
        updateCard.addView(divider())
        updateCard.addView(navRow(
            iconRes = R.drawable.ic_info,
            title = "GitHub Releases",
            subtitle = "${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}"
        ) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(updater.getReleasesPageUrl())))
            } catch (_: Exception) {
                Toast.makeText(this, "No browser found", Toast.LENGTH_SHORT).show()
            }
        })
        contentContainer.addView(updateCard)

        // Device footer
        val hz = DisplayUtils.maxRefreshRate(this).toInt()
        val dm = resources.displayMetrics
        contentContainer.addView(TextView(this).apply {
            text = "Hot20S Launcher v${BuildConfig.VERSION_NAME}  •  ${Build.MODEL}\nAndroid ${Build.VERSION.RELEASE}  •  ${dm.widthPixels}×${dm.heightPixels} @ ${hz} Hz"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(palette.textSecondary)
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 20f), 0, DisplayUtils.dp(this@SettingsActivity, 8f))
        })
        // Keep the user's place in Settings after a toggle or theme change.
        contentScroll.post { contentScroll.scrollTo(0, savedScrollY) }
    }

    private fun buildPreviewCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemeEngine.glassDrawable(
                palette.glassFill,
                palette.glassBorder,
                DisplayUtils.dpF(this@SettingsActivity, 26f),
                DisplayUtils.dp(this@SettingsActivity, 1f)
            )
            setPadding(
                DisplayUtils.dp(this@SettingsActivity, 10f),
                DisplayUtils.dp(this@SettingsActivity, 12f),
                DisplayUtils.dp(this@SettingsActivity, 10f),
                DisplayUtils.dp(this@SettingsActivity, 14f)
            )
        }
        val clock = ClockWidgetView(this).apply {
            applyStyle(prefs.clockStyle, palette)
            scaleX = 0.86f
            scaleY = 0.86f
        }
        card.addView(clock)
        if (prefs.showStatsWidget) {
            val stats = SystemStatsWidgetView(this).apply {
                applyPalette(palette)
                updateStats(statsProvider.snapshot(), animate = false)
            }
            card.addView(stats, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = DisplayUtils.dp(this@SettingsActivity, 6f)
                rightMargin = DisplayUtils.dp(this@SettingsActivity, 6f)
                topMargin = DisplayUtils.dp(this@SettingsActivity, 4f)
            })
        }
        return card
    }

    private fun tunedSummary(aimShake: Int, touchResponse: Int): String {
        val tune = FreeFireTune.of(aimShake, touchResponse)
        return "Guide numbers: ${tune.sensitivityText()} • Aim Precision: ${tune.aimPrecision}"
    }

    private fun tuneSlider(
        title: String,
        subtitle: String,
        value: Int,
        onChange: (Int) -> Unit
    ): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 8f), 0, DisplayUtils.dp(this@SettingsActivity, 6f))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(palette.textPrimary)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val valueTv = TextView(this).apply {
            text = "${value.coerceIn(0, 10)} / 10"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(palette.accent)
        }
        top.addView(valueTv)
        box.addView(top)
        box.addView(TextView(this).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.textSecondary)
        })
        val seek = SeekBar(this).apply {
            max = 10
            progress = value.coerceIn(0, 10)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    valueTv.text = "$progress / 10"
                    if (fromUser) onChange(progress)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        box.addView(seek, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = DisplayUtils.dp(this@SettingsActivity, 4f)
        })
        return box
    }

    private fun iconScaleSlider(): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 8f), 0, DisplayUtils.dp(this@SettingsActivity, 6f))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "Icon Scale"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(palette.textPrimary)
        }
        val valueTv = TextView(this).apply {
            text = "${prefs.iconScalePercent}%"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(palette.accent)
        }
        top.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(valueTv)
        box.addView(top)

        val seek = SeekBar(this).apply {
            max = 40 // 80..120
            progress = (prefs.iconScalePercent - 80).coerceIn(0, 40)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    val pct = 80 + progress
                    valueTv.text = "$pct%"
                    if (fromUser) prefs.iconScalePercent = pct
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        box.addView(seek, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = DisplayUtils.dp(this@SettingsActivity, 6f)
        })
        return box
    }

    private fun addSectionTitle(title: String) {
        contentContainer.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            letterSpacing = 0.14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(palette.accent)
            setPadding(
                DisplayUtils.dp(this@SettingsActivity, 6f),
                DisplayUtils.dp(this@SettingsActivity, 18f),
                DisplayUtils.dp(this@SettingsActivity, 6f),
                DisplayUtils.dp(this@SettingsActivity, 8f)
            )
        })
    }

    private fun createCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = ThemeEngine.glassDrawable(
            palette.glassFill,
            palette.glassBorder,
            DisplayUtils.dpF(this@SettingsActivity, 24f),
            DisplayUtils.dp(this@SettingsActivity, 1f)
        )
        setPadding(
            DisplayUtils.dp(this@SettingsActivity, 16f),
            DisplayUtils.dp(this@SettingsActivity, 12f),
            DisplayUtils.dp(this@SettingsActivity, 16f),
            DisplayUtils.dp(this@SettingsActivity, 12f)
        )
    }

    private fun rowLabel(title: String, subtitle: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, DisplayUtils.dp(this@SettingsActivity, 4f), 0, DisplayUtils.dp(this@SettingsActivity, 8f))
        addView(TextView(this@SettingsActivity).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(palette.textPrimary)
        })
        addView(TextView(this@SettingsActivity).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.textSecondary)
        })
    }

    private fun chipRow(
        options: List<Pair<String, String>>,
        selectedKey: String,
        onSelect: (String) -> Unit
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 2f), 0, DisplayUtils.dp(this@SettingsActivity, 8f))
        }
        for ((idx, pair) in options.withIndex()) {
            val (key, label) = pair
            val chip = chipView(key, label, key == selectedKey, onSelect)
            row.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) leftMargin = DisplayUtils.dp(this@SettingsActivity, 6f)
            })
        }
        return row
    }

    private fun chipView(
        key: String,
        label: String,
        active: Boolean,
        onSelect: (String) -> Unit
    ): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        maxLines = 1
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.create("sans-serif-medium", if (active) Typeface.BOLD else Typeface.NORMAL)
        setTextColor(if (active) palette.textOnAccent else palette.textPrimary)
        background = ThemeEngine.glassDrawable(
            fillColor = if (active) palette.accent else palette.glassFillStrong,
            borderColor = if (active) palette.accent else palette.glassBorder,
            cornerRadiusPx = DisplayUtils.dpF(this@SettingsActivity, 16f),
            strokeWidthPx = DisplayUtils.dp(this@SettingsActivity, 1f)
        )
        setPadding(
            DisplayUtils.dp(this@SettingsActivity, 8f),
            DisplayUtils.dp(this@SettingsActivity, 9f),
            DisplayUtils.dp(this@SettingsActivity, 8f),
            DisplayUtils.dp(this@SettingsActivity, 9f)
        )
        setOnClickListener { onSelect(key) }
    }

    /** Chips wrap in rows of three, for lists with more than three options. */
    private fun chipGrid(
        options: List<Pair<String, String>>,
        selectedKey: String,
        onSelect: (String) -> Unit
    ): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 2f), 0, DisplayUtils.dp(this@SettingsActivity, 8f))
        }
        options.chunked(3).forEachIndexed { rowIdx, chunk ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            chunk.forEachIndexed { idx, (key, label) ->
                row.addView(chipView(key, label, key == selectedKey, onSelect), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) leftMargin = DisplayUtils.dp(this@SettingsActivity, 6f)
                })
            }
            repeat(3 - chunk.size) { idx ->
                row.addView(View(this), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = DisplayUtils.dp(this@SettingsActivity, 6f)
                })
            }
            col.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                if (rowIdx > 0) topMargin = DisplayUtils.dp(this@SettingsActivity, 6f)
            })
        }
        return col
    }

    private fun switchRow(
        title: String,
        subtitle: String,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 8f), 0, DisplayUtils.dp(this@SettingsActivity, 8f))
        }
        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textCol.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(palette.textPrimary)
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.textSecondary)
        })
        val toggle = Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _: CompoundButton, isChecked: Boolean ->
                onToggle(isChecked)
            }
        }
        row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(toggle)
        row.setOnClickListener { toggle.isChecked = !toggle.isChecked }
        return row
    }

    private fun navRow(
        iconRes: Int,
        title: String,
        subtitle: String,
        onClick: () -> Unit
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 10f), 0, DisplayUtils.dp(this@SettingsActivity, 10f))
            setOnClickListener { onClick() }
        }
        val icon = ImageView(this).apply {
            setImageResource(iconRes)
            setColorFilter(palette.accent)
        }
        val sz = DisplayUtils.dp(this, 22f)
        row.addView(icon, LinearLayout.LayoutParams(sz, sz))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(palette.textPrimary)
        })
        col.addView(TextView(this).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.textSecondary)
        })
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = DisplayUtils.dp(this@SettingsActivity, 14f)
        })
        val chev = ImageView(this).apply {
            setImageResource(R.drawable.ic_chevron_right)
            setColorFilter(palette.textSecondary)
        }
        row.addView(chev, LinearLayout.LayoutParams(DisplayUtils.dp(this, 18f), DisplayUtils.dp(this, 18f)))
        return row
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(ColorUtils.setAlphaComponent(palette.textPrimary, 22))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            DisplayUtils.dp(this@SettingsActivity, 1f)
        ).apply {
            topMargin = DisplayUtils.dp(this@SettingsActivity, 4f)
            bottomMargin = DisplayUtils.dp(this@SettingsActivity, 4f)
        }
    }

    private fun requestDefaultHomeRole() {
        try {
            val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
            if (roleManager.isRoleAvailable(RoleManager.ROLE_HOME) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_HOME)
            ) {
                val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
                startActivityForResult(intent, REQUEST_ROLE)
                return
            }
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(this, "Open Settings → Apps → Default apps → Home", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showHiddenAppsDialog() {
        val hiddenKeys = prefs.hiddenApps.toList()
        if (hiddenKeys.isEmpty()) {
            Toast.makeText(this, "Long-press any app to hide it from the drawer", Toast.LENGTH_SHORT).show()
            return
        }
        val dialog = Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setGravity(Gravity.BOTTOM)
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemeEngine.glassDrawable(
                palette.glassFillStrong,
                palette.glassBorder,
                DisplayUtils.dpF(this@SettingsActivity, 28f),
                DisplayUtils.dp(this@SettingsActivity, 1f)
            )
            setPadding(
                DisplayUtils.dp(this@SettingsActivity, 18f),
                DisplayUtils.dp(this@SettingsActivity, 18f),
                DisplayUtils.dp(this@SettingsActivity, 18f),
                DisplayUtils.dp(this@SettingsActivity, 16f)
            )
        }
        card.addView(TextView(this).apply {
            text = "Hidden Apps (tap to restore)"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(palette.textPrimary)
            setPadding(0, 0, 0, DisplayUtils.dp(this@SettingsActivity, 10f))
        })

        for (key in hiddenKeys) {
            val app = repo.getApp(key)
            val label = app?.label ?: key.substringBefore("/")
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, DisplayUtils.dp(this@SettingsActivity, 10f), 0, DisplayUtils.dp(this@SettingsActivity, 10f))
                if (app != null) {
                    val iv = ImageView(this@SettingsActivity)
                    val cached = repo.getCachedIcon(app)
                    if (cached != null) {
                        iv.setImageDrawable(cached)
                    } else {
                        repo.loadIconAsync(app) { icon ->
                            if (iv.isAttachedToWindow) iv.setImageDrawable(icon)
                        }
                    }
                    val sz = DisplayUtils.dp(this@SettingsActivity, 34f)
                    addView(iv, LinearLayout.LayoutParams(sz, sz))
                }
                addView(TextView(this@SettingsActivity).apply {
                    text = label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTextColor(palette.textPrimary)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = DisplayUtils.dp(this@SettingsActivity, 12f)
                })
                addView(TextView(this@SettingsActivity).apply {
                    text = "Restore"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(palette.accent)
                })
                setOnClickListener {
                    prefs.unhideApp(key)
                    dialog.dismiss()
                    render()
                }
            }
            card.addView(row)
        }

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        DisplayUtils.showBottomSheetDialog(dialog, scroll, palette, this)
        trackSheetDialog(dialog)
        val maxHeight = (resources.displayMetrics.heightPixels * 0.7f).toInt()
        scroll.post {
            if (scroll.height > maxHeight) {
                val lp = scroll.layoutParams
                lp.height = maxHeight
                scroll.layoutParams = lp
            }
        }
    }

    private fun trackSheetDialog(dialog: Dialog) {
        activeSheetDialog?.dismiss()
        activeSheetDialog = dialog
        dialog.setOnDismissListener {
            if (activeSheetDialog === dialog) activeSheetDialog = null
        }
    }

    /** Finds Free Fire MAX first. Falls back to classic Free Fire if MAX is not installed. */
    private fun findFreeFirePackage(): String? {
        // Fast path: check the known packages directly instead of scanning every app.
        for (pkg in listOf("com.dts.freefiremax", "com.dts.freefireth")) {
            try {
                packageManager.getPackageInfo(pkg, 0)
                return pkg
            } catch (_: Exception) {
            }
        }
        return try {
            val installed = packageManager.getInstalledApplications(0).map {
                it.packageName to packageManager.getApplicationLabel(it).toString()
            }
            installed.firstOrNull { GameBooster.isFreeFireMax(it.first, it.second) }?.first
                ?: installed.firstOrNull { GameBooster.isFreeFire(it.first, it.second) }?.first
        } catch (_: Exception) {
            null
        }
    }

    private fun openFreeFireBatterySetting() {
        val pkg = findFreeFirePackage()
        if (pkg == null) {
            Toast.makeText(this, "Free Fire MAX is not installed", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
            Toast.makeText(this, "Tap Battery and choose Unrestricted", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to open Free Fire MAX settings", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showFreeFireGuideDialog() {
        val dialog = Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setGravity(Gravity.BOTTOM)
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemeEngine.glassDrawable(
                palette.glassFillStrong,
                palette.glassBorder,
                DisplayUtils.dpF(this@SettingsActivity, 28f),
                DisplayUtils.dp(this@SettingsActivity, 1f)
            )
            setPadding(
                DisplayUtils.dp(this@SettingsActivity, 20f),
                DisplayUtils.dp(this@SettingsActivity, 20f),
                DisplayUtils.dp(this@SettingsActivity, 20f),
                DisplayUtils.dp(this@SettingsActivity, 18f)
            )
        }
        card.addView(TextView(this).apply {
            text = "Free Fire MAX: Fast Touch + Steady Aim"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(palette.textPrimary)
        })
        card.addView(TextView(this).apply {
            text = "1. Open Free Fire MAX, tap the gear icon, then tap Settings.\n2. Open the Graphics tab. Set Graphics to Smooth and FPS to High. Tap Confirm and restart the game."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(palette.textSecondary)
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 10f), 0, DisplayUtils.dp(this@SettingsActivity, 6f))
        })
        card.addView(TextView(this).apply {
            text = "3. In this launcher, tap Free Fire MAX Battery Setting above and choose Unrestricted."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, DisplayUtils.dp(this@SettingsActivity, 6f))
        })
        card.addView(TextView(this).apply {
            text = "Keep FPS on High. Normal FPS makes touch feel heavy."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, DisplayUtils.dp(this@SettingsActivity, 8f))
        })
        card.addView(TextView(this).apply {
            text = "Keep aim steady without slow touch"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(palette.textPrimary)
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 4f), 0, 0)
        })
        val tuneOn = prefs.freeFireTuneEnabled
        val tune = FreeFireTune.of(prefs.freeFireAimShake, prefs.freeFireTouchResponse)
        val sensitivityLead = if (tuneOn) {
            "Start with these guide numbers from Game Boost: ${tune.sensitivityText()}."
        } else {
            "Start with this balanced set: General 185, Red Dot 175, 2x Scope 165, 4x Scope 155, AWM Scope 100, Free Look 140."
        }
        val precisionStep = if (tuneOn) {
            "3. Open Controls, then Aim Precision. Your Aim Shake slider recommends ${tune.aimPrecision}."
        } else {
            "3. If aim shakes when scoped: open Controls, set Aim Precision to Precise on Scope.\n4. If it shakes in close fights too: choose Full Control."
        }
        val changeStep = if (tuneOn) {
            "4. Change only the slider that still shakes or feels slow, by 5 at a time. Test in Training Ground."
        } else {
            "5. Change only the slider that shakes, by 5 at a time. Test in Training Ground."
        }
        card.addView(TextView(this).apply {
            text = "1. Open Settings, then Sensitivity. $sensitivityLead\n2. Set Gyroscope to 0.\n$precisionStep\n$changeStep"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(palette.textSecondary)
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 6f), 0, DisplayUtils.dp(this@SettingsActivity, 6f))
        })
        card.addView(TextView(this).apply {
            text = "Do not lower every slider. That makes touch feel heavy. Fix aim shake with the sensitivity and Aim Precision steps above."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, DisplayUtils.dp(this@SettingsActivity, 8f))
        })
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 10f), 0, 0)
        }
        val closeBtn = TextView(this).apply {
            text = "Close"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(palette.textPrimary)
            background = ThemeEngine.glassDrawable(
                palette.glassFill,
                palette.glassBorder,
                DisplayUtils.dpF(this@SettingsActivity, 18f),
                DisplayUtils.dp(this@SettingsActivity, 1f)
            )
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 12f), 0, DisplayUtils.dp(this@SettingsActivity, 12f))
            setOnClickListener { dialog.dismiss() }
        }
        val openBtn = TextView(this).apply {
            text = "Open Free Fire MAX"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(palette.textOnAccent)
            background = ThemeEngine.glassDrawable(
                palette.accent,
                palette.accent,
                DisplayUtils.dpF(this@SettingsActivity, 18f),
                0
            )
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 12f), 0, DisplayUtils.dp(this@SettingsActivity, 12f))
            setOnClickListener {
                dialog.dismiss()
                openFreeFireGame()
            }
        }
        btnRow.addView(closeBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        btnRow.addView(openBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f).apply {
            leftMargin = DisplayUtils.dp(this@SettingsActivity, 10f)
        })
        card.addView(btnRow)

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        DisplayUtils.showBottomSheetDialog(dialog, scroll, palette, this)
        trackSheetDialog(dialog)
        val maxHeight = (resources.displayMetrics.heightPixels * 0.78f).toInt()
        scroll.post {
            if (scroll.height > maxHeight) {
                val lp = scroll.layoutParams
                lp.height = maxHeight
                scroll.layoutParams = lp
            }
        }
    }

    private fun openFreeFireGame() {
        val pkg = findFreeFirePackage()
        if (pkg == null) {
            Toast.makeText(this, "Free Fire MAX is not installed", Toast.LENGTH_SHORT).show()
            return
        }
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch == null) {
            Toast.makeText(this, "Unable to open Free Fire MAX", Toast.LENGTH_SHORT).show()
            return
        }
        val appLabel = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            null
        }
        val gameName = if (GameBooster.isFreeFireMax(pkg, appLabel)) {
            "Free Fire MAX"
        } else {
            appLabel?.takeIf { it.isNotBlank() } ?: "Free Fire"
        }
        if (prefs.freeFireBoost) {
            // Run the same boost as the home screen launch so the guide button is consistent.
            gameBooster.boost { result ->
                Toast.makeText(
                    applicationContext,
                    "$gameName Boost: ${GameBooster.freedText(result.freedBytes)}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        try {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // Skip the open animation so Free Fire MAX starts faster.
            val opts = try {
                ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
            } catch (_: Exception) {
                null
            }
            if (opts != null) {
                startActivity(launch, opts)
            } else {
                startActivity(launch)
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to open Free Fire MAX", Toast.LENGTH_SHORT).show()
        }
    }

    private fun runBoostNow() {
        Toast.makeText(this, "Boosting Free Fire MAX…", Toast.LENGTH_SHORT).show()
        gameBooster.boost { result ->
            Toast.makeText(
                applicationContext,
                "Boost done · ${GameBooster.freedText(result.freedBytes)}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_ROLE && !isFinishing && !isDestroyed) {
            Toast.makeText(this, "Default home setting updated", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (blockedDevice) return
        DisplayUtils.preferHighestRefreshRate(this)
        // If user just granted "Install unknown apps" permission, resume installing cleanly
        val apk = pendingInstallApk
        if (apk != null && apk.exists()) {
            if (packageManager.canRequestPackageInstalls()) {
                pendingInstallApk = null
                activeUpdateDialog?.dismiss()
                activeUpdateDialog = null
                updater.installApk(apk)
            }
        }
    }

    override fun onDestroy() {
        activeUpdateDialog?.dismiss()
        activeUpdateDialog = null
        activeSheetDialog?.dismiss()
        activeSheetDialog = null
        if (!blockedDevice) {
            updater.shutdown()
            gameBooster.shutdown()
            repo.shutdown()
        }
        super.onDestroy()
    }

    private fun triggerUpdateCheck() {
        if (isCheckingUpdate) return
        isCheckingUpdate = true
        updateStatusText = "Checking GitHub Releases…"
        render()
        updater.checkForUpdate { result ->
            if (isFinishing || isDestroyed) return@checkForUpdate
            isCheckingUpdate = false
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    prefs.lastUpdateCheckMs = System.currentTimeMillis()
                    discoveredRelease = result.release
                    prefs.availableUpdateTag = result.release.tagName
                    updateStatusText = "Update ready: ${result.release.tagName}"
                    render()
                    showUpdateDialog(result.release)
                }
                is UpdateCheckResult.UpToDate -> {
                    prefs.lastUpdateCheckMs = System.currentTimeMillis()
                    discoveredRelease = null
                    prefs.availableUpdateTag = null
                    updateStatusText = "You're up to date (v${BuildConfig.VERSION_NAME})"
                    render()
                    Toast.makeText(this, "You're on the latest version (v${BuildConfig.VERSION_NAME})", Toast.LENGTH_SHORT).show()
                }
                is UpdateCheckResult.Error -> {
                    updateStatusText = "Update check failed: ${result.message}"
                    render()
                    Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showUpdateDialog(release: UpdateRelease) {
        val cancelFlag = AtomicBoolean(false)
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setGravity(Gravity.BOTTOM)
        dialog.setOnDismissListener {
            cancelFlag.set(true)
            if (activeUpdateDialog === dialog) activeUpdateDialog = null
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemeEngine.glassDrawable(
                palette.glassFillStrong,
                palette.glassBorder,
                DisplayUtils.dpF(this@SettingsActivity, 28f),
                DisplayUtils.dp(this@SettingsActivity, 1f)
            )
            setPadding(
                DisplayUtils.dp(this@SettingsActivity, 20f),
                DisplayUtils.dp(this@SettingsActivity, 20f),
                DisplayUtils.dp(this@SettingsActivity, 20f),
                DisplayUtils.dp(this@SettingsActivity, 18f)
            )
        }

        card.addView(TextView(this).apply {
            text = "Update Available • ${release.tagName}"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(palette.textPrimary)
        })
        val sizeStr = if (release.apkSizeBytes > 0L) AppUpdater.formatMb(release.apkSizeBytes) else "APK"
        card.addView(TextView(this).apply {
            text = "v${BuildConfig.VERSION_NAME} → ${release.tagName}  •  $sizeStr"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(palette.accent)
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 4f), 0, DisplayUtils.dp(this@SettingsActivity, 10f))
        })

        val notesScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
        }
        notesScroll.addView(TextView(this).apply {
            text = release.notes.trim()
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(palette.textSecondary)
        })
        card.addView(notesScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            DisplayUtils.dp(this@SettingsActivity, 140f)
        ))

        val progressTv = TextView(this).apply {
            text = ""
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(palette.textSecondary)
            visibility = View.GONE
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 10f), 0, DisplayUtils.dp(this@SettingsActivity, 4f))
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
        }
        card.addView(progressTv)
        card.addView(progressBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            DisplayUtils.dp(this@SettingsActivity, 8f)
        ))

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 16f), 0, 0)
        }
        val secondaryBtn = TextView(this).apply {
            text = "Later"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(palette.textPrimary)
            background = ThemeEngine.glassDrawable(
                palette.glassFill,
                palette.glassBorder,
                DisplayUtils.dpF(this@SettingsActivity, 18f),
                DisplayUtils.dp(this@SettingsActivity, 1f)
            )
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 12f), 0, DisplayUtils.dp(this@SettingsActivity, 12f))
            setOnClickListener {
                cancelFlag.set(true)
                dialog.dismiss()
            }
        }
        val cachedApk = updater.getCachedApkFor(release)
        val primaryBtn = TextView(this).apply {
            text = if (cachedApk != null) "Install Now" else "Download & Install"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(palette.textOnAccent)
            background = ThemeEngine.glassDrawable(
                palette.accent,
                palette.accent,
                DisplayUtils.dpF(this@SettingsActivity, 18f),
                0
            )
            setPadding(0, DisplayUtils.dp(this@SettingsActivity, 12f), 0, DisplayUtils.dp(this@SettingsActivity, 12f))
        }

        fun launchInstall(file: File) {
            val started = updater.installApk(file)
            if (!started) {
                pendingInstallApk = file
                Toast.makeText(
                    this,
                    "Allow Hot20S Launcher to install updates, then return here",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                dialog.dismiss()
            }
        }

        primaryBtn.setOnClickListener {
            val ready = updater.getCachedApkFor(release)
            if (ready != null) {
                launchInstall(ready)
                return@setOnClickListener
            }
            primaryBtn.isEnabled = false
            primaryBtn.alpha = 0.65f
            primaryBtn.text = "Downloading…"
            secondaryBtn.text = "Cancel"
            progressTv.visibility = View.VISIBLE
            progressBar.visibility = View.VISIBLE
            progressTv.text = "Starting download…"
            updater.downloadApk(
                release = release,
                cancelFlag = cancelFlag,
                onProgress = { downloaded, total ->
                    if (!isFinishing && !isDestroyed) {
                        val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                        progressBar.progress = pct
                        progressTv.text = if (total > 0L) {
                            "Downloading ${AppUpdater.formatMb(downloaded)} / ${AppUpdater.formatMb(total)} ($pct%)"
                        } else {
                            "Downloading ${AppUpdater.formatMb(downloaded)}…"
                        }
                    }
                },
                onComplete = { file ->
                    if (!isFinishing && !isDestroyed) {
                        progressBar.progress = 100
                        progressTv.text = "Download complete — opening installer…"
                        primaryBtn.isEnabled = true
                        primaryBtn.alpha = 1f
                        primaryBtn.text = "Install Now"
                        secondaryBtn.text = "Close"
                        launchInstall(file)
                    }
                },
                onError = { err ->
                    if (!isFinishing && !isDestroyed) {
                        progressTv.text = err
                        primaryBtn.isEnabled = true
                        primaryBtn.alpha = 1f
                        primaryBtn.text = "Retry"
                        secondaryBtn.text = "Close"
                    }
                }
            )
        }

        btnRow.addView(secondaryBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        btnRow.addView(primaryBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f).apply {
            leftMargin = DisplayUtils.dp(this@SettingsActivity, 10f)
        })
        card.addView(btnRow)

        activeUpdateDialog = dialog
        DisplayUtils.showBottomSheetDialog(dialog, card, palette, this)
    }
}
