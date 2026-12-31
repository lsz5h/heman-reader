package com.shizq.bika.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JmRouteHealthTest {
    @Test
    fun failedHostIsMovedBehindHealthyHostDuringCooldown() {
        val now = 2_000_000L
        val bad = "bad-$now.example"
        val good = "good-$now.example"
        JmRouteHealth.recordFailure(bad, now)
        JmRouteHealth.recordSuccess(good, 120)

        assertEquals(listOf(good, bad), JmRouteHealth.ordered(listOf(bad, good), now + 1_000))
        assertEquals(listOf(good, bad), JmRouteHealth.ordered(listOf(bad, good), now + 61_000))
    }

    @Test
    fun lastSuccessfulHostWinsAmongHealthyHosts() {
        val now = 3_000_000L
        val slow = "slow-$now.example"
        val fast = "fast-$now.example"
        JmRouteHealth.recordSuccess(slow, 900)
        JmRouteHealth.recordSuccess(fast, 100)

        assertEquals(listOf(fast, slow), JmRouteHealth.ordered(listOf(slow, fast), now))
    }

    @Test
    fun cachedHostListExpires() {
        val now = 4_000_000L
        val host = "expiry-$now.example"
        JmRouteHealth.updateHosts(listOf(host), now)
        assertEquals(listOf(host), JmRouteHealth.cachedHosts(now + 29 * 60 * 1000L))
        assertNull(JmRouteHealth.cachedHosts(now + 31 * 60 * 1000L))
    }
}
