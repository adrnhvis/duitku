package com.example.update

import android.content.Context
import androidx.core.content.edit
import com.example.domain.AppUpdateEngine
import com.example.domain.GitHubReleaseInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateConfig(
    val repoSlug: String = AppUpdateEngine.DEFAULT_REPO_SLUG,
    val autoCheckEnabled: Boolean = true,
    val dismissedVersionTag: String = "",
    val lastCheckedMillis: Long = 0L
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

    data class ReadyToInstall(
        val tagName: String,
        val fileName: String,
        val filePath: String
    ) : AppUpdateDownloadState

    data class Error(
        val message: String
    ) : AppUpdateDownloadState
}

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
            lastCheckedMillis = prefs.getLong(KEY_LAST_CHECKED_MILLIS, 0L)
        )
    }

    override fun saveConfig(config: AppUpdateConfig) {
        prefs.edit {
            putString(KEY_REPO_SLUG, AppUpdateEngine.DEFAULT_REPO_SLUG)
            putBoolean(KEY_AUTO_CHECK, config.autoCheckEnabled)
            putString(KEY_DISMISSED_TAG, config.dismissedVersionTag)
            putLong(KEY_LAST_CHECKED_MILLIS, config.lastCheckedMillis)
        }
    }

    private companion object {
        const val PREFS_NAME = "atur_duit_app_update"
        const val KEY_REPO_SLUG = "repo_slug"
        const val KEY_AUTO_CHECK = "auto_check_enabled"
        const val KEY_DISMISSED_TAG = "dismissed_version_tag"
        const val KEY_LAST_CHECKED_MILLIS = "last_checked_millis"
    }
}

interface AppUpdateChecker {
    suspend fun fetchLatestRelease(repoSlug: String = AppUpdateEngine.DEFAULT_REPO_SLUG): Result<GitHubReleaseInfo>
}

class GitHubAppUpdateChecker : AppUpdateChecker {

    override suspend fun fetchLatestRelease(repoSlug: String): Result<GitHubReleaseInfo> =
        withContext(Dispatchers.IO) {
            val cleanSlug = AppUpdateEngine.normalizeRepoSlug(repoSlug)
                ?: AppUpdateEngine.DEFAULT_REPO_SLUG

            try {
                // 1. Cek rilis stabil terbaru (/releases/latest)
                val latestResp = executeGitHubGet("https://api.github.com/repos/$cleanSlug/releases/latest")
                when (latestResp.code) {
                    in 200..299 -> {
                        val parsed = AppUpdateEngine.parseGitHubReleaseJson(latestResp.body)
                        if (parsed != null) {
                            return@withContext Result.success(parsed)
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
                                val fallbackRelease = AppUpdateEngine.parseGitHubReleaseListJson(listResp.body)
                                return@withContext if (fallbackRelease != null) {
                                    Result.success(fallbackRelease)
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

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Bersihkan file APK / unduhan parsial sebelumnya agar cache tetap ringan
        updatesDir.listFiles()?.forEach { old ->
            if (old.isFile) old.delete()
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
