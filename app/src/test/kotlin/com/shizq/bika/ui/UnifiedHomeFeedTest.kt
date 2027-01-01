package com.shizq.bika.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class UnifiedHomeFeedTest {
    private fun item(source: UnifiedSource, id: String) = UnifiedSearchItem(
        source = source,
        id = id,
        title = id,
        author = "author",
        coverUrl = null,
        category = null,
        mediaKind = null,
    )

    private fun section(source: UnifiedSource, vararg ids: String) = UnifiedHomeSection(
        title = source.name,
        source = source,
        items = ids.map { item(source, it) },
    )

    @Test
    fun refreshReplacesFreshSourceAndKeepsOldFailedOrEmptySources() {
        val previous = listOf(
            section(UnifiedSource.PIXIV, "old-pixiv"),
            section(UnifiedSource.JM, "old-jm"),
            section(UnifiedSource.BIKA, "old-bika"),
        )
        val incoming = mapOf(
            UnifiedSource.PIXIV to section(UnifiedSource.PIXIV, "new-pixiv"),
            UnifiedSource.JM to null,
            UnifiedSource.BIKA to section(UnifiedSource.BIKA),
        )

        val merged = mergeHomeSections(
            incoming = incoming,
            previous = previous,
            preserveMissing = true,
        )

        assertEquals(
            listOf("new-pixiv", "old-jm", "old-bika"),
            merged.flatMap { section -> section.items.map { it.id } },
        )
    }

    @Test
    fun initialLoadDropsMissingAndEmptySources() {
        val merged = mergeHomeSections(
            incoming = mapOf(
                UnifiedSource.PIXIV to section(UnifiedSource.PIXIV, "pixiv"),
                UnifiedSource.JM to null,
                UnifiedSource.BIKA to section(UnifiedSource.BIKA),
            ),
            previous = listOf(
                section(UnifiedSource.JM, "stale-jm"),
                section(UnifiedSource.BIKA, "stale-bika"),
            ),
            preserveMissing = false,
        )

        assertEquals(listOf(UnifiedSource.PIXIV), merged.map { it.source })
    }

    @Test
    fun mergedSectionsAlwaysUsePixivJmBikaOrder() {
        val merged = mergeHomeSections(
            incoming = mapOf(
                UnifiedSource.BIKA to section(UnifiedSource.BIKA, "bika"),
                UnifiedSource.JM to section(UnifiedSource.JM, "jm"),
                UnifiedSource.PIXIV to section(UnifiedSource.PIXIV, "pixiv"),
            ),
            previous = emptyList(),
            preserveMissing = true,
        )

        assertEquals(
            listOf(UnifiedSource.PIXIV, UnifiedSource.JM, UnifiedSource.BIKA),
            merged.map { it.source },
        )
    }

    @Test
    fun heroRoundRobinsAcrossSourcesAndStopsAtLimit() {
        val sections = listOf(
            section(UnifiedSource.PIXIV, "p1", "p2", "p3"),
            section(UnifiedSource.JM, "j1", "j2"),
            section(UnifiedSource.BIKA, "b1", "b2"),
        )

        val hero = buildHomeHero(sections, limit = 5)

        assertEquals(listOf("p1", "j1", "b1", "p2", "j2"), hero.map { it.id })
        assertTrue(buildHomeHero(sections, limit = 0).isEmpty())
    }

    @Test
    fun sourceTimeoutEndsWithNullInsteadOfHangingRefresh() = runTest {
        val result = loadHomeSource<String>(timeoutMs = 1_000L) {
            delay(20_000L)
            "too late"
        }

        assertNull(result)
    }

    @Test
    fun transportCancellationWhileActiveIsTreatedAsSourceFailure() = runTest {
        val result = loadHomeSource<String>(timeoutMs = 10_000L) {
            throw CancellationException("Request timeout has expired")
        }

        assertNull(result)
    }

    @Test
    fun parentCancellationStillPropagatesThroughSourceCeiling() = runTest {
        var completedNormally = false
        var result: String? = "sentinel"
        val job = launch {
            result = loadHomeSource<String>(timeoutMs = 60_000L) {
                awaitCancellation()
            }
            completedNormally = true
        }
        runCurrent()

        job.cancelAndJoin()

        assertTrue(job.isCancelled)
        assertFalse(completedNormally)
        assertEquals("sentinel", result)
    }
}
