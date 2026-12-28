package com.tony.incognitall.di.qualifier

import javax.inject.Qualifier

/**
 * Qualifies the [okhttp3.OkHttpClient] used exclusively for blocklist list downloads.
 *
 * This client has extended read timeouts (60 s) to accommodate multi-megabyte list files
 * and is kept separate from the general privacy-hardened client so that timeout tuning
 * does not affect regular browser-level requests.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class BlocklistHttpClient
