package com.tony.incognitall.di.qualifier

import javax.inject.Qualifier

/** Qualifies the [androidx.datastore.core.DataStore] used for blocklist metadata. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class BlocklistPreferences
