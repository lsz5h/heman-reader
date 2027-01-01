package com.shizq.bika.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil3.SingletonImageLoader
import coil3.request.CachePolicy

/**
 * Applies the global image cache mode to Coil's singleton loader and exposes
 * the effective state so the two persistent WebViews can follow it too.
 */
object UnifiedCachePolicy {
    var diskCacheAllowed by mutableStateOf(true)
        private set

    @Volatile
    private var lastAppliedKey: String? = null

    @Synchronized
    fun apply(context: Context, force: Boolean = false) {
        val mode = UnifiedRouting.cacheMode
        val allowed = when (mode) {
            UnifiedCacheMode.AUTO -> true
            UnifiedCacheMode.WIFI_ONLY -> isOnWifi(context)
            UnifiedCacheMode.OFF -> false
        }
        diskCacheAllowed = allowed
        val key = "${mode.name}:$allowed"
        if (!force && key == lastAppliedKey) return

        val loader = runCatching { SingletonImageLoader.get(context) }.getOrNull() ?: return
        val policy = if (allowed) CachePolicy.ENABLED else CachePolicy.DISABLED
        val replacement = runCatching {
            loader.newBuilder()
                .diskCachePolicy(policy)
                .networkCachePolicy(policy)
                .build()
        }.getOrNull()
        if (replacement != null) {
            SingletonImageLoader.setUnsafe(replacement)
        }
        if (!allowed && mode == UnifiedCacheMode.OFF) {
            runCatching { loader.diskCache?.clear() }
        }
        lastAppliedKey = key
    }

    fun isOnWifi(context: Context): Boolean {
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
