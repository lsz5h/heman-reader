package com.shizq.bika.core.network.dns

import android.content.Context
import com.shizq.bika.core.coroutine.ApplicationScope
import com.shizq.bika.core.datastore.UserPreferencesDataSource
import com.shizq.bika.core.network.route.RouteHealth
import dagger.hilt.android.qualifiers.ApplicationContext
import jakarta.inject.Inject
import jakarta.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Automatic route selection for Bika's DNS lines.
 *
 * A line is a pair of API IP + image IP for one carrier (unicom/telecom/...).
 * Health is tracked per line and per IP; a failed line is briefly cooled down
 * and the next read request switches to the best remaining line. The chosen
 * API IP, image IP and active line are persisted atomically through DataStore
 * so the app-channel header and DirectDns stay consistent.
 */
@Singleton
class BikaRouteManager @Inject constructor(
    private val userPreferencesDataSource: UserPreferencesDataSource,
    private val dnsHostResolver: DnsHostResolver,
    @ApplicationScope private val scope: CoroutineScope,
    @ApplicationContext context: Context,
) {
    private companion object {
        const val PREFS = "bika_route_auto"
        const val KEY_AUTO = "auto"
        const val CANDIDATE_TTL_MS = 30 * 60 * 1000L
        const val DEFAULT_LINE = "telecom"
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Volatile
    private var autoMode: Boolean = prefs.getBoolean(KEY_AUTO, true)

    private val lineHealth = RouteHealth()
    private val ipHealth = RouteHealth()
    private val candidatesLock = Mutex()
    private val switchLock = Mutex()
    private val connectionResets = CopyOnWriteArrayList<() -> Unit>()

    @Volatile
    private var candidates: List<ResolvedDnsHost> = emptyList()
    @Volatile
    private var candidatesAt: Long = 0L
    @Volatile
    private var overrideLine: String? = null
    @Volatile
    private var overrideApiIps: List<String> = emptyList()
    @Volatile
    private var overrideImageIps: List<String> = emptyList()
    @Volatile
    private var persistedLine: String = DEFAULT_LINE
    @Volatile
    private var persistedApiIps: List<String> = emptyList()
    @Volatile
    private var persistedImageIps: List<String> = emptyList()

    init {
        scope.launch(Dispatchers.IO) {
            userPreferencesDataSource.userData
                .map { it.network.dns }
                .distinctUntilChanged()
                .collect { dns ->
                    persistedLine = dns.activeLine.trim().lowercase(Locale.ROOT).ifEmpty { DEFAULT_LINE }
                    persistedApiIps = dns.apiDnsHosts.toList()
                    persistedImageIps = dns.imageDnsHosts.toList()
                }
        }
        scope.launch(Dispatchers.IO) { warmUpNow() }
    }

    fun isAutoMode(): Boolean = autoMode

    fun currentLineName(): String =
        if (autoMode) overrideLine ?: persistedLine else persistedLine

    /** Non-null only when auto mode has already picked and applied a line. */
    fun activeLineOverride(): String? = if (autoMode) overrideLine else null

    fun currentApiIp(): String? =
        if (autoMode) overrideApiIps.firstOrNull() ?: persistedApiIps.firstOrNull()
        else persistedApiIps.firstOrNull()

    fun currentImageIp(): String? =
        if (autoMode) overrideImageIps.firstOrNull() ?: persistedImageIps.firstOrNull()
        else persistedImageIps.firstOrNull()

    /** Non-null only while auto mode owns the currently selected line. */
    fun activeApiIps(): List<String>? =
        if (autoMode && overrideLine != null) overrideApiIps else null

    fun activeImageIps(): List<String>? =
        if (autoMode && overrideLine != null) overrideImageIps else null

    /** Clients register an idle-connection eviction hook so a line switch is immediate. */
    fun registerConnectionReset(action: () -> Unit) {
        connectionResets.add(action)
    }

    fun setAutoMode(enabled: Boolean) {
        if (autoMode == enabled) return
        autoMode = enabled
        prefs.edit().putBoolean(KEY_AUTO, enabled).apply()
        if (enabled) {
            scope.launch(Dispatchers.IO) { warmUpNow() }
        } else {
            overrideLine = null
            overrideApiIps = emptyList()
            overrideImageIps = emptyList()
        }
    }

    fun recordApiSuccess(elapsedMs: Long) {
        if (!autoMode) return
        val line = currentLineName()
        lineHealth.recordSuccess(line, elapsedMs)
        val activeIp = overrideApiIps.firstOrNull() ?: persistedApiIps.firstOrNull()
        activeIp?.let { ipHealth.recordSuccess(it, elapsedMs) }
    }

    fun recordApiFailure() {
        if (!autoMode) return
        val now = System.currentTimeMillis()
        val line = currentLineName()
        lineHealth.recordFailure(line, now)
        val activeIp = overrideApiIps.firstOrNull() ?: persistedApiIps.firstOrNull()
        activeIp?.let { ipHealth.recordFailure(it, now) }
    }

    /** Called before every Bika read; if the current line is cooling, switch first. */
    suspend fun beforeRead() {
        if (!autoMode) return
        val now = System.currentTimeMillis()
        if (!lineHealth.isCooling(currentLineName(), now)) return
        switchLock.withLock { ensureHealthyLineLocked(now) }
    }

    /** Marks the current line cooling and moves to the next healthy line. */
    suspend fun switchAfterFailure(): Boolean {
        if (!autoMode) return false
        return switchLock.withLock {
            val failed = currentLineName()
            val now = System.currentTimeMillis()
            lineHealth.recordFailure(failed, now)
            val activeIp = overrideApiIps.firstOrNull() ?: persistedApiIps.firstOrNull()
            activeIp?.let { ipHealth.recordFailure(it, now) }
            ensureHealthyLineLocked(now)
        }
    }

    /**
     * Select a line (preferring DataStore's current line) when auto mode starts
     * or after a process restart. Public so settings can await the first pick.
     */
    suspend fun warmUpNow() {
        if (!autoMode) return
        val dns = runCatching { userPreferencesDataSource.userData.first().network.dns }.getOrNull()
        if (dns != null) {
            persistedLine = dns.activeLine.trim().lowercase(Locale.ROOT).ifEmpty { DEFAULT_LINE }
            persistedApiIps = dns.apiDnsHosts.toList()
            persistedImageIps = dns.imageDnsHosts.toList()
        }
        switchLock.withLock {
            val now = System.currentTimeMillis()
            val hosts = ensureCandidates(force = false)
            val lines = BikaRoutePlanner.lines(hosts)
            val chosen = BikaRoutePlanner.chooseLine(
                lines = lines,
                health = lineHealth,
                preferredLine = persistedLine,
                now = now,
            ) ?: return
            if (overrideLine == chosen.name) return
            applyLine(chosen, now)
        }
    }

    private suspend fun ensureHealthyLineLocked(now: Long): Boolean {
        val failedLine = currentLineName()
        var hosts = ensureCandidates(force = false)
        var lines = BikaRoutePlanner.lines(hosts)
        var chosen = BikaRoutePlanner.chooseLine(
            lines = lines,
            health = lineHealth,
            preferredLine = null,
            now = now,
        )
        if (chosen == null || chosen.name == failedLine) {
            // The cached IP list may be stale; refresh once before giving up.
            hosts = ensureCandidates(force = true)
            lines = BikaRoutePlanner.lines(hosts)
            chosen = BikaRoutePlanner.chooseLine(
                lines = lines,
                health = lineHealth,
                preferredLine = null,
                now = now,
            )
        }
        if (chosen == null || chosen.name == failedLine) return false
        applyLine(chosen, now)
        return true
    }

    private fun applyLine(line: BikaRouteLine, now: Long) {
        val api = BikaRoutePlanner.chooseIps(line.apiIps, ipHealth, now).ifEmpty { line.apiIps }.first()
        val image = BikaRoutePlanner.chooseIps(line.imageIps, ipHealth, now).ifEmpty { line.imageIps }.first()
        overrideLine = line.name
        overrideApiIps = listOf(api)
        overrideImageIps = listOf(image)
        connectionResets.forEach { action -> runCatching { action() } }
        scope.launch(Dispatchers.IO) {
            val current = runCatching { userPreferencesDataSource.userData.first().network.dns }.getOrNull()
            if (current != null &&
                current.activeLine.trim().lowercase(Locale.ROOT) == line.name &&
                current.apiDnsHosts == setOf(api) &&
                current.imageDnsHosts == setOf(image)
            ) {
                return@launch
            }
            userPreferencesDataSource.updateDnsSettings(
                apiDns = setOf(api),
                imageDns = setOf(image),
                activeDnsLine = line.name,
            )
        }
    }

    private suspend fun ensureCandidates(force: Boolean): List<ResolvedDnsHost> {
        val cached = candidates
        if (!force && cached.isNotEmpty() && System.currentTimeMillis() - candidatesAt <= CANDIDATE_TTL_MS) {
            return cached
        }
        return candidatesLock.withLock {
            val current = candidates
            val now = System.currentTimeMillis()
            if (!force && current.isNotEmpty() && now - candidatesAt <= CANDIDATE_TTL_MS) {
                return@withLock current
            }
            val fresh = runCatching { dnsHostResolver.resolveHosts() }.getOrNull().orEmpty()
            if (fresh.isNotEmpty()) {
                candidates = fresh
                candidatesAt = now
                fresh
            } else {
                // A stale list is better than no candidate at all.
                cached
            }
        }
    }
}
