package com.example.ui.merge

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.MangaDocumentEntity
import com.example.data.model.PendingMergePdf
import com.example.data.repository.MangaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MergeUiState(
    val queue: List<PendingMergePdf> = emptyList(),
    val outputTitle: String = "",
    val openAfterMerge: Boolean = true,
    val isInspecting: Boolean = false,
    val isMerging: Boolean = false,
    val mergeProgressIndex: Int = 0,
    val mergeProgressTotal: Int = 0,
    val mergeStatusLabel: String = "",
    val mergedDocument: MangaDocumentEntity? = null,
    val errorMessage: String? = null
) {
    val totalPages: Int get() = queue.sumOf { it.pageCount }
    val totalBytes: Long get() = queue.sumOf { it.sizeBytes }
}

class MergeViewModel(private val repository: MangaRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(MergeUiState())
    val uiState: StateFlow<MergeUiState> = _uiState.asStateFlow()

    fun addPdfUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isInspecting = true, errorMessage = null, mergedDocument = null) }
            val inspected = mutableListOf<PendingMergePdf>()
            var skippedCount = 0
            for (uri in uris) {
                val item = repository.inspectPdfUri(uri)
                if (item != null) {
                    inspected.add(item)
                } else {
                    skippedCount++
                }
            }

            _uiState.update { state ->
                val updatedQueue = state.queue + inspected
                val suggestedTitle = if (state.outputTitle.isBlank() && updatedQueue.isNotEmpty()) {
                    suggestVolumeTitle(updatedQueue)
                } else {
                    state.outputTitle
                }
                state.copy(
                    queue = updatedQueue,
                    outputTitle = suggestedTitle,
                    isInspecting = false,
                    errorMessage = if (skippedCount > 0) {
                        "Skipped $skippedCount file(s) that could not be read as PDF."
                    } else null
                )
            }
        }
    }

    fun updateOutputTitle(title: String) {
        _uiState.update { it.copy(outputTitle = title) }
    }

    fun setOpenAfterMerge(enabled: Boolean) {
        _uiState.update { it.copy(openAfterMerge = enabled) }
    }

    fun moveUp(index: Int) {
        _uiState.update { state ->
            if (index <= 0 || index >= state.queue.size) return@update state
            val mutable = state.queue.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(index - 1, item)
            state.copy(queue = mutable)
        }
    }

    fun moveDown(index: Int) {
        _uiState.update { state ->
            if (index < 0 || index >= state.queue.lastIndex) return@update state
            val mutable = state.queue.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(index + 1, item)
            state.copy(queue = mutable)
        }
    }

    fun removeAt(index: Int) {
        _uiState.update { state ->
            if (index !in state.queue.indices) return@update state
            val mutable = state.queue.toMutableList()
            mutable.removeAt(index)
            state.copy(queue = mutable)
        }
    }

    fun sortNaturally() {
        _uiState.update { state ->
            val sorted = state.queue.sortedWith(NaturalNameComparator)
            state.copy(queue = sorted)
        }
    }

    fun reverseOrder() {
        _uiState.update { state ->
            state.copy(queue = state.queue.reversed())
        }
    }

    fun clearQueue() {
        _uiState.update {
            it.copy(
                queue = emptyList(),
                outputTitle = "",
                mergedDocument = null,
                errorMessage = null
            )
        }
    }

    fun mergeQueue(onAutoOpen: (Long) -> Unit) {
        val snapshot = _uiState.value
        if (snapshot.queue.isEmpty() || snapshot.isMerging) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isMerging = true,
                    mergeProgressIndex = 0,
                    mergeProgressTotal = snapshot.queue.size,
                    mergeStatusLabel = "Preparing chapters...",
                    errorMessage = null,
                    mergedDocument = null
                )
            }

            runCatching {
                val title = snapshot.outputTitle.trim().ifBlank { suggestVolumeTitle(snapshot.queue) }
                repository.mergeAndSavePdfs(
                    title = title,
                    items = snapshot.queue
                ) { index, total, label ->
                    _uiState.update {
                        it.copy(
                            mergeProgressIndex = index,
                            mergeProgressTotal = total,
                            mergeStatusLabel = label
                        )
                    }
                }
            }.onSuccess { savedDoc ->
                _uiState.update {
                    it.copy(
                        isMerging = false,
                        mergedDocument = savedDoc,
                        queue = emptyList(),
                        outputTitle = ""
                    )
                }
                if (snapshot.openAfterMerge) {
                    onAutoOpen(savedDoc.id)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isMerging = false,
                        errorMessage = err.message ?: "Failed to merge selected PDFs."
                    )
                }
            }
        }
    }

    fun exportMergedDocument(destUri: Uri, onResult: (Boolean) -> Unit) {
        val doc = _uiState.value.mergedDocument ?: return
        viewModelScope.launch {
            val ok = repository.exportDocument(doc, destUri)
            onResult(ok)
        }
    }

    fun createShareIntent(): Intent? {
        val doc = _uiState.value.mergedDocument ?: return null
        return repository.createShareIntent(doc)
    }

    fun dismissMergedBanner() {
        _uiState.update { it.copy(mergedDocument = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun suggestVolumeTitle(items: List<PendingMergePdf>): String {
        val firstBase = items.first().displayName
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .trim()
        return if (items.size == 1) {
            firstBase
        } else {
            val cleaned = firstBase.replace(Regex("""(?i)\b(ch|chapter|ep|vol|v)\.?\s*\d+.*$"""), "").trim()
            val prefix = cleaned.ifBlank { firstBase.take(24) }
            "$prefix (${items.size} Chapters)"
        }
    }

    private object NaturalNameComparator : Comparator<PendingMergePdf> {
        private val tokenRegex = Regex("""(\d+|\D+)""")

        override fun compare(a: PendingMergePdf, b: PendingMergePdf): Int {
            val aTokens = tokenRegex.findAll(a.displayName.lowercase()).map { it.value }.toList()
            val bTokens = tokenRegex.findAll(b.displayName.lowercase()).map { it.value }.toList()
            val count = minOf(aTokens.size, bTokens.size)
            for (i in 0 until count) {
                val ta = aTokens[i]
                val tb = bTokens[i]
                val na = ta.toLongOrNull()
                val nb = tb.toLongOrNull()
                val cmp = if (na != null && nb != null) na.compareTo(nb) else ta.compareTo(tb)
                if (cmp != 0) return cmp
            }
            return aTokens.size.compareTo(bTokens.size)
        }
    }

    companion object {
        fun factory(repository: MangaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MergeViewModel(repository) as T
                }
            }
    }
}
