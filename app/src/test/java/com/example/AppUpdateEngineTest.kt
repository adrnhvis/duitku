package com.example

import com.example.domain.AppUpdateEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateEngineTest {

    @Test
    fun `normalizeRepoSlug parses slugs and GitHub URLs and rejects invalid inputs`() {
        assertEquals("user/atur-duit", AppUpdateEngine.normalizeRepoSlug("user/atur-duit"))
        assertEquals("user/atur-duit", AppUpdateEngine.normalizeRepoSlug("https://github.com/user/atur-duit"))
        assertEquals("user/atur-duit", AppUpdateEngine.normalizeRepoSlug("https://github.com/user/atur-duit.git"))
        assertEquals("user/atur-duit", AppUpdateEngine.normalizeRepoSlug("http://www.github.com/user/atur-duit/releases/latest"))
        assertEquals("user/atur-duit", AppUpdateEngine.normalizeRepoSlug("  github.com/user/atur-duit/  "))

        assertNull(AppUpdateEngine.normalizeRepoSlug(""))
        assertNull(AppUpdateEngine.normalizeRepoSlug("only-owner"))
        assertNull(AppUpdateEngine.normalizeRepoSlug("https://gitlab.com/user/repo"))
        assertNull(AppUpdateEngine.normalizeRepoSlug("../bad"))
    }

    @Test
    fun `isNewerVersion compares SemVer accurately across v prefixes and prereleases`() {
        assertTrue(AppUpdateEngine.isNewerVersion("v1.0.1", "1.0"))
        assertTrue(AppUpdateEngine.isNewerVersion("v1.1", "1.0.9"))
        assertTrue(AppUpdateEngine.isNewerVersion("2.0.0", "v1.9.9"))
        assertTrue(AppUpdateEngine.isNewerVersion("v1.2.0", "1.2.0-beta.1"))

        assertFalse(AppUpdateEngine.isNewerVersion("v1.0.0", "1.0"))
        assertFalse(AppUpdateEngine.isNewerVersion("v1.0", "1.0.0"))
        assertFalse(AppUpdateEngine.isNewerVersion("v0.9.5", "1.0"))
        assertFalse(AppUpdateEngine.isNewerVersion("v1.2.0-rc1", "1.2.0"))
    }

    @Test
    fun `parseGitHubReleaseJson extracts apk asset URL when available or falls back to htmlUrl`() {
        val withApk = """
            {
              "tag_name": "v1.2.0",
              "name": "Rilis v1.2.0",
              "body": "Perbaikan catatan hutang & sumber dana.",
              "html_url": "https://github.com/test/repo/releases/tag/v1.2.0",
              "published_at": "2026-12-06T10:00:00Z",
              "draft": false,
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://github.com/test/repo/releases/download/v1.2.0/checksums.txt"
                },
                {
                  "name": "atur-duit-harian-v1.2.0.apk",
                  "browser_download_url": "https://github.com/test/repo/releases/download/v1.2.0/atur-duit-harian-v1.2.0.apk"
                }
              ]
            }
        """.trimIndent()

        val parsedApk = AppUpdateEngine.parseGitHubReleaseJson(withApk)
        assertNotNull(parsedApk)
        assertEquals("v1.2.0", parsedApk!!.tagName)
        assertEquals("1.2.0", parsedApk.versionName)
        assertEquals("atur-duit-harian-v1.2.0.apk", parsedApk.apkFileName)
        assertEquals(
            "https://github.com/test/repo/releases/download/v1.2.0/atur-duit-harian-v1.2.0.apk",
            parsedApk.preferredDownloadUrl
        )

        val withoutApk = """
            {
              "tag_name": "v1.2.1",
              "name": "",
              "body": "",
              "html_url": "https://github.com/test/repo/releases/tag/v1.2.1",
              "draft": false,
              "assets": []
            }
        """.trimIndent()
        val parsedFallback = AppUpdateEngine.parseGitHubReleaseJson(withoutApk)
        assertNotNull(parsedFallback)
        assertEquals("v1.2.1", parsedFallback!!.title)
        assertNull(parsedFallback.apkDownloadUrl)
        assertEquals("https://github.com/test/repo/releases/tag/v1.2.1", parsedFallback.preferredDownloadUrl)
    }
}
