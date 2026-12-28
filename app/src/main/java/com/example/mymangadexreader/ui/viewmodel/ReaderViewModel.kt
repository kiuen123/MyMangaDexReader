package com.example.mymangadexreader.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.ChapterNavigationManager
import com.example.mymangadexreader.data.DownloadManager
import com.example.mymangadexreader.data.MangaReaderSettingsManager
import com.example.mymangadexreader.data.PageBookmarkManager
import com.example.mymangadexreader.data.PreloadedChapterCache
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.ReadingStatsManager
import com.example.mymangadexreader.data.local.MangaReaderSettingsEntity
import com.example.mymangadexreader.data.local.PageBookmarkEntity
import com.example.mymangadexreader.data.normalizeNote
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
    val autoCropBorders: Boolean = AppPreferences.autoCropBorders,
    val perMangaSettingsEnabled: Boolean = false,
    val hasMangaId: Boolean = false,
    val blueLightFilter: Boolean = AppPreferences.blueLightFilter,
    val readerBrightness: Float = AppPreferences.readerBrightness,
    val autoScrollEnabled: Boolean = false,
    val autoScrollSpeed: Float = AppPreferences.autoScrollSpeed,
    val showControls: Boolean = true,
    val isOffline: Boolean = false,
    val hasNextChapter: Boolean = false,
    val nextChapterTitle: String = "",
    val hasPrevChapter: Boolean = false,
    val nextChapterPreloadUrls: List<String> = emptyList(),
    val commentThreadId: Int? = null,
    val commentRepliesCount: Int = 0
)

private inline fun <reified T : Enum<T>> safeEnumValue(name: String, default: T): T {
    return try {
        enumValueOf<T>(name)
    } catch (_: IllegalArgumentException) {
        default
    }
}

/** True when a rotated screen asks again for the chapter this state is already showing or loading. */
internal fun ReaderUiState.alreadyShows(chapterId: String): Boolean =
    this.chapterId == chapterId && (isLoading || pages.isNotEmpty())

private const val PAGE_URL_LIFETIME_MS = 15 * 60 * 1000L

internal fun pageUrlsExpired(loadedAtMs: Long, nowMs: Long): Boolean = nowMs - loadedAtMs >= PAGE_URL_LIFETIME_MS

internal fun bookmarkFor(
    state: ReaderUiState,
    navigation: ChapterNavigationManager.Snapshot,
    coverUrl: String?,
    pageIndex: Int,
    note: String
): PageBookmarkEntity? {
    val mangaId = navigation.mangaId?.takeIf { it.isNotBlank() } ?: return null
    if (state.chapterId.isBlank() || pageIndex !in state.pages.indices) return null
    return PageBookmarkEntity(
        chapterId = state.chapterId,
        pageIndex = pageIndex,
        mangaId = mangaId,
        mangaTitle = navigation.mangaTitle.orEmpty(),
        chapterTitle = state.chapterTitle,
        coverUrl = coverUrl,
        note = normalizeNote(note)
    )
}

class ReaderViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private var cachedAtHome: AtHomeResponse? = null
    private var atHomeLoadedAtMs = 0L
    private var completedOfflineChapterId: String? = null
    private var preloadedNextForChapterId: String? = null
    private val readingTimer = ReadingTimer()
    private var navigation = ChapterNavigationManager.snapshot()
    private var sessionChapterId: String? = null

    fun loadChapter(chapterId: String, chapterTitle: String) {
        if (_uiState.value.chapterId == chapterId) {
            // Another manga may have been read on top of this reader in the meantime.
            ChapterNavigationManager.restore(navigation)
        }
        if (_uiState.value.alreadyShows(chapterId)) return
        recordActiveReadingSession()
        cleanupCompletedOfflineChapterIfNeeded(nextChapterId = chapterId)
        readingTimer.start()
        sessionChapterId = chapterId
        val prevState = _uiState.value
        ChapterNavigationManager.setCurrentChapter(
            chapterId,
            downloaded = DownloadManager.downloadedChaptersFlow.value[chapterId]
        )
        navigation = ChapterNavigationManager.snapshot()
        val next = navigation.nextChapter
        val prev = navigation.prevChapter
        val mangaId = navigation.mangaId
        if (mangaId != null) ReadingHistoryManager.moveToChapter(mangaId, chapterId, chapterTitle)
        cachedAtHome = null
        preloadedNextForChapterId = null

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
            autoCropBorders = prevState.autoCropBorders,
            perMangaSettingsEnabled = prevState.perMangaSettingsEnabled,
            hasMangaId = mangaId != null,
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
            launch {
                val statsRes = MangaRepository.getChapterStatistics(chapterId)
                if (statsRes is Result.Success) {
                    val comments = statsRes.data?.comments
                    if (comments?.threadId != null) {
                        _uiState.value = _uiState.value.copy(
                            commentThreadId = comments.threadId,
                            commentRepliesCount = comments.repliesCount
                        )
                    }
                }
            }
            if (mangaId != null) {
                launch { MangaRepository.markChapterReadOnServer(mangaId, chapterId) }
                // Apply per-manga reading settings if stored
                val custom = MangaReaderSettingsManager.getForManga(mangaId)
                if (custom != null) {
                    _uiState.value = _uiState.value.copy(
                        perMangaSettingsEnabled = true,
                        readingMode = custom.readingMode?.let { safeEnumValue(it, ReadingMode.SCROLL) }
                            ?: safeEnumValue(AppPreferences.readingMode, ReadingMode.SCROLL),
                        readingDirection = custom.readingDirection?.let { safeEnumValue(it, ReadingDirection.LTR) }
                            ?: safeEnumValue(AppPreferences.readingDirection, ReadingDirection.LTR),
                        doublePageSpread = custom.doublePageSpread ?: AppPreferences.doublePageSpread,
                        autoCropBorders = custom.autoCropBorders ?: AppPreferences.autoCropBorders
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        perMangaSettingsEnabled = false,
                        readingMode = safeEnumValue(AppPreferences.readingMode, ReadingMode.SCROLL),
                        readingDirection = safeEnumValue(AppPreferences.readingDirection, ReadingDirection.LTR),
                        doublePageSpread = AppPreferences.doublePageSpread,
                        autoCropBorders = AppPreferences.autoCropBorders
                    )
                }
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
                checkPreloadNextChapter(savedPage, offlinePages.size, chapterId)
                return@launch
            }

            // Use preloaded AtHomeResponse if available
            val preloaded = PreloadedChapterCache.get(chapterId)
            if (preloaded != null) {
                PreloadedChapterCache.remove(chapterId)
                applyLoadedAtHome(chapterId, preloaded)
                return@launch
            }

            when (val result = MangaRepository.getChapterPages(chapterId)) {
                is Result.Success -> {
                    applyLoadedAtHome(chapterId, result.data)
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

    private fun applyLoadedAtHome(chapterId: String, atHome: AtHomeResponse) {
        cachedAtHome = atHome
        atHomeLoadedAtMs = System.currentTimeMillis()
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
        checkPreloadNextChapter(savedPage, pageUrls.size, chapterId)
    }

    /** MangaDex image servers are only valid for 15 minutes, so retrying a page after that needs new addresses. */
    fun refreshExpiredPageUrls() {
        val chapterId = _uiState.value.chapterId
        if (cachedAtHome == null || !pageUrlsExpired(atHomeLoadedAtMs, System.currentTimeMillis())) return
        atHomeLoadedAtMs = System.currentTimeMillis()
        viewModelScope.launch {
            val result = MangaRepository.getChapterPages(chapterId)
            if (_uiState.value.chapterId != chapterId) return@launch
            if (result is Result.Success) {
                cachedAtHome = result.data
                _uiState.value = _uiState.value.copy(pages = buildPageUrls(result.data, _uiState.value.dataSaver))
            } else {
                atHomeLoadedAtMs = 0L
            }
        }
    }

    private fun checkPreloadNextChapter(currentPage: Int, totalPages: Int, chapterId: String) {
        if (totalPages <= 0) return
        val progress = (currentPage + 1).toFloat() / totalPages.toFloat()
        if (progress < 0.8f) return
        if (preloadedNextForChapterId == chapterId) return
        val nextId = navigation.nextChapter?.id ?: return
        preloadedNextForChapterId = chapterId

        viewModelScope.launch {
            if (DownloadManager.getOfflinePageUris(nextId) != null) return@launch
            if (PreloadedChapterCache.get(nextId) == null) {
                val res = MangaRepository.getChapterPages(nextId)
                if (res is Result.Success) {
                    PreloadedChapterCache.put(nextId, res.data)
                    val urls = buildPageUrls(res.data, _uiState.value.dataSaver).take(3)
                    _uiState.value = _uiState.value.copy(nextChapterPreloadUrls = urls)
                }
            } else {
                PreloadedChapterCache.get(nextId)?.let { cached ->
                    val urls = buildPageUrls(cached, _uiState.value.dataSaver).take(3)
                    _uiState.value = _uiState.value.copy(nextChapterPreloadUrls = urls)
                }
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

    private fun recordActiveReadingSession() {
        val chId = sessionChapterId ?: return
        val elapsedSeconds = readingTimer.stop()
        sessionChapterId = null
        ReadingStatsManager.recordSession(
            mangaId = navigation.mangaId ?: "",
            mangaTitle = navigation.mangaTitle ?: _uiState.value.chapterTitle,
            chapterId = chId,
            durationSeconds = elapsedSeconds,
            tags = navigation.mangaTags
        )
    }

    fun onReaderVisible() = readingTimer.onVisible()

    fun onReaderHidden() = readingTimer.onHidden()

    override fun onCleared() {
        super.onCleared()
        recordActiveReadingSession()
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
        checkPreloadNextChapter(clamped, state.pages.size, state.chapterId)
    }

    fun toggleControls() {
        _uiState.value = _uiState.value.copy(showControls = !_uiState.value.showControls)
    }

    fun togglePerMangaSettings() {
        val mangaId = navigation.mangaId ?: return
        val next = !_uiState.value.perMangaSettingsEnabled
        _uiState.value = _uiState.value.copy(perMangaSettingsEnabled = next)
        viewModelScope.launch {
            if (next) {
                persistPerMangaSettings(mangaId)
            } else {
                MangaReaderSettingsManager.clearForManga(mangaId)
                _uiState.value = _uiState.value.copy(
                    readingMode = safeEnumValue(AppPreferences.readingMode, ReadingMode.SCROLL),
                    readingDirection = safeEnumValue(AppPreferences.readingDirection, ReadingDirection.LTR),
                    doublePageSpread = AppPreferences.doublePageSpread,
                    autoCropBorders = AppPreferences.autoCropBorders
                )
            }
        }
    }

    private fun persistPerMangaSettings(mangaId: String) {
        val s = _uiState.value
        viewModelScope.launch {
            MangaReaderSettingsManager.saveForManga(
                MangaReaderSettingsEntity(
                    mangaId = mangaId,
                    readingMode = s.readingMode.name,
                    readingDirection = s.readingDirection.name,
                    doublePageSpread = s.doublePageSpread,
                    autoCropBorders = s.autoCropBorders
                )
            )
        }
    }

    fun toggleReadingMode() {
        val newMode = if (_uiState.value.readingMode == ReadingMode.SCROLL)
            ReadingMode.PAGE else ReadingMode.SCROLL
        _uiState.value = _uiState.value.copy(
            readingMode = newMode,
            autoScrollEnabled = false
        )
        val mangaId = navigation.mangaId
        if (_uiState.value.perMangaSettingsEnabled && mangaId != null) {
            persistPerMangaSettings(mangaId)
        } else {
            AppPreferences.readingMode = newMode.name
        }
    }

    fun toggleReadingDirection() {
        val newDir = if (_uiState.value.readingDirection == ReadingDirection.LTR)
            ReadingDirection.RTL else ReadingDirection.LTR
        _uiState.value = _uiState.value.copy(readingDirection = newDir)
        val mangaId = navigation.mangaId
        if (_uiState.value.perMangaSettingsEnabled && mangaId != null) {
            persistPerMangaSettings(mangaId)
        } else {
            AppPreferences.readingDirection = newDir.name
        }
    }

    fun toggleDoublePageSpread() {
        val newValue = !_uiState.value.doublePageSpread
        _uiState.value = _uiState.value.copy(doublePageSpread = newValue)
        val mangaId = navigation.mangaId
        if (_uiState.value.perMangaSettingsEnabled && mangaId != null) {
            persistPerMangaSettings(mangaId)
        } else {
            AppPreferences.doublePageSpread = newValue
        }
    }

    fun toggleAutoCropBorders() {
        val newValue = !_uiState.value.autoCropBorders
        _uiState.value = _uiState.value.copy(autoCropBorders = newValue)
        val mangaId = navigation.mangaId
        if (_uiState.value.perMangaSettingsEnabled && mangaId != null) {
            persistPerMangaSettings(mangaId)
        } else {
            AppPreferences.autoCropBorders = newValue
        }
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

    fun saveBookmark(pageIndex: Int, note: String) {
        val mangaId = navigation.mangaId ?: return
        val coverUrl = ReadingHistoryManager.entriesFlow.value
            .firstOrNull { it.mangaId == mangaId }?.coverUrl
        val bookmark = bookmarkFor(_uiState.value, navigation, coverUrl, pageIndex, note) ?: return
        PageBookmarkManager.save(bookmark)
    }

    fun deleteBookmark(pageIndex: Int) {
        val bookmark = PageBookmarkManager.find(_uiState.value.chapterId, pageIndex) ?: return
        PageBookmarkManager.delete(bookmark)
    }
}
