package com.tony.incognitall.data.blocklist

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds the loaded filter lists for the extension, which needs them again each time it starts.
 */
@Singleton
class ExtensionRulesHolder @Inject constructor() {

    private val _rules = MutableStateFlow<ExtensionRules?>(null)

    /** The current lists, or `null` until they are loaded for the first time. */
    val rules: StateFlow<ExtensionRules?> = _rules.asStateFlow()

    /** Replaces the lists with [rules]. */
    fun update(rules: ExtensionRules) {
        _rules.value = rules
    }
}
