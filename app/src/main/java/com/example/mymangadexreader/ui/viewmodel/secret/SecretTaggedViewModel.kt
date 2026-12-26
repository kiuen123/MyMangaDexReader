package com.example.mymangadexreader.ui.viewmodel.secret

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.secret.NhentaiErrorKind
import com.example.mymangadexreader.data.secret.NhentaiGalleryDto
import com.example.mymangadexreader.data.secret.NhentaiGalleryListResponse
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiResult
import com.example.mymangadexreader.data.secret.NhentaiSortOption
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SecretTaggedUiState(
    val tagId: Long = 0L,
    val tagName: String = "",
    val galleries: List<NhentaiGalleryDto> = emptyList(),
    val sortOption: NhentaiSortOption = NhentaiSortOption.NEWEST,
    val currentPage: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val isCloudflareBlocked: Boolean = false
)

private suspend fun fetchTagged(s: SecretTaggedUiState, page: Int): NhentaiResult<NhentaiGalleryListResponse> {
    if (s.tagId > 0L) return NhentaiRepository.getTaggedGalleries(s.tagId, s.sortOption, page)
    val clean = s.tagName.trim()
    val query = if (clean.contains(" ")) "artist:\"$clean\"" else "artist:$clean"
    return NhentaiRepository.searchGalleries(query = query, sort = s.sortOption, page = page)
}

class SecretTaggedViewModel(
    private val fetch: suspend (SecretTaggedUiState, Int) -> NhentaiResult<NhentaiGalleryListResponse> = ::fetchTagged
) : ViewModel() {

    private var loadJob: Job? = null

    /** Sort order of the galleries in the current state. */
    private var loadedSort: NhentaiSortOption? = null

    private val _uiState = MutableStateFlow(SecretTaggedUiState())
    val uiState: StateFlow<SecretTaggedUiState> = _uiState.asStateFlow()

    fun load(tagId: Long, tagName: String) {
        if (_uiState.value.tagId == tagId && _uiState.value.galleries.isNotEmpty()) return
        _uiState.value = SecretTaggedUiState(tagId = tagId, tagName = tagName, isLoading = true)
        fetchPage(page = 1, reset = true)
    }

    fun selectSort(option: NhentaiSortOption) {
        if (_uiState.value.sortOption == option) return
        _uiState.value = _uiState.value.copy(
            sortOption = option, isLoading = true, isLoadingMore = false, error = null
        )
        fetchPage(page = 1, reset = true)
    }

    fun refresh() {
        _uiState.value = _uiState.value.copy(isLoading = true, isLoadingMore = false, error = null)
        fetchPage(page = 1, reset = true)
    }

    fun loadMore() {
        val s = _uiState.value
        if (s.isLoading || s.isLoadingMore || !s.hasMore) return
        _uiState.value = s.copy(isLoadingMore = true)
        fetchPage(page = s.currentPage + 1, reset = false)
    }

    private fun fetchPage(page: Int, reset: Boolean) {
        val s = _uiState.value
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val res = fetch(s, page)
            // The repository may turn a cancellation into an error result.
            ensureActive()
            when (res) {
                is NhentaiResult.Success -> {
                    val data = res.data
                    loadedSort = s.sortOption
                    val merged = if (reset) data.result
                    else (_uiState.value.galleries + data.result).distinctBy { it.id }
                    _uiState.value = _uiState.value.copy(
                        galleries = merged,
                        currentPage = page,
                        hasMore = page < data.numPages,
                        isLoading = false,
                        isLoadingMore = false,
                        error = null,
                        isCloudflareBlocked = false
                    )
                }
                is NhentaiResult.Error -> {
                    // Galleries in another sort order must not pose as the ones that failed to load.
                    val outdated = reset && loadedSort != s.sortOption
                    _uiState.value = _uiState.value.copy(
                        galleries = if (outdated) emptyList() else _uiState.value.galleries,
                        hasMore = !outdated && _uiState.value.hasMore,
                        isLoading = false,
                        isLoadingMore = false,
                        error = res.message,
                        isCloudflareBlocked = res.kind == NhentaiErrorKind.CLOUDFLARE
                    )
                }
            }
        }
    }
}
