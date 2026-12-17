package com.example.ui.library

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.MangaDocumentEntity
import com.example.data.prefs.ReaderSettings
import com.example.data.repository.MangaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryFilter(val label: String) {
    ALL("All"),
    MERGED("Merged Volumes"),
    SINGLE("Single PDFs")
}

data class LibraryUiState(
    val documents: List<MangaDocumentEntity> = emptyList(),
    val filteredDocuments: List<MangaDocumentEntity> = emptyList(),
    val continueReadingDoc: MangaDocumentEntity? = null,
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val searchQuery: String = "",
    val settings: ReaderSettings = ReaderSettings(),
    val isImporting: Boolean = false,
    val statusMessage: String? = null
)

class LibraryViewModel(private val repository: MangaRepository) : ViewModel() {

    private val selectedFilter = MutableStateFlow(LibraryFilter.ALL)
    private val searchQuery = MutableStateFlow("")
    private val isImporting = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    private var pendingExportDoc: MangaDocumentEntity? = null

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.allDocuments,
        repository.readerSettings,
        selectedFilter,
        searchQuery,
        isImporting,
        statusMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val docs = values[0] as List<MangaDocumentEntity>
        val settings = values[1] as ReaderSettings
        val filter = values[2] as LibraryFilter
        val query = values[3] as String
        val importing = values[4] as Boolean
        val message = values[5] as String?

        val filtered = docs.filter { doc ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.MERGED -> doc.isMerged
                LibraryFilter.SINGLE -> !doc.isMerged
            }
            val matchesQuery = query.isBlank() || doc.title.contains(query, ignoreCase = true)
            matchesFilter && matchesQuery
        }

        val continueDoc = docs.firstOrNull { it.hasStartedReading } ?: docs.firstOrNull()

        LibraryUiState(
            documents = docs,
            filteredDocuments = filtered,
            continueReadingDoc = continueDoc,
            selectedFilter = filter,
            searchQuery = query,
            settings = settings,
            isImporting = importing,
            statusMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    fun setFilter(filter: LibraryFilter) {
        selectedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun importSinglePdf(uri: Uri, onImported: (Long) -> Unit) {
        viewModelScope.launch {
            isImporting.value = true
            val imported = repository.importSinglePdf(uri)
            isImporting.value = false
            if (imported != null) {
                onImported(imported.id)
            } else {
                statusMessage.value = "Could not open the selected PDF file."
            }
        }
    }

    fun renameDocument(documentId: Long, newTitle: String) {
        viewModelScope.launch {
            repository.renameDocument(documentId, newTitle)
            statusMessage.value = "Renamed volume."
        }
    }

    fun deleteDocument(document: MangaDocumentEntity) {
        viewModelScope.launch {
            repository.deleteDocument(document)
            statusMessage.value = "Removed \"${document.title}\"."
        }
    }

    fun prepareExport(document: MangaDocumentEntity) {
        pendingExportDoc = document
    }

    fun completeExport(destUri: Uri) {
        val doc = pendingExportDoc ?: return
        pendingExportDoc = null
        viewModelScope.launch {
            val ok = repository.exportDocument(doc, destUri)
            statusMessage.value = if (ok) {
                "Saved \"${doc.title}.pdf\" to device."
            } else {
                "Failed to save PDF copy."
            }
        }
    }

    fun createShareIntent(document: MangaDocumentEntity): Intent? =
        repository.createShareIntent(document)

    fun setAutoResume(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoResumeLastPage(enabled)
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    companion object {
        fun factory(repository: MangaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LibraryViewModel(repository) as T
                }
            }
    }
}
