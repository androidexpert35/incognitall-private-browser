package com.tony.incognitall.data.browser

import java.util.UUID

/**
 * Decides whether a tab may reload its page after losing its content process.
 *
 * A page that crashes every time it loads would otherwise reload forever. Main thread only.
 */
internal class TabCrashPolicy {

    private val reloadTimes = HashMap<UUID, List<Long>>()

    /**
     * Records a reload attempt for [tabId] when one is still allowed.
     *
     * @param tabId Tab whose content process was lost.
     * @param nowMillis Current monotonic time.
     * @return `true` to reload the page, or `false` when it already failed too often recently.
     */
    fun tryReload(tabId: UUID, nowMillis: Long): Boolean {
        val recent = reloadTimes[tabId].orEmpty().filter { nowMillis - it < WINDOW_MILLIS }
        val isAllowed = recent.size < MAX_RELOADS
        reloadTimes[tabId] = if (isAllowed) recent + nowMillis else recent
        return isAllowed
    }

    private companion object {
        const val MAX_RELOADS = 2
        const val WINDOW_MILLIS = 60_000L
    }
}
