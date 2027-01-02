package com.shizq.bika.core.network.plugin

import com.shizq.bika.core.network.route.RouteHealth
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * One image-host table and one last-known-good host shared by Bika's Coil
 * fallback and the unified native reader/downloader.
 *
 * Keeping this state outside either transport prevents a successful mirror
 * found by one path from being re-probed by the other.
 */
object BikaImageHosts {
    val imageDomains: List<String> = listOf(
        "https://s3.picacomic.com",
        "https://s2.picacomic.com",
        "https://storage.diwodiwo.xyz",
        "https://storage1.picacomic.com",
        "https://storage.tipatipa.xyz",
        "https://www.picacomic.com",
        "https://storage-b.picacomic.com",
    )

    private val managedHostList: List<String> by lazy(LazyThreadSafetyMode.NONE) {
        imageDomains.map { it.toHttpUrl().host }
    }

    val managedHosts: Set<String> by lazy(LazyThreadSafetyMode.NONE) { managedHostList.toSet() }

    private val health = RouteHealth()

    @Volatile
    private var bestFallbackHost: String? = null

    fun bestHost(): String? = bestFallbackHost

    /** Hosts ordered by health, last success and EMA instead of table order. */
    fun orderedManagedHosts(): List<String> = health.ordered(managedHostList)

    fun remember(host: String, elapsedMs: Long = 1L) {
        if (host in managedHosts) {
            bestFallbackHost = host
            health.recordSuccess(host, elapsedMs)
        }
    }

    fun forget(host: String) {
        if (host in managedHosts) {
            health.recordFailure(host)
            if (bestFallbackHost == host) bestFallbackHost = null
        }
    }

    fun clear() {
        bestFallbackHost = null
        health.clear()
    }
}
