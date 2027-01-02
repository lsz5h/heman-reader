package com.shizq.bika.ui

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class UnifiedLocalLibraryTest {
    @Test
    fun favoritesRoundTripKeepsSourceMetadataAndOrder() {
        val favorites = listOf(
            UnifiedFavoriteEntry(
                source = UnifiedSource.PIXIV,
                id = "153990235",
                title = "葬フリ Log",
                author = "清水 未狐",
                coverUrl = "https://example.test/cover.jpg",
                category = null,
                mediaKind = "插画",
                addedAt = 200L,
            ),
            UnifiedFavoriteEntry(
                source = UnifiedSource.BIKA,
                id = "comic-1",
                title = "作品",
                author = "作者",
                category = "同人",
                addedAt = 100L,
            ),
        )

        val decoded = decodeFavorites(encodeFavorites(favorites))

        assertEquals(favorites, decoded)
        assertEquals(UnifiedSource.PIXIV, decoded.first().source)
        assertEquals("插画", decoded.first().mediaKind)
        assertEquals("同人", decoded.last().category)
    }

    @Test
    fun downloadTaskRoundTripKeepsChapterAndPageOfflineMetadata() {
        val request = UnifiedDownloadRequest(
            source = UnifiedSource.JM,
            workId = "123456",
            title = "测试作品",
            author = "作者",
            coverUrl = "https://example.test/cover.jpg",
            mediaKind = "漫画",
            chapterOrder = 2,
            chapterTitle = "第 2 话",
            pages = listOf(
                UnifiedDownloadPage(
                    page = 1,
                    sourceUrl = "https://example.test/1.jpg",
                    localPath = "/data/user/0/app/files/unified_downloads/a/page_0001.img",
                    jmAlbumId = "123456",
                    jmScrambleId = "220980",
                    referer = "https://www.cdnbtd.net/",
                ),
                UnifiedDownloadPage(
                    page = 2,
                    sourceUrl = "https://example.test/2.jpg",
                    referer = "https://www.cdnbtd.net/",
                ),
            ),
        )
        val task = request.toTask(now = 1234L).copy(
            status = UnifiedDownloadStatus.DOWNLOADING,
            error = null,
        )

        val decoded = decodeDownloadTasks(encodeDownloadTasks(listOf(task))).single()

        assertEquals(task.key, decoded.key)
        assertEquals("JM:123456:2", decoded.key)
        assertEquals("第 2 话", decoded.chapterTitle)
        assertEquals(UnifiedDownloadStatus.DOWNLOADING, decoded.status)
        assertEquals(2, decoded.pages.size)
        assertEquals(1, decoded.downloadedPages)
        assertEquals("220980", decoded.pages.first().jmScrambleId)
        assertEquals("https://www.cdnbtd.net/", decoded.pages.first().referer)
        assertTrue(decoded.pages.first().localPath!!.endsWith("page_0001.img"))
        assertFalse(decoded.isComplete)
    }

    @Test
    fun favoriteUpdateSnapshotRoundTripKeepsLastSeenChapters() {
        val favorite = UnifiedFavoriteEntry(
            source = UnifiedSource.BIKA,
            id = "comic-update",
            title = "追更作品",
            author = "作者",
            addedAt = 300L,
            lastKnownEpisodes = 12,
            lastKnownUpdatedAt = "2027-01-02T05:00:00Z",
        )

        val decoded = decodeFavorites(encodeFavorites(listOf(favorite))).single()

        assertEquals(12, decoded.lastKnownEpisodes)
        assertEquals("2027-01-02T05:00:00Z", decoded.lastKnownUpdatedAt)
    }

    @Test
    fun downloadKeySeparatesChaptersAndIsStableForTheSameItem() {
        val first = downloadKey(UnifiedSource.BIKA, "comic-1", 1)
        val second = downloadKey(UnifiedSource.BIKA, "comic-1", 2)
        assertEquals(first, downloadKey(UnifiedSource.BIKA, "comic-1", 1))
        assertTrue(first != second)
        assertEquals("PIXIV:42", downloadKey(UnifiedSource.PIXIV, "42", null))
    }

    @Test
    fun savedSearchRoundTripPreservesExcludesAndQueryPlans() {
        val workPlan = SearchQueryPlan(
            canonicalQuery = "葬送的芙莉莲",
            sourceQueries = mapOf(
                UnifiedSource.BIKA to listOf("葬送的芙莉莲"),
                UnifiedSource.JM to listOf("葬送的芙莉莲"),
                UnifiedSource.PIXIV to listOf("葬送のフリーレン", "frieren"),
            ),
            kind = "anime",
            matchKeys = setOf("葬送的芙莉莲", "frieren"),
        )
        val tagPlan = SearchQueryPlan(
            canonicalQuery = "巨乳",
            sourceQueries = mapOf(
                UnifiedSource.BIKA to listOf("巨乳"),
                UnifiedSource.JM to listOf("巨乳"),
                UnifiedSource.PIXIV to listOf("巨乳"),
            ),
            kind = "tag",
            matchKeys = setOf("巨乳"),
        )
        val excludePlan = SearchQueryPlan(
            canonicalQuery = "全彩",
            sourceQueries = mapOf(
                UnifiedSource.BIKA to listOf("全彩"),
                UnifiedSource.JM to listOf("全彩"),
                UnifiedSource.PIXIV to listOf("フルカラー"),
            ),
            kind = "tag",
            matchKeys = setOf("全彩", "フルカラー"),
        )
        val work = SearchChip(
            key = SearchKeywordPlanner.chipKey("葬送的芙莉莲", "anime", false),
            display = "葬送的芙莉莲",
            kind = "anime",
            plan = workPlan,
        )
        val tag = SearchChip(
            key = SearchKeywordPlanner.chipKey("巨乳", "tag", false),
            display = "巨乳",
            kind = "tag",
            plan = tagPlan,
        )
        val excluded = SearchChip(
            key = SearchKeywordPlanner.chipKey("全彩", "tag", true),
            display = "全彩",
            kind = "tag",
            plan = excludePlan,
            excluded = true,
        )
        val saved = SavedSearch(
            id = "s1",
            name = "测试搜索",
            chips = listOf(work, tag, excluded),
            createdAt = 123L,
        )

        val decoded = decodeSavedSearches(encodeSavedSearches(listOf(saved))).single()

        assertEquals("测试搜索", decoded.name)
        assertEquals(listOf("葬送的芙莉莲", "巨乳", "全彩"), decoded.chips.map { it.display })
        assertEquals(listOf(false, false, true), decoded.chips.map { it.excluded })
        assertEquals(listOf(work.key, tag.key, excluded.key), decoded.chips.map { it.key })
        assertEquals("葬送のフリーレン", decoded.chips[0].plan.primaryFor(UnifiedSource.PIXIV))
        assertEquals("フルカラー", decoded.chips[2].plan.primaryFor(UnifiedSource.PIXIV))
        assertEquals(setOf("全彩", "フルカラー"), decoded.chips[2].plan.matchKeys)
    }

    @Test
    fun savedSearchRoundTripKeepsStructuredCreatorAndLanguageScope() {
        val work = SearchKeywordPlanner.chipForQuery("蔚蓝档案")
        val language = SearchKeywordPlanner.chipForQuery("中文")
        val author = SearchKeywordPlanner.chipForAuthor("画师甲", UnifiedSource.BIKA)
        val team = SearchKeywordPlanner.chipForTeam("星塔旅人汉化组", UnifiedSource.BIKA)
        assertTrue(listOf(work, language, author, team).all { it != null })
        val chips = listOfNotNull(work, language, author, team)
        val decoded = decodeSavedSearches(
            encodeSavedSearches(
                listOf(
                    SavedSearch(
                        id = "structured",
                        name = "作者与语言",
                        chips = chips,
                        createdAt = 100L,
                    ),
                ),
            ),
        ).single()

        assertEquals(chips.map { it.key }, decoded.chips.map { it.key })
        assertEquals(chips.map { it.field }, decoded.chips.map { it.field })
        assertEquals(chips.map { it.sourceScope }, decoded.chips.map { it.sourceScope })
    }

    @Test
    fun legacySavedChineseTagIsUpgradedToScopedLanguageChip() {
        val legacy = """[{"id":"old","name":"旧搜索","createdAt":1,"chips":[{""" +
            """"display":"中文文字","kind":"tag","excluded":false,""" +
            """"canonicalQuery":"中文文字","queries":{"BIKA":["中文文字","汉字"]},""" +
            """"matchKeys":["中文文字"]}]}]"""
        val decoded = decodeSavedSearches(legacy).single()
        val chip = decoded.chips.single()
        assertEquals("中文", chip.display)
        assertEquals(SEARCH_KIND_LANGUAGE, chip.kind)
        assertEquals(SEARCH_FIELD_LANGUAGE, chip.field)
        assertEquals(setOf(UnifiedSource.BIKA, UnifiedSource.JM), chip.sourceScope)
        assertEquals(listOf("中文"), chip.plan.queriesFor(UnifiedSource.BIKA))
        assertFalse(SearchIntent(listOf(chip)).appliesTo(UnifiedSource.PIXIV))
    }
}
