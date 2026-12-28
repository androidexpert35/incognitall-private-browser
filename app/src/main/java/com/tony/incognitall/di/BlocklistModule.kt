package com.tony.incognitall.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.tony.incognitall.data.blocklist.AdblockEngine
import com.tony.incognitall.data.blocklist.BlocklistRepositoryImpl
import com.tony.incognitall.di.qualifier.BlocklistHttpClient
import com.tony.incognitall.di.qualifier.BlocklistPreferences
import com.tony.incognitall.domain.repository.BlocklistRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Hilt module that wires the blocklist subsystem for the process lifetime.
 *
 * Provides:
 * - [AdblockEngine] as a process-scoped singleton.
 * - A [BlocklistPreferences]-qualified [DataStore] backed by `noBackupFilesDir`,
 *   isolated from the user-preferences store.
 * - A [BlocklistHttpClient]-qualified [OkHttpClient] with 30 s connect / 60 s read
 *   timeouts suitable for multi-megabyte list downloads.
 * - The [BlocklistRepository] binding.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class BlocklistModule {

    @Binds
    @Singleton
    abstract fun bindBlocklistRepository(impl: BlocklistRepositoryImpl): BlocklistRepository

    companion object {

        @Provides
        @Singleton
        fun provideAdblockEngine(): AdblockEngine = AdblockEngine()

        /**
         * DataStore instance for blocklist metadata (version strings, rule counts,
         * last-updated timestamps, and the initialization flag).
         *
         * Stored in [Context.noBackupFilesDir] to prevent cloud backup of potentially
         * large metadata. Separate from the user-prefs DataStore so that blocklist
         * operations cannot corrupt user settings on DataStore write errors.
         */
        @Provides
        @Singleton
        @BlocklistPreferences
        fun provideBlocklistDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
            produceFile = {
                context.noBackupFilesDir.resolve("datastore/blocklist_prefs.preferences_pb")
            },
        )

        /**
         * OkHttpClient dedicated to blocklist downloads.
         *
         * Uses 30 s connect and 60 s read timeouts to accommodate EasyList-sized files
         * (several megabytes). DNS-over-HTTPS is reused from the main DoH instance so
         * that list server hostnames are never leaked to the system resolver.
         * Cookies are explicitly disabled — list servers never need them.
         */
        @Provides
        @Singleton
        @BlocklistHttpClient
        fun provideBlocklistOkHttpClient(doh: DnsOverHttps): OkHttpClient =
            OkHttpClient.Builder()
                .dns(doh)
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .cookieJar(CookieJar.NO_COOKIES)
                .build()
    }
}
