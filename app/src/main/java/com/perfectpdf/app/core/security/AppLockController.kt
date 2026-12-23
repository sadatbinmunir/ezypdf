package com.perfectpdf.app.core.security

/**
 * Pure timeout policy evaluator for Biometric App Lock (unit-testable).
 */
class AppLockController(
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private var backgroundedAtMs: Long? = null

    fun onAppBackgrounded() {
        backgroundedAtMs = clock()
    }

    fun shouldLockOnResume(appLockEnabled: Boolean, timeoutMs: Long): Boolean {
        if (!appLockEnabled) return false
        val bgAt = backgroundedAtMs ?: return true
        val elapsed = (clock() - bgAt).coerceAtLeast(0L)
        return elapsed >= timeoutMs.coerceAtLeast(0L)
    }

    fun onUnlocked() {
        backgroundedAtMs = null
    }
}
