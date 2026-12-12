package com.example.update

import android.content.Context
import androidx.core.content.edit
import com.example.domain.ApkBuildVariant
import com.example.domain.AppUpdateEngine
import com.example.domain.GitHubReleaseInfo
import com.example.domain.ReleaseApkAsset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AppUpdateConfig(
    val repoSlug: String = AppUpdateEngine.DEFAULT_REPO_SLUG,
    val autoCheckEnabled: Boolean = true,
    val dismissedVersionTag: String = "",
    val lastCheckedMillis: Long = 0L,
    val downloadedTagName: String = "",
    val downloadedFileName: String = "",
    val downloadedFilePath: String = "",
    val downloadedSizeBytes: Long = 0L,
    val pendingInstallTagName: String = "",
    val downloadedSha256: String = "",
    val isSha256Verified: Boolean = false
)

sealed interface AppUpdateStatus {
    data object Idle : AppUpdateStatus
    data object Checking : AppUpdateStatus
    data class UpToDate(
        val currentVersion: String,
        val latestTag: String? = null,
        val checkedAtMillis: Long
    ) : AppUpdateStatus

    data class UpdateAvailable(
        val currentVersion: String,
        val release: GitHubReleaseInfo,
        val isDismissed: Boolean,
        val checkedAtMillis: Long
    ) : AppUpdateStatus

    data class Error(
        val message: String,
        val checkedAtMillis: Long
    ) : AppUpdateStatus
}

sealed interface AppUpdateDownloadState {
    data object Idle : AppUpdateDownloadState

    data class Downloading(
        val tagName: String,
        val fileName: String,
        val downloadedBytes: Long,
        val totalBytes: Long?
    ) : AppUpdateDownloadState {
        val progressFraction: Float?
            get() = if (totalBytes != null && totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }

    data class VerifyingIntegrity(
        val tagName: String,
        val fileName: String
    ) : AppUpdateDownloadState

    data class ReadyToInstall(
        val tagName: String,
        val fileName: String,
        val filePath: String,
        val sha256Hex: String = "",
        val isSha256Verified: Boolean = false
    ) : AppUpdateDownloadState

    data class PreparingInstall(
        val tagName: String,
        val fileName: String,
        val filePath: String,
        val sha256Hex: String = "",
        val isSha256Verified: Boolean = false
    ) : AppUpdateDownloadState

    data class Error(
        val message: String
    ) : AppUpdateDownloadState
}

data class AppUpdateConflictState(
    val tagName: String,
    val fileName: String,
    val filePath: String,
    val isSignatureMismatch: Boolean,
    val installedVersionName: String,
    val installedVersionCode: Long,
    val apkVersionName: String,
    val apkVersionCode: Long,
    val reasonMessage: String,
    val alternateAsset: ReleaseApkAsset? = null
)

interface AppUpdateStorage {
    fun loadConfig(): AppUpdateConfig
    fun saveConfig(config: AppUpdateConfig)
}

class InMemoryAppUpdateStorage(
    initialConfig: AppUpdateConfig = AppUpdateConfig()
) : AppUpdateStorage {
    private var current = initialConfig

    override fun loadConfig(): AppUpdateConfig = current

    override fun saveConfig(config: AppUpdateConfig) {
        current = config
    }
}

class AndroidAppUpdateStorage(context: Context) : AppUpdateStorage {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadConfig(): AppUpdateConfig {
        return AppUpdateConfig(
            repoSlug = AppUpdateEngine.DEFAULT_REPO_SLUG,
            autoCheckEnabled = prefs.getBoolean(KEY_AUTO_CHECK, true),
            dismissedVersionTag = prefs.getString(KEY_DISMISSED_TAG, "") ?: "",
            lastCheckedMillis = prefs.getLong(KEY_LAST_CHECKED_MILLIS, 0L),
            downloadedTagName = prefs.getString(KEY_DOWNLOADED_TAG, "") ?: "",
            downloadedFileName = prefs.getString(KEY_DOWNLOADED_FILE_NAME, "") ?: "",
            downloadedFilePath = prefs.getString(KEY_DOWNLOADED_FILE_PATH, "") ?: "",
            downloadedSizeBytes = prefs.getLong(KEY_DOWNLOADED_SIZE_BYTES, 0L),
            pendingInstallTagName = prefs.getString(KEY_PENDING_INSTALL_TAG, "") ?: "",
            downloadedSha256 = prefs.getString(KEY_DOWNLOADED_SHA256, "") ?: "",
            isSha256Verified = prefs.getBoolean(KEY_IS_SHA256_VERIFIED, false)
        )
    }

