package com.hot20s.launcher.data

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import com.hot20s.launcher.model.AppEntry
import java.util.concurrent.Executors

/**
 * Gives Free Fire top priority on the device. Before the game starts, it clears
 * background processes of other user apps so the game gets the free RAM and CPU.
 */
class GameBooster(context: Context) {

    private val appContext = context.applicationContext
    private val activityManager =
        appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val packageManager = appContext.packageManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    fun boost(onDone: (() -> Unit)? = null) {
        executor.execute {
            try {
                val self = appContext.packageName
                val apps = packageManager.getInstalledApplications(0)
                for (info in apps) {
                    val pkg = info.packageName
                    if (pkg == self) continue
                    if ((info.flags and ApplicationInfo.FLAG_SYSTEM) != 0) continue
                    if (isFreeFire(pkg)) continue
                    try {
                        activityManager.killBackgroundProcesses(pkg)
                    } catch (_: Exception) {
                    }
                }
            } catch (_: Exception) {
            }
            if (onDone != null) {
                mainHandler.post { onDone() }
            }
        }
    }

    companion object {
        private val FREE_FIRE_PACKAGES = setOf("com.dts.freefireth", "com.dts.freefiremax")

        fun isFreeFire(packageName: String, label: String? = null): Boolean {
            val pkg = packageName.lowercase()
            if (pkg in FREE_FIRE_PACKAGES || pkg.contains("freefire")) return true
            val lbl = label?.lowercase() ?: return false
            return lbl.contains("free fire") || lbl.contains("freefire")
        }

        fun isFreeFire(app: AppEntry): Boolean = isFreeFire(app.packageName, app.label)
    }
}
