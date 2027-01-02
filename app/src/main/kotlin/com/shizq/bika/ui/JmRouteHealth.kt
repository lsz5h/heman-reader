package com.shizq.bika.ui

import com.shizq.bika.core.network.route.RouteHealth

/**
 * Process-wide health state for JM API hosts. The original app only remembers
 * a manual host and otherwise walks the list order; this keeps the last good
 * host, an EMA latency and a short failure cooldown instead.
 */
internal object JmRouteHealth {
    private const val HOST_TTL_MS = 30 * 60 * 1000L
    private const val FAILURE_COOLDOWN_MS = 60 * 1000L

    private val health = RouteHealth(defaultCooldownMs = FAILURE_COOLDOWN_MS)

    private val lock = Any()
    @Volatile
    private var hosts: List<String> = emptyList()
    @Volatile
    private var hostsFetchedAt: Long = 0L

    fun cachedHosts(now: Long = System.currentTimeMillis()): List<String>? {
        val current = hosts
        if (current.isEmpty()) return null
        if (now - hostsFetchedAt > HOST_TTL_MS) return null
        return current
    }

    fun updateHosts(fetched: List<String>, now: Long = System.currentTimeMillis()) {
        val clean = fetched.map { it.trim().trimEnd('/') }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return
        synchronized(lock) {
            hosts = clean
            hostsFetchedAt = now
        }
    }

    fun invalidateHosts() {
        synchronized(lock) {
            hosts = emptyList()
            hostsFetchedAt = 0L
        }
    }

    fun recordSuccess(host: String, elapsedMs: Long) {
        health.recordSuccess(host, elapsedMs)
        UnifiedRouting.setJmLastGoodHost(host)
    }

    /** Re-seeds the in-memory ranking after process start. */
    fun restoreLastSuccess(host: String?) {
        if (!host.isNullOrBlank()) health.recordSuccess(host, 1L)
    }

    fun recordFailure(host: String, now: Long = System.currentTimeMillis()) {
        health.recordFailure(host, now, FAILURE_COOLDOWN_MS)
    }

    /**
     * Healthy hosts first, then the last successful host, then lowest EMA.
     * Cooling hosts stay in the list (so an outage never makes the app
     * permanently unable to try them) but are only used after healthy ones.
     */
    fun ordered(candidates: List<String>, now: Long = System.currentTimeMillis()): List<String> =
        health.ordered(candidates, now)
}