    override fun saveConfig(config: AppUpdateConfig) {
        prefs.edit {
            putString(KEY_REPO_SLUG, AppUpdateEngine.DEFAULT_REPO_SLUG)
            putBoolean(KEY_AUTO_CHECK, config.autoCheckEnabled)
            putString(KEY_DISMISSED_TAG, config.dismissedVersionTag)
            putLong(KEY_LAST_CHECKED_MILLIS, config.lastCheckedMillis)
            putString(KEY_DOWNLOADED_TAG, config.downloadedTagName)
            putString(KEY_DOWNLOADED_FILE_NAME, config.downloadedFileName)
            putString(KEY_DOWNLOADED_FILE_PATH, config.downloadedFilePath)
            putLong(KEY_DOWNLOADED_SIZE_BYTES, config.downloadedSizeBytes)
            putString(KEY_PENDING_INSTALL_TAG, config.pendingInstallTagName)
            putString(KEY_DOWNLOADED_SHA256, config.downloadedSha256)
            putBoolean(KEY_IS_SHA256_VERIFIED, config.isSha256Verified)
        }
    }

    private companion object {
        const val PREFS_NAME = "atur_duit_app_update"
        const val KEY_REPO_SLUG = "repo_slug"
        const val KEY_AUTO_CHECK = "auto_check_enabled"
        const val KEY_DISMISSED_TAG = "dismissed_version_tag"
        const val KEY_LAST_CHECKED_MILLIS = "last_checked_millis"
        const val KEY_DOWNLOADED_TAG = "downloaded_tag_name"
        const val KEY_DOWNLOADED_FILE_NAME = "downloaded_file_name"
        const val KEY_DOWNLOADED_FILE_PATH = "downloaded_file_path"
        const val KEY_DOWNLOADED_SIZE_BYTES = "downloaded_size_bytes"
        const val KEY_PENDING_INSTALL_TAG = "pending_install_tag_name"
        const val KEY_DOWNLOADED_SHA256 = "downloaded_sha256"
        const val KEY_IS_SHA256_VERIFIED = "is_sha256_verified"
    }
}

data class StartupRestoredUpdateState(
    val config: AppUpdateConfig,
    val status: AppUpdateStatus,
    val downloadState: AppUpdateDownloadState,
    val staleFilePathToDelete: String? = null,
    val configChanged: Boolean = false
)

object AppUpdatePersistenceHelper {

    fun clearDownloadedMetadata(config: AppUpdateConfig): AppUpdateConfig {
        return config.copy(
            downloadedTagName = "",
            downloadedFileName = "",
            downloadedFilePath = "",
            downloadedSizeBytes = 0L,
            pendingInstallTagName = "",
            downloadedSha256 = "",
            isSha256Verified = false
        )
    }

