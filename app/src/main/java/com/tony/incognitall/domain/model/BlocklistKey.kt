package com.tony.incognitall.domain.model

/**
 * Stable identifiers for every managed privacy filter list.
 *
 * These keys are the single source of truth used by the data layer (file storage,
 * DataStore metadata), the presentation layer (display-name resolution), and any
 * diagnostic tooling. Changing a key here is the only change required to rename a list
 * across the entire codebase.
 */
object BlocklistKey {
    const val EASYLIST = "easylist"
    const val EASYPRIVACY = "easyprivacy"
    const val ISTILLDONTCARE_COOKIE = "istilldontcare_cookie"
    const val EASYLIST_COOKIE = "easylist_cookie"
}
