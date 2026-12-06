package com.example.security

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Opsi waktu tunggu kunci otomatis saat aplikasi tidak aktif atau di latar belakang.
 */
enum class AutoLockTimeout(val minutes: Int, val label: String) {
    ONE_MINUTE(1, "1 menit"),
    FIVE_MINUTES(5, "5 menit"),
    FIFTEEN_MINUTES(15, "15 menit"),
    ALWAYS(0, "Selalu");

    val durationMillis: Long
        get() = minutes * 60_000L

    companion object {
        fun fromMinutes(minutes: Int): AutoLockTimeout =
            entries.find { it.minutes == minutes } ?: ALWAYS
    }
}

/**
 * State keamanan kunci aplikasi yang diamati oleh UI/ViewModel.
 * Tidak pernah diekspor bersama file cadangan JSON/CSV.
 */
data class AppLockState(
    val isEnabled: Boolean = false,
    val isLocked: Boolean = false,
    val autoLockTimeout: AutoLockTimeout = AutoLockTimeout.ALWAYS,
    val biometricCredentialId: String? = null,
    val isBiometricAvailable: Boolean = false,
    val biometricStatusMessage: String? = null,
    val failedAttempts: Int = 0,
    val lockoutUntilMillis: Long = 0L
) {
    val canUseBiometricUnlock: Boolean
        get() = isEnabled && isBiometricAvailable && !biometricCredentialId.isNullOrBlank()
}

/**
 * Abstraksi penyimpanan lokal khusus keamanan kunci aplikasi agar terpisah dari data
 * pembagian pendapatan maupun pengingat, dan mudah diuji secara unit test.
 */
interface AppLockStorage {
    fun isEnabled(): Boolean
    fun setEnabled(enabled: Boolean)
    fun getPinHash(): String?
    fun getPinSalt(): String?
    fun setPinCredentials(hash: String, salt: String)
    fun clearPinCredentials()
    fun getBiometricCredentialId(): String?
    fun setBiometricCredentialId(credentialId: String?)
    fun getAutoLockMinutes(): Int
    fun setAutoLockMinutes(minutes: Int)
    fun getFailedAttempts(): Int
    fun setFailedAttempts(count: Int)
    fun getLockoutUntilMillis(): Long
    fun setLockoutUntilMillis(untilMillis: Long)
}

/**
 * Implementasi SharedPreferences lokal untuk menyimpan hash PIN (SHA-256 + salt)
 * dan credential ID biometrik secara terpisah dari data ekspor/impor.
 */
class AndroidAppLockStorage(context: Context) : AppLockStorage {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)
    override fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    override fun getPinHash(): String? = prefs.getString(KEY_PIN_HASH, null)
    override fun getPinSalt(): String? = prefs.getString(KEY_PIN_SALT, null)

    override fun setPinCredentials(hash: String, salt: String) {
        prefs.edit()
            .putString(KEY_PIN_HASH, hash)
            .putString(KEY_PIN_SALT, salt)
            .apply()
    }

    override fun clearPinCredentials() {
        prefs.edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .remove(KEY_BIOMETRIC_CREDENTIAL_ID)
            .remove(KEY_FAILED_ATTEMPTS)
            .remove(KEY_LOCKOUT_UNTIL)
            .putBoolean(KEY_ENABLED, false)
            .apply()
    }

    override fun getBiometricCredentialId(): String? = prefs.getString(KEY_BIOMETRIC_CREDENTIAL_ID, null)
    override fun setBiometricCredentialId(credentialId: String?) {
        prefs.edit().apply {
            if (credentialId == null) remove(KEY_BIOMETRIC_CREDENTIAL_ID)
            else putString(KEY_BIOMETRIC_CREDENTIAL_ID, credentialId)
        }.apply()
    }

    override fun getAutoLockMinutes(): Int = prefs.getInt(KEY_AUTO_LOCK_MINUTES, AutoLockTimeout.ALWAYS.minutes)
    override fun setAutoLockMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_AUTO_LOCK_MINUTES, minutes).apply()
    }

    override fun getFailedAttempts(): Int = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)
    override fun setFailedAttempts(count: Int) {
        prefs.edit().putInt(KEY_FAILED_ATTEMPTS, count).apply()
    }

    override fun getLockoutUntilMillis(): Long = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
    override fun setLockoutUntilMillis(untilMillis: Long) {
        prefs.edit().putLong(KEY_LOCKOUT_UNTIL, untilMillis).apply()
    }

    companion object {
        private const val PREFS_NAME = "atur_duit_app_lock_prefs"
        private const val KEY_ENABLED = "lock_enabled"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_BIOMETRIC_CREDENTIAL_ID = "biometric_credential_id"
        private const val KEY_AUTO_LOCK_MINUTES = "auto_lock_minutes"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until_millis"
    }
}

