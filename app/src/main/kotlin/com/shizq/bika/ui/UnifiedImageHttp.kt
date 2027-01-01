package com.shizq.bika.ui

import android.app.Application
import android.content.Context
import com.shizq.bika.core.network.di.ImageClient
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface UnifiedImageHttpEntryPoint {
    @ImageClient
    fun imageClient(): OkHttpClient
}

/**
 * The one native HTTP client for reader/download images. It derives from
 * Bika's @ImageClient, so it shares DirectDns, its connection pool and image
 * routing, instead of keeping a second DNS/host policy in the UI layer.
 */
object UnifiedImageHttp {
    @Volatile
    private var client: OkHttpClient? = null

    private val fallbackClient by lazy {
        buildClient(OkHttpClient())
    }

    fun init(context: Context) {
        if (client != null) return
        synchronized(this) {
            if (client != null) return
            val application = context.applicationContext as? Application ?: return
            val base = runCatching {
                EntryPointAccessors.fromApplication(
                    application,
                    UnifiedImageHttpEntryPoint::class.java,
                ).imageClient()
            }.getOrNull() ?: OkHttpClient()
            client = buildClient(base)
        }
    }

    fun client(): OkHttpClient = client ?: fallbackClient

    private fun buildClient(base: OkHttpClient): OkHttpClient = base.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()
}
