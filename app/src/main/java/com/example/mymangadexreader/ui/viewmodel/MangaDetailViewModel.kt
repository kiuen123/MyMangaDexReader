package com.example.mymangadexreader.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.LanguageOption
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaStatisticsData
import com.example.mymangadexreader.data.model.MangaStatus
import com.example.mymangadexreader.data.model.MdListData
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

const val CHAPTERS_PER_PAGE = 50   // kept for potential future use

data class MangaDetailUiState(
    val manga: MangaData? = null,
    val statistics: MangaStatisticsData? = null,
    val chapters: List<ChapterData> = emptyList(),
    val isLoading: Boolean = false,
    val isChaptersLoading: Boolean = false,
    val error: String? = null,
    val chaptersError: String? = null,
    val selectedLanguage: LanguageOption = LanguagePreference.selectedLanguage,
    val availableLanguages: List<LanguageOption> = emptyList(),
    val mangaStatus: MangaStatus? = null,
    val isSettingStatus: Boolean = false,
    val readChapterIds: Set<String> = emptySet(),
    val lastReadChapterId: String? = null,
    val lastReadChapterTitle: String? = null,
    val sortDescending: Boolean = true,
    val selectedVolume: String? = null,  // null = "Tất cả", else volume key e.g. "1", "2", ""
    // MDList integration
    val userLists: List<MdListData> = emptyList(),
    val isListsLoading: Boolean = false,
    val listsError: String? = null
)

class MangaDetailViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(MangaDetailUiState())
    val uiState: StateFlow<MangaDetailUiState> = _uiState.asStateFlow()

    private var currentMangaId: String? = null

    init {
        // Observe read chapters updates
        ReadingHistoryManager.readChapterIdsFlow
            .onEach { readIds ->
                _uiState.value = _uiState.value.copy(readChapterIds = readIds)
                updateLastReadChapter()
            }
            .launchIn(viewModelScope)
    }

    private fun updateLastReadChapter() {
        val chapters = _uiState.value.chapters
        if (chapters.isEmpty()) return
        val readIds = _uiState.value.readChapterIds
        // Find the last read chapter from the chapter list (highest index read)
        val lastReadIndex = chapters.indexOfLast { it.id in readIds }
        val lastRead = if (lastReadIndex >= 0) chapters[lastReadIndex] else null
        _uiState.value = _uiState.value.copy(
            lastReadChapterId = lastRead?.id,
            lastReadChapterTitle = lastRead?.attributes?.getDisplayTitle()
        )
    }

    fun loadManga(mangaId: String) {
        if (currentMangaId == mangaId && _uiState.value.manga != null) return
        currentMangaId = mangaId
        _uiState.value = MangaDetailUiState(isLoading = true)
        viewModelScope.launch {
            val detailResult = MangaRepository.getMangaDetail(mangaId)
            val manga = when (detailResult) {
                is Result.Success -> detailResult.data.data
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, error = detailResult.message)
                    return@launch
                }
                else -> return@launch
            }
            _uiState.value = _uiState.value.copy(manga = manga, isLoading = false)
            loadChapters(mangaId, _uiState.value.selectedLanguage.code)
            loadMangaStatus(mangaId)
            loadStatistics(mangaId)
        }
    }

    private fun loadStatistics(mangaId: String) {
        viewModelScope.launch {
            val result = MangaRepository.getMangaStatistics(mangaId)
            if (result is Result.Success) {
                _uiState.value = _uiState.value.copy(statistics = result.data)
            }
        }
    }

    private fun loadMangaStatus(mangaId: String) {
        viewModelScope.launch {
            when (val result = MangaRepository.getMangaStatuses()) {
                is Result.Success -> {
                    val code = result.data[mangaId]
                    _uiState.value = _uiState.value.copy(mangaStatus = MangaStatus.fromCode(code))
                }
                else -> {}
            }
        }
    }

    fun setMangaStatus(status: MangaStatus?) {
        val mangaId = currentMangaId ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSettingStatus = true)
            when (MangaRepository.setMangaStatus(mangaId, status?.code)) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(mangaStatus = status, isSettingStatus = false)
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(isSettingStatus = false)
                }
                else -> {}
            }
        }
    }

    fun toggleSortOrder() {
        _uiState.value = _uiState.value.copy(sortDescending = !_uiState.value.sortDescending)
    }

    fun setVolume(volume: String?) {
        _uiState.value = _uiState.value.copy(selectedVolume = volume)
    }

    fun setChapterPage(page: Int) {
        // kept for compatibility, not used with volume pagination
    }

    fun setLanguage(lang: LanguageOption) {
        val mangaId = currentMangaId ?: return
        _uiState.value = _uiState.value.copy(selectedLanguage = lang, selectedVolume = null)
        loadChapters(mangaId, lang.code)
    }

    fun loadUserLists() {
        _uiState.value = _uiState.value.copy(isListsLoading = true, listsError = null)
        viewModelScope.launch {
            when (val result = MangaRepository.getUserLists()) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(
                        userLists = result.data.data,
                        isListsLoading = false
                    )
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isListsLoading = false,
                        listsError = result.message
                    )
                }
                else -> {}
            }
        }
    }

    fun toggleMangaInList(listId: String) {
        val mangaId = currentMangaId ?: return
        val list = _uiState.value.userLists.find { it.id == listId } ?: return
        val isInList = list.getMangaIds().contains(mangaId)

        viewModelScope.launch {
            val result = if (isInList) {
                MangaRepository.removeMangaFromList(mangaId, listId)
            } else {
                MangaRepository.addMangaToList(mangaId, listId)
            }

            if (result is Result.Success) {
                // Refresh lists to update the UI (checkboxes)
                loadUserLists()
            } else if (result is Result.Error) {
                _uiState.value = _uiState.value.copy(listsError = result.message)
            }
        }
    }

    fun createListAndAddManga(name: String, visibility: String = "private") {
        val mangaId = currentMangaId ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        _uiState.value = _uiState.value.copy(isListsLoading = true, listsError = null)
        viewModelScope.launch {
            when (val created = MangaRepository.createMdList(trimmed, visibility)) {
                is Result.Success -> {
                    val addRes = MangaRepository.addMangaToList(mangaId, created.data.id)
                    if (addRes is Result.Error) {
                        _uiState.value = _uiState.value.copy(isListsLoading = false, listsError = addRes.message)
                    } else {
                        loadUserLists()
                    }
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(isListsLoading = false, listsError = created.message)
                }
                else -> {}
            }
        }
    }

    private fun loadChapters(mangaId: String, langCode: String) {
        _uiState.value = _uiState.value.copy(isChaptersLoading = true, chaptersError = null)
        viewModelScope.launch {
            val chaptersResult = MangaRepository.getMangaChapters(mangaId, langCode)
            when (chaptersResult) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(
                        chapters = chaptersResult.data.data,
                        isChaptersLoading = false,
                        chaptersError = null
                    )
                    updateLastReadChapter()
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        chapters = emptyList(),
                        isChaptersLoading = false,
                        chaptersError = chaptersResult.message
                    )
                }
                else -> {
                    _uiState.value = _uiState.value.copy(isChaptersLoading = false)
                }
            }
        }
    }
}
