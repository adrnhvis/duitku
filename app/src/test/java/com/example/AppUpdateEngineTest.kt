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
    fun `persisted downloaded APK restores ReadyToInstall on startup when still newer and valid`() {
        val cfg = com.example.update.AppUpdateConfig(
            autoCheckEnabled = true,
            lastCheckedMillis = 123456L,
            downloadedTagName = "v2.1.0",
            downloadedFileName = "duitku-v2.1.0.apk",
            downloadedFilePath = "/data/user/0/app/files/updates/duitku-v2.1.0.apk",
            downloadedSizeBytes = 12_345_678L,
            pendingInstallTagName = "v2.1.0"
        )
        val storage = com.example.update.InMemoryAppUpdateStorage(cfg)
        val loaded = storage.loadConfig()
        assertEquals("v2.1.0", loaded.downloadedTagName)
        assertEquals("v2.1.0", loaded.pendingInstallTagName)

        val restored = com.example.update.AppUpdatePersistenceHelper.resolveStartupState(
            config = loaded,
            currentVersion = "2.0",
            fileValidator = { path, expectedSize ->
                path == cfg.downloadedFilePath && expectedSize == 12_345_678L
            }
        )

        assertFalse(restored.configChanged)
        assertTrue(restored.status is com.example.update.AppUpdateStatus.UpdateAvailable)
        assertTrue(restored.downloadState is com.example.update.AppUpdateDownloadState.ReadyToInstall)
        val ready = restored.downloadState as com.example.update.AppUpdateDownloadState.ReadyToInstall
        assertEquals("v2.1.0", ready.tagName)
        assertEquals(cfg.downloadedFilePath, ready.filePath)
    }

    @Test
    fun `startup cleans persisted APK metadata after app is already updated or file missing`() {
        val cfg = com.example.update.AppUpdateConfig(
            downloadedTagName = "v2.0",
            downloadedFileName = "duitku-v2.0.apk",
            downloadedFilePath = "/data/user/0/app/files/updates/duitku-v2.0.apk",
            downloadedSizeBytes = 9_000_000L,
            pendingInstallTagName = "v2.0"
        )

        val upgraded = com.example.update.AppUpdatePersistenceHelper.resolveStartupState(
            config = cfg,
            currentVersion = "2.0",
            fileValidator = { _, _ -> true }
        )
        assertTrue(upgraded.configChanged)
        assertEquals(cfg.downloadedFilePath, upgraded.staleFilePathToDelete)
        assertEquals("", upgraded.config.downloadedTagName)
        assertEquals("", upgraded.config.pendingInstallTagName)
        assertTrue(upgraded.downloadState is com.example.update.AppUpdateDownloadState.Idle)

        val missingFile = com.example.update.AppUpdatePersistenceHelper.resolveStartupState(
            config = cfg.copy(downloadedTagName = "v2.5"),
            currentVersion = "2.0",
            fileValidator = { _, _ -> false }
        )
        assertTrue(missingFile.configChanged)
        assertEquals("", missingFile.config.downloadedFilePath)
        assertTrue(missingFile.downloadState is com.example.update.AppUpdateDownloadState.Idle)
    }

    @Test
    fun `hasMatchingReadyApk prevents re-download for matching valid tag only`() {
        val cfg = com.example.update.AppUpdateConfig(
            downloadedTagName = "v2.1.0",
            downloadedFileName = "duitku-v2.1.0.apk",
            downloadedFilePath = "/files/updates/duitku-v2.1.0.apk",
            downloadedSizeBytes = 5_000_000L
        )

        val match = com.example.update.AppUpdatePersistenceHelper.hasMatchingReadyApk(
            config = cfg,
            currentDownloadState = com.example.update.AppUpdateDownloadState.Idle,
            targetTagName = "V2.1.0",
            fileValidator = { path, size -> path == cfg.downloadedFilePath && size == 5_000_000L }
        )
        assertNotNull(match)
        assertEquals(cfg.downloadedFilePath, match!!.filePath)

        val differentTag = com.example.update.AppUpdatePersistenceHelper.hasMatchingReadyApk(
            config = cfg,
            currentDownloadState = com.example.update.AppUpdateDownloadState.Idle,
            targetTagName = "v2.2.0",
            fileValidator = { _, _ -> true }
        )
        assertNull(differentTag)
    }

    @Test
    fun `normalizeSha256Hex and parseSha256SumsText handle prefixes paths and invalid hashes`() {
        val validHex = "a3f1b2c4d5e6f708192a3b4c5d6e7f8091a2b3c4d5e6f708192a3b4c5d6e7f80"
        assertEquals(validHex, AppUpdateEngine.normalizeSha256Hex("sha256:${validHex.uppercase()}"))
        assertEquals(validHex, AppUpdateEngine.normalizeSha256Hex("  $validHex  "))
        assertNull(AppUpdateEngine.normalizeSha256Hex("short"))
        assertNull(AppUpdateEngine.normalizeSha256Hex("z".repeat(64)))

        val sumsContent = """
            # generated by sha256sum
            1111111111111111111111111111111111111111111111111111111111111111  other-file.zip
            ${validHex.uppercase()} *dist/Atur-Duit-Harian-v2.0.0.apk
        """.trimIndent()
        assertEquals(
            validHex,
            AppUpdateEngine.parseSha256SumsText(sumsContent, "Atur-Duit-Harian-v2.0.0.apk")
        )
        assertEquals(validHex, AppUpdateEngine.parseSha256SumsText(sumsContent, null))
        assertEquals("a3f1b2c4…6e7f80", AppUpdateEngine.formatShortSha256(validHex))
    }

    @Test
    fun `parseGitHubReleaseJson extracts apk digest and SHA256SUMS asset URL`() {
        val sampleDigest = "b4d2c3e4f5a60718293a4b5c6d7e8f90112233445566778899aabbccddeeff00"
        val json = """
            {
              "tag_name": "v2.0.0",
              "name": "Atur Duit Harian v2.0.0",
              "body": "Rilis resmi.",
              "html_url": "https://github.com/adrnhvis/duitku/releases/tag/v2.0.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "SHA256SUMS.txt",
                  "browser_download_url": "https://github.com/adrnhvis/duitku/releases/download/v2.0.0/SHA256SUMS.txt"
                },
                {
                  "name": "Atur-Duit-Harian-v2.0.0.apk",
                  "size": 12000000,
                  "digest": "sha256:$sampleDigest",
                  "browser_download_url": "https://github.com/adrnhvis/duitku/releases/download/v2.0.0/Atur-Duit-Harian-v2.0.0.apk"
                }
              ]
            }
        """.trimIndent()

        val info = AppUpdateEngine.parseGitHubReleaseJson(json)
        assertNotNull(info)
        assertEquals(sampleDigest, info!!.apkSha256)
        assertEquals(
            "https://github.com/adrnhvis/duitku/releases/download/v2.0.0/SHA256SUMS.txt",
            info.checksumAssetUrl
        )
    }

    @Test
    fun `AppUpdateIntegrityVerifier computes exact SHA-256 and startup restores verified status`() {
        val tempFile = java.io.File.createTempFile("duitku-sha-test", ".apk")
        try {
            tempFile.writeText("atur-duit-harian-apk-payload")
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest("atur-duit-harian-apk-payload".toByteArray())
                .joinToString("") { "%02x".format(it) }

            val computed = com.example.update.AppUpdateIntegrityVerifier.computeFileSha256Hex(tempFile.absolutePath)
            assertEquals(digest, computed)

            val cfg = com.example.update.AppUpdateConfig(
                downloadedTagName = "v2.1.0",
                downloadedFileName = tempFile.name,
                downloadedFilePath = tempFile.absolutePath,
                downloadedSizeBytes = tempFile.length(),
                downloadedSha256 = digest,
                isSha256Verified = true
            )
            val restored = com.example.update.AppUpdatePersistenceHelper.resolveStartupState(
                config = cfg,
                currentVersion = "2.0",
                fileValidator = { p, sz -> java.io.File(p).let { it.isFile && it.length() == sz } }
            )
            val ready = restored.downloadState as com.example.update.AppUpdateDownloadState.ReadyToInstall
            assertTrue(ready.isSha256Verified)
            assertEquals(digest, ready.sha256Hex)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `dual APK release selects matching variant and resolves alternate asset cleanly`() {
        val releaseSha = "1111111111111111111111111111111111111111111111111111111111111111"
        val debugSha = "2222222222222222222222222222222222222222222222222222222222222222"
        val dualJson = """
            {
              "tag_name": "v1.0.12",
              "name": "Rilis v1.0.12",
              "body": "Perbaikan pembaruan dual APK.",
              "html_url": "https://github.com/adrnhvis/duitku/releases/tag/v1.0.12",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "Atur-Duit-Harian-v1.0.12-release.apk",
                  "size": 10000000,
                  "digest": "sha256:$releaseSha",
                  "browser_download_url": "https://github.com/adrnhvis/duitku/releases/download/v1.0.12/Atur-Duit-Harian-v1.0.12-release.apk"
                },
                {
                  "name": "Atur-Duit-Harian-v1.0.12-debug.apk",
                  "size": 14000000,
                  "digest": "sha256:$debugSha",
                  "browser_download_url": "https://github.com/adrnhvis/duitku/releases/download/v1.0.12/Atur-Duit-Harian-v1.0.12-debug.apk"
                }
              ]
            }
        """.trimIndent()

        val releasePreferred = AppUpdateEngine.parseGitHubReleaseJson(dualJson, preferDebugVariant = false)
        assertNotNull(releasePreferred)
        assertEquals(com.example.domain.ApkBuildVariant.RELEASE, releasePreferred!!.selectedApkVariant)
        assertEquals("Atur-Duit-Harian-v1.0.12-release.apk", releasePreferred.apkFileName)
        assertEquals(releaseSha, releasePreferred.apkSha256)
        assertEquals(2, releasePreferred.apkAssets.size)

        val altDebug = releasePreferred.findAlternateApkAsset(releasePreferred.apkFileName)
        assertNotNull(altDebug)
        assertEquals(com.example.domain.ApkBuildVariant.DEBUG, altDebug!!.variant)

        val switched = releasePreferred.withSelectedApkAsset(altDebug)
        assertEquals(com.example.domain.ApkBuildVariant.DEBUG, switched.selectedApkVariant)
        assertEquals("Atur-Duit-Harian-v1.0.12-debug.apk", switched.apkFileName)
        assertEquals(debugSha, switched.apkSha256)

        val debugPreferred = AppUpdateEngine.parseGitHubReleaseJson(dualJson, preferDebugVariant = true)
        assertNotNull(debugPreferred)
        assertEquals(com.example.domain.ApkBuildVariant.DEBUG, debugPreferred!!.selectedApkVariant)
        assertEquals("Atur-Duit-Harian-v1.0.12-debug.apk", debugPreferred.apkFileName)
        assertEquals(debugSha, debugPreferred.apkSha256)
    }

    @Test
    fun `parseSha256SumsText strictly matches target file when multiple APKs exist`() {
        val releaseSha = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val debugSha = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        val sums = """
            $releaseSha  Atur-Duit-Harian-v1.0.12-release.apk
            $debugSha  Atur-Duit-Harian-v1.0.12-debug.apk
        """.trimIndent()

        assertEquals(
            releaseSha,
            AppUpdateEngine.parseSha256SumsText(sums, "Atur-Duit-Harian-v1.0.12-release.apk")
        )
        assertEquals(
            debugSha,
            AppUpdateEngine.parseSha256SumsText(sums, "Atur-Duit-Harian-v1.0.12-debug.apk")
        )
        assertNull(
            AppUpdateEngine.parseSha256SumsText(sums, "Atur-Duit-Harian-v1.0.12-unknown.apk")
        )
    }

    @Test
    fun `hasMatchingReadyApk rejects cached release APK when debug APK is required`() {
        val cfg = com.example.update.AppUpdateConfig(
            downloadedTagName = "v1.0.12",
            downloadedFileName = "Atur-Duit-Harian-v1.0.12-release.apk",
            downloadedFilePath = "/files/updates/Atur-Duit-Harian-v1.0.12-release.apk",
            downloadedSizeBytes = 10_000_000L
        )
        val readyState = com.example.update.AppUpdateDownloadState.ReadyToInstall(
            tagName = "v1.0.12",
            fileName = "Atur-Duit-Harian-v1.0.12-release.apk",
            filePath = "/files/updates/Atur-Duit-Harian-v1.0.12-release.apk"
        )

        val mismatched = com.example.update.AppUpdatePersistenceHelper.hasMatchingReadyApk(
            config = cfg,
            currentDownloadState = readyState,
            targetTagName = "v1.0.12",
            targetFileName = "Atur-Duit-Harian-v1.0.12-debug.apk",
            fileValidator = { _, _ -> true }
        )
        assertNull(mismatched)

        val matched = com.example.update.AppUpdatePersistenceHelper.hasMatchingReadyApk(
            config = cfg,
            currentDownloadState = readyState,
            targetTagName = "v1.0.12",
            targetFileName = "Atur-Duit-Harian-v1.0.12-release.apk",
            fileValidator = { _, _ -> true }
        )
        assertNotNull(matched)
    }

    @Test
    fun `formatInstallConflictMessage translates raw Android installer errors cleanly`() {
        val sigMsg = com.example.update.AppUpdateInstaller.formatInstallConflictMessage(
            "INSTALL_FAILED_UPDATE_INCOMPATIBLE: Existing package com.aistudio.aturduitharian.wkpvzt signatures do not match newer version; ignoring!"
        )
        assertFalse(sigMsg.contains("INSTALL_FAILED_UPDATE_INCOMPATIBLE"))
        assertTrue(sigMsg.contains("Tanda tangan digital", ignoreCase = true))

        val downgradeMsg = com.example.update.AppUpdateInstaller.formatInstallConflictMessage(
            "INSTALL_FAILED_VERSION_DOWNGRADE"
        )
        assertFalse(downgradeMsg.contains("INSTALL_FAILED_VERSION_DOWNGRADE"))
        assertTrue(downgradeMsg.contains("lebih rendah", ignoreCase = true))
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
