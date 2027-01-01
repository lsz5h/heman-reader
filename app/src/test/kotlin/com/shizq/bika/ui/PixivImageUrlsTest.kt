package com.shizq.bika.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PixivImageUrlsTest {
    private val original =
        "https://i.pixiv.re/img-original/img/2027/01/01/03/56/55/154012263_p0.png"

    @Test
    fun derivesTheMatchingMasterThumbnailForTheSamePage() {
        assertEquals(
            "https://i.pixiv.re/c/600x1200_90/img-master/img/2027/01/01/03/56/55/154012263_p0_master1200.jpg",
            pixivThumbnailUrl(original),
        )
    }

    @Test
    fun acceptsTheDirectPximgHostAndDropsQueryParameters() {
        val direct = "https://i.pximg.net/img-original/img/2027/01/01/03/56/55/154012263_p1.jpg?x=1"
        assertEquals(
            "https://i.pixiv.re/c/600x1200_90/img-master/img/2027/01/01/03/56/55/154012263_p1_master1200.jpg",
            pixivThumbnailUrl(direct),
        )
    }

    @Test
    fun doesNotCreateAnotherMirrorForArbitraryHostsOrResizedUrls() {
        assertNull(pixivThumbnailUrl("https://example.com/img-original/img/a_p0.png"))
        assertNull(
            pixivThumbnailUrl(
                "https://i.pixiv.re/c/600x1200_90/img-master/img/a_p0_master1200.jpg",
            ),
        )
        assertNull(pixivThumbnailUrl(null))
        assertNull(pixivThumbnailUrl("not a url"))
    }
}
