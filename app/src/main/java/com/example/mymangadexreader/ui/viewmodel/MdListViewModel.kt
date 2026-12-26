package com.example.mymangadexreader.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaListResponse
import com.example.mymangadexreader.data.model.MdListData
import com.example.mymangadexreader.data.model.MdListResponse
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class MdListUiState(
    val isLoggedIn: Boolean = TokenManager.isLoggedIn(),
    val lists: List<MdListData> = emptyList(),
    val followedLists: List<MdListData> = emptyList(),
    val isLoading: Boolean = false,
    val isMutating: Boolean = false,
    val error: String? = null,
    val actionMessage: String? = null,
    // opened list content
    val selectedList: MdListData? = null,
    val listManga: List<MangaData> = emptyList(),
    val isMangaLoading: Boolean = false,
    val mangaError: String? = null
)

private fun MdListData.withoutManga(mangaId: String): MdListData =
    copy(relationships = relationships.filterNot { it.type == "manga" && it.id == mangaId })

class MdListViewModel(
    private val fetchLists: suspend () -> Result<MdListResponse> = { MangaRepository.getUserLists() },
    private val fetchFollowedLists: suspend () -> Result<List<MdListData>> = { MangaRepository.getFollowedLists() },
    private val fetchList: suspend (listId: String) -> Result<MdListData> = { MangaRepository.getPublicMdList(it) },
    private val fetchManga: suspend (ids: List<String>) -> Result<MangaListResponse> =
        { MangaRepository.getMangaByIds(it) },
    private val saveList: suspend (listId: String, name: String, visibility: String, version: Int) -> Result<MdListData> =
        { listId, name, visibility, version -> MangaRepository.updateMdList(listId, name, visibility, version) },
    private val removeManga: suspend (mangaId: String, listId: String) -> Result<Unit> =
        { mangaId, listId -> MangaRepository.removeMangaFromList(mangaId, listId) }
) : ViewModel() {

    private val _uiState = MutableStateFlow(MdListUiState())
    val uiState: StateFlow<MdListUiState> = _uiState.asStateFlow()

    private var listsJob: Job? = null
    private var mangaJob: Job? = null

    /** Changes go out one at a time: each of them raises the version that the next one has to name. */
    private val mutations = Mutex()

    init {
        TokenManager.isLoggedInFlow
            .onEach { loggedIn ->
                _uiState.value = _uiState.value.copy(isLoggedIn = loggedIn)
                if (loggedIn) {
                    loadLists()
                } else {
                    listsJob?.cancel()
                    mangaJob?.cancel()
                    _uiState.value = MdListUiState(isLoggedIn = false)
                }
            }
            .launchIn(viewModelScope)
    }

    fun clearActionMessage() {
        _uiState.value = _uiState.value.copy(actionMessage = null)
    }

    fun loadLists() {
        if (!TokenManager.isLoggedIn()) {
            _uiState.value = MdListUiState(isLoggedIn = false)
            return
        }
        _uiState.value = _uiState.value.copy(isLoading = true, error = null)
        listsJob?.cancel()
        listsJob = viewModelScope.launch {
            val followedRes = fetchFollowedLists()
            val followed = (followedRes as? Result.Success)?.data ?: _uiState.value.followedLists
            when (val result = fetchLists()) {
                is Result.Success -> {
                    val fetchedLists = result.data.data
                    val updatedSelected = _uiState.value.selectedList?.let { current ->
                        fetchedLists.firstOrNull { it.id == current.id }
                    }
                    _uiState.value = _uiState.value.copy(
                        lists = fetchedLists,
                        followedLists = followed.filter { f -> fetchedLists.none { it.id == f.id } },
                        selectedList = updatedSelected ?: _uiState.value.selectedList,
                        isLoading = false
                    )
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        followedLists = followed,
                        isLoading = false,
                        error = result.message
                    )
                }
                else -> {}
            }
        }
    }

    private fun mutate(change: suspend () -> Unit) {
        viewModelScope.launch {
            mutations.withLock {
                _uiState.value = _uiState.value.copy(isMutating = true)
                change()
            }
        }
    }

    fun createList(name: String, visibility: String = "private") {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        mutate {
            when (val result = MangaRepository.createMdList(trimmed, visibility)) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isMutating = false,
                        actionMessage = "Đã tạo danh sách \"$trimmed\""
                    )
                    loadLists()
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isMutating = false,
                        actionMessage = result.message
                    )
                }
                else -> {}
            }
        }
    }

    /** [version] is the one on screen; a newer one on the server is used instead, or the edit would be refused. */
    fun updateList(listId: String, name: String, visibility: String, version: Int) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        mutate {
            val currentVersion = (fetchList(listId) as? Result.Success)?.data?.attributes?.version
                ?: _uiState.value.lists.firstOrNull { it.id == listId }?.attributes?.version
                ?: version
            when (val result = saveList(listId, trimmed, visibility, currentVersion)) {
                is Result.Success -> {
                    // Only name, visibility and version change here, so the manga already known are kept.
                    val updated = result.data.attributes
                    val state = _uiState.value
                    _uiState.value = state.copy(
                        isMutating = false,
                        lists = state.lists.map { if (it.id == listId) it.copy(attributes = updated) else it },
                        selectedList = state.selectedList?.let { if (it.id == listId) it.copy(attributes = updated) else it },
                        actionMessage = "Đã cập nhật danh sách"
                    )
                    loadLists()
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isMutating = false,
                        actionMessage = result.message
                    )
                }
                else -> {}
            }
        }
    }

    fun deleteList(listId: String) {
        mutate {
            when (val result = MangaRepository.deleteMdList(listId)) {
                is Result.Success -> {
                    if (_uiState.value.selectedList?.id == listId) {
                        clearSelectedList()
                    }
                    _uiState.value = _uiState.value.copy(
                        isMutating = false,
                        actionMessage = "Đã xóa danh sách"
                    )
                    loadLists()
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isMutating = false,
                        actionMessage = result.message
                    )
                }
                else -> {}
            }
        }
    }

    fun removeMangaFromSelectedList(mangaId: String) {
        val listId = _uiState.value.selectedList?.id ?: return
        mutate {
            when (val result = removeManga(mangaId, listId)) {
                is Result.Success -> {
                    val state = _uiState.value
                    // Another list may have been opened in the meantime; it keeps its manga.
                    val stillOpen = state.selectedList?.id == listId
                    _uiState.value = state.copy(
                        isMutating = false,
                        lists = state.lists.map { if (it.id == listId) it.withoutManga(mangaId) else it },
                        selectedList = if (stillOpen) state.selectedList?.withoutManga(mangaId) else state.selectedList,
                        listManga = if (stillOpen) state.listManga.filterNot { it.id == mangaId } else state.listManga,
                        actionMessage = "Đã xóa truyện khỏi danh sách"
                    )
                    loadLists()
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isMutating = false,
                        actionMessage = result.message
                    )
                }
                else -> {}
            }
        }
    }

    fun selectList(list: MdListData) {
        _uiState.value = _uiState.value.copy(
            selectedList = list,
            listManga = emptyList(),
            isMangaLoading = true,
            mangaError = null
        )
        mangaJob?.cancel()
        mangaJob = viewModelScope.launch {
            val ids = list.getMangaIds()
            when (val result = fetchManga(ids)) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(
                        listManga = result.data.data,
                        isMangaLoading = false
                    )
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isMangaLoading = false,
                        mangaError = result.message
                    )
                }
                else -> {}
            }
        }
    }

    fun clearSelectedList() {
        mangaJob?.cancel()
        _uiState.value = _uiState.value.copy(
            selectedList = null,
            listManga = emptyList(),
            isMangaLoading = false,
            mangaError = null
        )
    }
}
