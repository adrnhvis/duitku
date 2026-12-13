package com.example.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

sealed interface AppUpdateArchiveCheckResult {
    data object Compatible : AppUpdateArchiveCheckResult

    data class SignatureMismatch(
        val installedVersionName: String,
        val installedVersionCode: Long,
        val apkVersionName: String,
        val apkVersionCode: Long
    ) : AppUpdateArchiveCheckResult

    data class VersionNotNewer(
        val installedVersionName: String,
        val installedVersionCode: Long,
        val apkVersionName: String,
        val apkVersionCode: Long
    ) : AppUpdateArchiveCheckResult

    data class InvalidArchive(val reason: String) : AppUpdateArchiveCheckResult
}

sealed interface AppUpdateInstallEvent {
    data object UserActionPrompted : AppUpdateInstallEvent
    data object Succeeded : AppUpdateInstallEvent
    data class Conflict(val message: String) : AppUpdateInstallEvent
    data object Aborted : AppUpdateInstallEvent
    data class Failed(val message: String) : AppUpdateInstallEvent
}

object AppUpdateInstallBus {
    private val _events = MutableSharedFlow<AppUpdateInstallEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppUpdateInstallEvent> = _events.asSharedFlow()

    fun publish(event: AppUpdateInstallEvent) {
        _events.tryEmit(event)
    }
}

class AppUpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)
        val statusMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_INTENT,
                    Intent::class.java
                )
                if (confirmIntent != null) {
                    runCatching {
                        confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(confirmIntent)
                        AppUpdateInstallBus.publish(AppUpdateInstallEvent.UserActionPrompted)
                    }.onFailure {
                        AppUpdateInstallBus.publish(
                            AppUpdateInstallEvent.Failed("Gagal membuka dialog konfirmasi pemasangan sistem.")
                        )
                    }
                } else {
                    AppUpdateInstallBus.publish(
                        AppUpdateInstallEvent.Failed("Dialog konfirmasi pemasangan tidak tersedia.")
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                AppUpdateInstallBus.publish(AppUpdateInstallEvent.Succeeded)
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                AppUpdateInstallBus.publish(
                    AppUpdateInstallEvent.Conflict(
                        AppUpdateInstaller.formatInstallConflictMessage(statusMsg)
                    )
                )
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AppUpdateInstallBus.publish(AppUpdateInstallEvent.Aborted)
            }

            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                AppUpdateInstallBus.publish(
                    AppUpdateInstallEvent.Failed("Penyimpanan perangkat tidak mencukupi untuk memasang pembaruan.")
                )
            }

            PackageInstaller.STATUS_FAILURE_INVALID -> {
                AppUpdateInstallBus.publish(
                    AppUpdateInstallEvent.Failed("File APK tidak valid atau rusak.")
                )
            }

            else -> {
                AppUpdateInstallBus.publish(
                    AppUpdateInstallEvent.Failed(
                        statusMsg.ifBlank { "Pemasangan pembaruan gagal (kode status $status)." }
                    )
                )
            }
        }
    }
}

object AppUpdateInstaller {

    private const val SESSION_REQUEST_CODE = 44021

