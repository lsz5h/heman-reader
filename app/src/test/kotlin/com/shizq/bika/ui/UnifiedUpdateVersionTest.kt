package com.shizq.bika.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedUpdateVersionTest {
    @Test
    fun parsesStableAndPrereleaseTags() {
        assertEquals(UnifiedSemver(0, 13, 0), parseSanyuanVersion("0.13.0"))
        assertEquals(
            UnifiedSemver(0, 13, 0, UnifiedReleaseStage.BETA, 1),
            parseSanyuanVersion("v0.13.0-beta.1"),
        )
        assertEquals(
            UnifiedSemver(0, 13, 0, UnifiedReleaseStage.ALPHA),
            parseSanyuanVersion("v0.13.0-alpha"),
        )
        assertEquals(
            UnifiedSemver(0, 13, 0, UnifiedReleaseStage.RC, 2),
            parseSanyuanVersion("V0.13.0-RC.2"),
        )
    }

    @Test
    fun prereleaseStagesSortBeforeStable() {
        val alpha = parseSanyuanVersion("v0.13.0-alpha")!!
        val beta = parseSanyuanVersion("v0.13.0-beta.1")!!
        val rc = parseSanyuanVersion("v0.13.0-rc.1")!!
        val stable = parseSanyuanVersion("v0.13.0")!!

        assertTrue(alpha < beta)
        assertTrue(beta < rc)
        assertTrue(rc < stable)
    }

    @Test
    fun betaNumbersSortNumericallyAndNextMinorIsNewer() {
        val beta1 = parseSanyuanVersion("v0.13.0-beta.1")!!
        val beta2 = parseSanyuanVersion("v0.13.0-beta.2")!!
        val beta10 = parseSanyuanVersion("v0.13.0-beta.10")!!
        val oldAlpha = parseSanyuanVersion("v0.12.0-alpha")!!

        assertTrue(beta1 > oldAlpha)
        assertTrue(beta2 > beta1)
        assertTrue(beta10 > beta2)
        assertTrue(parseSanyuanVersion("v0.13.0")!! > beta10)
        assertEquals(0, beta1.compareTo(parseSanyuanVersion("v0.13.0-beta.1")!!))
    }

    @Test
    fun rejectsUnknownOrMalformedTags() {
        assertNull(parseSanyuanVersion("nightly"))
        assertNull(parseSanyuanVersion("v0.13.0-beta1"))
        assertNull(parseSanyuanVersion("v0.13.0-preview.1"))
        assertNull(parseSanyuanVersion("v0.13"))
    }

    @Test
    fun updateLogShowsOnlyACompactMarkdownBulletDigest() {
        val notes = """
            # Release
            Lead paragraph.
            - **New home**: pull to refresh
            - **Search**: keep per-source scroll
            - Third line
            - Fourth line
        """.trimIndent()

        assertEquals(
            listOf("New home: pull to refresh", "Search: keep per-source scroll", "Third line"),
            releaseNotesHighlights(notes, maxLines = 3),
        )
        assertEquals(emptyList<String>(), releaseNotesHighlights(null))
    }

    @Test
    fun onlyProjectGithubReleaseDownloadsAreTrustedForInAppInstall() {
        assertTrue(
            isTrustedUpdateAssetUrl(
                "https://github.com/lsz5h/sanyuanse/releases/download/v0.14.1-beta.1/" +
                    "sanyuanse-v0.14.1-beta.1-clean-arm64-v8a.apk",
            ),
        )
        assertFalse(isTrustedUpdateAssetUrl("http://github.com/lsz5h/sanyuanse/releases/download/v1/x.apk"))
        assertFalse(isTrustedUpdateAssetUrl("https://github.com/someone/else/releases/download/v1/x.apk"))
        assertFalse(isTrustedUpdateAssetUrl("https://example.com/sanyuanse.apk"))
    }
}
