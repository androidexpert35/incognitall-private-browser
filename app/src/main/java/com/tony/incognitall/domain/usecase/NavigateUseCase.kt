package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.repository.BrowserEngine
import javax.inject.Inject

/**
 * Resolves address-bar input and forwards the resulting absolute URL to the browser engine.
 *
 * @property resolveNavigationTargetUseCase Domain resolver for URL-versus-search decisions.
 * @property browserEngine Browser runtime that performs the final navigation.
 */
class NavigateUseCase @Inject constructor(
    private val resolveNavigationTargetUseCase: ResolveNavigationTargetUseCase,
    private val browserEngine: BrowserEngine,
) {

    /**
     * Resolves [rawInput] and loads the resulting URL in the browser engine.
     *
     * The call is suspend because [ResolveNavigationTargetUseCase] reads the active search engine
     * from DataStore to build search URLs.
     *
     * @param rawInput User-entered address-bar text.
     */
    suspend operator fun invoke(rawInput: String) {
        val target = resolveNavigationTargetUseCase(rawInput)
        browserEngine.navigate(target.resolvedUrl)
    }
}
