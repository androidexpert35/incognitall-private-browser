package com.tony.incognitall.data.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Strips the `Referer` header from every outgoing request and injects
 * `Referrer-Policy: no-referrer`, ensuring that the destination server cannot
 * determine which page or app originated the navigation.
 */
class ReferrerInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(
            chain.request().newBuilder()
                .removeHeader("Referer")
                .header("Referrer-Policy", "no-referrer")
                .build()
        )
}
