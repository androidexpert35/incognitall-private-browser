package com.tony.incognitall

import android.app.Application
import com.tony.coreui.data.strings.CoreUiStringProvider
import dagger.hilt.android.HiltAndroidApp

/**
 * Application entry point.
 *
 * Initialises the CoreUI string provider before any ViewModel is created.
 */
@HiltAndroidApp
class IncognitAllApp : Application() {

    override fun onCreate() {
        super.onCreate()
        CoreUiStringProvider.init(this)
    }
}