    fun resolveStartupState(
        config: AppUpdateConfig,
        currentVersion: String,
        fileValidator: (path: String, expectedSizeBytes: Long) -> Boolean
    ): StartupRestoredUpdateState {
        if (config.downloadedTagName.isBlank()) {
            return StartupRestoredUpdateState(
                config = config,
                status = AppUpdateStatus.Idle,
                downloadState = AppUpdateDownloadState.Idle
            )
        }

        val stillNewer = AppUpdateEngine.isNewerVersion(config.downloadedTagName, currentVersion)
        val hasValidFile = stillNewer &&
            config.downloadedFilePath.isNotBlank() &&
            fileValidator(config.downloadedFilePath, config.downloadedSizeBytes)

        if (!hasValidFile) {
            val cleaned = clearDownloadedMetadata(config)
            return StartupRestoredUpdateState(
                config = cleaned,
                status = AppUpdateStatus.Idle,
                downloadState = AppUpdateDownloadState.Idle,
                staleFilePathToDelete = config.downloadedFilePath.takeIf { it.isNotBlank() },
                configChanged = true
            )
        }

        val resolvedFileName = config.downloadedFileName.ifBlank {
            "atur-duit-harian-${config.downloadedTagName}.apk"
        }
        val cachedRelease = GitHubReleaseInfo(
            tagName = config.downloadedTagName,
            versionName = AppUpdateEngine.stripVersionPrefix(config.downloadedTagName),
            title = "Rilis ${config.downloadedTagName}",
            changelog = "Berkas pembaruan sudah tersimpan di perangkat dan siap dipasang.",
            htmlUrl = AppUpdateEngine.DEFAULT_RELEASES_PAGE_URL,
            apkDownloadUrl = "cached://ready",
            apkFileName = resolvedFileName,
            apkSizeBytes = config.downloadedSizeBytes.takeIf { it > 0L },
            apkSha256 = config.downloadedSha256.takeIf { it.isNotBlank() },
            selectedApkVariant = AppUpdateEngine.inferApkVariant(resolvedFileName)
        )
        val isDismissed = config.dismissedVersionTag.equals(config.downloadedTagName, ignoreCase = true)

        return StartupRestoredUpdateState(
            config = config,
            status = AppUpdateStatus.UpdateAvailable(
                currentVersion = currentVersion,
                release = cachedRelease,
                isDismissed = isDismissed,
                checkedAtMillis = config.lastCheckedMillis
            ),
            downloadState = AppUpdateDownloadState.ReadyToInstall(
                tagName = config.downloadedTagName,
                fileName = resolvedFileName,
                filePath = config.downloadedFilePath,
                sha256Hex = config.downloadedSha256,
                isSha256Verified = config.isSha256Verified
            )
        )
    }

    fun hasMatchingReadyApk(
        config: AppUpdateConfig,
        currentDownloadState: AppUpdateDownloadState,
        targetTagName: String,
        targetFileName: String? = null,
        fileValidator: (path: String, expectedSizeBytes: Long) -> Boolean
    ): AppUpdateDownloadState.ReadyToInstall? {
        val cleanTargetFile = targetFileName?.trim()?.takeIf { it.isNotEmpty() }
        val expectedFromConfig = if (config.downloadedTagName.equals(targetTagName, ignoreCase = true)) {
            config.downloadedSizeBytes
        } else {
            0L
        }

        if (currentDownloadState is AppUpdateDownloadState.ReadyToInstall &&
            currentDownloadState.tagName.equals(targetTagName, ignoreCase = true) &&
            (cleanTargetFile == null || currentDownloadState.fileName.equals(cleanTargetFile, ignoreCase = true)) &&
            fileValidator(currentDownloadState.filePath, expectedFromConfig)
        ) {
            return currentDownloadState
        }

        if (config.downloadedTagName.equals(targetTagName, ignoreCase = true) &&
            config.downloadedFilePath.isNotBlank() &&
            (cleanTargetFile == null || config.downloadedFileName.equals(cleanTargetFile, ignoreCase = true)) &&
            fileValidator(config.downloadedFilePath, config.downloadedSizeBytes)
        ) {
            return AppUpdateDownloadState.ReadyToInstall(
                tagName = config.downloadedTagName,
                fileName = config.downloadedFileName.ifBlank {
                    "atur-duit-harian-${config.downloadedTagName}.apk"
                },
                filePath = config.downloadedFilePath,
                sha256Hex = config.downloadedSha256,
                isSha256Verified = config.isSha256Verified
            )
        }

        return null
    }
}

object AppUpdateIntegrityVerifier {

    fun computeFileSha256Hex(filePath: String): String? {
        val file = File(filePath)
        if (!file.isFile || file.length() <= 0L) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { b -> "%02x".format(b) }
        }.getOrNull()
    }
}

interface AppUpdateChecker {
    suspend fun fetchLatestRelease(
        repoSlug: String = AppUpdateEngine.DEFAULT_REPO_SLUG,
        preferDebugApk: Boolean = false
    ): Result<GitHubReleaseInfo>
}

