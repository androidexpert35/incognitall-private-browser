package com.tony.incognitall.domain.repository

import java.net.InetAddress

/**
 * Routes DNS queries through a privacy-safe provider (typically DNS-over-HTTPS)
 * so that ISP-level DNS surveillance is avoided.
 *
 * **OkHttpClient note:** the original interface specification returned an `OkHttpClient`
 * from this method. `OkHttpClient` is a third-party framework type whose place is the
 * data layer, not the domain. The data-layer implementation of this interface receives
 * its HTTP client via constructor injection and uses the results of [resolve] to
 * configure it — keeping this contract framework-free.
 */
interface DnsResolver {

    /**
     * Resolves [hostname] to one or more IP addresses using the configured
     * privacy-safe DNS provider.
     *
     * @param hostname Plain hostname to resolve (e.g. `"example.com"`).
     * @return Non-empty list of resolved [InetAddress] values.
     * @throws java.io.IOException if the DNS query fails or times out.
     */
    suspend fun resolve(hostname: String): List<InetAddress>

    /**
     * `true` when DNS-over-HTTPS is active and all queries are encrypted in transit.
     * Exposed so the UI can surface a clear security indicator to the user.
     */
    val isDoHActive: Boolean
}
