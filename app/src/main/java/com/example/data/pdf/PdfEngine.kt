package com.example.data.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.core.content.FileProvider
import com.example.data.model.ChapterMarker
import com.example.data.model.MangaDocumentEntity
import com.example.data.model.PendingMergePdf
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

data class MergeResult(
    val filePath: String,
    val coverPath: String?,
    val totalPages: Int,
    val fileSizeBytes: Long,
    val chapters: List<ChapterMarker>
)

data class ImportResult(
    val title: String,
    val filePath: String?,
    val contentUri: String?,
    val coverPath: String?,
    val totalPages: Int,
    val fileSizeBytes: Long
)

class PdfEngine(private val context: Context) {

    @Volatile
    private var pdfBoxInitialized = false

    private val mergedDir: File
        get() = File(context.filesDir, "merged_pdfs").apply { mkdirs() }

    private val importedDir: File
        get() = File(context.filesDir, "imported_pdfs").apply { mkdirs() }

    private val coversDir: File
        get() = File(context.filesDir, "covers").apply { mkdirs() }

    private fun ensurePdfBoxInitialized() {
        if (!pdfBoxInitialized) {
            synchronized(this) {
                if (!pdfBoxInitialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    pdfBoxInitialized = true
                }
            }
        }
    }

    suspend fun inspectPdfUri(uri: Uri): PendingMergePdf? = withContext(Dispatchers.IO) {
        runCatching {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            var displayName = "Manga Chapter.pdf"
            var sizeBytes = 0L
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.let { displayName = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }

            val pageCount = context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                if (sizeBytes <= 0L && pfd.statSize > 0L) {
                    sizeBytes = pfd.statSize
                }
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            } ?: 0

            if (pageCount <= 0) return@runCatching null

            PendingMergePdf(
                id = UUID.randomUUID().toString(),
                uri = uri,
                displayName = displayName,
                pageCount = pageCount,
                sizeBytes = sizeBytes
            )
        }.getOrNull()
    }

    suspend fun importSinglePdf(uri: Uri): ImportResult? = withContext(Dispatchers.IO) {
        val inspected = inspectPdfUri(uri) ?: return@withContext null
        val cleanTitle = inspected.displayName.removeSuffix(".pdf").removeSuffix(".PDF").ifBlank { "Manga PDF" }

        var persistedUri: String? = null
        var localFilePath: String? = null

        val canPersist = runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            true
        }.getOrDefault(false)

        if (canPersist) {
            persistedUri = uri.toString()
        } else {
            val destFile = File(importedDir, "manga_${System.currentTimeMillis()}.pdf")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (destFile.exists() && destFile.length() > 0L) {
                localFilePath = destFile.absolutePath
            } else {
                persistedUri = uri.toString()
            }
        }

        val coverPath = generateCoverFromSource(
            filePath = localFilePath,
            contentUri = persistedUri ?: uri.toString(),
            tag = "imp_${System.currentTimeMillis()}"
        )

        ImportResult(
            title = cleanTitle,
            filePath = localFilePath,
            contentUri = persistedUri,
            coverPath = coverPath,
            totalPages = inspected.pageCount,
            fileSizeBytes = inspected.sizeBytes
        )
    }

    suspend fun mergePdfs(
        items: List<PendingMergePdf>,
        onProgress: (index: Int, total: Int, label: String) -> Unit
    ): MergeResult = withContext(Dispatchers.IO) {
        require(items.isNotEmpty()) { "Select at least one PDF to merge." }
        ensurePdfBoxInitialized()

        val timestamp = System.currentTimeMillis()
        val outputFile = File(mergedDir, "merged_$timestamp.pdf")

        val chapters = mutableListOf<ChapterMarker>()
        var runningPage = 1
        items.forEachIndexed { idx, item ->
            val cleanChapterTitle = item.displayName
                .removeSuffix(".pdf")
                .removeSuffix(".PDF")
                .ifBlank { "Chapter ${idx + 1}" }
            val start = runningPage
            val end = runningPage + item.pageCount - 1
            chapters.add(
                ChapterMarker(
                    title = cleanChapterTitle,
                    startPage = start,
                    endPage = end,
                    pageCount = item.pageCount
                )
            )
            runningPage = end + 1
        }

        val pdfBoxSucceeded = runCatching {
            val merger = PDFMergerUtility()
            merger.destinationFileName = outputFile.absolutePath
            val openedStreams = mutableListOf<InputStream>()
            try {
                items.forEachIndexed { index, item ->
                    onProgress(index + 1, items.size, "Binding ${item.displayName}")
                    val stream = context.contentResolver.openInputStream(item.uri)
                        ?: error("Unable to open ${item.displayName}")
                    openedStreams.add(stream)
                    merger.addSource(stream)
                }
                onProgress(items.size, items.size, "Finalizing single PDF volume...")
                val memorySetting = MemoryUsageSetting.setupTempFileOnly().apply {
                    tempDir = context.cacheDir
                }
                merger.mergeDocuments(memorySetting)
            } finally {
                openedStreams.forEach { runCatching { it.close() } }
            }
            outputFile.exists() && outputFile.length() > 0L
        }.getOrDefault(false)

        if (!pdfBoxSucceeded) {
            if (outputFile.exists()) outputFile.delete()
            mergeWithPdfRendererFallback(items, outputFile, onProgress)
        }

        val actualPageCount = ParcelFileDescriptor.open(outputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { it.pageCount }
        }

        val coverPath = generateCoverFromSource(
            filePath = outputFile.absolutePath,
            contentUri = null,
            tag = "mrg_$timestamp"
        )

        MergeResult(
            filePath = outputFile.absolutePath,
            coverPath = coverPath,
            totalPages = actualPageCount,
            fileSizeBytes = outputFile.length(),
            chapters = chapters
        )
    }

    private fun mergeWithPdfRendererFallback(
        items: List<PendingMergePdf>,
        outputFile: File,
        onProgress: (index: Int, total: Int, label: String) -> Unit
    ) {
        val outDoc = PdfDocument()
        try {
            items.forEachIndexed { index, item ->
                onProgress(index + 1, items.size, "Rendering ${item.displayName}")
                context.contentResolver.openFileDescriptor(item.uri, "r")?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (pageIdx in 0 until renderer.pageCount) {
                            renderer.openPage(pageIdx).use { page ->
                                val targetWidth = page.width.coerceIn(720, 1440)
                                val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                                val targetHeight = (page.height * scale).toInt().coerceAtLeast(1)

                                val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                                bitmap.eraseColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                val pageInfo = PdfDocument.PageInfo.Builder(targetWidth, targetHeight, outDoc.pages.size + 1).create()
                                val outPage = outDoc.startPage(pageInfo)
                                outPage.canvas.drawBitmap(bitmap, 0f, 0f, null)
                                outDoc.finishPage(outPage)
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
            FileOutputStream(outputFile).use { fos ->
                outDoc.writeTo(fos)
            }
        } finally {
            outDoc.close()
        }
    }

    private fun generateCoverFromSource(
        filePath: String?,
        contentUri: String?,
        tag: String
    ): String? {
        return runCatching {
            val pfd = openPdfFileDescriptor(filePath, contentUri) ?: return@runCatching null
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    if (renderer.pageCount <= 0) return@runCatching null
                    renderer.openPage(0).use { page ->
                        val targetWidth = 360
                        val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val targetHeight = (targetWidth * ratio).toInt().coerceIn(240, 640)
                        val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        val coverFile = File(coversDir, "cover_$tag.jpg")
                        FileOutputStream(coverFile).use { fos ->
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                        }
                        bitmap.recycle()
                        coverFile.absolutePath
                    }
                }
            }
        }.getOrNull()
    }

    fun openPdfFileDescriptor(filePath: String?, contentUri: String?): ParcelFileDescriptor? {
        if (!filePath.isNullOrBlank()) {
            val file = File(filePath)
            if (file.exists()) {
                return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
        }
        if (!contentUri.isNullOrBlank()) {
            return runCatching {
                context.contentResolver.openFileDescriptor(Uri.parse(contentUri), "r")
            }.getOrNull()
        }
        return null
    }

    fun openReaderSession(document: MangaDocumentEntity): PdfPageSession? {
        val pfd = openPdfFileDescriptor(document.filePath, document.contentUri) ?: return null
        return runCatching {
            PdfPageSession(pfd)
        }.onFailure {
            runCatching { pfd.close() }
        }.getOrNull()
    }

    suspend fun exportDocumentToUri(document: MangaDocumentEntity, destUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(destUri)?.use { output ->
                    if (!document.filePath.isNullOrBlank()) {
                        File(document.filePath).inputStream().use { input ->
                            input.copyTo(output)
                        }
                    } else if (!document.contentUri.isNullOrBlank()) {
                        context.contentResolver.openInputStream(Uri.parse(document.contentUri))?.use { input ->
                            input.copyTo(output)
                        } ?: error("Cannot open source stream")
                    } else {
                        error("No PDF source available")
                    }
                } ?: error("Cannot open destination output stream")
                true
            }.getOrDefault(false)
        }

    fun createShareIntent(document: MangaDocumentEntity): Intent? {
        val shareUri: Uri? = when {
            !document.filePath.isNullOrBlank() -> {
                val file = File(document.filePath)
                if (file.exists()) {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                } else null
            }
            !document.contentUri.isNullOrBlank() -> Uri.parse(document.contentUri)
            else -> null
        }
        if (shareUri == null) return null

        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, document.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun deleteLocalFiles(document: MangaDocumentEntity) {
        document.filePath?.let { path ->
            val file = File(path)
            if (file.exists()) file.delete()
        }
        document.coverPath?.let { path ->
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }
}

class PdfPageSession(
    private val pfd: ParcelFileDescriptor
) : Closeable {
    private val renderer = PdfRenderer(pfd)
    private val mutex = Mutex()

    val pageCount: Int = renderer.pageCount

    private val pageCache = object : LruCache<Int, Bitmap>(6) {
        override fun entryRemoved(
            evicted: Boolean,
            key: Int,
            oldValue: Bitmap,
            newValue: Bitmap?
        ) {
            if (evicted && !oldValue.isRecycled) {
                // Defer recycle safety: Compose ImageBitmap handles GC smoothly; avoid recycling while drawn
            }
        }
    }

    private val aspectRatioCache = mutableMapOf<Int, Float>()

    suspend fun getPageAspectRatio(pageIndex: Int): Float = withContext(Dispatchers.IO) {
        aspectRatioCache[pageIndex]?.let { return@withContext it }
        mutex.withLock {
            aspectRatioCache[pageIndex]?.let { return@withLock it }
            if (pageIndex !in 0 until pageCount) return@withLock 0.707f
            renderer.openPage(pageIndex).use { page ->
                val ratio = page.width.toFloat() / page.height.coerceAtLeast(1).toFloat()
                aspectRatioCache[pageIndex] = ratio
                ratio
            }
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        if (pageIndex !in 0 until pageCount) return@withContext null
        pageCache.get(pageIndex)?.let { cached ->
            if (!cached.isRecycled && cached.width >= (targetWidthPx * 0.8f).toInt()) {
                return@withContext cached
            }
        }

        mutex.withLock {
            pageCache.get(pageIndex)?.let { cached ->
                if (!cached.isRecycled && cached.width >= (targetWidthPx * 0.8f).toInt()) {
                    return@withLock cached
                }
            }
            renderer.openPage(pageIndex).use { page ->
                val clampedWidth = targetWidthPx.coerceIn(720, 1600)
                val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                val targetHeight = (clampedWidth * aspect).toInt().coerceIn(200, 3200)
                val bitmap = Bitmap.createBitmap(clampedWidth, targetHeight, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                aspectRatioCache[pageIndex] = page.width.toFloat() / page.height.coerceAtLeast(1).toFloat()
                pageCache.put(pageIndex, bitmap)
                bitmap
            }
        }
    }

    override fun close() {
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}
