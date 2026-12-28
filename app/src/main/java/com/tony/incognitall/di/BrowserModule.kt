package com.tony.incognitall.di

import com.tony.incognitall.data.browser.BrowserPromptQueue
import com.tony.incognitall.data.browser.GeckoViewBrowserEngine
import com.tony.incognitall.domain.repository.BrowserEngine
import com.tony.incognitall.domain.repository.BrowserPromptRepository
import com.tony.incognitall.domain.repository.PageTools
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module that binds the [BrowserEngine] domain interface to its
 * GeckoView-backed implementation for the process lifetime.
 *
 * [GeckoViewBrowserEngine] is scoped as a singleton to match [GeckoRuntime]'s
 * process-wide lifetime and to ensure a single [GeckoSession] is active at any
 * given time, consistent with the "one session per app start" contract.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class BrowserModule {

    /**
     * @return the process-scoped [GeckoViewBrowserEngine] as [BrowserEngine].
     */
    @Binds
    @Singleton
    abstract fun bindBrowserEngine(impl: GeckoViewBrowserEngine): BrowserEngine

    /**
     * @return the process-scoped [GeckoViewBrowserEngine] as [PageTools].
     */
    @Binds
    @Singleton
    abstract fun bindPageTools(impl: GeckoViewBrowserEngine): PageTools

    /**
     * @return the process-scoped [BrowserPromptQueue] as [BrowserPromptRepository].
     */
    @Binds
    @Singleton
    abstract fun bindBrowserPromptRepository(impl: BrowserPromptQueue): BrowserPromptRepository
}
