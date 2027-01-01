package com.example.update

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
    val publishedAt: String,
) {
    val primaryActionUrl: String
        get() = apkDownloadUrl ?: releasePageUrl

    val formattedSize: String
        get() = when {
            apkSizeBytes <= 0L -> ""
            apkSizeBytes < 1024L * 1024L -> "${apkSizeBytes / 1024L} KB"
            else -> String.format("%.1f MB", apkSizeBytes / (1024.0 * 1024.0))
        }
}

sealed class UpdateCheckResult {
    data class UpToDate(
        val currentVersion: String,
        val latestTag: String,
        val latestRelease: AppReleaseInfo? = null,
    ) : UpdateCheckResult()

    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object AppUpdateChecker {
    private val repoRegex = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

    fun normalizeRepoSlug(raw: String): String? {
        var trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        trimmed = trimmed
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
        if (trimmed.startsWith("github.com/", ignoreCase = true)) {
            trimmed = trimmed.substringAfter("github.com/")
        }
        trimmed = trimmed.trim('/')
        val parts = trimmed.split('/').map { it.trim() }.filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val owner = parts[0]
        val repo = parts[1].removeSuffix(".git")
        val candidate = "$owner/$repo"
        return if (repoRegex.matches(candidate)) candidate else null
    }

    fun isSafeHttpsUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase() ?: return false
            scheme == "https" && (
                host == "github.com" ||
                    host.endsWith(".github.com") ||
                    host == "githubusercontent.com" ||
                    host.endsWith(".githubusercontent.com")
                )
        } catch (_: Throwable) {
            false
        }
    }

    private fun isSafeDownloadRedirectUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase() ?: return false
            scheme == "https" && (
                host == "github.com" ||
                    host.endsWith(".github.com") ||
                    host == "githubusercontent.com" ||
                    host.endsWith(".githubusercontent.com") ||
                    host.endsWith(".amazonaws.com")
                )
        } catch (_: Throwable) {
            false
        }
    }

    fun isNewerVersion(remoteTagOrVersion: String, currentVersion: String): Boolean {
        val remoteParts = extractVersionParts(remoteTagOrVersion)
        val localParts = extractVersionParts(currentVersion)
        if (remoteParts.isEmpty() || localParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun extractVersionParts(raw: String): List<Int> {
        val clean = raw.trim().removePrefix("v").removePrefix("V")
        return Regex("\\d+").findAll(clean)
            .mapNotNull { it.value.toIntOrNull() }
            .toList()
    }

    suspend fun checkLatestRelease(
        repoInput: String,
        currentVersion: String,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(repoInput)
            ?: return@withContext UpdateCheckResult.Error(
                "ശരിയായ GitHub Repository (ഉദാ: username/lipi-studio) നൽകുക.",
            )

        // 1. Try /releases/latest first
        val latestUrl = "https://api.github.com/repos/$slug/releases/latest"
        val (latestCode, latestBody) = fetchGithubJson(latestUrl, currentVersion)
        if (latestCode in 200..299 && latestBody != null) {
            return@withContext parseLatestReleaseJson(latestBody, currentVersion)
        }

        // 2. Fallback to /releases?per_page=5 (catches pre-releases when /latest returns 404)
        if (latestCode == 404) {
            val listUrl = "https://api.github.com/repos/$slug/releases?per_page=5"
            val (listCode, listBody) = fetchGithubJson(listUrl, currentVersion)
            if (listCode in 200..299 && listBody != null) {
                return@withContext parseReleaseListJson(listBody, slug, currentVersion)
            }
            if (listCode == 404) {
                return@withContext UpdateCheckResult.Error(
                    "$slug കണ്ടെത്താനായില്ല (Repository public ആണോ എന്ന് പരിശോധിക്കുക).",
                )
            }
            if (listCode == 403 || listCode == 429) {
                return@withContext UpdateCheckResult.Error(
                    "GitHub API limit ആയി. അല്പം കഴിഞ്ഞ് വീണ്ടും ശ്രമിക്കുക.",
                )
            }
            return@withContext UpdateCheckResult.Error(
                "$slug-ൽ ഇതുവരെ GitHub Release ഒന്നും പബ്ലിഷ് ചെയ്തിട്ടില്ല.",
            )
        }

        if (latestCode == 403 || latestCode == 429) {
            return@withContext UpdateCheckResult.Error(
                "GitHub API limit ആയി. അല്പം കഴിഞ്ഞ് വീണ്ടും ശ്രമിക്കുക.",
            )
        }
        if (latestCode < 0) {
            return@withContext UpdateCheckResult.Error(
                latestBody ?: "ഇന്റർനെറ്റ് കണക്ഷൻ പരിശോധിക്കുക.",
            )
        }
        UpdateCheckResult.Error("Update server error (HTTP $latestCode).")
    }

    private fun fetchGithubJson(apiUrl: String, currentVersion: String): Pair<Int, String?> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "LipiStudio-Android/$currentVersion")
            }
            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
            code to body
        } catch (t: Throwable) {
            -1 to "ഇന്റർനെറ്റ് കണക്ഷൻ പരിശോധിക്കുക (${t.javaClass.simpleName})."
        } finally {
            conn?.disconnect()
        }
    }

    internal fun parseReleaseListJson(
        jsonArrayText: String,
        slug: String,
        currentVersion: String,
    ): UpdateCheckResult {
        return try {
            val arr = JSONArray(jsonArrayText)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optBoolean("draft", false)) continue
                return parseReleaseObject(obj, currentVersion)
            }
            UpdateCheckResult.Error(
                "$slug-ൽ ഇതുവരെ GitHub Release ഒന്നും പബ്ലിഷ് ചെയ്തിട്ടില്ല.",
            )
        } catch (t: Throwable) {
            UpdateCheckResult.Error("Release വിവരങ്ങൾ വായിക്കാനായില്ല: ${t.message}")
        }
    }

    internal fun parseLatestReleaseJson(
        jsonText: String,
        currentVersion: String,
    ): UpdateCheckResult {
        return try {
            val obj = JSONObject(jsonText)
            parseReleaseObject(obj, currentVersion)
        } catch (t: Throwable) {
            UpdateCheckResult.Error("Release വിവരങ്ങൾ വായിക്കാനായില്ല: ${t.message}")
        }
    }

    private fun parseReleaseObject(
        obj: JSONObject,
        currentVersion: String,
    ): UpdateCheckResult {
        if (obj.optBoolean("draft", false)) {
            return UpdateCheckResult.UpToDate(currentVersion, currentVersion)
        }
        val tagName = obj.optString("tag_name", "").trim()
        if (tagName.isEmpty()) {
            return UpdateCheckResult.Error("Release tag കണ്ടെത്താനായില്ല.")
        }
        val versionName = tagName.removePrefix("v").removePrefix("V")
        val releaseTitle = obj.optString("name", tagName).ifBlank { tagName }
        val releaseNotes = obj.optString("body", "").trim()
        val htmlUrl = obj.optString("html_url", "").trim()
        val publishedAt = obj.optString("published_at", "").trim()

        if (!isSafeHttpsUrl(htmlUrl)) {
            return UpdateCheckResult.Error("അനുമതിയില്ലാത്ത Release URL.")
        }

        var bestApkUrl: String? = null
        var bestApkSize = 0L
        val assets = obj.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val dlUrl = asset.optString("browser_download_url", "").trim()
                if (name.endsWith(".apk", ignoreCase = true) && isSafeHttpsUrl(dlUrl)) {
                    val isReleaseNamed = name.contains("release", ignoreCase = true)
                    if (bestApkUrl == null || isReleaseNamed) {
                        bestApkUrl = dlUrl
                        bestApkSize = asset.optLong("size", 0L)
                        if (isReleaseNamed) break
                    }
                }
            }
        }

        val release = AppReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            releaseTitle = releaseTitle,
            releaseNotes = releaseNotes,
            releasePageUrl = htmlUrl,
            apkDownloadUrl = bestApkUrl,
            apkSizeBytes = bestApkSize,
            publishedAt = publishedAt,
        )

        if (!isNewerVersion(tagName, currentVersion)) {
            return UpdateCheckResult.UpToDate(currentVersion, tagName, release)
        }
        return UpdateCheckResult.UpdateAvailable(release)
    }

    suspend fun downloadApkToUri(
        apkUrl: String,
        contentResolver: ContentResolver,
        targetUri: Uri,
        onProgress: (Int) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isSafeHttpsUrl(apkUrl)) return@withContext false
        var currentUrl = apkUrl
        var redirects = 0
        var conn: HttpURLConnection? = null
        try {
            while (redirects < 5) {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 10_000
                    readTimeout = 20_000
                    setRequestProperty("User-Agent", "LipiStudio-Android")
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (!isSafeDownloadRedirectUrl(loc)) return@withContext false
                    currentUrl = loc
                    redirects++
                    continue
                }
                if (code !in 200..299) return@withContext false

                val total = conn.contentLengthLong
                var downloaded = 0L
                val buf = ByteArray(16 * 1024)
                val out = contentResolver.openOutputStream(targetUri) ?: return@withContext false
                out.use { stream ->
                    conn.inputStream.use { input ->
                        while (true) {
                            val read = input.read(buf)
                            if (read < 0) break
                            stream.write(buf, 0, read)
                            downloaded += read
                            if (total > 0) {
                                onProgress(((downloaded * 100L) / total).toInt().coerceIn(0, 100))
                            }
                        }
                    }
                }
                onProgress(100)
                return@withContext downloaded > 0L
            }
            false
        } catch (_: Throwable) {
            false
        } finally {
            conn?.disconnect()
        }
    }
}
