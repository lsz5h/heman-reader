package com.shizq.bika.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchKeywordPlannerTest {
    @Test
    fun suggestionLabelsUseOneCanonicalLanguage() {
        assertEquals(
            listOf("原神", "初音未来", "蔚蓝档案", "Fate/stay night", "葬送的芙莉莲", "同人"),
            SearchKeywordPlanner.suggestedLabels,
        )
        assertTrue(SearchKeywordPlanner.suggestedLabels.none { it == "初音ミク" || it == "韩漫" })
    }

    @Test
    fun mikuUsesTheRightPrimaryQueryPerSource() {
        val plan = SearchKeywordPlanner.plan("初音ミク")
        assertEquals("初音未来", plan.canonicalQuery)
        assertEquals("初音未来", plan.primaryFor(UnifiedSource.BIKA))
        assertEquals("初音未来", plan.primaryFor(UnifiedSource.JM))
        assertEquals("初音ミク", plan.primaryFor(UnifiedSource.PIXIV))
        assertTrue(plan.queriesFor(UnifiedSource.PIXIV).size > 1)
    }

    @Test
    fun aliasesIgnoreCaseWidthAndExtraSpaces() {
        val miku = SearchKeywordPlanner.plan("  ＨＡＴＳＵＮＥ　ＭＩＫＵ ")
        assertEquals("初音未来", miku.canonicalQuery)
        assertEquals("初音ミク", miku.primaryFor(UnifiedSource.PIXIV))
        assertEquals("蔚蓝档案", SearchKeywordPlanner.plan("ブルーアーカイブ").canonicalQuery)
        assertEquals("蔚蓝档案", SearchKeywordPlanner.plan("Blue Archive").canonicalQuery)
        assertEquals("蔚蓝档案", SearchKeywordPlanner.plan("蔚藍檔案").canonicalQuery)
        assertEquals("葬送的芙莉莲", SearchKeywordPlanner.plan("葬送のフリーレン").canonicalQuery)
        assertEquals("Fate/stay night", SearchKeywordPlanner.plan("fsn").canonicalQuery)
    }

    @Test
    fun unknownQueriesPassThroughUnchanged() {
        val plan = SearchKeywordPlanner.plan("  自定义   关键词 ")
        assertEquals("自定义 关键词", plan.canonicalQuery)
        UnifiedSource.entries.forEach { source ->
            assertEquals(plan.canonicalQuery, plan.primaryFor(source))
        }
    }

    @Test
    fun blueArchiveUsesJapaneseTagsOnPixivAndChineseOnBikaAndJm() {
        val plan = SearchKeywordPlanner.plan("蔚蓝档案")
        assertEquals("蔚蓝档案", plan.primaryFor(UnifiedSource.BIKA))
        assertEquals("蔚蓝档案", plan.primaryFor(UnifiedSource.JM))
        assertEquals("ブルーアーカイブ", plan.primaryFor(UnifiedSource.PIXIV))
    }

    @Test
    fun everySuggestionResolvesToItself() {
        SearchKeywordPlanner.suggestedLabels.forEach { label ->
            assertEquals(label, SearchKeywordPlanner.plan(label).canonicalQuery)
        }
    }
}
