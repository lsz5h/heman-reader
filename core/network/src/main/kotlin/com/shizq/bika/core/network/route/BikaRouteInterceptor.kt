package com.shizq.bika.core.network.route

import com.shizq.bika.core.network.BikaEndpoints
import com.shizq.bika.core.network.dns.BikaRouteManager
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Records Bika API request health on the shared OkHttp client. Only the API
 * host is tracked; image/CDN requests use BikaImageHosts and DirectDns.
 */
class BikaRouteInterceptor(
    private val routeManager: BikaRouteManager,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.url.host.equals(BikaEndpoints.API_HOST, ignoreCase = true)) {
            return chain.proceed(request)
        }
        val started = System.nanoTime()
        return try {
            val response = chain.proceed(request)
            if (response.code == 429 || response.code >= 500) {
                routeManager.recordApiFailure()
            } else {
                val elapsed = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
                routeManager.recordApiSuccess(elapsed)
            }
            response
        } catch (e: IOException) {
            if (!chain.call().isCanceled()) routeManager.recordApiFailure()
            throw e
        }
    }
}
