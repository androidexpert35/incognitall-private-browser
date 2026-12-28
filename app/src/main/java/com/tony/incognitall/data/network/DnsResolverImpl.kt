package com.tony.incognitall.data.network

import com.tony.incognitall.di.qualifier.IoDispatcher
import com.tony.incognitall.domain.repository.DnsResolver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import javax.inject.Inject

/**
 * Resolves hostnames exclusively via Cloudflare's DNS-over-HTTPS endpoint,
 * preventing ISP-level DNS surveillance and on-path manipulation.
 *
 * This implementation never falls back to the system resolver; any failure is
 * propagated as an [java.io.IOException] to the caller as documented by [DnsResolver].
 *
 * @property doh Pre-configured [DnsOverHttps] instance pointed at `cloudflare-dns.com`.
 * @property ioDispatcher Dispatcher used to offload the blocking [DnsOverHttps.lookup] call.
 */
class DnsResolverImpl @Inject constructor(
    private val doh: DnsOverHttps,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : DnsResolver {

    /**
     * Always `true` — this implementation has no system-DNS fallback path.
     */
    override val isDoHActive: Boolean = true

    override suspend fun resolve(hostname: String): List<InetAddress> =
        withContext(ioDispatcher) { doh.lookup(hostname) }
}
