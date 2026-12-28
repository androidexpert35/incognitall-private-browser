package com.tony.incognitall.di

import com.tony.incognitall.data.network.DnsResolverImpl
import com.tony.incognitall.data.network.interceptor.HttpsEnforceInterceptor
import com.tony.incognitall.data.network.interceptor.ReferrerInterceptor
import com.tony.incognitall.di.qualifier.IoDispatcher
import com.tony.incognitall.di.qualifier.MainDispatcher
import com.tony.incognitall.domain.repository.DnsResolver
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Hilt module that assembles the privacy-hardened networking stack:
 *
 * - A [DnsOverHttps] resolver tunnelling every DNS query through Cloudflare (1.1.1.1),
 *   with no system-DNS fallback.
 * - A singleton [OkHttpClient] configured for maximum user privacy, with two
 *   interceptors applied in order: [ReferrerInterceptor], then [HttpsEnforceInterceptor].
 * - The [DnsResolver] domain interface bound to [DnsResolverImpl].
 * - The [IoDispatcher] qualifier binding for [Dispatchers.IO].
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /**
     * Provides the [IoDispatcher]-qualified [Dispatchers.IO] instance.
     * Injecting this qualifier instead of referencing [Dispatchers.IO] directly
     * keeps call sites testable with a [kotlinx.coroutines.test.TestCoroutineDispatcher].
     */
    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    /**
     * Provides the main-immediate dispatcher required by Gecko and session lifecycle work.
     *
     * @return Main dispatcher that executes inline when already on the UI thread.
     */
    @Provides
    @MainDispatcher
    fun provideMainDispatcher(): CoroutineDispatcher = Dispatchers.Main.immediate

    /**
     * Builds a [DnsOverHttps] resolver pointed at `https://cloudflare-dns.com/dns-query`
     * using bootstrap IP `1.1.1.1`.
     *
     * Key flags:
     * - `includeIPv6 = true` — requests both A and AAAA records.
     * - `post = false` — uses HTTP GET with the JSON wire format.
     * - No fallback to system DNS: [DnsOverHttps] only contacts the DoH endpoint.
     *
     * The bootstrap [OkHttpClient] is a minimal, private instance used solely to
     * reach the DoH endpoint and is not shared with the main client.
     */
    @Provides
    @Singleton
    fun provideDnsOverHttps(): DnsOverHttps {
        val bootstrapClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        return DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(InetAddress.getByName("1.1.1.1"))
            .includeIPv6(true)
            .post(false)
            .build()
    }

    /**
     * Provides the process-scoped, privacy-hardened [OkHttpClient].
     *
     * Configuration:
     * - DNS: [DnsOverHttps] via Cloudflare — no system resolver.
     * - Timeouts: 15 s connect / 30 s read.
     * - Redirects: followed for both HTTP and HTTPS.
     * - Cookies: disabled ([CookieJar.NO_COOKIES]).
     * - No analytics or logging interceptors in any build variant.
     *
     * Interceptor chain (applied in declaration order):
     * 1. [ReferrerInterceptor] — strips `Referer`; injects `Referrer-Policy: no-referrer`.
     * 2. [HttpsEnforceInterceptor] — upgrades any `http://` URL to `https://`.
     *
     * OkHttp handles only application-level requests, so it intentionally keeps its native
     * client identity instead of impersonating the independent Gecko browser stack.
     */
    @Provides
    @Singleton
    fun provideOkHttpClient(
        doh: DnsOverHttps,
    ): OkHttpClient =
        OkHttpClient.Builder()
            .dns(doh)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .cookieJar(CookieJar.NO_COOKIES)
            .addInterceptor(ReferrerInterceptor())
            .addInterceptor(HttpsEnforceInterceptor())
            .build()

    /**
     * Provides [DnsResolver] backed by [DnsResolverImpl], which delegates all
     * resolution to the Cloudflare [DnsOverHttps] instance — never the system resolver.
     */
    @Provides
    @Singleton
    fun provideDnsResolver(
        doh: DnsOverHttps,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): DnsResolver = DnsResolverImpl(doh, ioDispatcher)
}
