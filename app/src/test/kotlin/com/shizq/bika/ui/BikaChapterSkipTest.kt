package com.shizq.bika.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BikaChapterSkipTest {
    private val chapters = listOf(
        BikaUnifiedChapter(id = "1", order = 1, title = "第一话", updatedAt = ""),
        BikaUnifiedChapter(id = "2", order = 2, title = "第二话", updatedAt = ""),
        BikaUnifiedChapter(id = "3", order = 3, title = "第三话", updatedAt = ""),
        BikaUnifiedChapter(id = "4", order = 4, title = "第四话", updatedAt = ""),
    )

    private fun next(
        order: Int,
        skipRead: Boolean,
        progress: Map<String, Int>,
        totals: Map<String, Int>,
    ): BikaUnifiedChapter? = nextBikaChapterForReader(
        chapters = chapters,
        currentOrder = order,
        comicId = "comic",
        skipRead = skipRead,
        progressOf = { progress[it] ?: 0 },
        totalPagesOf = { totals[it] ?: 0 },
    )

    @Test
    fun skipReadSkipsOnlyFullyReadNextChapter() {
        val next = next(
            order = 1,
            skipRead = true,
            progress = mapOf("bika:comic:2" to 12, "bika:comic:3" to 4),
            totals = mapOf("bika:comic:2" to 12, "bika:comic:3" to 20),
        )

        assertEquals(3, next?.order)
    }

    @Test
    fun skipReadDoesNotSkipChapterWithUnknownTotal() {
        val next = next(
            order = 1,
            skipRead = true,
            progress = mapOf("bika:comic:2" to 12, "bika:comic:3" to 20),
            totals = mapOf("bika:comic:3" to 20),
        )

        assertEquals(2, next?.order)
    }

    @Test
    fun skipReadReturnsNullAfterLastChapter() {
        val next = next(
            order = 4,
            skipRead = true,
            progress = emptyMap(),
            totals = emptyMap(),
        )

        assertNull(next)
    }
}
