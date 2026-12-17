package com.example.ui.reader

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.ChapterMarker
import com.example.data.model.MangaDocumentEntity
import com.example.data.model.ReadingMode
import com.example.data.pdf.PdfPageSession
import com.example.data.repository.MangaRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReaderUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val document: MangaDocumentEntity? = null,
    val totalPages: Int = 0,
    val currentPage: Int = 1,
    val initialSavedPage: Int = 1,
    val hasInitialSavedProgress: Boolean = false,
    val readingMode: ReadingMode = ReadingMode.VERTICAL,
    val chapters: List<ChapterMarker> = emptyList(),
    val bookmarks: List<Int> = emptyList(),
    val showTimeSaverBanner: Boolean = false,
    val showTimeSaverPromptDialog: Boolean = false,
    val jumpRequestId: Long = 0L,
    val jumpTargetPage: Int = 1
) {
    val currentChapter: ChapterMarker?
        get() = chapters.firstOrNull { currentPage in it.startPage..it.endPage }

    val isCurrentPageBookmarked: Boolean
        get() = bookmarks.contains(currentPage)
}

class ReaderViewModel(
    private val documentId: Long,
    private val repository: MangaRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private var pageSession: PdfPageSession? = null
    private var saveProgressJob: Job? = null
    private var bannerAutoHideJob: Job? = null
    private var latestReportedPage: Int = 1

    init {
        loadDocument()
        observeDocumentMetadata()
    }

    private fun loadDocument() {
        viewModelScope.launch {
            val doc = repository.getDocument(documentId)
            if (doc == null) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = "Manga PDF could not be found.")
                }
                return@launch
            }

            val session = repository.openReaderSession(doc)
            if (session == null || session.pageCount <= 0) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Unable to open this PDF file. It may have been moved or deleted."
                    )
                }
                return@launch
            }

            pageSession = session
            val settings = repository.readerSettings.first()
            val total = session.pageCount
            val savedPage = doc.lastReadPage.coerceIn(1, total)
            val hasResume = doc.hasStartedReading && savedPage > 1
            val startPage = if (hasResume && settings.autoResumeLastPage) savedPage else 1
            latestReportedPage = startPage

            _uiState.update {
                it.copy(
                    isLoading = false,
                    document = doc,
                    totalPages = total,
                    currentPage = startPage,
                    initialSavedPage = savedPage,
                    hasInitialSavedProgress = hasResume,
                    readingMode = doc.resolvedReadingMode(),
                    chapters = doc.chapters(),
                    bookmarks = doc.bookmarks(),
                    showTimeSaverBanner = hasResume && settings.autoResumeLastPage,
                    showTimeSaverPromptDialog = hasResume && !settings.autoResumeLastPage,
                    jumpTargetPage = startPage
                )
            }

            if (hasResume && settings.autoResumeLastPage) {
                scheduleBannerAutoHide()
            }
        }
    }

    private fun observeDocumentMetadata() {
        viewModelScope.launch {
            repository.observeDocument(documentId).collect { doc ->
                if (doc != null) {
                    _uiState.update { state ->
                        state.copy(
                            document = doc,
                            bookmarks = doc.bookmarks(),
                            chapters = doc.chapters(),
                            readingMode = doc.resolvedReadingMode()
                        )
                    }
                }
            }
        }
    }

    private fun scheduleBannerAutoHide() {
        bannerAutoHideJob?.cancel()
        bannerAutoHideJob = viewModelScope.launch {
            delay(5000L)
            _uiState.update { it.copy(showTimeSaverBanner = false) }
        }
    }

    fun dismissTimeSaverBanner() {
        bannerAutoHideJob?.cancel()
        _uiState.update { it.copy(showTimeSaverBanner = false) }
    }

    fun acceptTimeSaverDialog() {
        val target = _uiState.value.initialSavedPage
        _uiState.update { it.copy(showTimeSaverPromptDialog = false) }
        jumpToPage(target)
    }

    fun declineTimeSaverDialog() {
        _uiState.update { it.copy(showTimeSaverPromptDialog = false) }
        jumpToPage(1)
    }

    fun onPageChanged(pageOneBased: Int) {
        val total = _uiState.value.totalPages
        if (total <= 0) return
        val clamped = pageOneBased.coerceIn(1, total)
        if (clamped == _uiState.value.currentPage) return

        latestReportedPage = clamped
        _uiState.update { it.copy(currentPage = clamped) }

        saveProgressJob?.cancel()
        saveProgressJob = viewModelScope.launch {
            delay(350L)
            repository.saveReadingProgress(documentId, clamped)
        }
    }

    fun jumpToPage(pageOneBased: Int) {
        val total = _uiState.value.totalPages
        if (total <= 0) return
        val clamped = pageOneBased.coerceIn(1, total)
        latestReportedPage = clamped
        _uiState.update { state ->
            state.copy(
                currentPage = clamped,
                jumpTargetPage = clamped,
                jumpRequestId = state.jumpRequestId + 1L
            )
        }
        viewModelScope.launch {
            repository.saveReadingProgress(documentId, clamped)
        }
    }

    fun setReadingMode(mode: ReadingMode) {
        val current = _uiState.value.currentPage
        _uiState.update {
            it.copy(
                readingMode = mode,
                jumpTargetPage = current,
                jumpRequestId = it.jumpRequestId + 1L
            )
        }
        viewModelScope.launch {
            repository.updateReadingMode(documentId, mode)
        }
    }

    fun toggleCurrentPageBookmark() {
        val current = _uiState.value.currentPage
        viewModelScope.launch {
            repository.toggleBookmark(documentId, current)
        }
    }

    suspend fun getPageAspectRatio(pageIndexZeroBased: Int): Float {
        return pageSession?.getPageAspectRatio(pageIndexZeroBased) ?: 0.707f
    }

    suspend fun renderPage(pageIndexZeroBased: Int, targetWidthPx: Int): Bitmap? {
        return pageSession?.renderPage(pageIndexZeroBased, targetWidthPx)
    }

    fun flushProgress() {
        saveProgressJob?.cancel()
        val pageToSave = latestReportedPage
        if (_uiState.value.totalPages > 0) {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                repository.saveReadingProgress(documentId, pageToSave)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        flushProgress()
        pageSession?.close()
        pageSession = null
    }

    companion object {
        fun factory(documentId: Long, repository: MangaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ReaderViewModel(documentId, repository) as T
                }
            }
    }
}
