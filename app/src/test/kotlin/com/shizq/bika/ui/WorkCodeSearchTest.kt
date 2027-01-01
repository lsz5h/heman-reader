package com.shizq.bika.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkCodeSearchTest {
    private val bikaId = "64a1b2c3d4e5f60718293a4b"

    @Test
    fun bareDigitsTargetJmAndPixiv() {
        val code = WorkCodeSearch.parse("4267")!!
        assertEquals("4267", code.display)
        assertEquals(setOf(UnifiedSource.JM, UnifiedSource.PIXIV), code.targets.keys)
        assertEquals("4267", code.targets[UnifiedSource.JM])
        assertEquals("4267", code.targets[UnifiedSource.PIXIV])
    }

    @Test
    fun bikaHexTargetsOnlyBika() {
        val code = WorkCodeSearch.parse(bikaId.uppercase())!!
        assertEquals("Bika ${bikaId.uppercase()}", code.display)
        assertEquals(setOf(UnifiedSource.BIKA), code.targets.keys)
        assertEquals(bikaId.uppercase(), code.targets[UnifiedSource.BIKA])
    }

    @Test
    fun allDigit24CharIsBikaObjectId() {
        val id = "123456789012345678901234"
        val code = WorkCodeSearch.parse(id)!!
        assertEquals(setOf(UnifiedSource.BIKA), code.targets.keys)
        assertEquals(id, code.targets[UnifiedSource.BIKA])
    }

    @Test
    fun explicitPrefixesAndSpellingsAreScoped() {
        assertEquals(
            mapOf(UnifiedSource.JM to "4267"),
            WorkCodeSearch.parse("jm:4267")!!.targets,
        )
        assertEquals(
            mapOf(UnifiedSource.JM to "4267"),
            WorkCodeSearch.parse("JM4267")!!.targets,
        )
        assertEquals(
            mapOf(UnifiedSource.PIXIV to "12345"),
            WorkCodeSearch.parse("Pixiv 12345")!!.targets,
        )
        assertEquals(
            mapOf(UnifiedSource.BIKA to bikaId),
            WorkCodeSearch.parse("bika:$bikaId")!!.targets,
        )
        assertEquals("Pixiv 12345", WorkCodeSearch.parse("pixiv://12345")!!.display)
    }

    @Test
    fun commonShareUrlsAreParsed() {
        assertEquals(
            mapOf(UnifiedSource.JM to "4267"),
            WorkCodeSearch.parse("https://18comic.vip/album/4267/")!!.targets,
        )
        assertEquals(
            mapOf(UnifiedSource.JM to "4267"),
            WorkCodeSearch.parse("https://jmcomic.me/photo/4267")!!.targets,
        )
        assertEquals(
            mapOf(UnifiedSource.PIXIV to "12345"),
            WorkCodeSearch.parse("https://www.pixiv.net/en/artworks/12345?foo=1")!!.targets,
        )
        assertEquals(
            mapOf(UnifiedSource.PIXIV to "12345"),
            WorkCodeSearch.parse("https://touch.pixiv.net/member_illust.php?mode=medium&illust_id=12345")!!.targets,
        )
        assertEquals(
            mapOf(UnifiedSource.BIKA to bikaId),
            WorkCodeSearch.parse("https://picaapi.picacomic.com/comics/$bikaId")!!.targets,
        )
    }

    @Test
    fun ordinaryKeywordsAndMalformedCodesFallBackToNormalSearch() {
        assertNull(WorkCodeSearch.parse("原神"))
        assertNull(WorkCodeSearch.parse("frieren"))
        assertNull(WorkCodeSearch.parse("123abc"))
        assertNull(WorkCodeSearch.parse("jm:abc"))
        assertNull(WorkCodeSearch.parse("bika:1234"))
        assertNull(WorkCodeSearch.parse("https://example.com/album/4267"))
        assertNull(WorkCodeSearch.parse("https://www.pixiv.net/users/12345"))
    }

    @Test
    fun codeChipIsOnlyValidForItsSources() {
        val chip = WorkCodeSearch.chipFor(WorkCodeSearch.parse("4267")!!)
        assertEquals(SEARCH_KIND_CODE, chip.kind)
        assertEquals(setOf(UnifiedSource.JM, UnifiedSource.PIXIV), chip.sourceScope)
        assertEquals("代号", SearchKeywordPlanner.kindLabel(chip.kind))

        val intent = SearchIntent(listOf(chip))
        assertTrue(intent.isValid)
        assertEquals(setOf(UnifiedSource.JM, UnifiedSource.PIXIV), intent.workCodeTargets)
        assertEquals("4267", intent.workCodeIdFor(UnifiedSource.JM))
        assertEquals("4267", intent.workCodeIdFor(UnifiedSource.PIXIV))
        assertNull(intent.workCodeIdFor(UnifiedSource.BIKA))
        assertEquals("", intent.serverQueryFor(UnifiedSource.BIKA))
    }

    @Test
    fun explicitCodeChipIsScopedToItsPrefix() {
        val chip = WorkCodeSearch.chipFor(WorkCodeSearch.parse("jm:4267")!!)
        assertEquals(setOf(UnifiedSource.JM), chip.sourceScope)
        val intent = SearchIntent(listOf(chip))
        assertEquals("4267", intent.workCodeIdFor(UnifiedSource.JM))
        assertNull(intent.workCodeIdFor(UnifiedSource.PIXIV))
    }
}
