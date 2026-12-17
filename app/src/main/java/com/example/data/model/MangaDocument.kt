package com.example.data.model

import android.net.Uri
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ChapterMarker(
    val title: String,
    val startPage: Int,
    val endPage: Int,
    val pageCount: Int
)

enum class ReadingMode(val label: String) {
    VERTICAL("Vertical"),
    LTR("Page LTR"),
    RTL("Manga RTL");

    companion object {
        fun fromString(value: String): ReadingMode =
            entries.firstOrNull { it.name == value } ?: VERTICAL
    }
}

@Entity(tableName = "manga_documents")
data class MangaDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val filePath: String? = null,
    val contentUri: String? = null,
    val coverPath: String? = null,
    val totalPages: Int,
    val lastReadPage: Int = 1,
    val hasStartedReading: Boolean = false,
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val fileSizeBytes: Long = 0L,
    val isMerged: Boolean = false,
    val chaptersJson: String = "[]",
    val bookmarksJson: String = "[]",
    val readingMode: String = ReadingMode.VERTICAL.name
) {
    val progressFraction: Float
        get() = if (totalPages <= 0) 0f else (lastReadPage.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f)

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt()

    fun chapters(): List<ChapterMarker> = PdfJsonCodec.decodeChapters(chaptersJson)

    fun bookmarks(): List<Int> = PdfJsonCodec.decodeBookmarks(bookmarksJson)

    fun resolvedReadingMode(): ReadingMode = ReadingMode.fromString(readingMode)
}

data class PendingMergePdf(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val pageCount: Int,
    val sizeBytes: Long
)

object PdfJsonCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encodeChapters(chapters: List<ChapterMarker>): String =
        json.encodeToString(chapters)

    fun decodeChapters(raw: String): List<ChapterMarker> =
        runCatching { json.decodeFromString<List<ChapterMarker>>(raw) }.getOrDefault(emptyList())

    fun encodeBookmarks(pages: List<Int>): String =
        json.encodeToString(pages.distinct().sorted())

    fun decodeBookmarks(raw: String): List<Int> =
        runCatching { json.decodeFromString<List<Int>>(raw) }.getOrDefault(emptyList())
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(java.util.Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(java.util.Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}
