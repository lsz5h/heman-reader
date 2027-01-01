package com.shizq.bika.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UnifiedDiscoverOptionsTest {
    @Test
    fun bikaChannelsKeepSpecialDestinationsAndExcludeOfflineOrRankingEntries() {
        val options = buildBikaChannelOptions()

        assertTrue(options.any { it.id == "collection" && it.label == "推荐" })
        assertTrue(options.any { it.id == "recent" && it.label == "最近更新" })
        assertTrue(options.any { it.id == "random" && it.label == "随机本子" })
        assertTrue(options.any { it.id == "topic:全彩" })
        assertTrue(options.any { it.id == "topic:同人" })
        assertFalse(options.any { it.label == "排行榜" })
        assertFalse(options.any { it.label == "留言板" })
        assertEquals(options.size, options.map { it.id }.distinct().size)
    }

    @Test
    fun rankingModesMatchTheModesEachSourceCanActuallyServe() {
        assertEquals(listOf("H24", "D7", "D30"), bikaRankingOptions.map { it.id })
        assertEquals(listOf("mp_w", "mv_m", "mv"), jmRankingOptions.map { it.id })
        assertEquals(
            listOf("day", "week", "month", "day_male"),
            pixivRankingOptions.map { it.id },
        )
    }

    @Test
    fun fallbackChannelsRemainUsableBeforeRemoteChannelListsArrive() {
        val jm = jmFallbackChannelOptions
        assertTrue(jm.any { it.id == "category:" && it.label == "最新A漫" })
        assertTrue(jm.any { it.id == "category:hanman" })
        assertEquals(jm.size, jm.map { it.id }.distinct().size)

        val pixiv = pixivFallbackChannelOptions
        assertTrue(pixiv.isNotEmpty())
        assertTrue(pixiv.all { it.id.startsWith("tag:") && it.label.startsWith("#") })
        assertEquals(pixiv.size, pixiv.map { it.id }.distinct().size)
    }

    @Test
    fun defaultDiscoveryStateStartsOnWeeklyRankingsForAllSources() {
        val state = UnifiedDiscoverUiState()

        assertEquals(UnifiedSource.BIKA, state.source)
        assertEquals(DiscoverSection.RANKING, state.section)
        assertEquals("D7", state.bika.selectedRankingId)
        assertEquals("mp_w", state.jm.selectedRankingId)
        assertEquals("week", state.pixiv.selectedRankingId)
        assertTrue(state.bika.channelOptions.isNotEmpty())
        assertTrue(state.jm.channelOptions.isNotEmpty())
        assertTrue(state.pixiv.channelOptions.isNotEmpty())
    }
}
