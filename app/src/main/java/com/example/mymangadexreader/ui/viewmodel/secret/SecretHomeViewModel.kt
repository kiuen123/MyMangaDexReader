package com.example.mymangadexreader.ui.viewmodel.secret

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.secret.NhentaiErrorKind
import com.example.mymangadexreader.data.secret.NhentaiGalleryDto
import com.example.mymangadexreader.data.secret.NhentaiGalleryListResponse
import com.example.mymangadexreader.data.secret.NhentaiLanguageFilter
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiResult
import com.example.mymangadexreader.data.secret.NhentaiSortOption
import com.example.mymangadexreader.data.secret.SavedSecretFilters
import com.example.mymangadexreader.data.secret.SecretAuthManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class SecretHomeUiState(
    val galleries: List<NhentaiGalleryDto> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val isCloudflareBlocked: Boolean = false,
    val searchQuery: String = "",
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val hasMore: Boolean = false,
    val sortOption: NhentaiSortOption = NhentaiSortOption.NEWEST,
    val languageFilter: NhentaiLanguageFilter = SecretAuthManager.defaultLanguage,
    val includedTags: Set<String> = emptySet(),
    val excludedTags: Set<String> = emptySet(),
    val includedArtists: Set<String> = emptySet(),
    val excludedArtists: Set<String> = emptySet(),
    val discoveredTags: List<String> = emptyList(),
    val discoveredArtists: List<String> = emptyList(),
    val isPickingRandom: Boolean = false,
    val actionMessage: String? = null
) {
    val activeFilterCount: Int
        get() = includedTags.size + excludedTags.size +
            includedArtists.size + excludedArtists.size +
            (if (sortOption != NhentaiSortOption.NEWEST) 1 else 0) +
            (if (languageFilter != SecretAuthManager.defaultLanguage) 1 else 0)

    val directNumericId: Long?
        get() = searchQuery.trim().removePrefix("#").toLongOrNull()?.takeIf { it > 0L }
}

/** Everything that decides which galleries are listed. */
private data class GalleryCriteria(val searchQuery: String, val filters: SavedSecretFilters)

private fun SecretHomeUiState.criteria() = GalleryCriteria(
    searchQuery = searchQuery,
    filters = SavedSecretFilters(
        sortOption = sortOption,
        languageFilter = languageFilter,
        includedTags = includedTags,
        excludedTags = excludedTags,
        includedArtists = includedArtists,
        excludedArtists = excludedArtists
    )
)

private suspend fun fetchGalleries(s: SecretHomeUiState, page: Int): NhentaiResult<NhentaiGalleryListResponse> {
    val hasQueryOrTags = s.searchQuery.isNotBlank() ||
        s.includedTags.isNotEmpty() ||
        s.excludedTags.isNotEmpty() ||
        s.includedArtists.isNotEmpty() ||
        s.excludedArtists.isNotEmpty()

    return if (hasQueryOrTags) {
        NhentaiRepository.searchGalleries(
            query = s.searchQuery,
            sort = s.sortOption,
            page = page,
            languageFilter = s.languageFilter,
            includedTags = s.includedTags,
            excludedTags = s.excludedTags,
            includedArtists = s.includedArtists,
            excludedArtists = s.excludedArtists
        )
    } else {
        NhentaiRepository.getGalleries(
            page = page,
            languageFilter = s.languageFilter,
            sort = s.sortOption
        )
    }
}

