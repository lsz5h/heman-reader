package com.shizq.bika.core.network.dns

import com.shizq.bika.core.network.route.RouteHealth
import java.util.Locale

/** One Bika DNS line: the API IP(s) and image IP(s) for a single carrier line. */
data class BikaRouteLine(
    val name: String,
    val apiIps: List<String>,
    val imageIps: List<String>,
) {
    val isComplete: Boolean get() = apiIps.isNotEmpty() && imageIps.isNotEmpty()
}

/**
 * Pure selection logic for Bika's DNS lines, kept separate from Android
 * preferences so it can be exercised by plain JVM unit tests.
 */
internal object BikaRoutePlanner {
    fun lines(hosts: List<ResolvedDnsHost>): List<BikaRouteLine> {
        val order = LinkedHashMap<String, MutableLine>()
        hosts.forEach { host ->
            val name = host.lineName.trim().lowercase(Locale.ROOT)
            val ip = host.ip.trim()
            if (name.isEmpty() || ip.isEmpty()) return@forEach
            val line = order.getOrPut(name) { MutableLine(name) }
            when (host.domain) {
                BikaDnsDomains.API -> line.apiIps.add(ip)
                BikaDnsDomains.IMAGE -> line.imageIps.add(ip)
            }
        }
        return order.values.map { BikaRouteLine(it.name, it.apiIps.distinct(), it.imageIps.distinct()) }
    }

    /**
     * Prefer [preferredLine] while it is healthy and complete; otherwise take
     * the best non-cooling complete line in health order. If every line is
     * cooling, take the soonest-recovering one so an outage cannot lock the
     * app out permanently.
     */
    fun chooseLine(
        lines: List<BikaRouteLine>,
        health: RouteHealth,
        preferredLine: String? = null,
        now: Long = System.currentTimeMillis(),
    ): BikaRouteLine? {
        val complete = lines.filter { it.isComplete }
        if (complete.isEmpty()) return null
        val preferred = preferredLine?.trim()?.lowercase(Locale.ROOT)
        if (preferred != null) {
            complete.firstOrNull { it.name == preferred && !health.isCooling(it.name, now) }?.let { return it }
        }
        val ordered = health.ordered(complete.map { it.name }, now)
        val healthyName = ordered.firstOrNull { !health.isCooling(it, now) }
        val chosenName = healthyName ?: ordered.firstOrNull()
        return complete.firstOrNull { it.name == chosenName } ?: complete.first()
    }

    fun chooseIps(
        ips: List<String>,
        ipHealth: RouteHealth,
        now: Long = System.currentTimeMillis(),
    ): List<String> = ipHealth.ordered(ips, now)

    private class MutableLine(val name: String) {
        val apiIps = mutableListOf<String>()
        val imageIps = mutableListOf<String>()
    }
}
