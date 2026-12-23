package com.perfectpdf.app.core.monetization

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Exposes user entitlement state. Defaults strictly to `false` in Phases 1 & 2 (no billing SDK).
 */
class EntitlementManager(initialPremium: Boolean = false) {
    private val _isPremium = MutableStateFlow(initialPremium)
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()
}
