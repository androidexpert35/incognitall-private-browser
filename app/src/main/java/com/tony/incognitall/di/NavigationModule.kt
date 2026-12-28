package com.tony.incognitall.di

import com.tony.coreui.data.navigation.NavigationManagerImpl
import com.tony.coreui.presentation.navigation.NavigationManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Exposes the process-wide CoreUI navigation manager used by ViewModels and the app root.
 */
@Module
@InstallIn(SingletonComponent::class)
object NavigationModule {

    /**
     * @return the shared [NavigationManager] instance backing all navigation commands.
     */
    @Provides
    @Singleton
    fun provideNavigationManager(): NavigationManager = NavigationManagerImpl()
}
