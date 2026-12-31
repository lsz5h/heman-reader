package com.shizq.bika.ui

import java.util.concurrent.ConcurrentHashMap

/**
 * Process-wide health state for JM API hosts. The original app only remembers
 * a manual host and otherwise walks the list order; this keeps the last good
 * host, an EMA latency and a short failure cooldown instead.
 */
internal object JmRouteHealth {
    private const val HOST_TTL_MS = 30 * 60 * 1000L
    private const val FAILURE_COOLDOWN_MS = 60 * 1000L

    private val lock = Any()
    @Volatile
    private var hosts: List<String> = emptyList()
    @Volatile
    private var hostsFetchedAt: Long = 0L
    private val failureUntilMs = ConcurrentHashMap<String, Long>()
    private val averageMs = ConcurrentHashMap<String, Long>()
    @Volatile
    private var lastSuccess: String? = null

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
        failureUntilMs.remove(host)
        averageMs.compute(host) { _, old ->
            val sample = elapsedMs.coerceAtLeast(1L)
            if (old == null || old <= 0L) sample else (old * 2 + sample) / 3
        }
        lastSuccess = host
    }

    fun recordFailure(host: String, now: Long = System.currentTimeMillis()) {
        failureUntilMs[host] = now + FAILURE_COOLDOWN_MS
    }

    /**
     * Healthy hosts first, then the last successful host, then lowest EMA.
     * Cooling hosts stay in the list (so an outage never makes the app
     * permanently unable to try them) but are only used after healthy ones.
     */
    fun ordered(candidates: List<String>, now: Long = System.currentTimeMillis()): List<String> {
        failureUntilMs.entries.removeIf { it.value <= now }
        val ranked = candidates.distinct().withIndex().sortedWith(
            compareBy<IndexedValue<String>> { isCooling(it.value, now) }
                .thenBy { if (isCooling(it.value, now)) failureUntilMs[it.value] ?: Long.MAX_VALUE else 0L }
                .thenBy { if (it.value == lastSuccess) 0 else 1 }
                .thenBy { averageMs[it.value] ?: Long.MAX_VALUE }
                .thenBy { it.index },
        )
        return ranked.map { it.value }
    }

    private fun isCooling(host: String, now: Long): Boolean =
        (failureUntilMs[host] ?: 0L) > now
}
