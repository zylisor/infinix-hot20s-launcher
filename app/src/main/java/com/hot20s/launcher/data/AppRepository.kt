package com.hot20s.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.util.LruCache
import android.widget.Toast
import com.hot20s.launcher.model.AppEntry
import java.text.Collator
import java.util.Locale
import java.util.concurrent.Executors

class AppRepository(context: Context) {

    private val appContext = context.applicationContext
    private val launcherApps = appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = appContext.getSystemService(Context.USER_SERVICE) as UserManager
    private val packageManager = appContext.packageManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private val iconCache = LruCache<String, Drawable>(160)
    @Volatile
    private var allApps: List<AppEntry> = emptyList()
    @Volatile
    private var appMap: Map<String, AppEntry> = emptyMap()

    private var callback: LauncherApps.Callback? = null
    private var onChangedListener: (() -> Unit)? = null
    private var refreshPaused = false
    private var pendingRefresh = false

    fun startListening(onChanged: () -> Unit) {
        onChangedListener = onChanged
        if (callback != null) return
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) = notifyRefresh()
            override fun onPackageAdded(packageName: String, user: UserHandle) = notifyRefresh()
            override fun onPackageChanged(packageName: String, user: UserHandle) = notifyRefresh()
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = notifyRefresh()
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = notifyRefresh()
        }
        callback = cb
        try {
            launcherApps.registerCallback(cb, mainHandler)
        } catch (_: Exception) {
        }
    }

    /** Stops package listening and releases the worker thread. */
    fun shutdown() {
        stopListening()
        executor.shutdown()
    }

    fun stopListening() {
        callback?.let {
            try {
                launcherApps.unregisterCallback(it)
            } catch (_: Exception) {
            }
        }
        callback = null
        onChangedListener = null
        refreshPaused = false
        pendingRefresh = false
    }

    /**
     * Stops package-change refreshes while the launcher is not visible, so
     * background app updates do not use CPU or RAM while a game is running.
     */
    fun setRefreshPaused(paused: Boolean) {
        refreshPaused = paused
        if (!paused && pendingRefresh) {
            pendingRefresh = false
            notifyRefresh()
        }
    }

    private fun notifyRefresh() {
        if (refreshPaused) {
            pendingRefresh = true
            return
        }
        iconCache.evictAll()
        reload {
            onChangedListener?.invoke()
        }
    }

    fun reload(onLoaded: (List<AppEntry>) -> Unit) {
        if (executor.isShutdown) return
        executor.execute {
            val loaded = queryInstalledApps()
            allApps = loaded
            appMap = loaded.associateBy { it.componentKey }
            mainHandler.post { onLoaded(loaded) }
        }
    }

    fun getCachedApps(): List<AppEntry> = allApps

    fun getApp(componentKey: String): AppEntry? = appMap[componentKey]

    private fun queryInstalledApps(): List<AppEntry> {
        val selfPkg = appContext.packageName
        val collator = Collator.getInstance(Locale.getDefault()).apply {
            strength = Collator.PRIMARY
        }
        val list = mutableListOf<AppEntry>()
        val profiles = try {
            userManager.userProfiles
        } catch (_: Exception) {
            listOf(Process.myUserHandle())
        }
        for (user in profiles) {
            val activities = try {
                launcherApps.getActivityList(null, user)
            } catch (_: Exception) {
                emptyList()
            }
            for (info in activities) {
                val component = info.componentName
                if (component.packageName == selfPkg) continue
                val label = info.label?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
                    ?: component.packageName
                val appFlags = info.applicationInfo?.flags ?: 0
                val isSystem = (appFlags and ApplicationInfo.FLAG_SYSTEM) != 0
                list.add(
                    AppEntry(
                        label = label,
                        componentName = component,
                        userHandle = user,
                        isSystemApp = isSystem
                    )
                )
            }
        }
        list.sortWith(compareBy(collator) { it.label })
        return list
    }

    /** Returns the icon only if it is already in RAM. Never blocks the main thread. */
    fun getCachedIcon(entry: AppEntry): Drawable? = iconCache.get(entry.componentKey)

    fun getIcon(entry: AppEntry): Drawable? {
        iconCache.get(entry.componentKey)?.let { return it }
        return try {
            val density = appContext.resources.displayMetrics.densityDpi
            val info = launcherApps.getActivityList(entry.packageName, entry.userHandle)
                .firstOrNull { it.componentName == entry.componentName }
            val raw = info?.getBadgedIcon(density)
                ?: packageManager.getActivityIcon(entry.componentName)
            val normalized = normalizeIcon(raw, (64 * appContext.resources.displayMetrics.density).toInt())
            iconCache.put(entry.componentKey, normalized)
            normalized
        } catch (_: Exception) {
            null
        }
    }

    fun loadIconAsync(entry: AppEntry, onReady: (Drawable?) -> Unit) {
        iconCache.get(entry.componentKey)?.let {
            onReady(it)
            return
        }
        if (executor.isShutdown) return
        executor.execute {
            val drawable = getIcon(entry)
            mainHandler.post { onReady(drawable) }
        }
    }

    /**
     * Clips icons gently to a clean Pixel-style rounded squircle/circle look so mixed
     * XOS / third-party icons sit harmoniously inside the glass grid.
     */
    private fun normalizeIcon(raw: Drawable, sizePx: Int): Drawable {
        if (raw is AdaptiveIconDrawable) {
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val path = Path().apply {
                addRoundRect(
                    RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
                    sizePx * 0.28f,
                    sizePx * 0.28f,
                    Path.Direction.CW
                )
            }
            canvas.save()
            canvas.clipPath(path)
            raw.setBounds(0, 0, sizePx, sizePx)
            raw.draw(canvas)
            canvas.restore()
            return BitmapDrawable(appContext.resources, bmp)
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val inset = (sizePx * 0.04f).toInt()
        val rect = RectF(inset.toFloat(), inset.toFloat(), (sizePx - inset).toFloat(), (sizePx - inset).toFloat())
        val path = Path().apply {
            addRoundRect(rect, sizePx * 0.26f, sizePx * 0.26f, Path.Direction.CW)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x18FFFFFF }
        canvas.drawPath(path, paint)
        canvas.save()
        canvas.clipPath(path)
        raw.setBounds(inset, inset, sizePx - inset, sizePx - inset)
        raw.draw(canvas)
        canvas.restore()
        return BitmapDrawable(appContext.resources, bmp)
    }

    fun getAppShortcuts(entry: AppEntry): List<ShortcutInfo> {
        return try {
            if (!launcherApps.hasShortcutHostPermission()) return emptyList()
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(entry.packageName)
                setActivity(entry.componentName)
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                )
            }
            launcherApps.getShortcuts(query, entry.userHandle)?.take(4) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun launchShortcut(shortcut: ShortcutInfo) {
        try {
            launcherApps.startShortcut(shortcut, null, null)
        } catch (_: Exception) {
            Toast.makeText(appContext, "Unable to open shortcut", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchApp(entry: AppEntry, prefs: LauncherPrefs? = null, options: Bundle? = null) {
        try {
            prefs?.recordLaunch(entry.componentKey)
            launcherApps.startMainActivity(entry.componentName, entry.userHandle, null, options)
        } catch (_: Exception) {
            try {
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    component = entry.componentName
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                appContext.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(appContext, "Couldn't open ${entry.label}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openAppInfo(entry: AppEntry) {
        try {
            launcherApps.startAppDetailsActivity(entry.componentName, entry.userHandle, null, null)
        } catch (_: Exception) {
            try {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${entry.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(appContext, "Unable to open App Info", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun uninstallApp(entry: AppEntry) {
        if (entry.isSystemApp) {
            Toast.makeText(appContext, "System app cannot be uninstalled", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val intent = Intent(Intent.ACTION_DELETE).apply {
                data = Uri.parse("package:${entry.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(appContext, "Unable to uninstall ${entry.label}", Toast.LENGTH_SHORT).show()
        }
    }

    fun findByKeywords(vararg keywords: String): AppEntry? {
        return allApps.firstOrNull { app ->
            val pkg = app.packageName.lowercase()
            val lbl = app.label.lowercase()
            keywords.any { kw -> pkg.contains(kw) || lbl.contains(kw) }
        }
    }
}