class SecretHomeViewModel(
    private val fetch: suspend (SecretHomeUiState, Int) -> NhentaiResult<NhentaiGalleryListResponse> = ::fetchGalleries,
    private val syncCdn: suspend () -> Unit = { NhentaiRepository.syncCdnConfig() }
) : ViewModel() {

    private val initialSavedFilters = SecretAuthManager.loadSavedFilters()
    private val _uiState = MutableStateFlow(
        SecretHomeUiState(
            sortOption = initialSavedFilters.sortOption,
            languageFilter = initialSavedFilters.languageFilter,
            includedTags = initialSavedFilters.includedTags,
            excludedTags = initialSavedFilters.excludedTags,
            includedArtists = initialSavedFilters.includedArtists,
            excludedArtists = initialSavedFilters.excludedArtists
        )
    )
    val uiState: StateFlow<SecretHomeUiState> = _uiState.asStateFlow()

    val searchHistory: StateFlow<List<String>> = SecretAuthManager.searchHistoryFlow

    private var searchJob: Job? = null
    private var loadJob: Job? = null
    private var filterRefreshJob: Job? = null

    /** Criteria of the galleries in the current state; null before the first load. */
    private var loadedCriteria: GalleryCriteria? = null

    init {
        viewModelScope.launch {
            syncCdn()
        }
        refresh()

        SecretAuthManager.defaultLanguageFlow
            .drop(1)
            .onEach { lang ->
                _uiState.value = _uiState.value.copy(languageFilter = lang)
                persistCurrentFilters()
                refresh()
            }
            .launchIn(viewModelScope)

        SecretAuthManager.blurBlacklistedFlow
            .drop(1)
            .onEach { refresh() }
            .launchIn(viewModelScope)

        NhentaiRepository.blacklistedTagIdsFlow
            .onEach { blockedIds ->
                if (blockedIds.isNotEmpty() && !SecretAuthManager.blurBlacklistedInsteadOfHide) {
                    val filtered = _uiState.value.galleries.filter { g ->
                        @Suppress("USELESS_ELVIS")
                        val tags = g.tags ?: emptyList()
                        tags.none { it.id in blockedIds }
                    }
                    if (filtered.size != _uiState.value.galleries.size) {
                        _uiState.value = _uiState.value.copy(galleries = filtered)
                    }
                }
            }
            .launchIn(viewModelScope)
    }

    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                isLoadingMore = false,
                error = null,
                isCloudflareBlocked = false
            )
            fetchPage(page = 1, reset = true)
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.value = _uiState.value.copy(searchQuery = newQuery)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(450L)
            refresh()
        }
    }

    fun submitSearch(query: String = _uiState.value.searchQuery) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isNotBlank()) {
            SecretAuthManager.addSearchHistory(trimmed)
        }
        _uiState.value = _uiState.value.copy(searchQuery = query)
        refresh()
    }

    fun removeSearchHistory(query: String) {
        SecretAuthManager.removeSearchHistory(query)
    }

    fun selectSortOption(option: NhentaiSortOption) {
        if (_uiState.value.sortOption == option) return
        _uiState.value = _uiState.value.copy(sortOption = option)
        persistCurrentFilters()
        refresh()
    }

    fun selectLanguageFilter(filter: NhentaiLanguageFilter) {
        if (_uiState.value.languageFilter == filter) return
        _uiState.value = _uiState.value.copy(languageFilter = filter)
        persistCurrentFilters()
        refresh()
    }

    fun applyFilters(
        languageFilter: NhentaiLanguageFilter,
        includedTags: Set<String>,
        excludedTags: Set<String>,
        includedArtists: Set<String>,
        excludedArtists: Set<String>
    ) {
        filterRefreshJob?.cancel()
        _uiState.value = _uiState.value.copy(
            languageFilter = languageFilter,
            includedTags = includedTags,
            excludedTags = excludedTags,
            includedArtists = includedArtists,
            excludedArtists = excludedArtists
        )
        persistCurrentFilters()
        refresh()
    }

    fun toggleTagTriState(tag: String) {
        val clean = tag.trim().lowercase()
        if (clean.isBlank()) return
        val s = _uiState.value
        val (nextInc, nextExc) = cycleTriStateSet(clean, s.includedTags, s.excludedTags)
        _uiState.value = s.copy(includedTags = nextInc, excludedTags = nextExc)
        persistCurrentFilters()
        scheduleFilterRefresh()
    }

    fun toggleArtistTriState(artist: String) {
        val clean = artist.trim().lowercase()
        if (clean.isBlank()) return
        val s = _uiState.value
        val (nextInc, nextExc) = cycleTriStateSet(clean, s.includedArtists, s.excludedArtists)
        _uiState.value = s.copy(includedArtists = nextInc, excludedArtists = nextExc)
        persistCurrentFilters()
        scheduleFilterRefresh()
    }

    fun addAndIncludeTag(tag: String) {
        val clean = tag.trim().lowercase()
        if (clean.isBlank()) return
        val s = _uiState.value
        _uiState.value = s.copy(
            excludedTags = s.excludedTags - clean,
            includedTags = s.includedTags + clean
        )
        persistCurrentFilters()
        scheduleFilterRefresh()
    }

    fun addAndIncludeArtist(artist: String) {
        val clean = artist.trim().lowercase()
        if (clean.isBlank()) return
        val s = _uiState.value
        _uiState.value = s.copy(
            excludedArtists = s.excludedArtists - clean,
            includedArtists = s.includedArtists + clean
        )
        persistCurrentFilters()
        scheduleFilterRefresh()
    }

    private fun persistCurrentFilters() {
        val s = _uiState.value
        SecretAuthManager.saveFilters(
            SavedSecretFilters(
                sortOption = s.sortOption,
                languageFilter = s.languageFilter,
                includedTags = s.includedTags,
                excludedTags = s.excludedTags,
                includedArtists = s.includedArtists,
                excludedArtists = s.excludedArtists
            )
        )
    }

    private fun scheduleFilterRefresh() {
        filterRefreshJob?.cancel()
        filterRefreshJob = viewModelScope.launch {
            delay(250L)
            refresh()
        }
    }

    private fun cycleTriStateSet(
        item: String,
        included: Set<String>,
        excluded: Set<String>
    ): Pair<Set<String>, Set<String>> = when {
        item !in included && item !in excluded -> (included + item) to excluded
        item in included -> (included - item) to (excluded + item)
        else -> included to (excluded - item)
    }

    fun clearAllFilters() {
        filterRefreshJob?.cancel()
        _uiState.value = _uiState.value.copy(
            includedTags = emptySet(),
            excludedTags = emptySet(),
            includedArtists = emptySet(),
            excludedArtists = emptySet(),
            sortOption = NhentaiSortOption.NEWEST,
            languageFilter = SecretAuthManager.defaultLanguage
        )
        SecretAuthManager.clearSavedFilters()
        refresh()
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        // New criteria are about to be loaded from page 1.
        if (state.criteria() != loadedCriteria) return
        _uiState.value = state.copy(isLoadingMore = true)
        loadJob = viewModelScope.launch {
            fetchPage(page = state.currentPage + 1, reset = false)
        }
    }

    private suspend fun fetchPage(page: Int, reset: Boolean) {
        val s = _uiState.value
        val criteria = s.criteria()
        val result = fetch(s, page)
        // The repository may turn a cancellation into an error result.
        currentCoroutineContext().ensureActive()
        // The criteria changed meanwhile: a refresh is already scheduled and resets the loading flags.
        if (_uiState.value.criteria() != criteria) return

        when (result) {
            is NhentaiResult.Success -> {
                val data = result.data
                loadedCriteria = criteria
                @Suppress("USELESS_ELVIS")
                val safeResult = data.result ?: emptyList()
                val merged = if (reset) safeResult else (_uiState.value.galleries + safeResult).distinctBy { it.id }
                val allTagsFromPage = safeResult.flatMap {
                    @Suppress("USELESS_ELVIS")
                    (it.tags ?: emptyList())
                }
                val newTags = allTagsFromPage
                    .filter { it.type.equals("tag", ignoreCase = true) && it.name.isNotBlank() }
                    .map { it.name.lowercase() }
                val newArtists = allTagsFromPage
                    .filter { it.type.equals("artist", ignoreCase = true) && it.name.isNotBlank() }
                    .map { it.name.lowercase() }
                _uiState.value = _uiState.value.copy(
                    galleries = merged,
                    discoveredTags = (_uiState.value.discoveredTags + newTags).distinct(),
                    discoveredArtists = (_uiState.value.discoveredArtists + newArtists).distinct(),
                    isLoading = false,
                    isLoadingMore = false,
                    error = null,
                    isCloudflareBlocked = false,
                    currentPage = page,
                    totalPages = data.numPages.coerceAtLeast(1),
                    hasMore = page < data.numPages
                )

                val missingTagIds = safeResult
                    .filter {
                        @Suppress("USELESS_ELVIS")
                        (it.tags ?: emptyList()).isEmpty()
                    }
                    .flatMap {
                        @Suppress("USELESS_ELVIS")
                        (it.tagIds ?: emptyList())
                    }
                    .distinct()
                    .take(60)
                if (missingTagIds.isNotEmpty()) {
                    viewModelScope.launch {
                        val resolved = NhentaiRepository.getTagsByIds(missingTagIds)
                        if (resolved is NhentaiResult.Success) {
                            val rTags = resolved.data
                                .filter { it.type.equals("tag", ignoreCase = true) && it.name.isNotBlank() }
                                .map { it.name.lowercase() }
                            val rArtists = resolved.data
                                .filter { it.type.equals("artist", ignoreCase = true) && it.name.isNotBlank() }
                                .map { it.name.lowercase() }
                            if (rTags.isNotEmpty() || rArtists.isNotEmpty()) {
                                _uiState.value = _uiState.value.copy(
                                    discoveredTags = (_uiState.value.discoveredTags + rTags).distinct(),
                                    discoveredArtists = (_uiState.value.discoveredArtists + rArtists).distinct()
                                )
                            }
                        }
                    }
                }
            }
            is NhentaiResult.Error -> {
                // Galleries of other criteria must not pose as the ones that failed to load.
                val outdated = reset && loadedCriteria != criteria
                _uiState.value = _uiState.value.copy(
                    galleries = if (outdated) emptyList() else _uiState.value.galleries,
                    hasMore = !outdated && _uiState.value.hasMore,
                    isLoading = false,
                    isLoadingMore = false,
                    error = result.message,
                    isCloudflareBlocked = result.kind == NhentaiErrorKind.CLOUDFLARE
                )
            }
        }
    }

    fun pickRandomGallery(onSuccess: (Long) -> Unit) {
        if (_uiState.value.isPickingRandom) return
        _uiState.value = _uiState.value.copy(isPickingRandom = true)
        viewModelScope.launch {
            when (val res = NhentaiRepository.getRandomGallery()) {
                is NhentaiResult.Success -> {
                    _uiState.value = _uiState.value.copy(isPickingRandom = false)
                    onSuccess(res.data.id)
                }
                is NhentaiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isPickingRandom = false,
                        actionMessage = res.message
                    )
                }
            }
        }
    }

    fun clearActionMessage() {
        _uiState.value = _uiState.value.copy(actionMessage = null)
    }
}
