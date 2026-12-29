package com.hot20s.launcher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Html
import androidx.core.content.FileProvider
import com.hot20s.launcher.BuildConfig
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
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
        if (executor.isShutdown) return
        executor.execute {
            val result = try {
                // The public REST API is limited to 60 requests/hour per IP and returns
                // HTTP 403 once that limit is shared or used up, so the regular GitHub
                // web endpoints (redirect + expanded assets + Atom feed) are the primary
                // source and the API is only a fallback.
                checkViaWeb() ?: checkViaApi()
            } catch (e: Exception) {
                UpdateCheckResult.Error(e.localizedMessage ?: "Couldn't reach GitHub")
            }
            mainHandler.post { onResult(result) }
        }
    }

    private fun getWebBaseUrl(): String =
        "https://github.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}"

    private fun checkViaApi(): UpdateCheckResult {
        val conn = openConnection(getLatestApiUrl()).apply {
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        try {
            val code = conn.responseCode
            return if (code == 404) {
                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME, BuildConfig.VERSION_NAME)
            } else if (code !in 200..299) {
                UpdateCheckResult.Error("GitHub returned HTTP $code")
            } else {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseRelease(body)
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Reads the latest release from GitHub's regular web endpoints:
     * 1. /releases/latest redirects to /releases/tag/<tag>
     * 2. /releases/expanded_assets/<tag> lists the APK download links
     * 3. /releases.atom supplies the release title and notes
     * Returns null when the page format is not understood, so the caller can try the API.
     */
    private fun checkViaWeb(): UpdateCheckResult? {
        val base = getWebBaseUrl()
        val currentVersion = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V").trim()
        val tag = fetchLatestTag(base) ?: return null
        if (tag.isEmpty()) {
            return UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME, BuildConfig.VERSION_NAME)
        }
        val remoteVersion = tag.removePrefix("v").removePrefix("V").trim()
        if (remoteVersion.isEmpty()) return null

        if (!isNewerVersion(remoteVersion, currentVersion)) {
            return UpdateCheckResult.UpToDate(tag, currentVersion)
        }

        val encodedTag = URLEncoder.encode(tag, "UTF-8").replace("+", "%20")
        val assetsHtml = httpGetText("$base/releases/expanded_assets/$encodedTag")
        val apkHref = pickApkHref(assetsHtml)
            ?: return UpdateCheckResult.Error("Release $tag found, but no APK asset is attached yet")
        val apkName = apkHref.substringAfterLast('/')
        val apkUrl = if (apkHref.startsWith("http")) apkHref else "https://github.com$apkHref"
        val apkSize = parseAssetSize(assetsHtml, apkHref)

        val entry = try {
            parseAtomEntry(httpGetText("$base/releases.atom"), tag)
        } catch (_: Exception) {
            null
        }
        val release = UpdateRelease(
            tagName = tag,
            versionName = remoteVersion,
            title = entry?.title?.takeIf { it.isNotBlank() } ?: "Hot20S Launcher $tag",
            notes = entry?.notes?.takeIf { it.isNotBlank() }
                ?: "Bug fixes and improvements. Tap Download & Install to update.",
            apkName = apkName,
            apkUrl = apkUrl,
            apkSizeBytes = apkSize,
            htmlUrl = "$base/releases/tag/$encodedTag",
            publishedAt = entry?.updated.orEmpty()
        )
        return UpdateCheckResult.UpdateAvailable(release)
    }

    /** Returns the latest tag, "" when the repo has no releases yet, or null if unknown. */
    private fun fetchLatestTag(base: String): String? {
        val conn = openConnection("$base/releases/latest")
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("Accept", "text/html,application/xhtml+xml")
        try {
            val code = conn.responseCode
            if (code == 404) return ""
            val marker = "/releases/tag/"
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location") ?: return null
                val idx = location.indexOf(marker)
                if (idx < 0) return null
                val raw = location.substring(idx + marker.length)
                    .substringBefore('?').substringBefore('#')
                return URLDecoder.decode(raw, "UTF-8")
            }
            if (code in 200..299) {
                val html = conn.inputStream.bufferedReader().use { it.readText() }
                val match = Regex("/releases/tag/([^\"'?#<>\\s]+)").find(html) ?: return null
                return URLDecoder.decode(match.groupValues[1], "UTF-8")
            }
            return null
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGetText(url: String): String {
        val conn = openConnection(url)
        conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("GitHub returned HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun pickApkHref(html: String): String? {
        val regex = Regex("href=\"([^\"]*/releases/download/[^\"]+\\.apk)\"")
        var best: String? = null
        for (match in regex.findAll(html)) {
            val href = match.groupValues[1]
            val name = href.substringAfterLast('/')
            val bestName = best?.substringAfterLast('/').orEmpty()
            if (best == null || (bestName.contains("debug", ignoreCase = true) && !name.contains("debug", ignoreCase = true))) {
                best = href
            }
        }
        return best
    }

    /** Reads the human-readable asset size (for example "756 KB") next to the APK link. */
    private fun parseAssetSize(html: String, apkHref: String): Long {
        val idx = html.indexOf(apkHref)
        if (idx < 0) return 0L
        val tail = html.substring(idx)
        val match = Regex("(\\d+(?:\\.\\d+)?)\\s*(KB|MB|GB)").find(tail) ?: return 0L
        val value = match.groupValues[1].toDoubleOrNull() ?: return 0L
        val multiplier = when (match.groupValues[2]) {
            "GB" -> 1024.0 * 1024.0 * 1024.0
            "MB" -> 1024.0 * 1024.0
            else -> 1024.0
        }
        return (value * multiplier).toLong()
    }

    private data class AtomEntry(val title: String, val notes: String, val updated: String)

    private fun parseAtomEntry(feed: String, tag: String): AtomEntry? {
        val entryRegex = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL)
        val tagNeedle = "/releases/tag/$tag"
        for (match in entryRegex.findAll(feed)) {
            val block = match.groupValues[1]
            if (!block.contains(tagNeedle)) continue
            val title = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
                .find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val updated = Regex("<updated>(.*?)</updated>")
                .find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val content = Regex("<content[^>]*>(.*?)</content>", RegexOption.DOT_MATCHES_ALL)
                .find(block)?.groupValues?.get(1).orEmpty()
            val notes = htmlToPlainText(content)
            return AtomEntry(unescapeHtml(title), notes, updated)
        }
        return null
    }

    private fun unescapeHtml(text: String): String =
        text.replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&amp;", "&")

    private fun htmlToPlainText(escapedHtml: String): String {
        val html = unescapeHtml(escapedHtml)
        val plain = try {
            Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
        } catch (_: Exception) {
            html.replace(Regex("<[^>]+>"), " ")
        }
        return plain.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
            .trim()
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

    /** Stops the worker thread. A running download sees its cancel flag and exits. */
    fun shutdown() {
        executor.shutdown()
    }

    fun getCachedApkFor(release: UpdateRelease): File? {
        val safeName = sanitizeFilename("Hot20SLauncher-${release.versionName}.apk")
        val f = File(updatesDir, safeName)
        if (!f.exists() || f.length() <= 100_000L) return null
        if (release.apkSizeBytes <= 0L) return f
        // Web asset sizes are rounded (for example "1.14 MB"), so compare with the same
        // tolerance that the download check uses instead of requiring an exact match.
        val diff = f.length() - release.apkSizeBytes
        val allowed = maxOf(64L * 1024L, release.apkSizeBytes / 20L)
        return if (diff in -allowed..allowed) f else null
    }

    fun downloadApk(
        release: UpdateRelease,
        cancelFlag: AtomicBoolean,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        onComplete: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        if (executor.isShutdown) return
        executor.execute {
            val dir = updatesDir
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
                val expectedExact = conn.contentLengthLong.takeIf { it > 0L }
                val expectedApprox = release.apkSizeBytes.takeIf { it > 0L } ?: 0L
                val total = expectedExact ?: expectedApprox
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

                val downloadedSize = tempFile.length()
                // Web asset sizes are rounded (for example "1.14 MB"), so only compare closely.
                val sizeMismatch = if (expectedExact != null) {
                    downloadedSize != expectedExact
                } else if (expectedApprox > 0L) {
                    val diff = downloadedSize - expectedApprox
                    val allowed = maxOf(64L * 1024L, expectedApprox / 20L)
                    diff > allowed || diff < -allowed
                } else {
                    false
                }
                if (downloadedSize < 100_000L || sizeMismatch) {
                    tempFile.delete()
                    mainHandler.post { onError("Download incomplete. Tap Retry to download again.") }
                    return@execute
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                // Remove older APKs only after the new file is complete.
                dir.listFiles()?.forEach { old ->
                    if (old.isFile && old.name.endsWith(".apk") && old.absolutePath != targetFile.absolutePath) {
                        try {
                            old.delete()
                        } catch (_: Exception) {
                        }
                    }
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
        if (!appContext.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${appContext.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(permIntent)
            return false
        }
        return try {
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
            true
        } catch (_: Exception) {
            android.widget.Toast.makeText(
                appContext,
                "Unable to open the installer",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            // Treat it as handled so the dialog closes and no install loop starts.
            true
        }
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
