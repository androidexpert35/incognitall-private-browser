package com.tony.incognitall.di.qualifier

import javax.inject.Qualifier

/**
 * Hilt qualifier for the [kotlinx.coroutines.Dispatchers.IO] coroutine dispatcher.
 * Inject this to avoid hardcoding [kotlinx.coroutines.Dispatchers.IO] at call sites.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher
