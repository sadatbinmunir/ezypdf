package com.perfectpdf.app.core.monetization

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.perfectpdf.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Zero-network, zero-UI AdManager implementation for Phases 1 & 2.
 * BannerAdSlot renders literally nothing (0.dp — no reserved gap).
 */
class NoOpAdManager(
    private val cooldownTracker: AdCooldownTracker,
    private val entitlementManager: EntitlementManager,
    private val scope: CoroutineScope
) : AdManager {

    @Composable
    override fun BannerAdSlot(modifier: Modifier) {
        // Intentionally renders 0.dp with no spacer or blank reservation.
    }

    override fun maybeShowInterstitial(action: AdTriggerAction) {
        scope.launch {
            val eligible = cooldownTracker.canShowInterstitial(
                isPremium = entitlementManager.isPremium.value,
                adsEnabled = BuildConfig.ADS_ENABLED
            )
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "maybeShowInterstitial($action) eligible=$eligible (NoOp)")
            }
            if (eligible) {
                cooldownTracker.markInterstitialShown()
            }
        }
    }

    override fun showRewardedAd(onRewardEarned: () -> Unit) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "showRewardedAd() -> granting reward immediately (NoOp)")
        }
        onRewardEarned()
    }

    companion object {
        private const val TAG = "NoOpAdManager"
    }
}
