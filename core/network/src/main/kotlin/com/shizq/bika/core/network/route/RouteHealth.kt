package com.shizq.bika.core.network.route

import java.util.concurrent.ConcurrentHashMap

/**
 * Process-wide health state for interchangeable upstream routes (JM hosts,
 * Pixiv API bases, Bika DNS lines/IPs, Bika image hosts).
 *
 * Healthy routes come first; among healthy routes the last successful route
 * wins, then the lowest EMA latency, then the original candidate order.
 * Cooled-down routes stay in the candidate list (so an outage can never lock
 * the app out permanently) and are ordered by their recovery time.
 */
class RouteHealth(
    private val defaultCooldownMs: Long = 60_000L,
) {
    private val failureUntilMs = ConcurrentHashMap<String, Long>()
    private val averageMs = ConcurrentHashMap<String, Long>()

    @Volatile
    private var lastSuccess: String? = null

    fun recordSuccess(key: String, elapsedMs: Long) {
        failureUntilMs.remove(key)
        averageMs.compute(key) { _, old ->
            val sample = elapsedMs.coerceAtLeast(1L)
            if (old == null || old <= 0L) sample else (old * 2 + sample) / 3
        }
        lastSuccess = key
    }

    fun recordFailure(
        key: String,
        now: Long = System.currentTimeMillis(),
        cooldownMs: Long = defaultCooldownMs,
    ) {
        failureUntilMs[key] = now + cooldownMs.coerceAtLeast(0L)
    }

    fun ordered(
        candidates: List<String>,
        now: Long = System.currentTimeMillis(),
    ): List<String> {
        pruneExpiredCooldowns(now)
        val ranked = candidates.distinct().withIndex().sortedWith(
            compareBy<IndexedValue<String>> { isCooling(it.value, now) }
                .thenBy { if (isCooling(it.value, now)) failureUntilMs[it.value] ?: Long.MAX_VALUE else 0L }
                .thenBy { if (it.value == lastSuccess) 0 else 1 }
                .thenBy { averageMs[it.value] ?: Long.MAX_VALUE }
                .thenBy { it.index },
        )
        return ranked.map { it.value }
    }

    fun isCooling(key: String, now: Long = System.currentTimeMillis()): Boolean =
        (failureUntilMs[key] ?: 0L) > now

    fun lastSuccessKey(): String? = lastSuccess

    fun averageMs(key: String): Long? = averageMs[key]

    fun clear() {
        failureUntilMs.clear()
        averageMs.clear()
        lastSuccess = null
    }

    private fun pruneExpiredCooldowns(now: Long) {
        failureUntilMs.entries.removeIf { it.value <= now }
    }
}
