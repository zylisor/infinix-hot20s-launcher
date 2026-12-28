package com.hot20s.launcher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import com.hot20s.launcher.BuildConfig
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class UpdateRelease(
    val tagName: String,
    val versionName: String,
    val title: String,
    val notes: String,
    val apkName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val htmlUrl: String,
    val publishedAt: String
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: UpdateRelease) : UpdateCheckResult()
    data class UpToDate(val latestTag: String, val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

class AppUpdater(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private val updatesDir: File
        get() = File(appContext.cacheDir, "updates").apply { if (!exists()) mkdirs() }

    fun getReleasesPageUrl(): String =
        "https://github.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases"

    private fun getLatestApiUrl(): String =
        "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest"

    fun checkForUpdate(onResult: (UpdateCheckResult) -> Unit) {
        executor.execute {
            val result = try {
                val conn = openConnection(getLatestApiUrl()).apply {
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                }
                val code = conn.responseCode
                if (code == 404) {
                    UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME, BuildConfig.VERSION_NAME)
                } else if (code !in 200..299) {
                    UpdateCheckResult.Error("GitHub returned HTTP $code")
                } else {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()
                    parseRelease(body)
                }
            } catch (e: Exception) {
                UpdateCheckResult.Error(e.localizedMessage ?: "Couldn't reach GitHub")
            }
            mainHandler.post { onResult(result) }
        }
    }

    private fun parseRelease(jsonText: String): UpdateCheckResult {
        val obj = JSONObject(jsonText)
        val tag = obj.optString("tag_name").trim()
        if (tag.isEmpty()) {
            return UpdateCheckResult.Error("Latest release has no version tag")
        }
        val remoteVersion = tag.removePrefix("v").removePrefix("V").trim()
        val currentVersion = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V").trim()
        val assets = obj.optJSONArray("assets")
        var apkName = ""
        var apkUrl = ""
        var apkSize = 0L

        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (name.lowercase(Locale.US).endsWith(".apk") && url.isNotEmpty()) {
                    // Prefer signed release APK over debug APK if both are attached
                    val isBetter = apkUrl.isEmpty() ||
                        (apkName.contains("debug", ignoreCase = true) && !name.contains("debug", ignoreCase = true))
                    if (isBetter) {
                        apkName = name
                        apkUrl = url
                        apkSize = asset.optLong("size", 0L)
                    }
                }
            }
        }

        if (!isNewerVersion(remoteVersion, currentVersion)) {
            return UpdateCheckResult.UpToDate(tag, currentVersion)
        }
        if (apkUrl.isEmpty()) {
            return UpdateCheckResult.Error("Release $tag found, but no APK asset is attached yet")
        }

        val release = UpdateRelease(
            tagName = tag,
            versionName = remoteVersion,
            title = obj.optString("name").ifBlank { tag },
            notes = obj.optString("body").ifBlank { "Bug fixes and improvements." },
            apkName = apkName,
            apkUrl = apkUrl,
            apkSizeBytes = apkSize,
            htmlUrl = obj.optString("html_url").ifBlank { getReleasesPageUrl() },
            publishedAt = obj.optString("published_at")
        )
        return UpdateCheckResult.UpdateAvailable(release)
    }

    fun getCachedApkFor(release: UpdateRelease): File? {
        val safeName = sanitizeFilename("Hot20SLauncher-${release.versionName}.apk")
        val f = File(updatesDir, safeName)
        return if (f.exists() && f.length() > 100_000L && (release.apkSizeBytes <= 0L || f.length() == release.apkSizeBytes)) {
            f
        } else {
            null
        }
    }

    fun downloadApk(
        release: UpdateRelease,
        cancelFlag: AtomicBoolean,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        onComplete: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        executor.execute {
            val dir = updatesDir
            // Clean older downloaded APKs so cache stays lean
            dir.listFiles()?.forEach { old ->
                if (old.isFile && old.name.endsWith(".apk")) {
                    try {
                        old.delete()
                    } catch (_: Exception) {
                    }
                }
            }
            val safeName = sanitizeFilename("Hot20SLauncher-${release.versionName}.apk")
            val targetFile = File(dir, safeName)
            val tempFile = File(dir, "$safeName.part")

            var conn: HttpURLConnection? = null
            try {
                conn = openFollowingRedirects(release.apkUrl)
                val code = conn.responseCode
                if (code !in 200..299) {
                    mainHandler.post { onError("Download failed (HTTP $code)") }
                    return@execute
                }
                val total = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
                BufferedInputStream(conn.inputStream).use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastReport = 0L
                        while (true) {
                            if (cancelFlag.get()) {
                                tempFile.delete()
                                mainHandler.post { onError("Download cancelled") }
                                return@execute
                            }
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReport >= 80L || (total > 0L && downloaded >= total)) {
                                lastReport = now
                                val d = downloaded
                                mainHandler.post { onProgress(d, total) }
                            }
                        }
                        output.flush()
                    }
                }

                if (tempFile.length() < 100_000L) {
                    tempFile.delete()
                    mainHandler.post { onError("Downloaded file looks incomplete") }
                    return@execute
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                mainHandler.post { onComplete(targetFile) }
            } catch (e: Exception) {
                tempFile.delete()
                val msg = if (cancelFlag.get()) "Download cancelled" else (e.localizedMessage ?: "Download failed")
                mainHandler.post { onError(msg) }
            } finally {
                conn?.disconnect()
            }
        }
    }

    /**
     * Returns true if the system package installer was opened, or false if the user
     * first needs to grant "Install unknown apps" permission (Settings screen opened).
     */
    fun installApk(apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!appContext.packageManager.canRequestPackageInstalls()) {
                val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${appContext.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(permIntent)
                return false
            }
        }
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        return true
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var current = startUrl
        var redirects = 0
        while (redirects < 6) {
            val conn = openConnection(current)
            conn.instanceFollowRedirects = false
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val next = conn.getHeaderField("Location")
                    ?: throw IllegalStateException("Redirect missing Location header")
                conn.disconnect()
                val resolved = URL(URL(current), next).toString()
                if (!resolved.startsWith("https://")) {
                    throw IllegalStateException("Refusing non-HTTPS update redirect")
                }
                current = resolved
                redirects++
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading update")
    }

    private fun openConnection(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 20_000
        conn.readTimeout = 60_000
        conn.setRequestProperty("User-Agent", "Hot20SLauncher/${BuildConfig.VERSION_NAME}")
        return conn
    }

    private fun sanitizeFilename(name: String): String =
        name.replace(Regex("[^A-Za-z0-9._-]"), "_")

    companion object {
        fun isNewerVersion(remote: String, current: String): Boolean {
            val rParts = parseVersionParts(remote)
            val cParts = parseVersionParts(current)
            val max = maxOf(rParts.size, cParts.size)
            for (i in 0 until max) {
                val r = rParts.getOrElse(i) { 0 }
                val c = cParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }
            return false
        }

        private fun parseVersionParts(raw: String): List<Int> {
            val clean = raw.trim().removePrefix("v").removePrefix("V")
                .substringBefore("-")
                .substringBefore("+")
            return clean.split(".").map { segment ->
                segment.filter { it.isDigit() }.toIntOrNull() ?: 0
            }.ifEmpty { listOf(0) }
        }

        fun formatMb(bytes: Long): String {
            if (bytes <= 0L) return "0.0 MB"
            return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