class GitHubAppUpdateChecker(
    private val defaultPreferDebugProvider: () -> Boolean = { false }
) : AppUpdateChecker {

    override suspend fun fetchLatestRelease(
        repoSlug: String,
        preferDebugApk: Boolean
    ): Result<GitHubReleaseInfo> =
        withContext(Dispatchers.IO) {
            val cleanSlug = AppUpdateEngine.normalizeRepoSlug(repoSlug)
                ?: AppUpdateEngine.DEFAULT_REPO_SLUG
            val useDebugVariant = preferDebugApk || defaultPreferDebugProvider()

            try {
                // 1. Cek rilis stabil terbaru (/releases/latest)
                val latestResp = executeGitHubGet("https://api.github.com/repos/$cleanSlug/releases/latest")
                when (latestResp.code) {
                    in 200..299 -> {
                        val parsed = AppUpdateEngine.parseGitHubReleaseJson(
                            jsonString = latestResp.body,
                            preferDebugVariant = useDebugVariant
                        )
                        if (parsed != null) {
                            return@withContext Result.success(enrichReleaseWithSha256(parsed))
                        }
                    }
                    403, 429 -> {
                        return@withContext Result.failure(
                            IllegalStateException("Batas akses API GitHub tercapai. Coba beberapa saat lagi.")
                        )
                    }
                    404 -> {
                        // 2. Fallback ke daftar /releases (untuk mendeteksi pre-release / beta non-draft)
                        val listResp = executeGitHubGet("https://api.github.com/repos/$cleanSlug/releases?per_page=10")
                        when (listResp.code) {
                            in 200..299 -> {
                                val fallbackRelease = AppUpdateEngine.parseGitHubReleaseListJson(
                                    jsonString = listResp.body,
                                    preferDebugVariant = useDebugVariant
                                )
                                return@withContext if (fallbackRelease != null) {
                                    Result.success(enrichReleaseWithSha256(fallbackRelease))
                                } else {
                                    Result.failure(
                                        IllegalStateException(
                                            "Repositori $cleanSlug terhubung, tetapi belum ada GitHub Release yang dipublikasikan."
                                        )
                                    )
                                }
                            }
                            404 -> {
                                return@withContext Result.failure(
                                    IllegalStateException(
                                        "Repositori $cleanSlug tidak ditemukan atau masih bersifat privat di GitHub."
                                    )
                                )
                            }
                            403, 429 -> {
                                return@withContext Result.failure(
                                    IllegalStateException("Batas akses API GitHub tercapai. Coba beberapa saat lagi.")
                                )
                            }
                            else -> {
                                return@withContext Result.failure(
                                    IllegalStateException("Gagal memeriksa daftar rilis GitHub (kode HTTP ${listResp.code}).")
                                )
                            }
                        }
                    }
                    else -> {
                        return@withContext Result.failure(
                            IllegalStateException("Gagal memeriksa rilis GitHub (kode HTTP ${latestResp.code}).")
                        )
                    }
                }

                Result.failure(IllegalStateException("Format data rilis GitHub tidak dikenali."))
            } catch (_: IOException) {
                Result.failure(
                    IllegalStateException("Tidak dapat terhubung ke GitHub. Periksa koneksi internet Anda.")
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Result.failure(
                    IllegalStateException(e.message ?: "Terjadi kesalahan saat memeriksa pembaruan.")
                )
            }
        }

    private data class HttpResponse(val code: Int, val body: String)

    private fun enrichReleaseWithSha256(release: GitHubReleaseInfo): GitHubReleaseInfo {
        val needAssetHashes = release.apkSha256.isNullOrBlank() ||
            release.apkAssets.any { it.sha256.isNullOrBlank() }
        if (!needAssetHashes) return release
        val checksumUrl = release.checksumAssetUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: return release
        val sumsText = runCatching { executePlainGetWithRedirects(checksumUrl) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: return release

        val enrichedAssets = release.apkAssets.map { asset ->
            if (!asset.sha256.isNullOrBlank()) {
                asset
            } else {
                val hash = AppUpdateEngine.parseSha256SumsText(sumsText, asset.fileName)
                if (hash != null) asset.copy(sha256 = hash) else asset
            }
        }
        val selectedHash = release.apkSha256?.takeIf { it.isNotBlank() }
            ?: AppUpdateEngine.parseSha256SumsText(sumsText, release.apkFileName)
            ?: enrichedAssets.firstOrNull {
                it.fileName.equals(release.apkFileName, ignoreCase = true)
            }?.sha256

        return release.copy(
            apkSha256 = selectedHash,
            apkAssets = enrichedAssets
        )
    }

    private fun executePlainGetWithRedirects(initialUrl: String): String {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "text/plain, */*")
                setRequestProperty("User-Agent", "AturDuitHarian-Android")
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect location missing")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                redirects++
                continue
            }
            return try {
                if (code in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    ""
                }
            } finally {
                conn.disconnect()
            }
        }
        return ""
    }

    private fun executeGitHubGet(urlString: String): HttpResponse {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "AturDuitHarian-Android")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()
            HttpResponse(code = code, body = body)
        } finally {
            conn?.disconnect()
        }
    }
}

