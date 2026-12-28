package com.tony.incognitall.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.tony.incognitall.data.repository.SessionMarkerRepositoryImpl
import com.tony.incognitall.data.repository.TextSizeRepositoryImpl
import com.tony.incognitall.data.repository.UserPreferencesRepositoryImpl
import com.tony.incognitall.domain.repository.SessionMarkerRepository
import com.tony.incognitall.domain.repository.TextSizeRepository
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PreferencesModule {

    @Binds
    @Singleton
    abstract fun bindUserPreferencesRepository(
        impl: UserPreferencesRepositoryImpl,
    ): UserPreferencesRepository

    /**
     * @return No-backup persistence for the non-sensitive clean-session marker.
     */
    @Binds
    @Singleton
    abstract fun bindSessionMarkerRepository(
        impl: SessionMarkerRepositoryImpl,
    ): SessionMarkerRepository

    /**
     * @return the process-scoped [TextSizeRepositoryImpl] as [TextSizeRepository].
     */
    @Binds
    @Singleton
    abstract fun bindTextSizeRepository(impl: TextSizeRepositoryImpl): TextSizeRepository

    companion object {

        /**
         * Creates the singleton DataStore backed by [Context.noBackupFilesDir] so the
         * preference file is never included in Android Auto-Backup or cloud sync.
         *
         * File location: `noBackupFilesDir/datastore/user_prefs.preferences_pb`
         */
        @Provides
        @Singleton
        fun provideUserPreferencesDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler {
                UserPreferencesRepositoryImpl.afterCorruption()
            },
            produceFile = {
                context.noBackupFilesDir.resolve("datastore/user_prefs.preferences_pb")
            },
        )
    }
}
