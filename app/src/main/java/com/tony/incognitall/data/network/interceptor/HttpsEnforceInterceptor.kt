package com.tony.incognitall.data.network.interceptor

import android.util.Log
import com.tony.incognitall.BuildConfig
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Upgrades any plain `http://` request URL to `https://` before it reaches the
 * network, providing a last-resort guard against accidental cleartext traffic
 * even when the network security config is the primary enforcement mechanism.
 */
class HttpsEnforceInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.url.scheme != "http") return chain.proceed(original)

        if (BuildConfig.DEBUG) {
            Log.w(TAG, "Upgrading insecure request to HTTPS: ${original.url.host}")
        }

        val upgraded = original.newBuilder()
            .url(original.url.newBuilder().scheme("https").build())
            .build()
        return chain.proceed(upgraded)
    }

    private companion object {
        const val TAG = "HttpsEnforce"
    }
}
