package com.tony.incognitall.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.tony.incognitall.data.repository.FavouritesRepositoryImpl
import com.tony.incognitall.data.security.DurableCipher
import com.tony.incognitall.data.security.KeystoreCipher
import com.tony.incognitall.di.qualifier.FavouritesStorage
import com.tony.incognitall.domain.repository.FavouritesRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Hilt module for the favourites, the only browsing data that outlives a session. */
@Module
@InstallIn(SingletonComponent::class)
abstract class FavouritesModule {

    /** @return the process-scoped [FavouritesRepositoryImpl]. */
    @Binds
    @Singleton
    abstract fun bindFavouritesRepository(impl: FavouritesRepositoryImpl): FavouritesRepository

    companion object {
        /** @return the file of the favourites, outside every backup. */
        @Provides
        @Singleton
        @FavouritesStorage
        fun provideFavouritesDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            produceFile = { context.noBackupFilesDir.resolve("datastore/favourites.preferences_pb") },
        )

        /** @return the cipher whose key serves the favourites alone. */
        @Provides
        @Singleton
        @FavouritesStorage
        fun provideFavouritesCipher(): DurableCipher = KeystoreCipher(alias = "incognitall_favourites")
    }
}
