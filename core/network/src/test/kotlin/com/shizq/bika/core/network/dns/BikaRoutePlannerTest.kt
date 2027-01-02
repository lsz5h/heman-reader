package com.shizq.bika.core.network.dns

import com.shizq.bika.core.network.route.RouteHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class BikaRoutePlannerTest {
    private fun host(ip: String, line: String, domain: String) =
        ResolvedDnsHost(ip = ip, lineName = line, domain = domain)

    private fun sampleHosts() = listOf(
        host("10.0.0.1", "telecom", BikaDnsDomains.API),
        host("10.0.0.2", "telecom", BikaDnsDomains.IMAGE),
        host("10.1.0.1", "unicom", BikaDnsDomains.API),
        host("10.1.0.2", "unicom", BikaDnsDomains.IMAGE),
        host("10.1.0.3", "unicom", BikaDnsDomains.API),
        host("10.2.0.1", "mobile", BikaDnsDomains.IMAGE),
    )

    @Test
    fun groupsApiAndImageIpsIntoCarrierLines() {
        val lines = BikaRoutePlanner.lines(sampleHosts())

        assertEquals(listOf("telecom", "unicom", "mobile"), lines.map { it.name })
        val unicom = lines.first { it.name == "unicom" }
        assertEquals(listOf("10.1.0.1", "10.1.0.3"), unicom.apiIps)
        assertEquals(listOf("10.1.0.2"), unicom.imageIps)
        assertNotNull(lines.firstOrNull { it.name == "telecom" && it.isComplete })
        assertEquals(false, lines.first { it.name == "mobile" }.isComplete)
    }

    @Test
    fun preferredHealthyLineWins() {
        val lines = BikaRoutePlanner.lines(sampleHosts())
        val health = RouteHealth()

        val chosen = BikaRoutePlanner.chooseLine(lines, health, preferredLine = "unicom", now = 1_000L)

        assertEquals("unicom", chosen?.name)
        assertEquals(listOf("10.1.0.1"), chosen?.apiIps?.take(1))
        assertEquals(listOf("10.1.0.2"), chosen?.imageIps)
    }

    @Test
    fun coolingLineIsSkippedThenCanRecover() {
        val lines = BikaRoutePlanner.lines(sampleHosts())
        val health = RouteHealth()
        val now = 2_000_000L

        health.recordFailure("unicom", now)

        val whileCooling = BikaRoutePlanner.chooseLine(lines, health, preferredLine = "unicom", now = now + 1_000L)
        assertEquals("telecom", whileCooling?.name)
        val afterCooldown = BikaRoutePlanner.chooseLine(lines, health, preferredLine = "unicom", now = now + 61_000L)
        assertEquals("unicom", afterCooldown?.name)
    }

    @Test
    fun allCoolingLinesStillReturnSoonestRecovery() {
        val lines = BikaRoutePlanner.lines(sampleHosts())
        val health = RouteHealth()
        val now = 3_000_000L

        health.recordFailure("telecom", now, cooldownMs = 120_000L)
        health.recordFailure("unicom", now, cooldownMs = 30_000L)

        val chosen = BikaRoutePlanner.chooseLine(lines, health, now = now + 1_000L)

        assertEquals("unicom", chosen?.name)
    }
}
