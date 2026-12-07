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

    @Test
    fun `default repo constants and adrnhvis duitku URL normalization match`() {
        assertEquals("adrnhvis/duitku", AppUpdateEngine.DEFAULT_REPO_SLUG)
        assertEquals(
            "adrnhvis/duitku",
            AppUpdateEngine.normalizeRepoSlug("https://github.com/adrnhvis/duitku")
        )
        assertEquals(
            "adrnhvis/duitku",
            AppUpdateEngine.normalizeRepoSlug("https://github.com/adrnhvis/duitku/releases")
        )
    }

    @Test
    fun `parseGitHubReleaseListJson skips drafts and extracts pre-release with apk size`() {
        val listJson = """
            [
              {
                "tag_name": "v1.3.0-draft",
                "name": "Draft",
                "html_url": "https://github.com/adrnhvis/duitku/releases/tag/v1.3.0-draft",
                "draft": true,
                "prerelease": true,
                "assets": []
              },
              {
                "tag_name": "v1.2.5-beta",
                "name": "Beta v1.2.5",
                "body": "Uji coba update otomatis.",
                "html_url": "https://github.com/adrnhvis/duitku/releases/tag/v1.2.5-beta",
                "draft": false,
                "prerelease": true,
                "assets": [
                  {
                    "name": "duitku-v1.2.5-beta.apk",
                    "size": 15728640,
                    "browser_download_url": "https://github.com/adrnhvis/duitku/releases/download/v1.2.5-beta/duitku-v1.2.5-beta.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val parsed = AppUpdateEngine.parseGitHubReleaseListJson(listJson)
        assertNotNull(parsed)
        assertEquals("v1.2.5-beta", parsed!!.tagName)
        assertTrue(parsed.isPreRelease)
        assertEquals(15_728_640L, parsed.apkSizeBytes)
        assertEquals("duitku-v1.2.5-beta.apk", parsed.apkFileName)
        assertEquals("15.0 MB", AppUpdateEngine.formatBytesReadable(parsed.apkSizeBytes!!))
    }

    @Test
    fun `download state computes progress fraction accurately`() {
        val dl = com.example.update.AppUpdateDownloadState.Downloading(
            tagName = "v1.1.0",
            fileName = "duitku.apk",
            downloadedBytes = 512_000L,
            totalBytes = 1_024_000L
        )
        assertEquals(0.5f, dl.progressFraction ?: 0f, 0.001f)

        val unknownSize = dl.copy(totalBytes = null)
        assertNull(unknownSize.progressFraction)
    }

    @Test
    fun `live GitHubAppUpdateChecker probe for adrnhvis duitku returns structured result`() {
        val checker = com.example.update.GitHubAppUpdateChecker()
        val result = kotlinx.coroutines.runBlocking {
            checker.fetchLatestRelease(AppUpdateEngine.DEFAULT_REPO_SLUG)
        }
        if (result.isSuccess) {
            val info = result.getOrThrow()
            println("LIVE_CHECK_SUCCESS: tag=${info.tagName}, title=${info.title}, pre=${info.isPreRelease}, apk=${info.apkFileName}, url=${info.preferredDownloadUrl}")
            assertTrue(info.tagName.isNotBlank())
        } else {
            val errMsg = result.exceptionOrNull()?.message.orEmpty()
            println("LIVE_CHECK_RESULT: $errMsg")
            assertTrue(errMsg.isNotBlank())
        }
    }
}
