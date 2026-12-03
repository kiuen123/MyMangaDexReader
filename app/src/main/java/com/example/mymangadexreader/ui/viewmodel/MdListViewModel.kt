package com.example.mymangadexreader.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MdListData
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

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

class MdListViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(MdListUiState())
    val uiState: StateFlow<MdListUiState> = _uiState.asStateFlow()

    init {
        TokenManager.isLoggedInFlow
            .onEach { loggedIn ->
                _uiState.value = _uiState.value.copy(isLoggedIn = loggedIn)
                if (loggedIn) {
                    loadLists()
                } else {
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
        viewModelScope.launch {
            val followedRes = MangaRepository.getFollowedLists()
            val followed = (followedRes as? Result.Success)?.data ?: _uiState.value.followedLists
            when (val result = MangaRepository.getUserLists()) {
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

    fun createList(name: String, visibility: String = "private") {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        _uiState.value = _uiState.value.copy(isMutating = true)
        viewModelScope.launch {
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

    fun updateList(listId: String, name: String, visibility: String, version: Int) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        _uiState.value = _uiState.value.copy(isMutating = true)
        viewModelScope.launch {
            when (val result = MangaRepository.updateMdList(listId, trimmed, visibility, version)) {
                is Result.Success -> {
                    val updated = result.data
                    val currentSelected = _uiState.value.selectedList
                    _uiState.value = _uiState.value.copy(
                        isMutating = false,
                        selectedList = if (currentSelected?.id == listId) updated else currentSelected,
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
        _uiState.value = _uiState.value.copy(isMutating = true)
        viewModelScope.launch {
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
        _uiState.value = _uiState.value.copy(isMutating = true)
        viewModelScope.launch {
            when (val result = MangaRepository.removeMangaFromList(mangaId, listId)) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isMutating = false,
                        listManga = _uiState.value.listManga.filterNot { it.id == mangaId },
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
        viewModelScope.launch {
            val ids = list.getMangaIds()
            when (val result = MangaRepository.getMangaByIds(ids)) {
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
        _uiState.value = _uiState.value.copy(
            selectedList = null,
            listManga = emptyList()
        )
    }
}
