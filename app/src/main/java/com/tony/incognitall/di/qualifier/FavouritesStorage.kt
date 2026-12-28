package com.tony.incognitall.di.qualifier

import javax.inject.Qualifier

/** Qualifies the file and the cipher that belong to the favourites alone. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class FavouritesStorage
