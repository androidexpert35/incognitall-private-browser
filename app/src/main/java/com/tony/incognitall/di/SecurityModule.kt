package com.tony.incognitall.di

import com.tony.incognitall.data.security.SessionKeyManagerImpl
import com.tony.incognitall.domain.security.SessionKeyManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module that binds security-layer interfaces to their singleton implementations
 * for the lifetime of the process.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SecurityModule {

    /**
     * @return the process-scoped [SessionKeyManagerImpl] instance.
     */
    @Binds
    @Singleton
    abstract fun bindSessionKeyManager(impl: SessionKeyManagerImpl): SessionKeyManager
}
