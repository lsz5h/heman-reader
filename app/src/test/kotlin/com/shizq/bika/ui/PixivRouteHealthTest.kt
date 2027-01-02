package com.shizq.bika.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PixivRouteHealthTest {
    @Test
    fun failedNodeIsMovedBehindHealthyNodeDuringCooldown() {
        val now = 9_000_000L
        val bad = "https://bad-$now.example/api/pixiv"
        val good = "https://good-$now.example/api/pixiv"

        PixivRouteHealth.recordFailure(bad, now)
        PixivRouteHealth.recordSuccess(good, 150)

        assertEquals(listOf(good, bad), PixivRouteHealth.ordered(listOf(bad, good), now + 1_000))
        assertTrue(PixivRouteHealth.isCooling(bad, now + 1_000))
        assertFalse(PixivRouteHealth.isCooling(bad, now + 61_000))
    }

    @Test
    fun rateLimitedNodesUseLongerCooldown() {
        val now = 10_000_000L
        val base = "https://limited-$now.example/api/pixiv"
        val rateLimited = java.io.IOException("Pixiv HTTP 429: too many requests")

        PixivRouteHealth.recordFailure(base, now, PixivRouteHealth.cooldownFor(rateLimited))

        assertTrue(PixivRouteHealth.isCooling(base, now + 9 * 60 * 1000L))
        assertFalse(PixivRouteHealth.isCooling(base, now + 11 * 60 * 1000L))
    }
}
