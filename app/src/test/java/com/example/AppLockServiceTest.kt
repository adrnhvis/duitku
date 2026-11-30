package com.example

import com.example.security.AndroidBiometricPlatformAdapter
import com.example.security.AppLockService
import com.example.security.AppLockStorage
import com.example.security.AutoLockTimeout
import com.example.security.BiometricPlatformAdapter
import com.example.security.PinVerifyOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeAppLockStorage : AppLockStorage {
    private var enabled = false
    private var pinHash: String? = null
    private var pinSalt: String? = null
    private var bioCredId: String? = null
    private var autoLockMinutes = AutoLockTimeout.ALWAYS.minutes
    private var failedAttempts = 0
    private var lockoutUntil = 0L

    override fun isEnabled(): Boolean = enabled
    override fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
    }

    override fun getPinHash(): String? = pinHash
    override fun getPinSalt(): String? = pinSalt
    override fun setPinCredentials(hash: String, salt: String) {
        pinHash = hash
        pinSalt = salt
    }

    override fun clearPinCredentials() {
        pinHash = null
        pinSalt = null
        bioCredId = null
        failedAttempts = 0
        lockoutUntil = 0L
        enabled = false
    }

    override fun getBiometricCredentialId(): String? = bioCredId
    override fun setBiometricCredentialId(credentialId: String?) {
        bioCredId = credentialId
    }

    override fun getAutoLockMinutes(): Int = autoLockMinutes
    override fun setAutoLockMinutes(minutes: Int) {
        autoLockMinutes = minutes
    }

    override fun getFailedAttempts(): Int = failedAttempts
    override fun setFailedAttempts(count: Int) {
        failedAttempts = count
    }

    override fun getLockoutUntilMillis(): Long = lockoutUntil
    override fun setLockoutUntilMillis(untilMillis: Long) {
        lockoutUntil = untilMillis
    }
}

private class FakeBiometricAdapter(
    var supported: Boolean = true,
    var shouldSucceed: Boolean = true,
    var errorMessage: String = AndroidBiometricPlatformAdapter.MSG_BIOMETRIC_UNAVAILABLE
) : BiometricPlatformAdapter {
    override fun isBiometricSupported(): Boolean = supported

    override fun authenticate(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onUnavailableOrError: (String) -> Unit
    ) {
        if (!supported || !shouldSucceed) {
            onUnavailableOrError(errorMessage)
        } else {
            onSuccess()
        }
    }
}

class AppLockServiceTest {

    @Test
    fun `isValidPinFormat accepts 4 to 6 digits and rejects invalid inputs`() {
        val service = AppLockService(FakeAppLockStorage(), FakeBiometricAdapter())
        assertTrue(service.isValidPinFormat("1234"))
        assertTrue(service.isValidPinFormat("12345"))
        assertTrue(service.isValidPinFormat("123456"))
        assertFalse(service.isValidPinFormat("123"))
        assertFalse(service.isValidPinFormat("1234567"))
        assertFalse(service.isValidPinFormat("12ab"))
        assertFalse(service.isValidPinFormat(""))
    }

    @Test
    fun `enableWithPin stores salted SHA-256 hash instead of plaintext and verifies pin`() {
        val storage = FakeAppLockStorage()
        val service = AppLockService(storage, FakeBiometricAdapter())

        assertTrue(service.enableWithPin("2580"))
        assertTrue(storage.isEnabled())
        assertNotNull(storage.getPinSalt())
        assertNotNull(storage.getPinHash())
        assertNotEquals("2580", storage.getPinHash())
        assertFalse(storage.getPinHash()!!.contains("2580"))
        assertEquals(64, storage.getPinHash()!!.length) // SHA-256 hex length

        val initial = service.loadInitialState()
        assertTrue(initial.isEnabled)
        assertTrue(initial.isLocked)

        assertEquals(PinVerifyOutcome.Success, service.verifyPin("2580"))
    }

