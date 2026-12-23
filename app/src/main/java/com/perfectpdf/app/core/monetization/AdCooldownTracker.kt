package com.perfectpdf.app.core.monetization

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

interface AdCooldownStore {
    val sessionCount: Flow<Int>
    val lastInterstitialMs: Flow<Long>
    suspend fun incrementSessionCount(): Int
    suspend fun setLastInterstitialMs(timestampMs: Long)
}

/**
 * Enforces ad eligibility rules purely on-device:
 * - Skip all ads for the first 3 app sessions.
 * - Enforce a 4-minute cooldown between interstitial ads.
 */
class AdCooldownTracker(
    private val store: AdCooldownStore,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    suspend fun recordSessionStart(): Int = store.incrementSessionCount()

    suspend fun canShowInterstitial(isPremium: Boolean, adsEnabled: Boolean): Boolean {
        if (!adsEnabled || isPremium) return false
        val sessions = store.sessionCount.first()
        if (sessions <= FREE_GRACE_SESSIONS) return false
        val lastShown = store.lastInterstitialMs.first()
        if (lastShown == 0L) return true
        return (clock() - lastShown) >= INTERSTITIAL_COOLDOWN_MS
    }

    suspend fun markInterstitialShown() {
        store.setLastInterstitialMs(clock())
    }

    companion object {
        const val FREE_GRACE_SESSIONS = 3
        const val INTERSTITIAL_COOLDOWN_MS = 4L * 60L * 1000L // 4 minutes
    }
}
