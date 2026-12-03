package com.example.mymangadexreader.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.UpdateNotificationManager
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import com.example.mymangadexreader.data.repository.TrackedMangaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

enum class UpdatesSourceFilter(val displayName: String) {
    ALL("Tất cả"),
    LIBRARY("Thư viện"),
    MDLIST("MDList"),
    FOLLOW_FEED("Follow Feed"),
    PUBLIC_LATEST("Mới toàn sàn")
}

data class UpdatesUiState(
    val isLoggedIn: Boolean = TokenManager.isLoggedIn(),
    val allItems: List<TrackedMangaItem> = emptyList(),
    val followFeedChapters: List<ChapterData> = emptyList(),
    val publicLatestChapters: List<ChapterData> = emptyList(),
    val selectedFilter: UpdatesSourceFilter = if (TokenManager.isLoggedIn()) UpdatesSourceFilter.ALL else UpdatesSourceFilter.PUBLIC_LATEST,
    val isLoading: Boolean = false,
    val isFeedLoading: Boolean = false,
    val isPublicLoading: Boolean = false,
    val error: String? = null,
    val feedError: String? = null,
    val publicError: String? = null
) {
    val filteredItems: List<TrackedMangaItem>
        get() = when (selectedFilter) {
            UpdatesSourceFilter.ALL -> allItems
            UpdatesSourceFilter.LIBRARY -> allItems.filter { it.inLibrary }
            UpdatesSourceFilter.MDLIST -> allItems.filter { it.inMdList }
            UpdatesSourceFilter.FOLLOW_FEED, UpdatesSourceFilter.PUBLIC_LATEST -> emptyList()
        }

    fun countFor(filter: UpdatesSourceFilter): Int = when (filter) {
        UpdatesSourceFilter.ALL -> allItems.size
        UpdatesSourceFilter.LIBRARY -> allItems.count { it.inLibrary }
        UpdatesSourceFilter.MDLIST -> allItems.count { it.inMdList }
        UpdatesSourceFilter.FOLLOW_FEED -> followFeedChapters.size
        UpdatesSourceFilter.PUBLIC_LATEST -> publicLatestChapters.size
    }
}

class UpdatesViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(UpdatesUiState())
    val uiState: StateFlow<UpdatesUiState> = _uiState.asStateFlow()

    val unreadUpdatedIds: StateFlow<Set<String>> = UpdateNotificationManager.unreadUpdatedIdsFlow

    init {
        TokenManager.isLoggedInFlow
            .onEach { loggedIn ->
                val currentFilter = _uiState.value.selectedFilter
                val nextFilter = if (!loggedIn && currentFilter != UpdatesSourceFilter.PUBLIC_LATEST) {
                    UpdatesSourceFilter.PUBLIC_LATEST
                } else {
                    currentFilter
                }
                _uiState.value = _uiState.value.copy(isLoggedIn = loggedIn, selectedFilter = nextFilter)
                if (loggedIn && nextFilter != UpdatesSourceFilter.PUBLIC_LATEST) {
                    loadUpdates()
                } else if (nextFilter == UpdatesSourceFilter.PUBLIC_LATEST) {
                    loadPublicLatest()
                }
            }
            .launchIn(viewModelScope)
    }

    fun loadUpdates(context: Context? = null) {
        when (_uiState.value.selectedFilter) {
            UpdatesSourceFilter.FOLLOW_FEED -> {
                loadFollowFeed()
                return
            }
            UpdatesSourceFilter.PUBLIC_LATEST -> {
                loadPublicLatest()
                return
            }
            else -> {}
        }
        if (!TokenManager.isLoggedIn()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            when (val result = MangaRepository.getTrackedMangaUpdates()) {
                is Result.Success -> {
                    UpdateNotificationManager.processFetchedManga(
                        mangaList = result.data.map { it.manga },
                        context = context
                    )
                    _uiState.value = _uiState.value.copy(
                        allItems = result.data,
                        isLoading = false,
                        error = null
                    )
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = result.message
                    )
                }
                else -> {}
            }
        }
    }

    fun loadFollowFeed() {
        if (!TokenManager.isLoggedIn()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isFeedLoading = true, feedError = null)
            when (val result = MangaRepository.getFollowedMangaFeed()) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(
                        followFeedChapters = result.data.data,
                        isFeedLoading = false,
                        feedError = null
                    )
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isFeedLoading = false,
                        feedError = result.message
                    )
                }
                else -> {}
            }
        }
    }

    fun loadPublicLatest() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isPublicLoading = true, publicError = null)
            when (val result = MangaRepository.getLatestChapters()) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(
                        publicLatestChapters = result.data.data,
                        isPublicLoading = false,
                        publicError = null
                    )
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isPublicLoading = false,
                        publicError = result.message
                    )
                }
                else -> {}
            }
        }
    }

    fun selectFilter(filter: UpdatesSourceFilter) {
        _uiState.value = _uiState.value.copy(selectedFilter = filter)
        when (filter) {
            UpdatesSourceFilter.FOLLOW_FEED -> if (_uiState.value.followFeedChapters.isEmpty()) loadFollowFeed()
            UpdatesSourceFilter.PUBLIC_LATEST -> if (_uiState.value.publicLatestChapters.isEmpty()) loadPublicLatest()
            else -> if (TokenManager.isLoggedIn() && _uiState.value.allItems.isEmpty()) loadUpdates()
        }
    }

    fun markMangaAsRead(mangaId: String) {
        UpdateNotificationManager.markMangaAsRead(mangaId)
    }

    fun markAllAsRead() {
        UpdateNotificationManager.markAllAsRead()
    }
}
