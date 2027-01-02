package com.shizq.bika.ui

import com.shizq.bika.core.network.route.RouteHealth

/**
 * Process-wide health state for the public HibiAPI nodes used by the native
 * Pixiv client. Reuses the same ranking/cooldown semantics as JM routes.
 */
internal object PixivRouteHealth {
    private const val FAILURE_COOLDOWN_MS = 60_000L
    private const val RATE_LIMIT_COOLDOWN_MS = 10 * 60 * 1000L

    private val health = RouteHealth(defaultCooldownMs = FAILURE_COOLDOWN_MS)

    fun recordSuccess(base: String, elapsedMs: Long) {
        health.recordSuccess(base, elapsedMs)
        UnifiedRouting.setPixivLastGoodBase(base)
    }

    /** Re-seeds the in-memory ranking after process start. */
    fun restoreLastSuccess(base: String?) {
        if (!base.isNullOrBlank()) health.recordSuccess(base, 1L)
    }

    fun recordFailure(
        base: String,
        now: Long = System.currentTimeMillis(),
        cooldownMs: Long = FAILURE_COOLDOWN_MS,
    ) {
        health.recordFailure(base, now, cooldownMs)
    }

    fun ordered(candidates: List<String>, now: Long = System.currentTimeMillis()): List<String> =
        health.ordered(candidates, now)

    fun lastSuccessBase(): String? = health.lastSuccessKey()

    fun isCooling(base: String, now: Long = System.currentTimeMillis()): Boolean =
        health.isCooling(base, now)

    /** Rate-limited nodes stay out of rotation longer than ordinary failures. */
    fun cooldownFor(error: Exception): Long {
        val message = error.message.orEmpty().lowercase()
        val rateLimited = "429" in message ||
            "too many requests" in message ||
            ("rate" in message && "limit" in message) ||
            "限流" in message ||
            "频繁" in message
        return if (rateLimited) RATE_LIMIT_COOLDOWN_MS else FAILURE_COOLDOWN_MS
    }
}
