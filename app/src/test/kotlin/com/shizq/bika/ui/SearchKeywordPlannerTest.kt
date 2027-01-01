package com.shizq.bika.ui

import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchKeywordPlannerTest {
    @BeforeTest
    fun loadBundledDictionary() {
        val candidates = listOf(
            File("src/main/assets/search_aliases.json"),
            File("app/src/main/assets/search_aliases.json"),
        )
        val asset = candidates.firstOrNull { it.isFile }
            ?: error("search_aliases.json not found from ${File(".").absolutePath}")
        SearchKeywordPlanner.loadFromJson(asset.readText(Charsets.UTF_8))
    }

    @Test
    fun suggestionLabelsUseOneCanonicalLanguage() {
        assertEquals(
            listOf("原神", "初音未来", "蔚蓝档案", "Fate/stay night", "葬送的芙莉莲", "同人"),
            SearchKeywordPlanner.suggestedLabels,
        )
        assertTrue(SearchKeywordPlanner.suggestedLabels.none { it == "初音ミク" || it == "韩漫" })
    }

    @Test
    fun bundledDictionaryCoversManyIps() {
        val candidates = SearchKeywordPlanner.candidates("鬼灭")
        assertTrue(candidates.any { it.display == "鬼灭之刃" }, "candidates=$candidates")
        val miku = SearchKeywordPlanner.candidates("初音")
        assertEquals("初音未来", miku.first().display)
        assertTrue(
            SearchKeywordPlanner.candidates("frieren").any { it.display == "葬送的芙莉莲" },
            "frieren alias should be type-ahead searchable",
        )
        assertTrue(
            SearchKeywordPlanner.candidates("进击").any { it.display == "进击的巨人" },
        )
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
        assertEquals("Fate/stay night", SearchKeywordPlanner.plan("fate stay night").canonicalQuery)
        assertEquals("鬼灭之刃", SearchKeywordPlanner.plan("kimetsu no yaiba").canonicalQuery)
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
    fun frierenUsesJapaneseTitleOnPixiv() {
        val plan = SearchKeywordPlanner.plan("frieren")
        assertEquals("葬送的芙莉莲", plan.canonicalQuery)
        assertEquals("葬送的芙莉莲", plan.primaryFor(UnifiedSource.BIKA))
        assertEquals("葬送のフリーレン", plan.primaryFor(UnifiedSource.PIXIV))
    }

    @Test
    fun everySuggestionResolvesToItself() {
        SearchKeywordPlanner.suggestedLabels.forEach { label ->
            assertEquals(label, SearchKeywordPlanner.plan(label).canonicalQuery)
        }
    }

    @Test
    fun ambiguousAliasIsNotAutoGuessedButCandidateCanBeChosenById() {
        // fma is an AniList synonym shared by both the base FMA entry and Brotherhood.
        assertTrue(SearchKeywordPlanner.isAmbiguous("fma"))
        assertEquals("fma", SearchKeywordPlanner.plan("fma").canonicalQuery)

        val candidates = SearchKeywordPlanner.candidates("fma")
        assertTrue(candidates.size >= 2, "expected ambiguous candidates, got $candidates")
        assertTrue(candidates.all { it.display.contains("炼金术师") }, "unexpected fma candidates: $candidates")
        val chosen = candidates.first()
        val plan = SearchKeywordPlanner.planById(chosen.id)
        assertNotNull(plan)
        assertEquals(chosen.display, plan.canonicalQuery)
        assertFalse(plan.canonicalQuery == "fma")
        // Punctuation-insensitive lookup still resolves a canonical label whose display has brackets.
        assertEquals("【我推的孩子】", SearchKeywordPlanner.plan("我推的孩子").canonicalQuery)
    }

    @Test
    fun shortGenericAliasIsCandidateOnly() {
        // Short exact aliases are intentionally not auto-applied from free text;
        // tapping the candidate uses the id-based plan instead.
        val candidates = SearchKeywordPlanner.candidates("死神")
        assertTrue(candidates.any { it.display == "死神" || it.display.contains("死神") })
    }

    @Test
    fun aTypoProducesAFuzzyCandidateWithoutAutoSearchingIt() {
        val candidates = SearchKeywordPlanner.candidates("frierem")
        val match = candidates.firstOrNull { it.display == "葬送的芙莉莲" }
        assertNotNull(match, "typo candidates=$candidates")
        assertTrue(match.fuzzy)
        assertEquals("frierem", SearchKeywordPlanner.plan("frierem").canonicalQuery)

        val chosen = SearchKeywordPlanner.planById(match.id)
        assertNotNull(chosen)
        assertEquals("葬送的芙莉莲", chosen.canonicalQuery)
        assertEquals("葬送のフリーレン", chosen.primaryFor(UnifiedSource.PIXIV))
    }

    @Test
    fun curatedCharactersAuthorsAndTagsAreTypedAndUseSourceWords() {
        val frieren = SearchKeywordPlanner.candidates("芙莉莲")
            .firstOrNull { it.display == "芙莉莲" }
        assertNotNull(frieren, "character candidates should include 芙莉莲")
        assertEquals("character", frieren.kind)

        assertTrue(
            SearchKeywordPlanner.candidates("藤本").any {
                it.display == "藤本树" && it.kind == "author"
            },
        )
        val tag = SearchKeywordPlanner.candidates("白发")
            .firstOrNull { it.display == "白发" }
        assertNotNull(tag)
        assertEquals("tag", tag.kind)
        val tagPlan = SearchKeywordPlanner.planById(tag.id)
        assertEquals("白发", tagPlan?.primaryFor(UnifiedSource.BIKA))
        assertEquals("白髪", tagPlan?.primaryFor(UnifiedSource.PIXIV))
        assertEquals("角色", SearchKeywordPlanner.kindLabel("character"))
        assertEquals("标签", SearchKeywordPlanner.kindLabel("tag"))
    }

    @Test
    fun adjacentTranspositionIsOneFuzzyEdit() {
        assertEquals(1, editDistanceWithin("frierem", "frieren", 2))
        assertEquals(1, editDistanceWithin("miku", "mkiu", 1))
        assertEquals(2, editDistanceWithin("ab", "cd", 1))
    }

    @Test
    fun multiChipIntentUsesServerAndForPixivAndBaseQueryForJmAndBika() {
        val work = SearchKeywordPlanner.chipForQuery("葬送的芙莉莲")
        val tag = SearchKeywordPlanner.chipForQuery("白发")
        assertNotNull(work)
        assertNotNull(tag)
        val intent = SearchIntent(listOf(tag, work))

        // A work chip becomes the base even when a tag was selected first.
        assertEquals(work.key, intent.main.key)
        assertEquals("葬送のフリーレン 白髪", intent.serverQueryFor(UnifiedSource.PIXIV))
        assertEquals("葬送的芙莉莲", intent.serverQueryFor(UnifiedSource.JM))
        assertEquals("葬送的芙莉莲", intent.serverQueryFor(UnifiedSource.BIKA))
        assertTrue(intent.usesClientFilter(UnifiedSource.JM))
        assertTrue(intent.usesClientFilter(UnifiedSource.BIKA))
        assertFalse(intent.usesClientFilter(UnifiedSource.PIXIV))
        assertEquals(listOf(tag.key), intent.tagFilters.map { it.key })
        val bikaItem = UnifiedSearchItem(
            source = UnifiedSource.BIKA,
            id = "1",
            title = "葬送的芙莉莲",
            author = "作者",
            tags = listOf("白发"),
        )
        assertTrue(intent.matches(bikaItem, UnifiedSource.BIKA))
        assertFalse(intent.matches(bikaItem.copy(tags = listOf("全彩")), UnifiedSource.BIKA))

        // JM's tag chip is verified through its separate tag result set;
        // metadata filtering only checks the remaining non-tag chips.
        assertTrue(
            intent.matches(
                bikaItem.copy(
                    source = UnifiedSource.JM,
                    title = "葬送的芙莉莲",
                    tags = emptyList(),
                    description = null,
                ),
                UnifiedSource.JM,
            ),
        )
    }

    @Test
    fun singleChipAndRawUnknownChipKeepTheirIntendedScope() {
        val single = SearchKeywordPlanner.chipForQuery("frieren")
        assertNotNull(single)
        assertEquals("葬送的芙莉莲", single.display)
        assertEquals("anime", single.kind)
        val singleIntent = SearchIntent(listOf(single))
        assertFalse(singleIntent.usesClientFilter(UnifiedSource.JM))
        assertEquals("葬送のフリーレン", singleIntent.serverQueryFor(UnifiedSource.PIXIV))

        val raw = SearchKeywordPlanner.chipForQuery("frierem")
        assertNotNull(raw)
        assertEquals("frierem", raw.display)
        assertNull(raw.kind)
        assertFalse(raw.plan.matchesText("葬送的芙莉莲"))
    }
}
