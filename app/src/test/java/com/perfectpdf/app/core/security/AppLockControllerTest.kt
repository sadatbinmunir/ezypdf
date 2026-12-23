package com.perfectpdf.app.core.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockControllerTest {

    @Test
    fun `never locks when app lock is disabled`() {
        val controller = AppLockController(clock = { 10_000L })
        assertFalse(controller.shouldLockOnResume(appLockEnabled = false, timeoutMs = 0L))
    }

    @Test
    fun `enforces immediate and delayed lock timeouts accurately`() {
        var now = 1_000_000L
        val controller = AppLockController(clock = { now })

        // Cold start locks when enabled
        assertTrue(controller.shouldLockOnResume(appLockEnabled = true, timeoutMs = 60_000L))

        controller.onUnlocked()
        controller.onAppBackgrounded()

        // 30s elapsed with 1-minute timeout -> stay unlocked
        now += 30_000L
        assertFalse(controller.shouldLockOnResume(appLockEnabled = true, timeoutMs = 60_000L))

        // 60s elapsed -> lock
        now += 30_000L
        assertTrue(controller.shouldLockOnResume(appLockEnabled = true, timeoutMs = 60_000L))

        // Immediate lock (0ms)
        controller.onUnlocked()
        controller.onAppBackgrounded()
        assertTrue(controller.shouldLockOnResume(appLockEnabled = true, timeoutMs = 0L))
    }
}
