package com.example

import com.example.security.AppLockManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndUtilityTest {

    @Test
    fun `salted SHA-256 PIN verification accepts matching PIN and rejects wrong PIN`() {
        val salt = AppLockManager.generateSalt()
        val hash = AppLockManager.hashSecret("2580", salt)

        assertTrue(AppLockManager.verifySecret("2580", hash, salt))
        assertFalse(AppLockManager.verifySecret("2581", hash, salt))
        assertNotEquals(hash, "2580")
    }

    @Test
    fun `pattern encoding and verification works reliably`() {
        val pattern = AppLockManager.patternToSecret(listOf(0, 1, 2, 5, 8))
        assertEquals("0-1-2-5-8", pattern)
        val salt = AppLockManager.generateSalt()
        val hash = AppLockManager.hashSecret(pattern, salt)

        assertTrue(AppLockManager.verifySecret("0-1-2-5-8", hash, salt))
        assertFalse(AppLockManager.verifySecret("0-1-2-5-7", hash, salt))
    }

    @Test
    fun `format helpers output clean readable values`() {
        assertEquals("1:05", com.example.ui.components.formatDuration(65_000L))
        assertEquals("1:01:02", com.example.ui.components.formatDuration(3_662_000L))
        assertEquals("1.0 MB", com.example.ui.components.formatFileSize(1_048_576L))
    }
}
