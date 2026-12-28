package com.example.mymangadexreader.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.LanguageOption
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.SavedFilterPreset
import com.example.mymangadexreader.data.SearchFilterManager
import com.example.mymangadexreader.data.model.AuthorData
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaStatisticsData
import com.example.mymangadexreader.data.model.ScanlationGroupData
import com.example.mymangadexreader.data.model.Tag
import com.example.mymangadexreader.data.model.MangaListResponse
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

enum class HomeSearchMode(val displayName: String) {
    MANGA("Truyện"),
    AUTHOR("Tác giả"),
    GROUP("Nhóm dịch")
}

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
    val searchMode: HomeSearchMode = HomeSearchMode.MANGA,
    val mangaList: List<MangaData> = emptyList(),
    val statisticsMap: Map<String, MangaStatisticsData> = emptyMap(),
    val authorResults: List<AuthorData> = emptyList(),
    val groupResults: List<ScanlationGroupData> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreFailed: Boolean = false,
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
    val sortOption: MangaSortOption = MangaSortOption.FOLLOWED_COUNT,
    val isPickingRandom: Boolean = false,
    val actionMessage: String? = null
) {
    val activeFilterCount: Int
        get() = selectedTagIds.size + excludedTagIds.size + selectedStatuses.size +
            selectedOriginalLanguages.size + selectedDemographics.size +
            if (sortOption != MangaSortOption.FOLLOWED_COUNT) 1 else 0
}

internal fun shouldAutoLoadMore(
    totalItems: Int,
    lastVisibleIndex: Int,
    hasMore: Boolean,
    isLoadingMore: Boolean,
    loadMoreFailed: Boolean
): Boolean = totalItems > 0 && lastVisibleIndex >= totalItems - 4 && hasMore && !isLoadingMore && !loadMoreFailed

private suspend fun discoverManga(query: String, offset: Int, state: HomeUiState): Result<MangaListResponse> =
    MangaRepository.discoverManga(
        query = query,
        offset = offset,
        statuses = state.selectedStatuses.map { it.apiValue }.toSet(),
        includedTagIds = state.selectedTagIds,
        excludedTagIds = state.excludedTagIds,
        originalLanguages = state.selectedOriginalLanguages.map { it.apiValue }.toSet(),
        demographics = state.selectedDemographics.map { it.apiValue }.toSet(),
        sortKey = state.sortOption.apiKey
    )

