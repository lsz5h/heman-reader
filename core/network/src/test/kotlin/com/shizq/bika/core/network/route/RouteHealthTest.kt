package com.shizq.bika.core.network.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteHealthTest {
    @Test
    fun failedRouteIsMovedBehindHealthyRouteDuringCooldown() {
        val health = RouteHealth()
        val now = 5_000_000L
        val bad = "bad-$now"
        val good = "good-$now"

        health.recordFailure(bad, now)
        health.recordSuccess(good, 120)

        assertEquals(listOf(good, bad), health.ordered(listOf(bad, good), now + 1_000))
        assertTrue(health.isCooling(bad, now + 1_000))
        assertFalse(health.isCooling(bad, now + 61_000))
        assertEquals(listOf(good, bad), health.ordered(listOf(bad, good), now + 61_000))
    }

    @Test
    fun lastSuccessfulRouteWinsAmongHealthyRoutes() {
        val health = RouteHealth()
        val now = 6_000_000L
        val slow = "slow-$now"
        val fast = "fast-$now"

        health.recordSuccess(slow, 900)
        health.recordSuccess(fast, 100)

        assertEquals(listOf(fast, slow), health.ordered(listOf(slow, fast), now))
        assertEquals(fast, health.lastSuccessKey())
    }

    @Test
    fun allCoolingRoutesStillReturnedInRecoveryOrder() {
        val health = RouteHealth()
        val now = 7_000_000L
        val later = "later-$now"
        val sooner = "sooner-$now"

        health.recordFailure(later, now, cooldownMs = 120_000L)
        health.recordFailure(sooner, now, cooldownMs = 30_000L)

        assertEquals(listOf(sooner, later), health.ordered(listOf(later, sooner), now + 1_000))
    }

    @Test
    fun customCooldownIsRespected() {
        val health = RouteHealth(defaultCooldownMs = 60_000L)
        val now = 8_000_000L
        val base = "limited-$now"

        health.recordFailure(base, now, cooldownMs = 600_000L)

        assertTrue(health.isCooling(base, now + 599_000))
        assertFalse(health.isCooling(base, now + 601_000))
    }
}
