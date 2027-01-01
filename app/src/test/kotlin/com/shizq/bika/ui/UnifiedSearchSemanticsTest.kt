package com.shizq.bika.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class UnifiedSearchSemanticsTest {
    private fun workChip(): SearchChip {
        val plan = SearchQueryPlan(
            canonicalQuery = "蔚蓝档案",
            sourceQueries = mapOf(
                UnifiedSource.BIKA to listOf("蔚蓝档案"),
                UnifiedSource.JM to listOf("蔚蓝档案"),
                UnifiedSource.PIXIV to listOf("ブルーアーカイブ"),
            ),
            kind = "game",
            matchKeys = setOf("蔚蓝档案"),
        )
        return SearchChip(
            key = SearchKeywordPlanner.chipKey("蔚蓝档案", "game", false),
            display = "蔚蓝档案",
            kind = "game",
            plan = plan,
        )
    }

    private fun pixivItem(title: String = "🎄") = UnifiedSearchItem(
        source = UnifiedSource.PIXIV,
        id = "pixiv-1",
        title = title,
        author = "kieed",
    )

    @Test
    fun languageFilterIsScopedAwayFromPixivAndMatchesBikaTranslationTeam() {
        val language = SearchKeywordPlanner.chipForQuery("中文")
        assertNotNull(language)
        assertEquals(SEARCH_KIND_LANGUAGE, language.kind)
        assertEquals(setOf(UnifiedSource.BIKA, UnifiedSource.JM), language.sourceScope)

        val intent = SearchIntent(listOf(workChip(), language))

        assertTrue(intent.usesClientFilter(UnifiedSource.BIKA))
        assertTrue(intent.usesClientFilter(UnifiedSource.JM))
        assertFalse(intent.usesClientFilter(UnifiedSource.PIXIV))
        assertEquals("ブルーアーカイブ", intent.serverQueryFor(UnifiedSource.PIXIV))
        val languageOnly = SearchIntent(listOf(language))
        assertTrue(languageOnly.usesClientFilter(UnifiedSource.BIKA))
        assertTrue(languageOnly.usesClientFilter(UnifiedSource.JM))

        // A textless Pixiv illustration must survive a "中文" chip added for Bika.
        assertTrue(intent.matches(pixivItem(), UnifiedSource.PIXIV))

        val translated = UnifiedSearchItem(
            source = UnifiedSource.BIKA,
            id = "bika-1",
            title = "普通标题",
            author = "作者",
            chineseTeam = "星塔旅人汉化组、Liane个人汉化",
        )
        assertTrue(intent.matches(translated, UnifiedSource.BIKA))
        assertFalse(
            intent.matches(
                translated.copy(chineseTeam = "", tags = listOf("全彩")),
                UnifiedSource.BIKA,
            ),
        )
    }

    @Test
    fun authorAndTeamChipsMatchOnlyTheirStructuredFieldsAndOriginSource() {
        val author = SearchKeywordPlanner.chipForAuthor("画师甲", UnifiedSource.BIKA)
        val team = SearchKeywordPlanner.chipForTeam("星塔旅人汉化组", UnifiedSource.BIKA)
        assertNotNull(author)
        assertNotNull(team)
        assertEquals(SEARCH_FIELD_AUTHOR, author.field)
        assertEquals(SEARCH_FIELD_TEAM, team.field)
        assertEquals(setOf(UnifiedSource.BIKA), author.sourceScope)
        assertEquals(setOf(UnifiedSource.BIKA), team.sourceScope)

        val intent = SearchIntent(listOf(workChip(), author, team))
        assertTrue(intent.usesClientFilter(UnifiedSource.BIKA))
        assertFalse(intent.usesClientFilter(UnifiedSource.PIXIV))
        assertEquals("ブルーアーカイブ", intent.serverQueryFor(UnifiedSource.PIXIV))

        val match = UnifiedSearchItem(
            source = UnifiedSource.BIKA,
            id = "bika-1",
            title = "蔚蓝档案",
            author = "画师甲",
            chineseTeam = "星塔旅人汉化组",
        )
        assertTrue(intent.matches(match, UnifiedSource.BIKA))
        assertFalse(intent.matches(match.copy(author = "别的画师"), UnifiedSource.BIKA))
        assertFalse(intent.matches(match.copy(chineseTeam = "别的汉化组"), UnifiedSource.BIKA))
    }

    @Test
    fun semanticAliasesMatchEquivalentTagWording() {
        val uncensored = SearchKeywordPlanner.chipForQuery("无修正")
        assertNotNull(uncensored)
        assertEquals(SEARCH_KIND_SEMANTIC, uncensored.kind)
        assertEquals("无码", uncensored.display)

        val intent = SearchIntent(listOf(workChip(), uncensored))
        val item = UnifiedSearchItem(
            source = UnifiedSource.BIKA,
            id = "bika-1",
            title = "蔚蓝档案",
            author = "作者",
        )
        assertTrue(intent.matches(item.copy(tags = listOf("无码")), UnifiedSource.BIKA))
        assertFalse(intent.matches(item.copy(tags = listOf("全彩")), UnifiedSource.BIKA))
    }

    @Test
    fun englishChineseAliasWinsOverDictionaryTagAndDoesNotQueryPixivAlone() {
        val chinese = SearchKeywordPlanner.chipForQuery("chinese")
        assertNotNull(chinese)
        assertEquals("中文", chinese.display)
        assertEquals(SEARCH_KIND_LANGUAGE, chinese.kind)
        assertEquals(SEARCH_FIELD_LANGUAGE, chinese.field)
        assertEquals(setOf(UnifiedSource.BIKA, UnifiedSource.JM), chinese.sourceScope)
        assertEquals("中文", chinese.plan.canonicalQuery)
        assertEquals(listOf("中文"), chinese.plan.queriesFor(UnifiedSource.BIKA))

        val intent = SearchIntent(listOf(chinese))
        assertTrue(intent.appliesTo(UnifiedSource.BIKA))
        assertTrue(intent.appliesTo(UnifiedSource.JM))
        assertFalse(intent.appliesTo(UnifiedSource.PIXIV))
        assertEquals("中文", intent.serverQueryFor(UnifiedSource.BIKA))
        assertEquals("", intent.serverQueryFor(UnifiedSource.PIXIV))
        assertTrue(intent.variantsFor(UnifiedSource.PIXIV).isEmpty())
        assertTrue(intent.usesClientFilter(UnifiedSource.BIKA))
    }

    @Test
    fun loneCreatorChipIsVerifiedAgainstItsStructuredField() {
        val team = SearchKeywordPlanner.chipForTeam("LC整合汉化组", UnifiedSource.BIKA)
        assertNotNull(team)
        val intent = SearchIntent(listOf(team))
        assertTrue(intent.usesClientFilter(UnifiedSource.BIKA))
        assertFalse(intent.appliesTo(UnifiedSource.JM))

        val translated = UnifiedSearchItem(
            source = UnifiedSource.BIKA,
            id = "bika-1",
            title = "普通标题",
            author = "作者",
            chineseTeam = "LC整合汉化组",
        )
        assertTrue(intent.matches(translated, UnifiedSource.BIKA))
        assertFalse(intent.matches(translated.copy(chineseTeam = "别的汉化组"), UnifiedSource.BIKA))
    }

    @Test
    fun creatorNamesSplitOnCommonSeparators() {
        assertEquals(
            listOf("星塔旅人汉化组", "Liane个人汉化", "初雪個人漢化", "A", "B"),
            SearchKeywordPlanner.splitCreators("星塔旅人汉化组、Liane个人汉化 / 初雪個人漢化，A|B"),
        )
    }
}
