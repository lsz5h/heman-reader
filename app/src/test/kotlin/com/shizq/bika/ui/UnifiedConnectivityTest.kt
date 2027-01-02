package com.shizq.bika.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class UnifiedConnectivityTest {
    @Test
    fun offlineReplacesLowLevelException() {
        assertEquals(
            UnifiedConnectivity.OFFLINE_MESSAGE,
            networkErrorMessage(
                online = false,
                raw = "Failed to connect to /104.18.37.76:443",
                fallback = "请求失败，请稍后重试",
            ),
        )
    }

    @Test
    fun offlineKeepMessageIsUsedForLoadMore() {
        assertEquals(
            UnifiedConnectivity.OFFLINE_KEEP_MESSAGE,
            networkErrorMessage(
                online = false,
                raw = "timeout",
                fallback = "加载下一段失败，请稍后重试",
                offlineText = UnifiedConnectivity.OFFLINE_KEEP_MESSAGE,
            ),
        )
    }

    @Test
    fun onlineKeepsTrimmedRawMessageAndFallback() {
        assertEquals(
            "HTTP 502",
            networkErrorMessage(online = true, raw = "  HTTP 502  ", fallback = "fallback"),
        )
        assertEquals(
            "fallback",
            networkErrorMessage(online = true, raw = "   ", fallback = "fallback"),
        )
    }
}