class HomeViewModel(
    private val fetchTags: suspend () -> Result<List<Tag>> = { MangaRepository.getMangaTags() },
    private val discover: suspend (query: String, offset: Int, state: HomeUiState) -> Result<MangaListResponse> =
        ::discoverManga,
    private val fetchStatistics: suspend (mangaIds: List<String>) -> Result<Map<String, MangaStatisticsData>> =
        { MangaRepository.getBatchMangaStatistics(it) }
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val searchHistory: StateFlow<List<String>> = SearchFilterManager.searchHistoryFlow
    val savedPresets: StateFlow<List<SavedFilterPreset>> = SearchFilterManager.savedPresetsFlow

    private var searchJob: Job? = null
    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var tagsJob: Job? = null
    private var currentQuery: String = ""

    init {
        loadTagsIfNeeded()
        LanguagePreference.selectedLanguageFlow
            .onEach { lang ->
                _uiState.value = _uiState.value.copy(selectedLanguage = lang)
                loadInitial()
            }
            .launchIn(viewModelScope)
    }

    private fun loadTagsIfNeeded() {
        if (_uiState.value.availableTags.isNotEmpty() || tagsJob?.isActive == true) return
        tagsJob = viewModelScope.launch {
            val tagsResult = fetchTags()
            if (tagsResult is Result.Success) {
                _uiState.value = _uiState.value.copy(availableTags = tagsResult.data)
            }
        }
    }

    private fun loadInitial() {
        loadJob?.cancel()
        loadMoreJob?.cancel()
        loadJob = viewModelScope.launch {
            val mode = _uiState.value.searchMode
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                isLoadingMore = false,
                loadMoreFailed = false,
                error = null,
                mangaList = if (mode == HomeSearchMode.MANGA) emptyList() else _uiState.value.mangaList,
                currentOffset = if (mode == HomeSearchMode.MANGA) 0 else _uiState.value.currentOffset,
                hasMore = if (mode == HomeSearchMode.MANGA) false else _uiState.value.hasMore
            )
            when (mode) {
                HomeSearchMode.MANGA -> fetchManga(reset = true)
                HomeSearchMode.AUTHOR -> fetchAuthors()
                HomeSearchMode.GROUP -> fetchGroups()
            }
        }
    }

    private suspend fun fetchAuthors() {
        when (val res = MangaRepository.searchAuthors(currentQuery)) {
            is Result.Success -> {
                _uiState.value = _uiState.value.copy(
                    authorResults = res.data,
                    isLoading = false,
                    error = null
                )
            }
            is Result.Error -> {
                _uiState.value = _uiState.value.copy(isLoading = false, error = res.message)
            }
            else -> {}
        }
    }

    private suspend fun fetchGroups() {
        when (val res = MangaRepository.searchGroups(currentQuery)) {
            is Result.Success -> {
                _uiState.value = _uiState.value.copy(
                    groupResults = res.data,
                    isLoading = false,
                    error = null
                )
            }
            is Result.Error -> {
                _uiState.value = _uiState.value.copy(isLoading = false, error = res.message)
            }
            else -> {}
        }
    }

    private suspend fun fetchManga(reset: Boolean) {
        val state = _uiState.value
        val offset = if (reset) 0 else state.currentOffset
        val result = discover(currentQuery, offset, state)
        when (result) {
            is Result.Success -> {
                val fetched = result.data.data
                val newList = if (reset) fetched else (_uiState.value.mangaList + fetched).distinctBy { it.id }
                _uiState.value = _uiState.value.copy(
                    mangaList = newList,
                    isLoading = false,
                    isLoadingMore = false,
                    loadMoreFailed = false,
                    error = null,
                    currentOffset = offset + fetched.size,
                    hasMore = (offset + fetched.size) < result.data.total
                )
                fetchBatchStatistics(fetched.map { it.id })
            }
            is Result.Error -> {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    loadMoreFailed = !reset,
                    error = result.message
                )
            }
            else -> {}
        }
    }

    private fun fetchBatchStatistics(ids: List<String>) {
        val missingIds = ids.filter { it !in _uiState.value.statisticsMap }
        if (missingIds.isEmpty()) return
        viewModelScope.launch {
            val statsRes = fetchStatistics(missingIds)
            if (statsRes is Result.Success && statsRes.data.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(
                    statisticsMap = _uiState.value.statisticsMap + statsRes.data
                )
            }
        }
    }

    fun selectSearchMode(mode: HomeSearchMode) {
        if (_uiState.value.searchMode == mode) return
        _uiState.value = _uiState.value.copy(searchMode = mode)
        loadInitial()
    }

    fun onSearchQueryChange(query: String) {
        currentQuery = query
        _uiState.value = _uiState.value.copy(searchQuery = query)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(500)
            if (query.trim().length >= 2) {
                SearchFilterManager.addSearchQuery(query)
            }
            loadInitial()
        }
    }

    fun selectSearchHistory(query: String) {
        currentQuery = query
        _uiState.value = _uiState.value.copy(searchQuery = query)
        searchJob?.cancel()
        SearchFilterManager.addSearchQuery(query)
        loadInitial()
    }

    fun removeSearchHistory(query: String) {
        SearchFilterManager.removeSearchQuery(query)
    }

    fun clearSearchHistory() {
        SearchFilterManager.clearSearchHistory()
    }

    fun saveCurrentFilterPreset(
        name: String,
        statuses: Set<MangaPubStatus>,
        tagIds: Set<String>,
        excludedTagIds: Set<String>,
        originalLanguages: Set<MangaOriginalLang>,
        demographics: Set<MangaDemographic>,
        sortOption: MangaSortOption
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        SearchFilterManager.savePreset(
            SavedFilterPreset(
                name = cleanName,
                statuses = statuses.map { it.name },
                includedTagIds = tagIds.toList(),
                excludedTagIds = excludedTagIds.toList(),
                originalLanguages = originalLanguages.map { it.name },
                demographics = demographics.map { it.name },
                sortOption = sortOption.name
            )
        )
    }

    fun applySavedPreset(preset: SavedFilterPreset) {
        val statuses = preset.statuses.mapNotNull { runCatching { MangaPubStatus.valueOf(it) }.getOrNull() }.toSet()
        val origLangs = preset.originalLanguages.mapNotNull { runCatching { MangaOriginalLang.valueOf(it) }.getOrNull() }.toSet()
        val demos = preset.demographics.mapNotNull { runCatching { MangaDemographic.valueOf(it) }.getOrNull() }.toSet()
        val sort = runCatching { MangaSortOption.valueOf(preset.sortOption) }.getOrElse { MangaSortOption.FOLLOWED_COUNT }
        applyFilters(
            statuses = statuses,
            tagIds = preset.includedTagIds.toSet(),
            excludedTagIds = preset.excludedTagIds.toSet(),
            originalLanguages = origLangs,
            demographics = demos,
            sortOption = sort
        )
    }

    fun deleteSavedPreset(id: String) {
        SearchFilterManager.deletePreset(id)
    }

    fun loadMore() {
        if (_uiState.value.searchMode != HomeSearchMode.MANGA) return
        if (_uiState.value.isLoadingMore || !_uiState.value.hasMore || _uiState.value.isLoading || _uiState.value.loadMoreFailed) return
        _uiState.value = _uiState.value.copy(isLoadingMore = true, loadMoreFailed = false, error = null)
        loadMoreJob = viewModelScope.launch { fetchManga(reset = false) }
    }

    internal fun retryLoadMore() {
        if (_uiState.value.searchMode != HomeSearchMode.MANGA) return
        if (_uiState.value.isLoadingMore || !_uiState.value.hasMore || _uiState.value.isLoading) return
        _uiState.value = _uiState.value.copy(isLoadingMore = true, loadMoreFailed = false, error = null)
        loadMoreJob = viewModelScope.launch { fetchManga(reset = false) }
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

    fun retry() {
        loadTagsIfNeeded()
        loadInitial()
    }

    fun clearActionMessage() {
        _uiState.value = _uiState.value.copy(actionMessage = null)
    }

    fun pickRandomManga(onPicked: (String) -> Unit) {
        if (_uiState.value.isPickingRandom) return
        val state = _uiState.value
        _uiState.value = state.copy(isPickingRandom = true, actionMessage = null)
        viewModelScope.launch {
            val res = MangaRepository.getRandomManga(
                query = currentQuery,
                statuses = state.selectedStatuses.map { it.apiValue }.toSet(),
                includedTagIds = state.selectedTagIds,
                excludedTagIds = state.excludedTagIds,
                originalLanguages = state.selectedOriginalLanguages.map { it.apiValue }.toSet(),
                demographics = state.selectedDemographics.map { it.apiValue }.toSet()
            )
            when (res) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(isPickingRandom = false)
                    onPicked(res.data.id)
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isPickingRandom = false,
                        actionMessage = res.message
                    )
                }
                else -> {
                    _uiState.value = _uiState.value.copy(isPickingRandom = false)
                }
            }
        }
    }
}
