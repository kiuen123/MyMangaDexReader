package com.example.mymangadexreader.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.UpdateNotificationManager
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import com.example.mymangadexreader.data.repository.TrackedMangaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class UpdatesSourceFilter(val displayName: String) {
    ALL("Tất cả"),
    LIBRARY("Thư viện"),
    MDLIST("MDList"),
    FOLLOW_FEED("Follow Feed")
}

data class UpdatesUiState(
    val allItems: List<TrackedMangaItem> = emptyList(),
    val followFeedChapters: List<ChapterData> = emptyList(),
    val selectedFilter: UpdatesSourceFilter = UpdatesSourceFilter.ALL,
    val isLoading: Boolean = false,
    val isFeedLoading: Boolean = false,
    val error: String? = null,
    val feedError: String? = null
) {
    val filteredItems: List<TrackedMangaItem>
        get() = when (selectedFilter) {
            UpdatesSourceFilter.ALL -> allItems
            UpdatesSourceFilter.LIBRARY -> allItems.filter { it.inLibrary }
            UpdatesSourceFilter.MDLIST -> allItems.filter { it.inMdList }
            UpdatesSourceFilter.FOLLOW_FEED -> emptyList()
        }

    fun countFor(filter: UpdatesSourceFilter): Int = when (filter) {
        UpdatesSourceFilter.ALL -> allItems.size
        UpdatesSourceFilter.LIBRARY -> allItems.count { it.inLibrary }
        UpdatesSourceFilter.MDLIST -> allItems.count { it.inMdList }
        UpdatesSourceFilter.FOLLOW_FEED -> followFeedChapters.size
    }
}

class UpdatesViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(UpdatesUiState())
    val uiState: StateFlow<UpdatesUiState> = _uiState.asStateFlow()

    val unreadUpdatedIds: StateFlow<Set<String>> = UpdateNotificationManager.unreadUpdatedIdsFlow

    init {
        loadUpdates()
    }

    fun loadUpdates(context: Context? = null) {
        if (_uiState.value.selectedFilter == UpdatesSourceFilter.FOLLOW_FEED) {
            loadFollowFeed()
            return
        }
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

    fun selectFilter(filter: UpdatesSourceFilter) {
        _uiState.value = _uiState.value.copy(selectedFilter = filter)
        if (filter == UpdatesSourceFilter.FOLLOW_FEED && _uiState.value.followFeedChapters.isEmpty()) {
            loadFollowFeed()
        }
    }

    fun markMangaAsRead(mangaId: String) {
        UpdateNotificationManager.markMangaAsRead(mangaId)
    }

    fun markAllAsRead() {
        UpdateNotificationManager.markAllAsRead()
    }
}
