package com.tony.incognitall.di

import com.tony.incognitall.data.system.AndroidClipboardController
import com.tony.incognitall.data.system.AndroidProcessController
import com.tony.incognitall.domain.repository.ClipboardController
import com.tony.incognitall.domain.repository.ProcessController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module that binds platform-specific clipboard and process controllers.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SystemModule {

    /**
     * @return the singleton Android implementation of [ClipboardController].
     */
    @Binds
    @Singleton
    abstract fun bindClipboardController(impl: AndroidClipboardController): ClipboardController

    /**
     * @return the singleton Android implementation of [ProcessController].
     */
    @Binds
    @Singleton
    abstract fun bindProcessController(impl: AndroidProcessController): ProcessController
}
