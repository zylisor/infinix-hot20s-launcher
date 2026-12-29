package com.hot20s.launcher.data

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import com.hot20s.launcher.model.AppEntry
import java.util.concurrent.Executors

/**
 * Gives Free Fire MAX top priority on the device. Before the game starts, it clears
 * the launcher's cached files and background processes of other user apps so the
 * game gets the free RAM and CPU. Reports how much RAM was freed in the end.
 */
class GameBooster(context: Context) {

    data class BoostResult(val freedBytes: Long)

    private val appContext = context.applicationContext
    private val activityManager =
        appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val packageManager = appContext.packageManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    /** Releases the worker thread after queued work finishes. */
    fun shutdown() {
        executor.shutdown()
    }

    fun boost(onDone: ((BoostResult) -> Unit)? = null) {
        if (executor.isShutdown) return
        executor.execute {
            clearOwnCache()
            val before = availableRam()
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
            // Android frees the memory of killed apps a moment later. Poll for a short
            // time and keep the best value, so the freed RAM is reported correctly.
            var best = availableRam()
            for (i in 0 until POLL_COUNT) {
                try {
                    Thread.sleep(POLL_INTERVAL_MS)
                } catch (_: Exception) {
                }
                val now = availableRam()
                if (now > best) best = now
            }
            val freed = (best - before).coerceAtLeast(0L)
            if (onDone != null) {
                mainHandler.post { onDone(BoostResult(freed)) }
            }
        }
    }

    /** Removes the launcher's own cached files. Keeps a downloaded update ready to install. */
    private fun clearOwnCache() {
        val dirs = listOfNotNull(appContext.cacheDir, appContext.externalCacheDir)
        for (dir in dirs) {
            val children = try {
                dir.listFiles()
            } catch (_: Exception) {
                null
            } ?: continue
            for (child in children) {
                if (child.name == "updates") continue
                try {
                    child.deleteRecursively()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun availableRam(): Long {
        return try {
            val memInfo = ActivityManager.MemoryInfo()
            activityManager.getMemoryInfo(memInfo)
            memInfo.availMem.coerceAtLeast(0L)
        } catch (_: Exception) {
            0L
        }
    }

    companion object {
        private const val POLL_COUNT = 5
        private const val POLL_INTERVAL_MS = 150L
        private const val ONE_MB = 1024L * 1024L

        private val FREE_FIRE_MAX_PACKAGES = setOf("com.dts.freefiremax")
        private val FREE_FIRE_PACKAGES = setOf("com.dts.freefireth", "com.dts.freefiremax")

        /** True for Free Fire MAX (package com.dts.freefiremax or a "Free Fire MAX" label). */
        fun isFreeFireMax(packageName: String, label: String? = null): Boolean {
            val pkg = packageName.lowercase()
            if (pkg in FREE_FIRE_MAX_PACKAGES || pkg.contains("freefiremax")) return true
            val lbl = label?.lowercase() ?: return false
            return (lbl.contains("free fire") || lbl.contains("freefire")) && lbl.contains("max")
        }

        fun isFreeFireMax(app: AppEntry): Boolean = isFreeFireMax(app.packageName, app.label)

        /** True for Free Fire MAX and for the classic Free Fire. */
        fun isFreeFire(packageName: String, label: String? = null): Boolean {
            if (isFreeFireMax(packageName, label)) return true
            val pkg = packageName.lowercase()
            if (pkg in FREE_FIRE_PACKAGES || pkg.contains("freefire")) return true
            val lbl = label?.lowercase() ?: return false
            return lbl.contains("free fire") || lbl.contains("freefire")
        }

        fun isFreeFire(app: AppEntry): Boolean = isFreeFire(app.packageName, app.label)

        fun formatMb(bytes: Long): String {
            val mb = (bytes.coerceAtLeast(0L) / ONE_MB)
            return "$mb MB"
        }

        /** Toast-friendly text for the RAM freed by a boost. */
        fun freedText(bytes: Long): String =
            if (bytes >= ONE_MB) "${formatMb(bytes)} freed" else "background apps cleared"
    }
}
