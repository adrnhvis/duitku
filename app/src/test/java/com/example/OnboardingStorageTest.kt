package com.example

import com.example.ui.components.InMemoryOnboardingStorage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingStorageTest {

    @Test
    fun `first launch shows onboarding until dismissed and stays hidden afterwards`() {
        val storage = InMemoryOnboardingStorage(initialSeen = false)
        assertFalse(storage.hasSeenOnboarding())

        storage.markOnboardingSeen()
        assertTrue(storage.hasSeenOnboarding())

        storage.resetOnboardingSeen()
        assertFalse(storage.hasSeenOnboarding())
    }
}
