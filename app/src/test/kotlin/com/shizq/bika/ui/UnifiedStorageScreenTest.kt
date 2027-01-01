package com.shizq.bika.ui

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class UnifiedStorageScreenTest {
    @Test
    fun fileTreeSizeIncludesNestedFilesAndMissingPaths() {
        val directory = Files.createTempDirectory("storage-size-test").toFile()
        try {
            val nested = File(directory, "nested").apply { mkdirs() }
            File(directory, "one.bin").writeBytes(ByteArray(100))
            File(nested, "two.bin").writeBytes(ByteArray(250))

            assertEquals(350L, fileTreeSize(directory))
            assertEquals(100L, fileTreeSize(File(directory, "one.bin")))
            assertEquals(0L, fileTreeSize(File(directory, "missing.bin")))
            assertEquals(0L, fileTreeSize(null))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun unifiedDownloadSizeCountsOnlyExistingPageFiles() {
        val directory = Files.createTempDirectory("unified-size-test").toFile()
        try {
            val first = File(directory, "page_0001.img").apply { writeBytes(ByteArray(120)) }
            val task = UnifiedDownloadRequest(
                source = UnifiedSource.BIKA,
                workId = "work",
                title = "work",
                author = "author",
                chapterOrder = 1,
                pages = listOf(
                    UnifiedDownloadPage(
                        page = 1,
                        sourceUrl = "https://example.test/1.jpg",
                        localPath = first.absolutePath,
                    ),
                    UnifiedDownloadPage(
                        page = 2,
                        sourceUrl = "https://example.test/2.jpg",
                        localPath = File(directory, "missing.img").absolutePath,
                    ),
                ),
            ).toTask(now = 1L)

            assertEquals(120L, unifiedDownloadSize(task))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun storageSizeFormattingUsesReadableUnits() {
        assertEquals("0 B", formatStorageSize(0))
        assertEquals("512 B", formatStorageSize(512))
        assertEquals("1.0 KB", formatStorageSize(1024))
        assertEquals("1.5 KB", formatStorageSize(1536))
        assertEquals("1.0 MB", formatStorageSize(1024L * 1024L))
    }
}
