package com.shizq.bika.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SearchSyncBridgeTest {
    @Test
    fun jmFilterIsDecodedFromTheNativeSearchUrl() {
        assertEquals(
            "初音未来",
            jmSearchQueryFromUrl("http://localhost/search?filter=%E5%88%9D%E9%9F%B3%E6%9C%AA%E6%9D%A5&page=1"),
        )
        assertEquals("foo bar", jmSearchQueryFromUrl("http://localhost/search?filter=foo+bar"))
        assertNull(jmSearchQueryFromUrl("http://localhost/search?page=1"))
        assertNull(jmSearchQueryFromUrl("http://evil.example/search?filter=x"))
    }

    @Test
    fun pixivSearchKeywordIsDecodedFromTheNativeRoute() {
        assertEquals(
            "初音ミク",
            pixivSearchQueryFromUrl(
                "https://localhost/search/%E5%88%9D%E9%9F%B3%E3%83%9F%E3%82%AF",
            ),
        )
        assertNull(pixivSearchQueryFromUrl("https://localhost/search_novel/abc"))
        assertNull(pixivSearchQueryFromUrl("https://localhost/search/a/b"))
        assertNull(pixivSearchQueryFromUrl("https://example.com/search/abc"))
    }
}
