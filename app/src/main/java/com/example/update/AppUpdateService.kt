package com.example.update

import android.content.Context
import com.example.domain.AppUpdateEngine
import com.example.domain.GitHubReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateConfig(
    val repoSlug: String = "",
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
            repoSlug = prefs.getString(KEY_REPO_SLUG, "") ?: "",
            autoCheckEnabled = prefs.getBoolean(KEY_AUTO_CHECK, true),
            dismissedVersionTag = prefs.getString(KEY_DISMISSED_TAG, "") ?: "",
            lastCheckedMillis = prefs.getLong(KEY_LAST_CHECKED_MILLIS, 0L)
        )
    }

    override fun saveConfig(config: AppUpdateConfig) {
        prefs.edit()
            .putString(KEY_REPO_SLUG, config.repoSlug)
            .putBoolean(KEY_AUTO_CHECK, config.autoCheckEnabled)
            .putString(KEY_DISMISSED_TAG, config.dismissedVersionTag)
            .putLong(KEY_LAST_CHECKED_MILLIS, config.lastCheckedMillis)
            .apply()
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
    suspend fun fetchLatestRelease(repoSlug: String): Result<GitHubReleaseInfo>
}

class GitHubAppUpdateChecker : AppUpdateChecker {

    override suspend fun fetchLatestRelease(repoSlug: String): Result<GitHubReleaseInfo> =
        withContext(Dispatchers.IO) {
            val cleanSlug = AppUpdateEngine.normalizeRepoSlug(repoSlug)
                ?: return@withContext Result.failure(
                    IllegalArgumentException("Format repositori tidak valid. Gunakan owner/repo.")
                )

            var conn: HttpURLConnection? = null
            try {
                val url = URL("https://api.github.com/repos/$cleanSlug/releases/latest")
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

                when (code) {
                    in 200..299 -> {
                        val parsed = AppUpdateEngine.parseGitHubReleaseJson(body)
                        if (parsed != null) {
                            Result.success(parsed)
                        } else {
                            Result.failure(IllegalStateException("Format data rilis GitHub tidak dikenali."))
                        }
                    }
                    404 -> Result.failure(
                        IllegalStateException("Rilis tidak ditemukan. Pastikan repositori publik dan sudah ada GitHub Release.")
                    )
                    403, 429 -> Result.failure(
                        IllegalStateException("Batas akses API GitHub tercapai. Coba lagi beberapa saat lagi.")
                    )
                    else -> Result.failure(
                        IllegalStateException("Gagal memeriksa rilis GitHub (kode HTTP $code).")
                    )
                }
            } catch (_: IOException) {
                Result.failure(
                    IllegalStateException("Tidak dapat terhubung ke GitHub. Periksa koneksi internet Anda.")
                )
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException(e.message ?: "Terjadi kesalahan saat memeriksa pembaruan.")
                )
            } finally {
                conn?.disconnect()
            }
        }
}
