package com.tony.incognitall.presentation.viewmodel.browser

import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionPolicy

/**
 * High-level protection posture surfaced by the browser shield UI.
 *
 * [OFF] means that the posture is not known yet, never that everything is disabled.
 */
enum class BrowserProtectionState {
    ACTIVE,
    WARNING,
    OFF,
}

/**
 * Posture of this policy: reduced as soon as ad blocking or Safe Browsing is off, or every cookie
 * is allowed.
 */
internal fun ProtectionPolicy.protectionState(): BrowserProtectionState =
    if (adblockEnabled && safeBrowsingEnabled && cookieBlockingMode != CookieBlockingMode.DISABLED) {
        BrowserProtectionState.ACTIVE
    } else {
        BrowserProtectionState.WARNING
    }
