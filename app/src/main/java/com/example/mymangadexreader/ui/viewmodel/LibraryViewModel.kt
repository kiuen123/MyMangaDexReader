package com.example.mymangadexreader.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaListResponse
import com.example.mymangadexreader.data.model.MangaStatus
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class LibraryUiState(
    val isLoggedIn: Boolean = TokenManager.isLoggedIn(),
    val statusMap: Map<String, String> = emptyMap(),      // mangaId -> statusCode
    val followedManga: List<MangaData> = emptyList(),
    val selectedStatus: MangaStatus? = MangaStatus.READING, // null = Đang theo dõi
    val mangaList: List<MangaData> = emptyList(),
    val isLoadingStatuses: Boolean = false,
    val isLoadingManga: Boolean = false,
    val isSyncingReadMarkers: Boolean = false,
    val actionMessage: String? = null,
    val error: String? = null
) {
    /** IDs for the currently selected status */
    val selectedIds: List<String>
        get() = selectedStatus?.let { st ->
            statusMap.entries.filter { it.value == st.code }.map { it.key }
        } ?: emptyList()

    /** Count per status for badge display */
    fun countFor(status: MangaStatus) = statusMap.values.count { it == status.code }
}

class LibraryViewModel(
    private val fetchStatuses: suspend () -> Result<Map<String, String>> = { MangaRepository.getMangaStatuses() },
    private val fetchFollowed: suspend () -> Result<List<MangaData>> = { MangaRepository.getFollowedManga() },
    private val fetchManga: suspend (ids: List<String>) -> Result<MangaListResponse> =
        { MangaRepository.getMangaByIds(it) },
    private val fetchReadMarkers: suspend (mangaIds: List<String>) -> Result<Map<String, List<String>>> =
        { MangaRepository.getBatchMangaReadMarkers(it) }
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var libraryJob: Job? = null
    private var mangaJob: Job? = null

    /** An empty tab only counts as empty when the list behind it was really loaded. */
    private var statusError: String? = null
    private var followedError: String? = null

    init {
        TokenManager.isLoggedInFlow
            .onEach { loggedIn ->
                _uiState.value = _uiState.value.copy(isLoggedIn = loggedIn)
                if (loggedIn) {
                    loadLibrary()
                } else {
                    libraryJob?.cancel()
                    mangaJob?.cancel()
                    _uiState.value = LibraryUiState(isLoggedIn = false)
                }
            }
            .launchIn(viewModelScope)
    }

    fun loadLibrary() {
        if (!TokenManager.isLoggedIn()) {
            _uiState.value = LibraryUiState(isLoggedIn = false)
            return
        }
        libraryJob?.cancel()
        libraryJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingStatuses = true, error = null)
            val statusResult = fetchStatuses()
            val followedResult = fetchFollowed()
            statusError = (statusResult as? Result.Error)?.message
            followedError = (followedResult as? Result.Error)?.message
            val followed = (followedResult as? Result.Success)?.data ?: _uiState.value.followedManga

            when (statusResult) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(
                        statusMap = statusResult.data,
                        followedManga = followed,
                        isLoadingStatuses = false
                    )
                    loadMangaForCurrentSelection()
                    val allIds = (statusResult.data.keys + followed.map { it.id }).distinct()
                    syncBatchReadMarkers(allIds, showToast = false)
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        followedManga = followed,
                        isLoadingStatuses = false,
                        error = statusResult.message
                    )
                    if (_uiState.value.selectedStatus == null) loadMangaForCurrentSelection()
                }
                else -> {}
            }
        }
    }

    fun syncReadMarkersNow() {
        val allIds = (_uiState.value.statusMap.keys + _uiState.value.followedManga.map { it.id }).distinct()
        if (allIds.isEmpty()) return
        syncBatchReadMarkers(allIds, showToast = true)
    }

    private fun syncBatchReadMarkers(mangaIds: List<String>, showToast: Boolean) {
        if (mangaIds.isEmpty()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSyncingReadMarkers = true)
            when (val res = fetchReadMarkers(mangaIds)) {
                is Result.Success -> {
                    var totalMerged = 0
                    res.data.forEach { (mangaId, chapterIds) ->
                        if (chapterIds.isNotEmpty()) {
                            ReadingHistoryManager.markChaptersReadBatch(chapterIds, mangaId)
                            totalMerged += chapterIds.size
                        }
                    }
                    _uiState.value = _uiState.value.copy(
                        isSyncingReadMarkers = false,
                        actionMessage = if (showToast) "Đã đồng bộ $totalMerged dấu đã đọc" else null
                    )
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isSyncingReadMarkers = false,
                        actionMessage = if (showToast) res.message else null
                    )
                }
                else -> _uiState.value = _uiState.value.copy(isSyncingReadMarkers = false)
            }
        }
    }

    fun selectStatus(status: MangaStatus?) {
        if (_uiState.value.selectedStatus == status) return
        _uiState.value = _uiState.value.copy(
            selectedStatus = status,
            mangaList = emptyList()
        )
        loadMangaForCurrentSelection()
    }

    fun clearActionMessage() {
        _uiState.value = _uiState.value.copy(actionMessage = null)
    }

    private fun loadMangaForCurrentSelection() {
        mangaJob?.cancel()
        if (_uiState.value.selectedStatus == null) {
            _uiState.value = _uiState.value.copy(
                mangaList = _uiState.value.followedManga,
                isLoadingManga = false,
                error = followedError
            )
            return
        }
        val ids = _uiState.value.selectedIds
        if (ids.isEmpty()) {
            _uiState.value = _uiState.value.copy(mangaList = emptyList(), isLoadingManga = false, error = statusError)
            return
        }
        mangaJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingManga = true, error = null)
            when (val result = fetchManga(ids)) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(
                        mangaList = result.data.data,
                        isLoadingManga = false
                    )
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoadingManga = false,
                        error = result.message
                    )
                }
                else -> {}
            }
        }
    }
}
