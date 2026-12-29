package com.hot20s.launcher.data

import android.content.Context
import android.content.SharedPreferences
import com.hot20s.launcher.BuildConfig
import com.hot20s.launcher.model.AppEntry
import com.hot20s.launcher.model.ClockStyle
import com.hot20s.launcher.model.GestureAction
import com.hot20s.launcher.model.HomeGesture
import com.hot20s.launcher.model.HomeItem
import com.hot20s.launcher.model.ThemeMode
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class LauncherPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var themeMode: ThemeMode
        get() = ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, ThemeMode.AUTO.key))
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value.key).apply()

    var clockStyle: ClockStyle
        get() = ClockStyle.fromKey(prefs.getString(KEY_CLOCK_STYLE, ClockStyle.MINIMAL_STACK.key))
        set(value) = prefs.edit().putString(KEY_CLOCK_STYLE, value.key).apply()

    var gridColumns: Int
        get() = prefs.getInt(KEY_GRID_COLUMNS, 5).coerceIn(4, 5)
        set(value) = prefs.edit().putInt(KEY_GRID_COLUMNS, value.coerceIn(4, 5)).apply()

    var gridRows: Int
        get() = prefs.getInt(KEY_GRID_ROWS, 5).coerceIn(4, 6)
        set(value) = prefs.edit().putInt(KEY_GRID_ROWS, value.coerceIn(4, 6)).apply()

    var iconScalePercent: Int
        get() = prefs.getInt(KEY_ICON_SCALE, 100).coerceIn(80, 120)
        set(value) = prefs.edit().putInt(KEY_ICON_SCALE, value.coerceIn(80, 120)).apply()

    var showHomeLabels: Boolean
        get() = prefs.getBoolean(KEY_SHOW_HOME_LABELS, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_HOME_LABELS, value).apply()

    var showDockLabels: Boolean
        get() = prefs.getBoolean(KEY_SHOW_DOCK_LABELS, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_DOCK_LABELS, value).apply()

    var showStatsWidget: Boolean
        get() = prefs.getBoolean(KEY_SHOW_STATS_WIDGET, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_STATS_WIDGET, value).apply()

    var showSearchPill: Boolean
        get() = prefs.getBoolean(KEY_SHOW_SEARCH_PILL, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_SEARCH_PILL, value).apply()

    var glassBlurEnabled: Boolean
        get() = prefs.getBoolean(KEY_GLASS_BLUR, true)
        set(value) = prefs.edit().putBoolean(KEY_GLASS_BLUR, value).apply()

    var autoCheckUpdates: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, value).apply()

    var freeFireBoost: Boolean
        get() = prefs.getBoolean(KEY_FREE_FIRE_BOOST, true)
        set(value) = prefs.edit().putBoolean(KEY_FREE_FIRE_BOOST, value).apply()

    var freeFireTuneEnabled: Boolean
        get() = prefs.getBoolean(KEY_FREE_FIRE_TUNE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_FREE_FIRE_TUNE_ENABLED, value).apply()

    var freeFireAimShake: Int
        get() = prefs.getInt(KEY_FREE_FIRE_AIM_SHAKE, FreeFireTune.DEFAULT_AIM_SHAKE).coerceIn(0, 10)
        set(value) = prefs.edit().putInt(KEY_FREE_FIRE_AIM_SHAKE, value.coerceIn(0, 10)).apply()

    var freeFireTouchResponse: Int
        get() = prefs.getInt(KEY_FREE_FIRE_TOUCH_RESPONSE, FreeFireTune.DEFAULT_TOUCH_RESPONSE).coerceIn(0, 10)
        set(value) = prefs.edit().putInt(KEY_FREE_FIRE_TOUCH_RESPONSE, value.coerceIn(0, 10)).apply()

    fun gestureAction(gesture: HomeGesture): GestureAction {
        val key = prefs.getString(KEY_GESTURE_PREFIX + gesture.key, null) ?: return gesture.defaultAction
        return GestureAction.fromKey(key)
    }

    fun setGestureAction(gesture: HomeGesture, action: GestureAction) {
        prefs.edit().putString(KEY_GESTURE_PREFIX + gesture.key, action.key).apply()
    }

    var lastUpdateCheckMs: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, value).apply()

    var availableUpdateTag: String?
        get() {
            val tag = prefs.getString(KEY_AVAILABLE_UPDATE_TAG, null)
                ?.takeIf { it.isNotBlank() } ?: return null
            val current = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V").trim()
            val remote = tag.removePrefix("v").removePrefix("V").trim()
            // Drop stale tags left over after the app was updated.
            return if (AppUpdater.isNewerVersion(remote, current)) tag else null
        }
        set(value) = prefs.edit().putString(KEY_AVAILABLE_UPDATE_TAG, value).apply()

    var isLayoutSeeded: Boolean
        get() = prefs.getBoolean(KEY_LAYOUT_SEEDED, false)
        set(value) = prefs.edit().putBoolean(KEY_LAYOUT_SEEDED, value).apply()

    val layoutRevision: Int
        get() = prefs.getInt(KEY_LAYOUT_REVISION, 0)

    var hiddenApps: Set<String>
        get() = prefs.getStringSet(KEY_HIDDEN_APPS, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_HIDDEN_APPS, value).apply()

    fun hideApp(componentKey: String) {
        hiddenApps = hiddenApps + componentKey
    }

    fun unhideApp(componentKey: String) {
        hiddenApps = hiddenApps - componentKey
    }

    fun getRecentApps(): List<String> {
        val raw = prefs.getString(KEY_RECENT_APPS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    add(arr.getString(i))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordLaunch(componentKey: String) {
        val updated = buildList {
            add(componentKey)
            for (item in getRecentApps()) {
                if (item != componentKey) add(item)
                if (size >= 8) break
            }
        }
        val arr = JSONArray()
        updated.forEach { arr.put(it) }
        prefs.edit().putString(KEY_RECENT_APPS, arr.toString()).apply()
    }

    fun getHomeItems(): MutableList<HomeItem> {
        val raw = prefs.getString(KEY_HOME_ITEMS, null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(raw)
            val result = mutableListOf<HomeItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                result.add(
                    HomeItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        componentKey = obj.getString("component"),
                        page = obj.getInt("page").coerceAtLeast(0),
                        cellX = obj.getInt("x").coerceAtLeast(0),
                        cellY = obj.getInt("y").coerceAtLeast(0)
                    )
                )
            }
            result
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveHomeItems(items: List<HomeItem>) {
        val arr = JSONArray()
        for (item in items) {
            val obj = JSONObject()
                .put("id", item.id)
                .put("component", item.componentKey)
                .put("page", item.page)
                .put("x", item.cellX)
                .put("y", item.cellY)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_HOME_ITEMS, arr.toString()).apply()
    }

    fun getDockApps(slotCount: Int): MutableList<String?> {
        val raw = prefs.getString(KEY_DOCK_APPS, null)
        val parsed = if (raw == null) {
            mutableListOf()
        } else {
            try {
                val arr = JSONArray(raw)
                MutableList(arr.length()) { i ->
                    if (arr.isNull(i)) null else arr.optString(i).takeIf { it.isNotEmpty() }
                }
            } catch (_: Exception) {
                mutableListOf()
            }
        }
        while (parsed.size < slotCount) parsed.add(null)
        return parsed.take(slotCount).toMutableList()
    }

    fun saveDockApps(slots: List<String?>) {
        val arr = JSONArray()
        slots.forEach { slot ->
            if (slot == null) arr.put(JSONObject.NULL) else arr.put(slot)
        }
        prefs.edit().putString(KEY_DOCK_APPS, arr.toString()).apply()
    }

    fun getChangeToken(): String = listOf(
        themeMode.key,
        clockStyle.key,
        gridColumns,
        gridRows,
        iconScalePercent,
        showHomeLabels,
        showDockLabels,
        showStatsWidget,
        showSearchPill,
        glassBlurEnabled,
        hiddenApps.hashCode(),
        isLayoutSeeded,
        layoutRevision
    ).joinToString("|")

    /**
     * Populates a balanced Pixel-style starter layout on first launch or reset,
     * picking real apps installed on the user's Infinix Hot 20S.
     */
    fun seedDefaultLayout(allApps: List<AppEntry>) {
        if (allApps.isEmpty()) return
        val cols = gridColumns
        val rows = gridRows
        val used = mutableSetOf<String>()

        fun pickByKeywords(vararg keywords: String): AppEntry? {
            return allApps.firstOrNull { app ->
                app.componentKey !in used && keywords.any { kw ->
                    val pkg = app.packageName.lowercase()
                    val lbl = app.label.lowercase()
                    pkg.contains(kw) || lbl == kw || lbl.contains(kw)
                }
            }
        }

        // Dock priority: Phone, Messages, Browser, Camera, Play Store / Music
        val dockTargets = listOf(
            arrayOf("dialer", "telecom", "phone", "call"),
            arrayOf("messaging", "mms", "messages", "sms"),
            arrayOf("chrome", "browser", "brave", "firefox", "opera", "phoenix"),
            arrayOf("camera", "cam"),
            arrayOf("vending", "play store", "palmpay", "palmstore", "store")
        )
        val dock = MutableList<String?>(cols) { null }
        for (i in 0 until cols) {
            val match = if (i < dockTargets.size) pickByKeywords(*dockTargets[i]) else null
            val chosen = match ?: allApps.firstOrNull { it.componentKey !in used }
            if (chosen != null) {
                dock[i] = chosen.componentKey
                used.add(chosen.componentKey)
            }
        }
        saveDockApps(dock)

        // Home Page 0 bottom rows (leave room for Clock + live Stats widget)
        val page0StartRow = (rows - 2).coerceAtLeast(1)
        val homeTargets = listOf(
            arrayOf("settings"),
            arrayOf("gallery", "photos"),
            arrayOf("clock", "alarm", "deskclock"),
            arrayOf("calculator", "calc"),
            arrayOf("calendar"),
            arrayOf("youtube"),
            arrayOf("whatsapp"),
            arrayOf("gmail", "mail", "email"),
            arrayOf("maps"),
            arrayOf("filemanager", "files", "my files")
        )
        val homeItems = mutableListOf<HomeItem>()
        var targetIndex = 0
        for (y in page0StartRow until rows) {
            for (x in 0 until cols) {
                val chosen = if (targetIndex < homeTargets.size) {
                    pickByKeywords(*homeTargets[targetIndex++])
                } else {
                    null
                } ?: allApps.firstOrNull { it.componentKey !in used }
                if (chosen != null) {
                    used.add(chosen.componentKey)
                    homeItems.add(
                        HomeItem(
                            id = UUID.randomUUID().toString(),
                            componentKey = chosen.componentKey,
                            page = 0,
                            cellX = x,
                            cellY = y
                        )
                    )
                }
            }
        }

        // Seed up to 10 more popular apps on Page 1 so horizontal paging feels alive immediately
        val page1Max = (cols * 2).coerceAtMost(10)
        var placedP1 = 0
        var p1x = 0
        var p1y = 0
        for (app in allApps) {
            if (placedP1 >= page1Max) break
            if (app.componentKey in used) continue
            used.add(app.componentKey)
            homeItems.add(
                HomeItem(
                    id = UUID.randomUUID().toString(),
                    componentKey = app.componentKey,
                    page = 1,
                    cellX = p1x,
                    cellY = p1y
                )
            )
            placedP1++
            p1x++
            if (p1x >= cols) {
                p1x = 0
                p1y++
            }
        }

        saveHomeItems(homeItems)
        isLayoutSeeded = true
    }

    fun resetLayoutFlag() {
        prefs.edit()
            .remove(KEY_HOME_ITEMS)
            .remove(KEY_DOCK_APPS)
            .putBoolean(KEY_LAYOUT_SEEDED, false)
            .putInt(KEY_LAYOUT_REVISION, layoutRevision + 1)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "hot20s_launcher_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_CLOCK_STYLE = "clock_style"
        private const val KEY_GRID_COLUMNS = "grid_columns"
        private const val KEY_GRID_ROWS = "grid_rows"
        private const val KEY_ICON_SCALE = "icon_scale"
        private const val KEY_SHOW_HOME_LABELS = "show_home_labels"
        private const val KEY_SHOW_DOCK_LABELS = "show_dock_labels"
        private const val KEY_SHOW_STATS_WIDGET = "show_stats_widget"
        private const val KEY_SHOW_SEARCH_PILL = "show_search_pill"
        private const val KEY_GLASS_BLUR = "glass_blur"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_FREE_FIRE_BOOST = "free_fire_boost"
        private const val KEY_FREE_FIRE_TUNE_ENABLED = "free_fire_tune_enabled"
        private const val KEY_FREE_FIRE_AIM_SHAKE = "free_fire_aim_shake"
        private const val KEY_FREE_FIRE_TOUCH_RESPONSE = "free_fire_touch_response"
        private const val KEY_GESTURE_PREFIX = "gesture_action_"
        private const val KEY_LAST_UPDATE_CHECK = "last_update_check_ms"
        private const val KEY_AVAILABLE_UPDATE_TAG = "available_update_tag"
        private const val KEY_HIDDEN_APPS = "hidden_apps"
        private const val KEY_RECENT_APPS = "recent_apps"
        private const val KEY_HOME_ITEMS = "home_items"
        private const val KEY_DOCK_APPS = "dock_apps"
        private const val KEY_LAYOUT_SEEDED = "layout_seeded"
        private const val KEY_LAYOUT_REVISION = "layout_revision"
    }
}
