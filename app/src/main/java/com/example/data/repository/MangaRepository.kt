package com.example.data.repository

import android.content.Intent
import android.net.Uri
import com.example.data.db.MangaDao
import com.example.data.model.MangaDocumentEntity
import com.example.data.model.PdfJsonCodec
import com.example.data.model.PendingMergePdf
import com.example.data.model.ReadingMode
import com.example.data.pdf.PdfEngine
import com.example.data.pdf.PdfPageSession
import com.example.data.prefs.ReaderPreferences
import com.example.data.prefs.ReaderSettings
import kotlinx.coroutines.flow.Flow

class MangaRepository(
    private val dao: MangaDao,
    private val pdfEngine: PdfEngine,
    private val preferences: ReaderPreferences
) {
    val allDocuments: Flow<List<MangaDocumentEntity>> = dao.observeAllDocuments()
    val readerSettings: Flow<ReaderSettings> = preferences.settingsFlow

    fun observeDocument(id: Long): Flow<MangaDocumentEntity?> = dao.observeDocumentById(id)

    suspend fun getDocument(id: Long): MangaDocumentEntity? = dao.getDocumentById(id)

    suspend fun inspectPdfUri(uri: Uri): PendingMergePdf? = pdfEngine.inspectPdfUri(uri)

    suspend fun importSinglePdf(uri: Uri): MangaDocumentEntity? {
        val existing = dao.findByContentUri(uri.toString())
        if (existing != null) {
            dao.update(existing.copy(lastOpenedAt = System.currentTimeMillis()))
            return existing
        }

        val imported = pdfEngine.importSinglePdf(uri) ?: return null
        val now = System.currentTimeMillis()
        val entity = MangaDocumentEntity(
            title = imported.title,
            filePath = imported.filePath,
            contentUri = imported.contentUri,
            coverPath = imported.coverPath,
            totalPages = imported.totalPages,
            lastReadPage = 1,
            hasStartedReading = false,
            lastOpenedAt = now,
            createdAt = now,
            fileSizeBytes = imported.fileSizeBytes,
            isMerged = false
        )
        val newId = dao.insert(entity)
        return entity.copy(id = newId)
    }

    suspend fun mergeAndSavePdfs(
        title: String,
        items: List<PendingMergePdf>,
        onProgress: (index: Int, total: Int, label: String) -> Unit
    ): MangaDocumentEntity {
        val result = pdfEngine.mergePdfs(items, onProgress)
        val now = System.currentTimeMillis()
        val cleanTitle = title.trim().ifBlank { "Merged Manga Volume" }
        val entity = MangaDocumentEntity(
            title = cleanTitle,
            filePath = result.filePath,
            contentUri = null,
            coverPath = result.coverPath,
            totalPages = result.totalPages,
            lastReadPage = 1,
            hasStartedReading = false,
            lastOpenedAt = now,
            createdAt = now,
            fileSizeBytes = result.fileSizeBytes,
            isMerged = true,
            chaptersJson = PdfJsonCodec.encodeChapters(result.chapters),
            bookmarksJson = "[]",
            readingMode = ReadingMode.VERTICAL.name
        )
        val newId = dao.insert(entity)
        return entity.copy(id = newId)
    }

    suspend fun saveReadingProgress(documentId: Long, currentPage: Int) {
        val doc = dao.getDocumentById(documentId) ?: return
        val clamped = currentPage.coerceIn(1, doc.totalPages.coerceAtLeast(1))
        val started = doc.hasStartedReading || clamped > 1
        dao.updateProgress(
            id = documentId,
            lastReadPage = clamped,
            hasStartedReading = started,
            lastOpenedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateReadingMode(documentId: Long, mode: ReadingMode) {
        dao.updateReadingMode(documentId, mode.name)
    }

    suspend fun toggleBookmark(documentId: Long, pageNumber: Int) {
        val doc = dao.getDocumentById(documentId) ?: return
        val current = doc.bookmarks().toMutableList()
        if (current.contains(pageNumber)) {
            current.remove(pageNumber)
        } else {
            current.add(pageNumber)
        }
        dao.updateBookmarks(documentId, PdfJsonCodec.encodeBookmarks(current))
    }

    suspend fun renameDocument(documentId: Long, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isNotEmpty()) {
            dao.updateTitle(documentId, trimmed)
        }
    }

    suspend fun deleteDocument(document: MangaDocumentEntity) {
        dao.deleteById(document.id)
        pdfEngine.deleteLocalFiles(document)
    }

    fun openReaderSession(document: MangaDocumentEntity): PdfPageSession? =
        pdfEngine.openReaderSession(document)

    suspend fun exportDocument(document: MangaDocumentEntity, destUri: Uri): Boolean =
        pdfEngine.exportDocumentToUri(document, destUri)

    fun createShareIntent(document: MangaDocumentEntity): Intent? =
        pdfEngine.createShareIntent(document)

    suspend fun setAutoResumeLastPage(enabled: Boolean) {
        preferences.setAutoResumeLastPage(enabled)
    }

    suspend fun setThemeMode(mode: String) {
        preferences.setThemeMode(mode)
    }
}