interface AppUpdateDownloader {
    suspend fun downloadApk(
        downloadUrl: String,
        fileName: String,
        expectedSizeBytes: Long?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ): Result<String>
}

class NoOpAppUpdateDownloader : AppUpdateDownloader {
    override suspend fun downloadApk(
        downloadUrl: String,
        fileName: String,
        expectedSizeBytes: Long?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ): Result<String> = Result.failure(
        IllegalStateException("Pengunduh APK belum tersedia di lingkungan pengujian ini.")
    )
}

class AndroidAppUpdateDownloader(
    private val context: Context
) : AppUpdateDownloader {

    override suspend fun downloadApk(
        downloadUrl: String,
        fileName: String,
        expectedSizeBytes: Long?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = downloadUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(
                IllegalStateException("Tautan unduhan APK tidak valid.")
            )
        }

        // Simpan di filesDir agar tidak dibersihkan sistem saat aplikasi ditutup dan dibuka ulang
        val updatesDir = File(context.filesDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { old ->
            if (old.isFile) old.delete()
        }
        File(context.cacheDir, "updates").listFiles()?.forEach { legacy ->
            if (legacy.isFile) legacy.delete()
        }

        val safeName = sanitizeApkFileName(fileName)
        val finalFile = File(updatesDir, safeName)
        val partFile = File(updatesDir, "$safeName.part")

        var conn: HttpURLConnection? = null
        try {
            conn = openWithRedirects(cleanUrl)
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("Gagal mengunduh APK dari GitHub (kode HTTP $code).")
                )
            }

            val headerLen = conn.contentLengthLong.takeIf { it > 0L }
            val totalBytes = headerLen ?: expectedSizeBytes?.takeIf { it > 0L }
            onProgress(0L, totalBytes)

            var downloaded = 0L
            var lastEmitMs = 0L
            val buffer = ByteArray(16 * 1024)

            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastEmitMs >= 65L) {
                            lastEmitMs = nowMs
                            onProgress(downloaded, totalBytes)
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded <= 0L || !partFile.exists()) {
                partFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("File APK yang diunduh kosong atau rusak.")
                )
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            onProgress(downloaded, totalBytes ?: downloaded)
            Result.success(finalFile.absolutePath)
        } catch (ce: CancellationException) {
            partFile.delete()
            throw ce
        } catch (_: IOException) {
            partFile.delete()
            Result.failure(
                IllegalStateException("Koneksi terputus saat mengunduh APK. Silakan coba lagi.")
            )
        } catch (e: Exception) {
            partFile.delete()
            Result.failure(
                IllegalStateException(e.message ?: "Gagal mengunduh berkas pembaruan.")
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun openWithRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("User-Agent", "AturDuitHarian-Android")
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect location missing")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                redirects++
                continue
            }
            return conn
        }
        throw IOException("Terlalu banyak pengalihan saat mengunduh APK.")
    }

    private fun sanitizeApkFileName(raw: String): String {
        val trimmed = raw.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
        val base = trimmed.ifBlank { "duitku-update.apk" }
        return if (base.endsWith(".apk", ignoreCase = true)) base else "$base.apk"
    }
}
