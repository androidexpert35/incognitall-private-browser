package com.tony.incognitall.di

import com.tony.coreui.data.strings.CoreUiStringProvider
import com.tony.coreui.data.strings.StringResolver
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Exposes the application-wide CoreUI string resolver to presentation-layer classes.
 */
@Module
@InstallIn(SingletonComponent::class)
object StringModule {

    /**
     * @return the singleton [StringResolver] initialised in [com.tony.incognitall.IncognitAllApp].
     */
    @Provides
    @Singleton
    fun provideStringResolver(): StringResolver = CoreUiStringProvider
}
