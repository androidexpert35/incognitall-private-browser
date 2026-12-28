package com.tony.incognitall.di

import android.content.Context
import com.tony.incognitall.data.browser.GeckoProfileWiper
import com.tony.incognitall.data.browser.SessionResidueCleanerImpl
import com.tony.incognitall.domain.repository.SessionResidueCleaner
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module that provides process-scoped browser-engine privacy infrastructure.
 *
 * Kept separate from [BrowserModule] so profile lifecycle and engine binding can be reviewed
 * independently.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class EngineModule {

    /**
     * @return Process-scoped cleaner for Gecko profiles and plaintext temporary exports.
     */
    @Binds
    @Singleton
    abstract fun bindSessionResidueCleaner(
        impl: SessionResidueCleanerImpl,
    ): SessionResidueCleaner

    companion object {
        /**
         * Owns the cache-backed Gecko profile directory and its best-effort wipe operations.
         *
         * @param context Application context used to locate the private cache directory.
         * @return Process-scoped profile wiper shared by runtime startup and teardown.
         */
        @Provides
        @Singleton
        fun provideGeckoProfileWiper(
            @ApplicationContext context: Context,
        ): GeckoProfileWiper = GeckoProfileWiper(context)
    }
}
