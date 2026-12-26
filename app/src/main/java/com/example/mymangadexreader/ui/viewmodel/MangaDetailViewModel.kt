package com.example.mymangadexreader.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.LanguageOption
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.model.CoverData
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaStatisticsData
import com.example.mymangadexreader.data.model.MangaStatus
import com.example.mymangadexreader.data.model.MdListData
import com.example.mymangadexreader.data.model.ChapterListResponse
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import com.example.mymangadexreader.data.repository.withinContentFilter
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

internal fun chapterIdsUpTo(targetChapterId: String, ascendingChapters: List<ChapterData>): List<String> {
    val idx = ascendingChapters.indexOfFirst { it.id == targetChapterId }
    if (idx < 0) return emptyList()
    val targetNumber = ascendingChapters[idx].attributes.chapter?.toFloatOrNull()
    if (targetNumber == null) return listOf(targetChapterId)
    return ascendingChapters.take(idx + 1)
        .filter { it.attributes.chapter?.toFloatOrNull() != null }
        .map { it.id }
}

const val CHAPTERS_PER_PAGE = 50

data class RelatedMangaItem(
    val relationLabel: String,
    val manga: MangaData
)

data class MangaDetailUiState(
    val isLoggedIn: Boolean = TokenManager.isLoggedIn(),
    val manga: MangaData? = null,
    val statistics: MangaStatisticsData? = null,
    val relatedManga: List<RelatedMangaItem> = emptyList(),
    val covers: List<CoverData> = emptyList(),
    val isCoversLoading: Boolean = false,
    val missingChapters: List<Int> = emptyList(),
    val chapters: List<ChapterData> = emptyList(),
    val isLoading: Boolean = false,
    val isChaptersLoading: Boolean = false,
    val error: String? = null,
    val chaptersError: String? = null,
    val selectedLanguage: LanguageOption = LanguagePreference.selectedLanguage,
    val availableLanguages: List<LanguageOption> = emptyList(),
    val mangaStatus: MangaStatus? = null,
    val isSettingStatus: Boolean = false,
    val isFollowing: Boolean = false,
    val isTogglingFollow: Boolean = false,
    val userRating: Int? = null,
    val isSettingRating: Boolean = false,
    val readChapterIds: Set<String> = emptySet(),
    val lastReadChapterId: String? = null,
    val lastReadChapterTitle: String? = null,
    val sortDescending: Boolean = true,
    val selectedVolume: String? = null,
    val userLists: List<MdListData> = emptyList(),
    val isListsLoading: Boolean = false,
    val listsError: String? = null,
    val actionMessage: String? = null,
    val showAuthRequiredDialog: Boolean = false
)

