package com.example

import com.example.data.model.ChapterMarker
import com.example.data.model.MangaDocumentEntity
import com.example.data.model.PdfJsonCodec
import com.example.data.model.formatFileSize
import org.junit.Assert.assertEquals
import org.junit.Test

class MangaBindModelTest {

    @Test
    fun progressCalculation_matchesExpectedRatio() {
        val doc = MangaDocumentEntity(
            id = 1L,
            title = "Chainsaw Man Ch 1-3",
            totalPages = 50,
            lastReadPage = 15,
            hasStartedReading = true,
            isMerged = true
        )
        assertEquals(0.30f, doc.progressFraction, 0.001f)
        assertEquals(30, doc.progressPercent)
    }

    @Test
    fun chapterAndBookmarkJsonRoundTrip_preservesData() {
        val chapters = listOf(
            ChapterMarker("Chapter 1", startPage = 1, endPage = 18, pageCount = 18),
            ChapterMarker("Chapter 2", startPage = 19, endPage = 38, pageCount = 20)
        )
        val encodedChapters = PdfJsonCodec.encodeChapters(chapters)
        val decodedChapters = PdfJsonCodec.decodeChapters(encodedChapters)
        assertEquals(chapters, decodedChapters)

        val encodedBookmarks = PdfJsonCodec.encodeBookmarks(listOf(42, 15, 15, 3))
        val decodedBookmarks = PdfJsonCodec.decodeBookmarks(encodedBookmarks)
        assertEquals(listOf(3, 15, 42), decodedBookmarks)
    }

    @Test
    fun fileSizeFormatting_handlesKbAndMb() {
        assertEquals("512 KB", formatFileSize(512L * 1024L))
        assertEquals("2.5 MB", formatFileSize((2.5 * 1024 * 1024).toLong()))
    }
}
