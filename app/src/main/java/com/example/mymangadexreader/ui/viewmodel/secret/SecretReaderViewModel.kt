package com.example.mymangadexreader.ui.viewmodel.secret

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.secret.NhentaiErrorKind
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiResult
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretOfflineManager
import com.example.mymangadexreader.data.secret.SecretReadingHistoryManager
import com.example.mymangadexreader.ui.viewmodel.ReadingDirection
import com.example.mymangadexreader.ui.viewmodel.ReadingMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SecretReaderUiState(
    val galleryId: Long = 0L,
    val title: String = "",
    val coverUrl: String = "",
    val pages: List<String> = emptyList(),
    val currentPage: Int = 0,
    val isLoading: Boolean = false,
    val error: String? = null,
    val isCloudflareBlocked: Boolean = false,
    val readingMode: ReadingMode = safeMode(SecretAuthManager.secretReadingMode),
    val readingDirection: ReadingDirection = safeDir(SecretAuthManager.secretReadingDirection),
    val doublePageSpread: Boolean = SecretAuthManager.secretDoublePageSpread,
    val autoCropBorders: Boolean = SecretAuthManager.secretAutoCropBorders,
    val blueLightFilter: Boolean = SecretAuthManager.secretBlueLightFilter,
    val readerBrightness: Float = SecretAuthManager.secretReaderBrightness,
    val keepScreenOn: Boolean = SecretAuthManager.secretKeepScreenOn,
    val volumeKeyNavigation: Boolean = SecretAuthManager.secretVolumeKeyNavigation,
    val autoScrollEnabled: Boolean = false,
    val autoScrollSpeed: Float = SecretAuthManager.secretAutoScrollSpeed,
    val allowSaveToGallery: Boolean = SecretAuthManager.allowSaveToGallery,
    val showControls: Boolean = true
)

private fun safeMode(raw: String): ReadingMode =
    ReadingMode.entries.firstOrNull { it.name == raw } ?: ReadingMode.SCROLL

private fun safeDir(raw: String): ReadingDirection =
    ReadingDirection.entries.firstOrNull { it.name == raw } ?: ReadingDirection.LTR

/** True when a rotated screen asks again for the gallery that is already open or loading, to keep its current page. */
internal fun SecretReaderUiState.alreadyShows(galleryId: Long): Boolean =
    this.galleryId == galleryId && (isLoading || pages.isNotEmpty())

class SecretReaderViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SecretReaderUiState())
    val uiState: StateFlow<SecretReaderUiState> = _uiState.asStateFlow()

    fun loadGallery(galleryId: Long, initialPage: Int = -1) {
        if (_uiState.value.alreadyShows(galleryId)) return
        _uiState.value = _uiState.value.copy(
            galleryId = galleryId,
            isLoading = true,
            error = null,
            isCloudflareBlocked = false,
            autoScrollEnabled = false
        )
        viewModelScope.launch {
            val offlineUris = SecretOfflineManager.getOfflinePageUris(galleryId)
            val offlineMeta = SecretOfflineManager.getOfflineGallery(galleryId)
            if (offlineUris != null && offlineUris.isNotEmpty()) {
                val title = offlineMeta?.title?.takeIf { it.isNotBlank() } ?: "#$galleryId"
                val coverUrl = offlineMeta?.coverPath?.takeIf { it.isNotBlank() }?.let { "file://$it" }
                    ?: offlineUris.first()
                val targetPage = when {
                    initialPage >= 0 -> initialPage
                    else -> SecretReadingHistoryManager.getSavedPage(galleryId)
                }.coerceIn(0, (offlineUris.size - 1).coerceAtLeast(0))

                _uiState.value = _uiState.value.copy(
                    galleryId = galleryId,
                    title = title,
                    coverUrl = coverUrl,
                    pages = offlineUris,
                    currentPage = targetPage,
                    isLoading = false,
                    error = null
                )
                SecretReadingHistoryManager.updateProgress(
                    galleryId = galleryId,
                    title = title,
                    coverUrl = coverUrl,
                    currentPage = targetPage,
                    numPages = offlineUris.size
                )
                return@launch
            }

            when (val res = NhentaiRepository.getGalleryDetail(galleryId)) {
                is NhentaiResult.Success -> {
                    val gallery = res.data
                    val pageUrls = gallery.pageUrls()
                    val title = gallery.displayTitle()
                    val coverUrl = gallery.coverUrl()
                    val targetPage = when {
                        initialPage >= 0 -> initialPage
                        else -> SecretReadingHistoryManager.getSavedPage(galleryId)
                    }.coerceIn(0, (pageUrls.size - 1).coerceAtLeast(0))

                    _uiState.value = _uiState.value.copy(
                        galleryId = galleryId,
                        title = title,
                        coverUrl = coverUrl,
                        pages = pageUrls,
                        currentPage = targetPage,
                        isLoading = false,
                        error = null
                    )
                    if (pageUrls.isNotEmpty()) {
                        SecretReadingHistoryManager.updateProgress(
                            galleryId = galleryId,
                            title = title,
                            coverUrl = coverUrl,
                            currentPage = targetPage,
                            numPages = pageUrls.size
                        )
                    }
                }
                is NhentaiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = res.message,
                        isCloudflareBlocked = res.kind == NhentaiErrorKind.CLOUDFLARE
                    )
                }
            }
        }
    }

    fun setCurrentPage(page: Int) {
        val s = _uiState.value
        val maxIdx = (s.pages.size - 1).coerceAtLeast(0)
        val clamped = page.coerceIn(0, maxIdx)
        if (s.currentPage != clamped) {
            _uiState.value = s.copy(currentPage = clamped)
            if (s.pages.isNotEmpty() && s.galleryId > 0L) {
                SecretReadingHistoryManager.updateProgress(
                    galleryId = s.galleryId,
                    title = s.title,
                    coverUrl = s.coverUrl,
                    currentPage = clamped,
                    numPages = s.pages.size
                )
            }
        }
    }

    fun toggleControls() {
        _uiState.value = _uiState.value.copy(showControls = !_uiState.value.showControls)
    }

    fun toggleReadingMode() {
        val next = if (_uiState.value.readingMode == ReadingMode.SCROLL) ReadingMode.PAGE else ReadingMode.SCROLL
        SecretAuthManager.secretReadingMode = next.name
        _uiState.value = _uiState.value.copy(readingMode = next, autoScrollEnabled = false)
    }

    fun toggleReadingDirection() {
        val next = if (_uiState.value.readingDirection == ReadingDirection.LTR) ReadingDirection.RTL else ReadingDirection.LTR
        SecretAuthManager.secretReadingDirection = next.name
        _uiState.value = _uiState.value.copy(readingDirection = next)
    }

    fun toggleDoublePageSpread() {
        val next = !_uiState.value.doublePageSpread
        SecretAuthManager.secretDoublePageSpread = next
        _uiState.value = _uiState.value.copy(doublePageSpread = next)
    }

    fun toggleAutoCropBorders() {
        val next = !_uiState.value.autoCropBorders
        SecretAuthManager.secretAutoCropBorders = next
        _uiState.value = _uiState.value.copy(autoCropBorders = next)
    }

    fun toggleBlueLightFilter() {
        val next = !_uiState.value.blueLightFilter
        SecretAuthManager.secretBlueLightFilter = next
        _uiState.value = _uiState.value.copy(blueLightFilter = next)
    }

    fun setReaderBrightness(value: Float) {
        val clamped = if (value < 0f) -1f else value.coerceIn(0.05f, 1.0f)
        SecretAuthManager.secretReaderBrightness = clamped
        _uiState.value = _uiState.value.copy(readerBrightness = clamped)
    }

    fun toggleAutoScroll() {
        _uiState.value = _uiState.value.copy(autoScrollEnabled = !_uiState.value.autoScrollEnabled)
    }

    fun setAutoScrollSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        SecretAuthManager.secretAutoScrollSpeed = clamped
        _uiState.value = _uiState.value.copy(autoScrollSpeed = clamped)
    }

    fun toggleKeepScreenOn() {
        val next = !_uiState.value.keepScreenOn
        SecretAuthManager.secretKeepScreenOn = next
        _uiState.value = _uiState.value.copy(keepScreenOn = next)
    }

    fun toggleVolumeKeyNavigation() {
        val next = !_uiState.value.volumeKeyNavigation
        SecretAuthManager.secretVolumeKeyNavigation = next
        _uiState.value = _uiState.value.copy(volumeKeyNavigation = next)
    }

    fun toggleAllowSaveToGallery() {
        val next = !_uiState.value.allowSaveToGallery
        SecretAuthManager.allowSaveToGallery = next
        _uiState.value = _uiState.value.copy(allowSaveToGallery = next)
    }

    fun goToNextPage() {
        val s = _uiState.value
        val step = if (s.readingMode == ReadingMode.PAGE && s.doublePageSpread) 2 else 1
        if (s.currentPage < s.pages.size - 1) {
            setCurrentPage((s.currentPage + step).coerceAtMost(s.pages.size - 1))
        }
    }

    fun goToPrevPage() {
        val s = _uiState.value
        val step = if (s.readingMode == ReadingMode.PAGE && s.doublePageSpread) 2 else 1
        if (s.currentPage > 0) {
            setCurrentPage((s.currentPage - step).coerceAtLeast(0))
        }
    }
}
