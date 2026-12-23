package com.perfectpdf.app.core.monetization

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Abstraction for future monetization. Bound strictly to [NoOpAdManager] in Phases 1 & 2.
 * Swapping to AdMob in Phase 3 requires changing only the binding inside AppContainer.
 */
interface AdManager {
    @Composable
    fun BannerAdSlot(modifier: Modifier = Modifier)

    fun maybeShowInterstitial(action: AdTriggerAction)

    fun showRewardedAd(onRewardEarned: () -> Unit)
}
