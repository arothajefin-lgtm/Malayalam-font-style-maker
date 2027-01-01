package com.example.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    data class UpToDate(val currentVersion: String, val latestTag: String) : UpdateCheckResult()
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
        val parts = trimmed.split('/').filter { it.isNotBlank() }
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
        val numericPrefix = clean.takeWhile { it.isDigit() || it == '.' }
        if (numericPrefix.isEmpty()) return emptyList()
        return numericPrefix.split('.')
            .filter { it.isNotEmpty() }
            .mapNotNull { it.toIntOrNull() }
    }

    suspend fun checkLatestRelease(
        repoInput: String,
        currentVersion: String,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(repoInput)
            ?: return@withContext UpdateCheckResult.Error(
                "ശരിയായ GitHub Repository (ഉദാ: username/lipi-studio) നൽകുക.",
            )

        val apiUrl = "https://api.github.com/repos/$slug/releases/latest"
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "LipiStudio-Android/$currentVersion")
            }
            val code = conn.responseCode
            if (code == 404) {
                return@withContext UpdateCheckResult.Error(
                    "$slug-ൽ ഇതുവരെ GitHub Release ഒന്നും പബ്ലിഷ് ചെയ്തിട്ടില്ല.",
                )
            }
            if (code == 403 || code == 429) {
                return@withContext UpdateCheckResult.Error(
                    "GitHub API limit ആയി. അല്പം കഴിഞ്ഞ് വീണ്ടും ശ്രമിക്കുക.",
                )
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("Update server error (HTTP $code).")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseLatestReleaseJson(body, currentVersion)
        } catch (t: Throwable) {
            UpdateCheckResult.Error(
                "ഇന്റർനെറ്റ് കണക്ഷൻ പരിശോധിക്കുക (${t.javaClass.simpleName}).",
            )
        } finally {
            conn?.disconnect()
        }
    }

    internal fun parseLatestReleaseJson(
        jsonText: String,
        currentVersion: String,
    ): UpdateCheckResult {
        return try {
            val obj = JSONObject(jsonText)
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

            if (!isNewerVersion(tagName, currentVersion)) {
                return UpdateCheckResult.UpToDate(currentVersion, tagName)
            }

            UpdateCheckResult.UpdateAvailable(
                AppReleaseInfo(
                    tagName = tagName,
                    versionName = versionName,
                    releaseTitle = releaseTitle,
                    releaseNotes = releaseNotes,
                    releasePageUrl = htmlUrl,
                    apkDownloadUrl = bestApkUrl,
                    apkSizeBytes = bestApkSize,
                    publishedAt = publishedAt,
                ),
            )
        } catch (t: Throwable) {
            UpdateCheckResult.Error("Release വിവരങ്ങൾ വായിക്കാനായില്ല: ${t.message}")
        }
    }
}
