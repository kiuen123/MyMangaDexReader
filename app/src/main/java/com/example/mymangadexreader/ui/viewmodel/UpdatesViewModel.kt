package com.example.mymangadexreader.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.UpdateNotificationManager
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
    MDLIST("MDList")
}

data class UpdatesUiState(
    val allItems: List<TrackedMangaItem> = emptyList(),
    val selectedFilter: UpdatesSourceFilter = UpdatesSourceFilter.ALL,
    val isLoading: Boolean = false,
    val error: String? = null
) {
    val filteredItems: List<TrackedMangaItem>
        get() = when (selectedFilter) {
            UpdatesSourceFilter.ALL -> allItems
            UpdatesSourceFilter.LIBRARY -> allItems.filter { it.inLibrary }
            UpdatesSourceFilter.MDLIST -> allItems.filter { it.inMdList }
        }

    fun countFor(filter: UpdatesSourceFilter): Int = when (filter) {
        UpdatesSourceFilter.ALL -> allItems.size
        UpdatesSourceFilter.LIBRARY -> allItems.count { it.inLibrary }
        UpdatesSourceFilter.MDLIST -> allItems.count { it.inMdList }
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

    fun selectFilter(filter: UpdatesSourceFilter) {
        _uiState.value = _uiState.value.copy(selectedFilter = filter)
    }

    fun markMangaAsRead(mangaId: String) {
        UpdateNotificationManager.markMangaAsRead(mangaId)
    }

    fun markAllAsRead() {
        UpdateNotificationManager.markAllAsRead()
    }
}