class MangaDetailViewModel(
    private val fetchChapters: suspend (mangaId: String, language: String) -> Result<ChapterListResponse> =
        { id, language -> MangaRepository.getMangaChapters(id, language) },
    private val fetchMissingChapters: suspend (mangaId: String, language: String) -> Result<List<Int>> =
        { id, language -> MangaRepository.getMissingChapters(id, language) }
) : ViewModel() {

    private val _uiState = MutableStateFlow(MangaDetailUiState())
    val uiState: StateFlow<MangaDetailUiState> = _uiState.asStateFlow()

    private var currentMangaId: String? = null
    private var chaptersJob: Job? = null

    init {
        ReadingHistoryManager.readChapterIdsFlow
            .onEach { readIds ->
                _uiState.value = _uiState.value.copy(readChapterIds = readIds)
                updateLastReadChapter()
            }
            .launchIn(viewModelScope)

        TokenManager.isLoggedInFlow
            .onEach { loggedIn ->
                _uiState.value = _uiState.value.copy(isLoggedIn = loggedIn)
                val id = currentMangaId
                if (loggedIn && id != null && _uiState.value.manga != null) {
                    loadAuthData(id)
                }
            }
            .launchIn(viewModelScope)
    }

    private fun updateLastReadChapter() {
        val chapters = _uiState.value.chapters
        if (chapters.isEmpty()) return
        val readIds = _uiState.value.readChapterIds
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
        _uiState.value = MangaDetailUiState(isLoading = true, isLoggedIn = TokenManager.isLoggedIn())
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
            loadStatistics(mangaId)
            loadRelatedManga(manga)
            if (TokenManager.isLoggedIn()) {
                loadAuthData(mangaId)
            }
        }
    }

    private fun loadAuthData(mangaId: String) {
        loadMangaStatus(mangaId)
        loadFollowState(mangaId)
        loadUserRating(mangaId)
        syncServerReadMarkers(mangaId)
    }

    private fun syncServerReadMarkers(mangaId: String) {
        viewModelScope.launch {
            val res = MangaRepository.getMangaReadMarkers(mangaId)
            if (res is Result.Success && res.data.isNotEmpty()) {
                ReadingHistoryManager.markChaptersReadBatch(res.data, mangaId)
            }
        }
    }

    fun loadCovers() {
        val mangaId = currentMangaId ?: return
        if (_uiState.value.covers.isNotEmpty() || _uiState.value.isCoversLoading) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCoversLoading = true)
            when (val res = MangaRepository.getMangaCovers(mangaId)) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(covers = res.data, isCoversLoading = false)
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isCoversLoading = false,
                        actionMessage = res.message
                    )
                }
                else -> _uiState.value = _uiState.value.copy(isCoversLoading = false)
            }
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

    private fun loadRelatedManga(manga: MangaData) {
        val relEntries = manga.relationships.filter { it.type == "manga" }
        if (relEntries.isEmpty()) return
        val relMap = relEntries.associate { it.id to (it.related ?: "related") }
        viewModelScope.launch {
            val result = MangaRepository.getMangaByIds(relEntries.map { it.id })
            if (result is Result.Success) {
                val items = result.data.data.withinContentFilter().map { m ->
                    RelatedMangaItem(
                        relationLabel = relationLabel(relMap[m.id]),
                        manga = m
                    )
                }
                _uiState.value = _uiState.value.copy(relatedManga = items)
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

    private fun loadFollowState(mangaId: String) {
        viewModelScope.launch {
            when (val result = MangaRepository.isFollowingManga(mangaId)) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(isFollowing = result.data)
                }
                else -> {}
            }
        }
    }

    private fun loadUserRating(mangaId: String) {
        viewModelScope.launch {
            when (val result = MangaRepository.getUserMangaRating(mangaId)) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(userRating = result.data)
                }
                else -> {}
            }
        }
    }

    fun toggleFollow() {
        val mangaId = currentMangaId ?: return
        if (!TokenManager.isLoggedIn()) {
            _uiState.value = _uiState.value.copy(showAuthRequiredDialog = true)
            return
        }
        val targetFollow = !_uiState.value.isFollowing
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isTogglingFollow = true)
            val result = if (targetFollow) {
                MangaRepository.followManga(mangaId)
            } else {
                MangaRepository.unfollowManga(mangaId)
            }
            when (result) {
                is Result.Success -> {
                    val currentStats = _uiState.value.statistics
                    val updatedStats = currentStats?.let {
                        val delta = if (targetFollow) 1 else -1
                        it.copy(follows = (it.follows + delta).coerceAtLeast(0))
                    }
                    _uiState.value = _uiState.value.copy(
                        isFollowing = targetFollow,
                        isTogglingFollow = false,
                        statistics = updatedStats,
                        actionMessage = if (targetFollow) "Đã theo dõi truyện" else "Đã bỏ theo dõi truyện"
                    )
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isTogglingFollow = false,
                        actionMessage = result.message
                    )
                }
                else -> {}
            }
        }
    }

    fun setRating(score: Int?) {
        val mangaId = currentMangaId ?: return
        if (!TokenManager.isLoggedIn()) {
            _uiState.value = _uiState.value.copy(showAuthRequiredDialog = true)
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSettingRating = true)
            val result = if (score != null) {
                MangaRepository.setMangaRating(mangaId, score)
            } else {
                MangaRepository.deleteMangaRating(mangaId)
            }
            when (result) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(
                        userRating = score,
                        isSettingRating = false,
                        actionMessage = if (score != null) "Đã đánh giá $score/10 ⭐" else "Đã xóa đánh giá"
                    )
                    loadStatistics(mangaId)
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isSettingRating = false,
                        actionMessage = result.message
                    )
                }
                else -> {}
            }
        }
    }

    fun setMangaStatus(status: MangaStatus?) {
        val mangaId = currentMangaId ?: return
        if (!TokenManager.isLoggedIn()) {
            _uiState.value = _uiState.value.copy(showAuthRequiredDialog = true)
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSettingStatus = true)
            when (val result = MangaRepository.setMangaStatus(mangaId, status?.code)) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(mangaStatus = status, isSettingStatus = false)
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(isSettingStatus = false, actionMessage = result.message)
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

    fun setChapterPage(page: Int) {}

    fun setLanguage(lang: LanguageOption) {
        val mangaId = currentMangaId ?: return
        _uiState.value = _uiState.value.copy(selectedLanguage = lang, selectedVolume = null)
        loadChapters(mangaId, lang.code)
    }

    fun loadUserLists() {
        if (!TokenManager.isLoggedIn()) {
            _uiState.value = _uiState.value.copy(showAuthRequiredDialog = true)
            return
        }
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

    fun dismissAuthRequiredDialog() {
        _uiState.value = _uiState.value.copy(showAuthRequiredDialog = false)
    }

    fun clearActionMessage() {
        _uiState.value = _uiState.value.copy(actionMessage = null)
    }

    fun promptAuthIfNeeded(): Boolean {
        if (!TokenManager.isLoggedIn()) {
            _uiState.value = _uiState.value.copy(showAuthRequiredDialog = true)
            return true
        }
        return false
    }

    fun markChaptersRead(chapterIds: List<String>) {
        val mangaId = currentMangaId ?: return
        if (chapterIds.isEmpty()) return
        ReadingHistoryManager.markChaptersReadBatch(chapterIds, mangaId)
        _uiState.value = _uiState.value.copy(actionMessage = "Đã đánh dấu đã đọc ${chapterIds.size} chương")
        viewModelScope.launch {
            MangaRepository.updateMangaReadMarkersBatch(mangaId = mangaId, readIds = chapterIds)
        }
    }

    fun markChaptersUnread(chapterIds: List<String>) {
        val mangaId = currentMangaId ?: return
        if (chapterIds.isEmpty()) return
        ReadingHistoryManager.markChaptersUnreadBatch(chapterIds)
        _uiState.value = _uiState.value.copy(actionMessage = "Đã đánh dấu chưa đọc ${chapterIds.size} chương")
        viewModelScope.launch {
            MangaRepository.updateMangaReadMarkersBatch(mangaId = mangaId, unreadIds = chapterIds)
        }
    }

    fun markReadUpTo(targetChapterId: String, ascendingChapters: List<ChapterData>) {
        val ids = chapterIdsUpTo(targetChapterId, ascendingChapters)
        if (ids.isEmpty()) return
        markChaptersRead(ids)
    }

    internal fun loadChapters(mangaId: String, langCode: String) {
        _uiState.value = _uiState.value.copy(
            isChaptersLoading = true,
            chaptersError = null,
            missingChapters = emptyList()
        )
        chaptersJob?.cancel()
        chaptersJob = viewModelScope.launch {
            launch {
                val aggRes = fetchMissingChapters(mangaId, langCode)
                if (aggRes is Result.Success) {
                    _uiState.value = _uiState.value.copy(missingChapters = aggRes.data)
                }
            }
            val chaptersResult = fetchChapters(mangaId, langCode)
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

    private fun relationLabel(code: String?): String = when (code) {
        "sequel" -> "Phần tiếp theo"
        "prequel" -> "Phần trước"
        "spin_off" -> "Ngoại truyện"
        "side_story" -> "Truyện phụ"
        "alternate_story" -> "Phiên bản khác"
        "main_story" -> "Cốt truyện chính"
        "adapted_from" -> "Chuyển thể từ"
        "based_on" -> "Dựa trên"
        "monochrome" -> "Bản đen trắng"
        "colored" -> "Bản màu"
        "preserialization" -> "Bản trước khi đăng tạp chí"
        "serialization" -> "Bản chính thức"
        "doujinshi" -> "Doujinshi"
        "same_franchise" -> "Cùng series"
        "shared_universe" -> "Cùng vũ trụ"
        else -> "Liên quan"
    }
}