    fun canRequestPackageInstalls(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun openUnknownSourcesSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                "package:${context.packageName}".toUri()
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            true
        }.getOrDefault(false)
    }

    fun formatInstallConflictMessage(rawStatusMessage: String?): String {
        val raw = rawStatusMessage.orEmpty().trim()
        return when {
            raw.contains("UPDATE_INCOMPATIBLE", ignoreCase = true) ||
                raw.contains("signatures do not match", ignoreCase = true) -> {
                "Tanda tangan digital APK rilis berbeda dengan aplikasi yang terpasang di perangkat. Android menolak menimpa aplikasi jika sertifikat penandatanganannya tidak sama."
            }
            raw.contains("VERSION_DOWNGRADE", ignoreCase = true) -> {
                "Versi atau nomor build APK yang dipasang lebih rendah daripada aplikasi yang sudah terpasang."
            }
            raw.isNotEmpty() -> {
                "Pemasangan pembaruan tidak cocok dengan aplikasi yang sudah terpasang ($raw)."
            }
            else -> {
                "Paket APK bentrok atau tanda tangan digitalnya berbeda dengan aplikasi yang terpasang."
            }
        }
    }

    fun isInstalledAppDebugSigned(context: Context): Boolean {
        val isDebuggableFlag = runCatching {
            (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        }.getOrDefault(false)
        if (isDebuggableFlag || BuildConfig.DEBUG) return true

        val installedInfo = readInstalledPackageInfo(context.packageManager, context.packageName)
            ?: return false
        return hasAndroidDebugCertificate(installedInfo)
    }

    private fun hasAndroidDebugCertificate(info: PackageInfo): Boolean {
        val rawSignatures = extractRawSignatures(info)
        if (rawSignatures.isEmpty()) return false
        return runCatching {
            val certFactory = CertificateFactory.getInstance("X.509")
            rawSignatures.any { sig ->
                val cert = ByteArrayInputStream(sig.toByteArray()).use { stream ->
                    certFactory.generateCertificate(stream) as? X509Certificate
                } ?: return@any false
                val subject = cert.subjectX500Principal?.name.orEmpty()
                val issuer = cert.issuerX500Principal?.name.orEmpty()
                subject.contains("Android Debug", ignoreCase = true) ||
                    issuer.contains("Android Debug", ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    fun inspectApkCompatibility(
        context: Context,
        filePath: String
    ): AppUpdateArchiveCheckResult {
        val apkFile = File(filePath)
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            return AppUpdateArchiveCheckResult.InvalidArchive(
                "Berkas APK tidak ditemukan atau kosong."
            )
        }

        val pm = context.packageManager
        val archiveInfo = readArchivePackageInfo(pm, apkFile.absolutePath)
            ?: return AppUpdateArchiveCheckResult.InvalidArchive(
                "Berkas APK rusak atau tidak dapat dibaca oleh sistem."
            )

        if (!archiveInfo.packageName.equals(context.packageName, ignoreCase = false)) {
            return AppUpdateArchiveCheckResult.InvalidArchive(
                "ID paket APK (${archiveInfo.packageName}) tidak cocok dengan aplikasi ini."
            )
        }

        val installedInfo = readInstalledPackageInfo(pm, context.packageName)
            ?: return AppUpdateArchiveCheckResult.Compatible

        val installedVersionCode = PackageInfoCompat.getLongVersionCode(installedInfo)
        val installedVersionName = installedInfo.versionName.orEmpty().ifBlank { "?" }
        val apkVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo)
        val apkVersionName = archiveInfo.versionName.orEmpty().ifBlank { "?" }

        val installedCerts = extractCertSha256Set(installedInfo)
        val archiveCerts = extractCertSha256Set(archiveInfo)
        if (installedCerts.isNotEmpty() &&
            archiveCerts.isNotEmpty() &&
            (installedCerts intersect archiveCerts).isEmpty()
        ) {
            return AppUpdateArchiveCheckResult.SignatureMismatch(
                installedVersionName = installedVersionName,
                installedVersionCode = installedVersionCode,
                apkVersionName = apkVersionName,
                apkVersionCode = apkVersionCode
            )
        }

        if (apkVersionCode < installedVersionCode ||
            (apkVersionCode == installedVersionCode && apkVersionName == installedVersionName)
        ) {
            return AppUpdateArchiveCheckResult.VersionNotNewer(
                installedVersionName = installedVersionName,
                installedVersionCode = installedVersionCode,
                apkVersionName = apkVersionName,
                apkVersionCode = apkVersionCode
            )
        }

        return AppUpdateArchiveCheckResult.Compatible
    }

    suspend fun startPackageInstallerSession(
        context: Context,
        filePath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val apkFile = File(filePath)
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            return@withContext Result.failure(
                IllegalStateException("File APK pembaruan tidak ditemukan. Silakan unduh ulang.")
            )
        }

        var session: PackageInstaller.Session? = null
        try {
            val packageInstaller = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL
            ).apply {
                setAppPackageName(context.packageName)
                setSize(apkFile.length())
            }
            val sessionId = packageInstaller.createSession(params)
            session = packageInstaller.openSession(sessionId)

            session.openWrite("atur_duit_update.apk", 0L, apkFile.length()).use { out ->
                FileInputStream(apkFile).use { input ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                    }
                    session.fsync(out)
                }
            }

            val callbackIntent = Intent(context, AppUpdateInstallReceiver::class.java)
            val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                SESSION_REQUEST_CODE,
                callbackIntent,
                pendingFlags
            )
            session.commit(pendingIntent.intentSender)
            Result.success(Unit)
        } catch (e: Exception) {
            runCatching { session?.abandon() }
            Result.failure(e)
        } finally {
            runCatching { session?.close() }
        }
    }

    fun launchFallbackActionViewInstaller(
        context: Context,
        filePath: String
    ): Result<Unit> {
        return runCatching {
            val apkFile = File(filePath)
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
        }
    }

    private fun readArchivePackageInfo(pm: PackageManager, apkPath: String): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val primary = pm.getPackageArchiveInfo(
                apkPath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
            if (primary != null && extractCertSha256Set(primary).isNotEmpty()) {
                primary
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(
                    apkPath,
                    PackageManager.PackageInfoFlags.of(
                        (PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES).toLong()
                    )
                ) ?: primary
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            val primary = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
            if (primary != null && extractCertSha256Set(primary).isNotEmpty()) {
                primary
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(
                    apkPath,
                    PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
                ) ?: primary
            }
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
        }
    }

    private fun readInstalledPackageInfo(pm: PackageManager, packageName: String): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()
    }

    private fun extractRawSignatures(info: PackageInfo): Array<android.content.pm.Signature> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            val modern = signingInfo?.apkContentsSigners
                ?: signingInfo?.signingCertificateHistory
            if (!modern.isNullOrEmpty()) {
                modern
            } else {
                @Suppress("DEPRECATION")
                info.signatures
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: emptyArray()
    }

    private fun extractCertSha256Set(info: PackageInfo): Set<String> {
        val rawSignatures = extractRawSignatures(info)
        if (rawSignatures.isEmpty()) return emptySet()

        val digest = MessageDigest.getInstance("SHA-256")
        return rawSignatures.map { sig ->
            digest.digest(sig.toByteArray()).joinToString("") { b -> "%02x".format(b) }
        }.toSet()
    }
}
