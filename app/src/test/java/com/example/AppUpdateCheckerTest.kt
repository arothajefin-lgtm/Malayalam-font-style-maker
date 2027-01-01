package com.example

import com.example.update.AppUpdateChecker
import com.example.update.UpdateCheckResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateCheckerTest {

    @Test
    fun normalizeRepoSlug_acceptsSlugAndGithubUrls() {
        assertEquals("arotha/lipi-studio", AppUpdateChecker.normalizeRepoSlug("arotha/lipi-studio"))
        assertEquals("arotha/lipi-studio", AppUpdateChecker.normalizeRepoSlug(" arotha / lipi-studio "))
        assertEquals("arotha/lipi-studio", AppUpdateChecker.normalizeRepoSlug("https://github.com/arotha/lipi-studio"))
        assertEquals("arotha/lipi-studio", AppUpdateChecker.normalizeRepoSlug("https://github.com/arotha/lipi-studio.git"))
        assertEquals("arotha/lipi-studio", AppUpdateChecker.normalizeRepoSlug("https://github.com/arotha/lipi-studio/releases"))
        assertNull(AppUpdateChecker.normalizeRepoSlug("invalid-repo"))
        assertNull(AppUpdateChecker.normalizeRepoSlug(""))
    }

    @Test
    fun versionComparison_handlesSemverAndPrefix() {
        assertTrue(AppUpdateChecker.isNewerVersion("v1.0.1", "1.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.2.0", "1.0.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("release-2.0", "1.9.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("2.0", "1.9.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.0", "1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v0.9.5", "1.0"))
    }

    @Test
    fun isSafeHttpsUrl_allowsOnlyGithubHttps() {
        assertTrue(AppUpdateChecker.isSafeHttpsUrl("https://github.com/owner/repo/releases/download/v1.1/app-release.apk"))
        assertTrue(AppUpdateChecker.isSafeHttpsUrl("https://objects.githubusercontent.com/some/asset.apk"))
        assertFalse(AppUpdateChecker.isSafeHttpsUrl("http://github.com/owner/repo"))
        assertFalse(AppUpdateChecker.isSafeHttpsUrl("https://evil.example.com/app.apk"))
        assertFalse(AppUpdateChecker.isSafeHttpsUrl("javascript:alert(1)"))
    }

    @Test
    fun parseLatestReleaseJson_detectsNewerReleaseAndApkAsset() {
        val sampleJson = """
            {
              "tag_name": "v1.2.0",
              "name": "Lipi Studio v1.2.0",
              "body": "Added auto-update support.",
              "draft": false,
              "html_url": "https://github.com/arotha/lipi-studio/releases/tag/v1.2.0",
              "published_at": "2027-01-01T10:00:00Z",
              "assets": [
                {
                  "name": "app-release.apk",
                  "size": 12582912,
                  "browser_download_url": "https://github.com/arotha/lipi-studio/releases/download/v1.2.0/app-release.apk"
                }
              ]
            }
        """.trimIndent()

        val updateRes = AppUpdateChecker.parseLatestReleaseJson(sampleJson, "1.0")
        assertTrue(updateRes is UpdateCheckResult.UpdateAvailable)
        val release = (updateRes as UpdateCheckResult.UpdateAvailable).release
        assertEquals("v1.2.0", release.tagName)
        assertEquals("1.2.0", release.versionName)
        assertEquals(
            "https://github.com/arotha/lipi-studio/releases/download/v1.2.0/app-release.apk",
            release.apkDownloadUrl,
        )
        assertEquals("12.0 MB", release.formattedSize)

        val upToDateRes = AppUpdateChecker.parseLatestReleaseJson(sampleJson, "1.2.0")
        assertTrue(upToDateRes is UpdateCheckResult.UpToDate)
        assertEquals("v1.2.0", (upToDateRes as UpdateCheckResult.UpToDate).latestRelease?.tagName)
    }

    @Test
    fun parseReleaseListJson_handlesPrereleases() {
        val listJson = """
            [
              {
                "tag_name": "v1.0.5",
                "name": "Pre-release",
                "prerelease": true,
                "draft": false,
                "html_url": "https://github.com/arotha/lipi-studio/releases/tag/v1.0.5",
                "assets": [
                  {
                    "name": "app-release.apk",
                    "size": 1048576,
                    "browser_download_url": "https://github.com/arotha/lipi-studio/releases/download/v1.0.5/app-release.apk"
                  }
                ]
              }
            ]
        """.trimIndent()
        val res = AppUpdateChecker.parseReleaseListJson(listJson, "arotha/lipi-studio", "1.0")
        assertTrue(res is UpdateCheckResult.UpdateAvailable)
    }
}