enum class LockAuthMode {
    BIOMETRIC_FIRST,
    PIN_FALLBACK
}

/**
 * Abstraksi biometrik perangkat (padanan platform authenticator pada Android).
 */
interface BiometricPlatformAdapter {
    fun isBiometricSupported(): Boolean
    fun bindActivityContext(activityContext: Context?) {}
    fun cancelAuthentication() {}
    fun authenticate(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onCancelled: () -> Unit = {},
        onUnavailableOrError: (String) -> Unit
    )
}

/**
 * Implementasi native Android BiometricPrompt (API 28+).
 * Jika perangkat tidak mendukung atau belum mendaftarkan sidik jari/kunci layar,
 * mengembalikan pesan aman tanpa crash agar pengguna tetap bisa memakai PIN.
 */
class AndroidBiometricPlatformAdapter(
    private val context: Context
) : BiometricPlatformAdapter {

    private var activeActivityContext: Context? = null
    private var activeCancellationSignal: CancellationSignal? = null

    override fun bindActivityContext(activityContext: Context?) {
        if (activityContext == null) {
            cancelAuthentication()
        }
        activeActivityContext = activityContext
    }

    override fun cancelAuthentication() {
        runCatching { activeCancellationSignal?.cancel() }
        activeCancellationSignal = null
    }

    override fun isBiometricSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val bm = context.getSystemService(BiometricManager::class.java) ?: return false
                @Suppress("DEPRECATION")
                bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
            } else {
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
            }
        } catch (_: Exception) {
            false
        }
    }

    override fun authenticate(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onCancelled: () -> Unit,
        onUnavailableOrError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !isBiometricSupported()) {
            onUnavailableOrError(MSG_BIOMETRIC_UNAVAILABLE)
            return
        }

        val hostContext = activeActivityContext ?: run {
            onUnavailableOrError(MSG_BIOMETRIC_UNAVAILABLE)
            return
        }

        try {
            cancelAuthentication()
            val executor = ContextCompat.getMainExecutor(hostContext)
            val cancellationSignal = CancellationSignal()
            activeCancellationSignal = cancellationSignal
            val delivered = AtomicBoolean(false)

            val prompt = BiometricPrompt.Builder(hostContext)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton("Gunakan PIN", executor) { _, _ ->
                    if (delivered.compareAndSet(false, true)) {
                        activeCancellationSignal = null
                        onCancelled()
                    }
                }
                .build()

            prompt.authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        if (delivered.compareAndSet(false, true)) {
                            activeCancellationSignal = null
                            onSuccess()
                        }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        if (!delivered.compareAndSet(false, true)) return
                        activeCancellationSignal = null
                        when (errorCode) {
                            BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED,
                            BiometricPrompt.BIOMETRIC_ERROR_CANCELED,
                            13 -> onCancelled()
                            BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS,
                            BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT,
                            BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
                                onUnavailableOrError(MSG_BIOMETRIC_UNAVAILABLE)
                            BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT,
                            BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT_PERMANENT ->
                                onUnavailableOrError("Sidik jari terkunci sementara oleh perangkat, gunakan PIN")
                            else -> onUnavailableOrError(errString?.toString() ?: MSG_BIOMETRIC_UNAVAILABLE)
                        }
                    }
                }
            )
        } catch (_: Exception) {
            activeCancellationSignal = null
            onUnavailableOrError(MSG_BIOMETRIC_UNAVAILABLE)
        }
    }

    companion object {
        const val MSG_BIOMETRIC_UNAVAILABLE = "Sidik jari tidak tersedia di lingkungan ini, gunakan PIN"
    }
}

sealed interface PinVerifyOutcome {
    data object Success : PinVerifyOutcome
    data class WrongPin(val remainingAttempts: Int) : PinVerifyOutcome
    data class LockedOut(val remainingSeconds: Int) : PinVerifyOutcome
}

