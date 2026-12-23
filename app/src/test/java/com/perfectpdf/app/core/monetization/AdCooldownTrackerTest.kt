package com.perfectpdf.app.core.monetization

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeAdCooldownStore(
    initialSessions: Int = 0,
    initialLastInterstitialMs: Long = 0L
) : AdCooldownStore {
    private val sessions = MutableStateFlow(initialSessions)
    private val lastMs = MutableStateFlow(initialLastInterstitialMs)

    override val sessionCount: Flow<Int> = sessions
    override val lastInterstitialMs: Flow<Long> = lastMs

    override suspend fun incrementSessionCount(): Int {
        sessions.value += 1
        return sessions.value
    }

    override suspend fun setLastInterstitialMs(timestampMs: Long) {
        lastMs.value = timestampMs
    }
}

class AdCooldownTrackerTest {

    @Test
    fun `skips interstitials during first 3 sessions`() = runTest {
        var now = 1_000_000L
        val store = FakeAdCooldownStore()
        val tracker = AdCooldownTracker(store = store, clock = { now })

        repeat(3) { index ->
            assertEquals(index + 1, tracker.recordSessionStart())
            assertFalse(tracker.canShowInterstitial(isPremium = false, adsEnabled = true))
        }

        // 4th session becomes eligible
        assertEquals(4, tracker.recordSessionStart())
        assertTrue(tracker.canShowInterstitial(isPremium = false, adsEnabled = true))
    }

    @Test
    fun `enforces 4-minute cooldown between interstitials`() = runTest {
        var now = 10_000_000L
        val store = FakeAdCooldownStore(initialSessions = 5)
        val tracker = AdCooldownTracker(store = store, clock = { now })

        assertTrue(tracker.canShowInterstitial(isPremium = false, adsEnabled = true))
        tracker.markInterstitialShown()

        // 3m 59s later -> still blocked
        now += AdCooldownTracker.INTERSTITIAL_COOLDOWN_MS - 1_000L
        assertFalse(tracker.canShowInterstitial(isPremium = false, adsEnabled = true))

        // Exactly 4m later -> allowed
        now += 1_000L
        assertTrue(tracker.canShowInterstitial(isPremium = false, adsEnabled = true))
    }

    @Test
    fun `never shows ads when disabled or user is premium`() = runTest {
        val store = FakeAdCooldownStore(initialSessions = 10)
        val tracker = AdCooldownTracker(store = store, clock = { 5_000_000L })

        assertFalse(tracker.canShowInterstitial(isPremium = false, adsEnabled = false))
        assertFalse(tracker.canShowInterstitial(isPremium = true, adsEnabled = true))
    }
}
