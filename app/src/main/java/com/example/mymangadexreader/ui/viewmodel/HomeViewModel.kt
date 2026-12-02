package com.example.mymangadexreader.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.LanguageOption
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.Tag
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

enum class MangaSortOption(val apiKey: String, val displayName: String) {
    FOLLOWED_COUNT("followedCount", "Truyện hot"),
    LATEST_CHAPTER("latestUploadedChapter", "Mới cập nhật"),
    RATING("rating", "Đánh giá cao"),
    CREATED_AT("createdAt", "Truyện mới")
}

enum class MangaPubStatus(val apiValue: String, val displayName: String) {
    ONGOING("ongoing", "Đang ra"),
    COMPLETED("completed", "Hoàn thành"),
    HIATUS("hiatus", "Tạm ngưng"),
    CANCELLED("cancelled", "Đã hủy")
}

enum class MangaOriginalLang(val apiValue: String, val displayName: String) {
    JAPANESE("ja", "Manga (Nhật)"),
    KOREAN("ko", "Manhwa (Hàn)"),
    CHINESE("zh", "Manhua (Trung)")
}

enum class MangaDemographic(val apiValue: String, val displayName: String) {
    SHOUNEN("shounen", "Shounen"),
    SEINEN("seinen", "Seinen"),
    SHOUJO("shoujo", "Shoujo"),
    JOSEI("josei", "Josei")
}

data class HomeUiState(
    val mangaList: List<MangaData> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    val hasMore: Boolean = true,
    val currentOffset: Int = 0,
    val selectedLanguage: LanguageOption = LanguagePreference.selectedLanguage,
    val availableTags: List<Tag> = emptyList(),
    val selectedTagIds: Set<String> = emptySet(),
    val excludedTagIds: Set<String> = emptySet(),
    val selectedStatuses: Set<MangaPubStatus> = emptySet(),
    val selectedOriginalLanguages: Set<MangaOriginalLang> = emptySet(),
    val selectedDemographics: Set<MangaDemographic> = emptySet(),
    val sortOption: MangaSortOption = MangaSortOption.FOLLOWED_COUNT
) {
    val activeFilterCount: Int
        get() = selectedTagIds.size + excludedTagIds.size + selectedStatuses.size +
            selectedOriginalLanguages.size + selectedDemographics.size +
            if (sortOption != MangaSortOption.FOLLOWED_COUNT) 1 else 0
}

class HomeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var loadJob: Job? = null
    private var currentQuery: String = ""

    init {
        viewModelScope.launch {
            val tagsResult = MangaRepository.getMangaTags()
            if (tagsResult is Result.Success) {
                _uiState.value = _uiState.value.copy(availableTags = tagsResult.data)
            }
        }
        // Reload when language changes globally
        LanguagePreference.selectedLanguageFlow
            .onEach { lang ->
                _uiState.value = _uiState.value.copy(selectedLanguage = lang)
                loadInitial()
            }
            .launchIn(viewModelScope)
    }

    private fun loadInitial() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            fetchManga(reset = true)
        }
    }

    private suspend fun fetchManga(reset: Boolean) {
        val state = _uiState.value
        val offset = if (reset) 0 else state.currentOffset
        val result = MangaRepository.discoverManga(
            query = currentQuery,
            offset = offset,
            statuses = state.selectedStatuses.map { it.apiValue }.toSet(),
            includedTagIds = state.selectedTagIds,
            excludedTagIds = state.excludedTagIds,
            originalLanguages = state.selectedOriginalLanguages.map { it.apiValue }.toSet(),
            demographics = state.selectedDemographics.map { it.apiValue }.toSet(),
            sortKey = state.sortOption.apiKey
        )
        when (result) {
            is Result.Success -> {
                val newList = if (reset) result.data.data
                else _uiState.value.mangaList + result.data.data
                _uiState.value = _uiState.value.copy(
                    mangaList = newList,
                    isLoading = false,
                    isLoadingMore = false,
                    error = null,
                    currentOffset = offset + result.data.data.size,
                    hasMore = (offset + result.data.data.size) < result.data.total
                )
            }
            is Result.Error -> {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    error = result.message
                )
            }
            else -> {}
        }
    }

    fun onSearchQueryChange(query: String) {
        currentQuery = query
        _uiState.value = _uiState.value.copy(searchQuery = query)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(500)
            loadInitial()
        }
    }

    fun loadMore() {
        if (_uiState.value.isLoadingMore || !_uiState.value.hasMore || _uiState.value.isLoading) return
        _uiState.value = _uiState.value.copy(isLoadingMore = true)
        viewModelScope.launch { fetchManga(reset = false) }
    }

    fun selectSortOption(sortOption: MangaSortOption) {
        if (_uiState.value.sortOption == sortOption) return
        _uiState.value = _uiState.value.copy(sortOption = sortOption)
        loadInitial()
    }

    fun applyFilters(
        statuses: Set<MangaPubStatus>,
        tagIds: Set<String>,
        excludedTagIds: Set<String>,
        originalLanguages: Set<MangaOriginalLang>,
        demographics: Set<MangaDemographic>,
        sortOption: MangaSortOption
    ) {
        _uiState.value = _uiState.value.copy(
            selectedStatuses = statuses,
            selectedTagIds = tagIds,
            excludedTagIds = excludedTagIds,
            selectedOriginalLanguages = originalLanguages,
            selectedDemographics = demographics,
            sortOption = sortOption
        )
        loadInitial()
    }

    fun clearFilters() {
        applyFilters(emptySet(), emptySet(), emptySet(), emptySet(), emptySet(), MangaSortOption.FOLLOWED_COUNT)
    }

    fun retry() { loadInitial() }
}