/**
 * Layanan utama Kunci Aplikasi (PIN SHA-256 + salt, biometrik, kunci otomatis, jeda salah 5x).
 * Catatan: Kunci ini mencegah orang meminjam HP membuka aplikasi, bukan enkripsi data.
 */
class AppLockService(
    private val storage: AppLockStorage,
    private val biometric: BiometricPlatformAdapter,
    private val timeProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val random = SecureRandom()

    fun bindActivityContext(activityContext: Context?) {
        biometric.bindActivityContext(activityContext)
    }

    /**
     * Memuat state awal kunci aplikasi saat aplikasi dibuka.
     * Jika kunci aktif, aplikasi langsung dimulai dalam kondisi terkunci.
     */
    fun loadInitialState(): AppLockState {
        val enabled = storage.isEnabled() && !storage.getPinHash().isNullOrBlank()
        val bioAvailable = biometric.isBiometricSupported()
        val credId = storage.getBiometricCredentialId()
        return AppLockState(
            isEnabled = enabled,
            isLocked = enabled,
            autoLockTimeout = AutoLockTimeout.fromMinutes(storage.getAutoLockMinutes()),
            biometricCredentialId = credId,
            isBiometricAvailable = bioAvailable,
            biometricStatusMessage = if (!bioAvailable && credId != null) {
                AndroidBiometricPlatformAdapter.MSG_BIOMETRIC_UNAVAILABLE
            } else {
                null
            },
            failedAttempts = storage.getFailedAttempts(),
            lockoutUntilMillis = storage.getLockoutUntilMillis()
        )
    }

    /**
     * Memvalidasi format PIN (wajib 4 hingga 6 digit angka).
     */
    fun isValidPinFormat(pin: String): Boolean {
        return pin.length in 4..6 && pin.all { it.isDigit() }
    }

    /**
     * Mengaktifkan kunci aplikasi dengan membuat salt acak dan menyimpan hash SHA-256(salt + ":" + pin).
     * PIN asli tidak pernah disimpan.
     */
    fun enableWithPin(pin: String): Boolean {
        if (!isValidPinFormat(pin)) return false
        val salt = generateSalt()
        val hash = hashPin(pin, salt)
        storage.setPinCredentials(hash, salt)
        storage.setEnabled(true)
        storage.setFailedAttempts(0)
        storage.setLockoutUntilMillis(0L)
        return true
    }

    /**
     * Mengganti PIN lama dengan PIN baru setelah memverifikasi PIN lama terlebih dahulu.
     */
    fun changePin(oldPin: String, newPin: String): PinVerifyOutcome {
        val verify = verifyPin(oldPin)
        if (verify !is PinVerifyOutcome.Success) return verify
        if (!isValidPinFormat(newPin)) return PinVerifyOutcome.WrongPin(MAX_ATTEMPTS)
        val salt = generateSalt()
        val hash = hashPin(newPin, salt)
        storage.setPinCredentials(hash, salt)
        return PinVerifyOutcome.Success
    }

    /**
     * Mematikan kunci aplikasi setelah memverifikasi PIN saat ini.
     */
    fun disableWithPin(pin: String): PinVerifyOutcome {
        val verify = verifyPin(pin)
        if (verify is PinVerifyOutcome.Success) {
            storage.clearPinCredentials()
        }
        return verify
    }

    /**
     * Memverifikasi input PIN terhadap hash SHA-256 + salt tersimpan.
     * Setelah 5 kali salah berturut-turut, mengaktifkan jeda 30 detik.
     */
    fun verifyPin(inputPin: String): PinVerifyOutcome {
        val now = timeProvider()
        val lockoutUntil = storage.getLockoutUntilMillis()
        if (lockoutUntil > now) {
            val remSec = (((lockoutUntil - now) + 999L) / 1000L).toInt().coerceAtLeast(1)
            return PinVerifyOutcome.LockedOut(remSec)
        }

        // Jika jeda 30 detik sebelumnya sudah lewat, reset penghitung salah
        var attempts = storage.getFailedAttempts()
        if (lockoutUntil in 1L..now) {
            attempts = 0
            storage.setFailedAttempts(0)
            storage.setLockoutUntilMillis(0L)
        }

        val savedHash = storage.getPinHash() ?: return PinVerifyOutcome.WrongPin(MAX_ATTEMPTS)
        val savedSalt = storage.getPinSalt() ?: return PinVerifyOutcome.WrongPin(MAX_ATTEMPTS)
        val candidateHash = hashPin(inputPin, savedSalt)

        val matched = MessageDigest.isEqual(
            savedHash.toByteArray(Charsets.UTF_8),
            candidateHash.toByteArray(Charsets.UTF_8)
        )

        return if (matched) {
            storage.setFailedAttempts(0)
            storage.setLockoutUntilMillis(0L)
            PinVerifyOutcome.Success
        } else {
            val nextAttempts = attempts + 1
            if (nextAttempts >= MAX_ATTEMPTS) {
                val until = now + LOCKOUT_DURATION_MILLIS
                storage.setFailedAttempts(nextAttempts)
                storage.setLockoutUntilMillis(until)
                PinVerifyOutcome.LockedOut(30)
            } else {
                storage.setFailedAttempts(nextAttempts)
                PinVerifyOutcome.WrongPin(MAX_ATTEMPTS - nextAttempts)
            }
        }
    }

    /**
     * Mendaftarkan kunci biometrik/sidik jari dan menyimpan credential ID secara lokal.
     */
    fun registerBiometric(
        onRegistered: (credentialId: String) -> Unit,
        onUnavailableOrFailed: (message: String) -> Unit
    ) {
        if (!biometric.isBiometricSupported()) {
            onUnavailableOrFailed(AndroidBiometricPlatformAdapter.MSG_BIOMETRIC_UNAVAILABLE)
            return
        }
        biometric.authenticate(
            title = "Daftarkan Sidik Jari",
            subtitle = "Verifikasi sidik jari atau kunci layar perangkat untuk membuka Atur Duit",
            onSuccess = {
                val credId = "bio-cred-${UUID.randomUUID()}"
                storage.setBiometricCredentialId(credId)
                onRegistered(credId)
            },
            onUnavailableOrError = { msg ->
                onUnavailableOrFailed(msg)
            }
        )
    }

    fun unregisterBiometric() {
        storage.setBiometricCredentialId(null)
    }

    fun cancelBiometricPrompt() {
        biometric.cancelAuthentication()
    }

    /**
     * Membuka kunci aplikasi menggunakan sidik jari / kunci layar jika sudah terdaftar.
     */
    fun unlockWithBiometric(
        onUnlocked: () -> Unit,
        onCancelled: () -> Unit = {},
        onUnavailableOrFailed: (String) -> Unit
    ) {
        if (storage.getBiometricCredentialId().isNullOrBlank() || !biometric.isBiometricSupported()) {
            onUnavailableOrFailed(AndroidBiometricPlatformAdapter.MSG_BIOMETRIC_UNAVAILABLE)
            return
        }
        biometric.authenticate(
            title = "Buka Kunci Atur Duit",
            subtitle = "Gunakan sidik jari untuk membuka aplikasi",
            onSuccess = {
                storage.setFailedAttempts(0)
                storage.setLockoutUntilMillis(0L)
                onUnlocked()
            },
            onCancelled = onCancelled,
            onUnavailableOrError = onUnavailableOrFailed
        )
    }

    fun setAutoLockTimeout(timeout: AutoLockTimeout) {
        storage.setAutoLockMinutes(timeout.minutes)
    }

    /**
     * Menentukan apakah aplikasi harus dikunci saat kembali dari latar belakang / setelah tidak aktif.
     */
    fun shouldLockAfterElapsed(elapsedMillis: Long, timeout: AutoLockTimeout): Boolean {
        if (!storage.isEnabled()) return false
        val safeElapsed = elapsedMillis.coerceAtLeast(0L)
        return when (timeout) {
            AutoLockTimeout.ALWAYS -> true
            else -> safeElapsed >= timeout.durationMillis
        }
    }

    fun remainingLockoutSeconds(nowMillis: Long = timeProvider()): Int {
        val until = storage.getLockoutUntilMillis()
        if (until <= nowMillis) return 0
        return (((until - nowMillis) + 999L) / 1000L).toInt().coerceAtLeast(1)
    }

    private fun generateSalt(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val MAX_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MILLIS = 30_000L
    }
}
