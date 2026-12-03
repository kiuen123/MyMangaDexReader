package com.example.mymangadexreader.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.ChapterNavigationManager
import com.example.mymangadexreader.data.DownloadManager
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.model.AtHomeResponse
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ReadingMode { SCROLL, PAGE }
enum class ReadingDirection { LTR, RTL }

data class ReaderUiState(
    val chapterId: String = "",
    val pages: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val chapterTitle: String = "",
    val currentPage: Int = 0,
    val readingMode: ReadingMode = safeEnumValue(AppPreferences.readingMode, ReadingMode.SCROLL),
    val readingDirection: ReadingDirection = safeEnumValue(AppPreferences.readingDirection, ReadingDirection.LTR),
    val dataSaver: Boolean = AppPreferences.dataSaver,
    val keepScreenOn: Boolean = AppPreferences.keepScreenOn,
    val volumeKeyNavigation: Boolean = AppPreferences.volumeKeyNavigation,
    val doublePageSpread: Boolean = AppPreferences.doublePageSpread,
    val blueLightFilter: Boolean = AppPreferences.blueLightFilter,
    val readerBrightness: Float = AppPreferences.readerBrightness,
    val autoScrollEnabled: Boolean = false,
    val autoScrollSpeed: Float = AppPreferences.autoScrollSpeed,
    val showControls: Boolean = true,
    val isOffline: Boolean = false,
    val hasNextChapter: Boolean = false,
    val nextChapterTitle: String = "",
    val hasPrevChapter: Boolean = false
)

private inline fun <reified T : Enum<T>> safeEnumValue(name: String, default: T): T {
    return try {
        enumValueOf<T>(name)
    } catch (_: IllegalArgumentException) {
        default
    }
}

class ReaderViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private var cachedAtHome: AtHomeResponse? = null
    private var completedOfflineChapterId: String? = null

    fun loadChapter(chapterId: String, chapterTitle: String) {
        cleanupCompletedOfflineChapterIfNeeded(nextChapterId = chapterId)
        val prevState = _uiState.value
        ChapterNavigationManager.setCurrentChapter(chapterId)
        val next = ChapterNavigationManager.nextChapter
        val prev = ChapterNavigationManager.prevChapter
        cachedAtHome = null

        _uiState.value = ReaderUiState(
            chapterId = chapterId,
            isLoading = true,
            chapterTitle = chapterTitle,
            readingMode = prevState.readingMode,
            readingDirection = prevState.readingDirection,
            dataSaver = prevState.dataSaver,
            keepScreenOn = prevState.keepScreenOn,
            volumeKeyNavigation = prevState.volumeKeyNavigation,
            doublePageSpread = prevState.doublePageSpread,
            blueLightFilter = prevState.blueLightFilter,
            readerBrightness = prevState.readerBrightness,
            autoScrollEnabled = false,
            autoScrollSpeed = prevState.autoScrollSpeed,
            showControls = true,
            hasNextChapter = next != null,
            nextChapterTitle = next?.title ?: "",
            hasPrevChapter = prev != null
        )

        viewModelScope.launch {
            ChapterNavigationManager.currentMangaId?.let { mangaId ->
                launch { MangaRepository.markChapterReadOnServer(mangaId, chapterId) }
            }

            val offlinePages = DownloadManager.getOfflinePageUris(chapterId)
            if (offlinePages != null) {
                val savedPage = ReadingHistoryManager.getSavedPage(chapterId)
                    .coerceIn(0, (offlinePages.size - 1).coerceAtLeast(0))
                _uiState.value = _uiState.value.copy(
                    pages = offlinePages,
                    currentPage = savedPage,
                    isLoading = false,
                    isOffline = true
                )
                ReadingHistoryManager.updateProgress(chapterId, savedPage, offlinePages.size)
                checkLastPageOffline(chapterId, savedPage, offlinePages.size, true)
                return@launch
            }

            when (val result = MangaRepository.getChapterPages(chapterId)) {
                is Result.Success -> {
                    val atHome = result.data
                    cachedAtHome = atHome
                    val pageUrls = buildPageUrls(atHome, _uiState.value.dataSaver)
                    val savedPage = ReadingHistoryManager.getSavedPage(chapterId)
                        .coerceIn(0, (pageUrls.size - 1).coerceAtLeast(0))
                    _uiState.value = _uiState.value.copy(
                        pages = pageUrls,
                        currentPage = savedPage,
                        isLoading = false,
                        isOffline = false
                    )
                    ReadingHistoryManager.updateProgress(chapterId, savedPage, pageUrls.size)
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

    private fun checkLastPageOffline(
        chapterId: String,
        currentPage: Int,
        totalPages: Int,
        isOffline: Boolean
    ) {
        if (isOffline && totalPages > 0 && currentPage >= totalPages - 1) {
            completedOfflineChapterId = chapterId
        }
    }

    private fun cleanupCompletedOfflineChapterIfNeeded(nextChapterId: String? = null) {
        val finishedId = completedOfflineChapterId ?: return
        if (finishedId != nextChapterId && AppPreferences.autoDeleteOfflineAfterRead) {
            DownloadManager.deleteChapter(finishedId)
        }
        completedOfflineChapterId = null
    }

    override fun onCleared() {
        super.onCleared()
        cleanupCompletedOfflineChapterIfNeeded()
    }

    private fun buildPageUrls(atHome: AtHomeResponse, useDataSaver: Boolean): List<String> {
        val files = if (useDataSaver && atHome.chapter.dataSaver.isNotEmpty()) {
            atHome.chapter.dataSaver
        } else {
            atHome.chapter.data
        }
        val qualityPath = if (useDataSaver && atHome.chapter.dataSaver.isNotEmpty()) "data-saver" else "data"
        return files.map { fileName ->
            "${atHome.baseUrl}/$qualityPath/${atHome.chapter.hash}/$fileName"
        }
    }

    fun setCurrentPage(page: Int) {
        val state = _uiState.value
        val maxIdx = (state.pages.size - 1).coerceAtLeast(0)
        val clamped = page.coerceIn(0, maxIdx)
        if (state.currentPage != clamped) {
            _uiState.value = state.copy(currentPage = clamped)
            ReadingHistoryManager.updateProgress(
                state.chapterId,
                clamped,
                state.pages.size
            )
        }
        checkLastPageOffline(state.chapterId, clamped, state.pages.size, state.isOffline)
    }

    fun toggleControls() {
        _uiState.value = _uiState.value.copy(showControls = !_uiState.value.showControls)
    }

    fun toggleReadingMode() {
        val newMode = if (_uiState.value.readingMode == ReadingMode.SCROLL)
            ReadingMode.PAGE else ReadingMode.SCROLL
        _uiState.value = _uiState.value.copy(
            readingMode = newMode,
            autoScrollEnabled = false
        )
        AppPreferences.readingMode = newMode.name
    }

    fun toggleReadingDirection() {
        val newDir = if (_uiState.value.readingDirection == ReadingDirection.LTR)
            ReadingDirection.RTL else ReadingDirection.LTR
        _uiState.value = _uiState.value.copy(readingDirection = newDir)
        AppPreferences.readingDirection = newDir.name
    }

    fun toggleDoublePageSpread() {
        val newValue = !_uiState.value.doublePageSpread
        AppPreferences.doublePageSpread = newValue
        _uiState.value = _uiState.value.copy(doublePageSpread = newValue)
    }

    fun toggleBlueLightFilter() {
        val newValue = !_uiState.value.blueLightFilter
        AppPreferences.blueLightFilter = newValue
        _uiState.value = _uiState.value.copy(blueLightFilter = newValue)
    }

    fun setReaderBrightness(value: Float) {
        val clamped = if (value < 0f) -1f else value.coerceIn(0.05f, 1.0f)
        AppPreferences.readerBrightness = clamped
        _uiState.value = _uiState.value.copy(readerBrightness = clamped)
    }

    fun toggleAutoScroll() {
        _uiState.value = _uiState.value.copy(autoScrollEnabled = !_uiState.value.autoScrollEnabled)
    }

    fun setAutoScrollSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        AppPreferences.autoScrollSpeed = clamped
        _uiState.value = _uiState.value.copy(autoScrollSpeed = clamped)
    }

    fun toggleDataSaver() {
        val newValue = !_uiState.value.dataSaver
        AppPreferences.dataSaver = newValue
        val updatedPages = cachedAtHome?.let { buildPageUrls(it, newValue) } ?: _uiState.value.pages
        _uiState.value = _uiState.value.copy(
            dataSaver = newValue,
            pages = updatedPages
        )
    }

    fun toggleKeepScreenOn() {
        val newValue = !_uiState.value.keepScreenOn
        AppPreferences.keepScreenOn = newValue
        _uiState.value = _uiState.value.copy(keepScreenOn = newValue)
    }

    fun toggleVolumeKeyNavigation() {
        val newValue = !_uiState.value.volumeKeyNavigation
        AppPreferences.volumeKeyNavigation = newValue
        _uiState.value = _uiState.value.copy(volumeKeyNavigation = newValue)
    }

    fun goToNextPage() {
        val state = _uiState.value
        val step = if (state.readingMode == ReadingMode.PAGE && state.doublePageSpread) 2 else 1
        if (state.currentPage < state.pages.size - 1) {
            setCurrentPage((state.currentPage + step).coerceAtMost(state.pages.size - 1))
        }
    }

    fun goToPrevPage() {
        val state = _uiState.value
        val step = if (state.readingMode == ReadingMode.PAGE && state.doublePageSpread) 2 else 1
        if (state.currentPage > 0) {
            setCurrentPage((state.currentPage - step).coerceAtLeast(0))
        }
    }
}
