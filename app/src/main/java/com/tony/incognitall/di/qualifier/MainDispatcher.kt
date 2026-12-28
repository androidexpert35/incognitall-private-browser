package com.tony.incognitall.di.qualifier

import javax.inject.Qualifier

/** Qualifies the main-immediate dispatcher used for Gecko and application lifecycle work. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MainDispatcher