    @Test
    fun `5 wrong pin attempts trigger 30 second lockout and reset after cooldown`() {
        val storage = FakeAppLockStorage()
        var nowMillis = 1_000_000L
        val service = AppLockService(
            storage = storage,
            biometric = FakeBiometricAdapter(),
            timeProvider = { nowMillis }
        )
        assertTrue(service.enableWithPin("1357"))

        // Attempts 1..4
        for (i in 1..4) {
            val outcome = service.verifyPin("0000")
            assertEquals(PinVerifyOutcome.WrongPin(5 - i), outcome)
        }

        // 5th wrong attempt triggers 30s lockout
        val fifth = service.verifyPin("0000")
        assertEquals(PinVerifyOutcome.LockedOut(30), fifth)
        assertEquals(30, service.remainingLockoutSeconds(nowMillis))

        // Even the correct PIN is rejected while locked out
        nowMillis += 10_000L
        val duringCooldown = service.verifyPin("1357")
        assertEquals(PinVerifyOutcome.LockedOut(20), duringCooldown)

        // After 30 seconds pass, correct PIN succeeds
        nowMillis += 20_000L
        assertEquals(0, service.remainingLockoutSeconds(nowMillis))
        assertEquals(PinVerifyOutcome.Success, service.verifyPin("1357"))
        assertEquals(0, storage.getFailedAttempts())
    }

    @Test
    fun `changePin and disableWithPin require valid current pin`() {
        val storage = FakeAppLockStorage()
        val service = AppLockService(storage, FakeBiometricAdapter())
        service.enableWithPin("1234")
        val oldHash = storage.getPinHash()

        val wrongChange = service.changePin("9999", "5678")
        assertTrue(wrongChange is PinVerifyOutcome.WrongPin)
        assertEquals(oldHash, storage.getPinHash())

        assertEquals(PinVerifyOutcome.Success, service.changePin("1234", "5678"))
        assertNotEquals(oldHash, storage.getPinHash())
        assertTrue(service.verifyPin("1234") is PinVerifyOutcome.WrongPin)
        assertEquals(PinVerifyOutcome.Success, service.verifyPin("5678"))

        assertTrue(service.disableWithPin("1234") is PinVerifyOutcome.WrongPin)
        assertTrue(storage.isEnabled())

        assertEquals(PinVerifyOutcome.Success, service.disableWithPin("5678"))
        assertFalse(storage.isEnabled())
        assertNull(storage.getPinHash())
        assertNull(storage.getPinSalt())
    }

    @Test
    fun `biometric unavailable returns clear message and keeps PIN working`() {
        val storage = FakeAppLockStorage()
        val bio = FakeBiometricAdapter(supported = false)
        val service = AppLockService(storage, bio)
        service.enableWithPin("4321")

        var errorMsg: String? = null
        var registeredId: String? = null
        service.registerBiometric(
            onRegistered = { registeredId = it },
            onUnavailableOrFailed = { errorMsg = it }
        )

        assertNull(registeredId)
        assertEquals(AndroidBiometricPlatformAdapter.MSG_BIOMETRIC_UNAVAILABLE, errorMsg)
        assertFalse(service.loadInitialState().canUseBiometricUnlock)

        // PIN still works
        assertEquals(PinVerifyOutcome.Success, service.verifyPin("4321"))

        // If biometric becomes supported and registered, unlockWithBiometric works
        bio.supported = true
        bio.shouldSucceed = true
        service.registerBiometric(
            onRegistered = { registeredId = it },
            onUnavailableOrFailed = { errorMsg = it }
        )
        assertNotNull(registeredId)
        assertTrue(service.loadInitialState().canUseBiometricUnlock)

        var unlocked = false
        service.unlockWithBiometric(
            onUnlocked = { unlocked = true },
            onUnavailableOrFailed = { errorMsg = it }
        )
        assertTrue(unlocked)
    }

    @Test
    fun `shouldLockAfterElapsed respects ALWAYS and minute timeouts`() {
        val storage = FakeAppLockStorage()
        val service = AppLockService(storage, FakeBiometricAdapter())
        assertFalse(service.shouldLockAfterElapsed(120_000L, AutoLockTimeout.ALWAYS))

        service.enableWithPin("1111")
        assertTrue(service.shouldLockAfterElapsed(0L, AutoLockTimeout.ALWAYS))
        assertFalse(service.shouldLockAfterElapsed(59_000L, AutoLockTimeout.ONE_MINUTE))
        assertTrue(service.shouldLockAfterElapsed(60_000L, AutoLockTimeout.ONE_MINUTE))
        assertFalse(service.shouldLockAfterElapsed(4 * 60_000L, AutoLockTimeout.FIVE_MINUTES))
        assertTrue(service.shouldLockAfterElapsed(5 * 60_000L, AutoLockTimeout.FIVE_MINUTES))
        assertFalse(service.shouldLockAfterElapsed(14 * 60_000L, AutoLockTimeout.FIFTEEN_MINUTES))
        assertTrue(service.shouldLockAfterElapsed(15 * 60_000L, AutoLockTimeout.FIFTEEN_MINUTES))
    }
}
