package com.tony.incognitall.di

import com.tony.incognitall.data.browser.TabManagerImpl
import com.tony.incognitall.domain.repository.TabRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module that binds the [TabRepository] domain interface to its
 * GeckoSession-backed implementation for the process lifetime.
 *
 * [TabManagerImpl] is scoped as a singleton because it owns the in-memory map of
 * all open [org.mozilla.geckoview.GeckoSession] instances. Multiple instances would
 * each hold independent session sets with no knowledge of each other, breaking the
 * shared tab state contract.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class TabModule {

    /**
     * @return the process-scoped [TabManagerImpl] as [TabRepository].
     */
    @Binds
    @Singleton
    abstract fun bindTabRepository(impl: TabManagerImpl): TabRepository
}
