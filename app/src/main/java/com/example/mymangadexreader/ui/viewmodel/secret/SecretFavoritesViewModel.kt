package com.example.mymangadexreader.ui.viewmodel.secret

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.secret.NhentaiErrorKind
import com.example.mymangadexreader.data.secret.NhentaiGalleryDto
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiResult
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretFavoriteArtist
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.data.secret.SecretGallerySummary
import com.example.mymangadexreader.data.secret.SecretOfflineGallery
import com.example.mymangadexreader.data.secret.SecretOfflineManager
import com.example.mymangadexreader.data.secret.SecretReadingStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

enum class SecretFavoritesFilterTab(val label: String) {
    CLOUD_FAVORITES("☁️ Yêu thích (Tài khoản)"),
    LOCAL_FAVORITES("❤️ Yêu thích (Máy)"),
    OFFLINE("📥 Đã tải"),
    FAVORITE_ARTISTS("🎨 Tác giả"),
    READING("📖 Đang đọc"),
    PLAN_TO_READ("📌 Để dành"),
    COMPLETED("✅ Hoàn thành")
}

data class SecretFavoritesUiState(
    val isLoggedIn: Boolean = !SecretAuthManager.getNhentaiToken().isNullOrBlank(),
    val selectedTab: SecretFavoritesFilterTab =
        if (!SecretAuthManager.getNhentaiToken().isNullOrBlank()) SecretFavoritesFilterTab.CLOUD_FAVORITES
        else SecretFavoritesFilterTab.LOCAL_FAVORITES,
    val cloudFavorites: List<NhentaiGalleryDto> = emptyList(),
    val localFavorites: List<SecretGallerySummary> = emptyList(),
    val offlineGalleries: List<SecretOfflineGallery> = emptyList(),
    val favoriteArtists: List<SecretFavoriteArtist> = emptyList(),
    val statusEntries: Map<Long, SecretReadingStatus> = emptyMap(),
    val statusItemsMap: Map<SecretReadingStatus, List<SecretGallerySummary>> = emptyMap(),
    val filterQuery: String = "",
    val isLoadingCloud: Boolean = false,
    val isLoadingMoreCloud: Boolean = false,
    val isPickingRandom: Boolean = false,
    val currentCloudPage: Int = 1,
    val hasMoreCloud: Boolean = false,
    val error: String? = null,
    val isCloudflareBlocked: Boolean = false,
    val actionMessage: String? = null
) {
    fun countFor(tab: SecretFavoritesFilterTab): Int = when (tab) {
        SecretFavoritesFilterTab.CLOUD_FAVORITES -> cloudFavorites.size
        SecretFavoritesFilterTab.LOCAL_FAVORITES -> localFavorites.size
        SecretFavoritesFilterTab.OFFLINE -> offlineGalleries.size
        SecretFavoritesFilterTab.FAVORITE_ARTISTS -> favoriteArtists.size
        SecretFavoritesFilterTab.READING -> statusItemsMap[SecretReadingStatus.READING]?.size ?: 0
        SecretFavoritesFilterTab.PLAN_TO_READ -> statusItemsMap[SecretReadingStatus.PLAN_TO_READ]?.size ?: 0
        SecretFavoritesFilterTab.COMPLETED -> statusItemsMap[SecretReadingStatus.COMPLETED]?.size ?: 0
    }

    fun visibleArtists(): List<SecretFavoriteArtist> {
        val q = filterQuery.trim()
        if (q.isBlank()) return favoriteArtists
        return favoriteArtists.filter { it.name.contains(q, ignoreCase = true) }
    }

    fun visibleItems(): List<SecretGallerySummary> {
        val base = when (selectedTab) {
            SecretFavoritesFilterTab.CLOUD_FAVORITES -> cloudFavorites.map { it.toSummary() }
            SecretFavoritesFilterTab.LOCAL_FAVORITES -> localFavorites
            SecretFavoritesFilterTab.OFFLINE -> offlineGalleries.map {
                SecretGallerySummary(
                    id = it.id,
                    title = it.title,
                    coverUrl = if (it.coverPath.isNotBlank()) "file://${it.coverPath}" else "",
                    numPages = it.numPages
                )
            }
            SecretFavoritesFilterTab.FAVORITE_ARTISTS -> emptyList()
            SecretFavoritesFilterTab.READING -> statusItemsMap[SecretReadingStatus.READING].orEmpty()
            SecretFavoritesFilterTab.PLAN_TO_READ -> statusItemsMap[SecretReadingStatus.PLAN_TO_READ].orEmpty()
            SecretFavoritesFilterTab.COMPLETED -> statusItemsMap[SecretReadingStatus.COMPLETED].orEmpty()
        }
        val q = filterQuery.trim()
        if (q.isBlank()) return base
        return base.filter {
            it.title.contains(q, ignoreCase = true) || it.id.toString().contains(q)
        }
    }
}

class SecretFavoritesViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SecretFavoritesUiState())
    val uiState: StateFlow<SecretFavoritesUiState> = _uiState.asStateFlow()

    init {
        SecretAuthManager.isNhentaiLoggedInFlow
            .onEach { loggedIn ->
                val current = _uiState.value
                val nextTab = if (!loggedIn && current.selectedTab == SecretFavoritesFilterTab.CLOUD_FAVORITES) {
                    SecretFavoritesFilterTab.LOCAL_FAVORITES
                } else if (loggedIn && current.cloudFavorites.isEmpty()) {
                    SecretFavoritesFilterTab.CLOUD_FAVORITES
                } else {
                    current.selectedTab
                }
                _uiState.value = current.copy(isLoggedIn = loggedIn, selectedTab = nextTab)
                if (loggedIn) {
                    syncCloudFavorites(page = 1, reset = true)
                } else {
                    _uiState.value = _uiState.value.copy(
                        cloudFavorites = emptyList(),
                        hasMoreCloud = false,
                        error = null
                    )
                }
            }
            .launchIn(viewModelScope)

        combine(
            SecretFavoritesManager.localFavoritesFlow,
            SecretFavoritesManager.statusEntriesFlow,
            SecretFavoritesManager.favoriteArtistsFlow
        ) { localFavs, statuses, artists ->
            val grouped = SecretReadingStatus.entries.associateWith { st ->
                statuses.values.filter { it.status == st }.sortedByDescending { it.updatedAt }.map { it.item }
            }
            val idToStatus = statuses.mapValues { it.value.status }
            Triple(localFavs, artists, idToStatus to grouped)
        }
            .onEach { (localFavs, artists, statusPair) ->
                _uiState.value = _uiState.value.copy(
                    localFavorites = localFavs,
                    favoriteArtists = artists,
                    statusEntries = statusPair.first,
                    statusItemsMap = statusPair.second
                )
            }
            .launchIn(viewModelScope)

        SecretOfflineManager.offlineGalleriesFlow
            .onEach { list ->
                _uiState.value = _uiState.value.copy(offlineGalleries = list)
            }
            .launchIn(viewModelScope)
    }

    fun selectTab(tab: SecretFavoritesFilterTab) {
        _uiState.value = _uiState.value.copy(selectedTab = tab)
    }

    fun onFilterQueryChange(q: String) {
        _uiState.value = _uiState.value.copy(filterQuery = q)
    }

    fun refresh() {
        if (_uiState.value.isLoggedIn) {
            syncCloudFavorites(page = 1, reset = true)
        } else {
            _uiState.value = _uiState.value.copy(actionMessage = "Đã làm mới danh sách cục bộ")
        }
    }

    fun loadMoreCloudFavorites() {
        val s = _uiState.value
        if (!s.isLoggedIn || s.isLoadingCloud || s.isLoadingMoreCloud || !s.hasMoreCloud) return
        _uiState.value = s.copy(isLoadingMoreCloud = true)
        syncCloudFavorites(page = s.currentCloudPage + 1, reset = false)
    }

    private fun syncCloudFavorites(page: Int, reset: Boolean) {
        viewModelScope.launch {
            if (reset) {
                _uiState.value = _uiState.value.copy(
                    isLoadingCloud = true,
                    error = null,
                    isCloudflareBlocked = false
                )
            }
            when (val res = NhentaiRepository.getFavorites(page)) {
                is NhentaiResult.Success -> {
                    val data = res.data
                    val merged = if (reset) data.result
                    else (_uiState.value.cloudFavorites + data.result).distinctBy { it.id }
                    _uiState.value = _uiState.value.copy(
                        cloudFavorites = merged,
                        isLoadingCloud = false,
                        isLoadingMoreCloud = false,
                        currentCloudPage = page,
                        hasMoreCloud = page < data.numPages,
                        error = null,
                        isCloudflareBlocked = false
                    )
                }
                is NhentaiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoadingCloud = false,
                        isLoadingMoreCloud = false,
                        error = res.message,
                        isCloudflareBlocked = res.kind == NhentaiErrorKind.CLOUDFLARE
                    )
                }
            }
        }
    }

    fun removeFavoriteItem(item: SecretGallerySummary) {
        val tab = _uiState.value.selectedTab
        when (tab) {
            SecretFavoritesFilterTab.CLOUD_FAVORITES -> {
                viewModelScope.launch {
                    when (val res = NhentaiRepository.toggleFavorite(item.id, currentlyFavorited = true)) {
                        is NhentaiResult.Success -> {
                            if (!res.data) {
                                _uiState.value = _uiState.value.copy(
                                    cloudFavorites = _uiState.value.cloudFavorites.filterNot { it.id == item.id },
                                    actionMessage = "Đã bỏ yêu thích #${item.id}"
                                )
                            }
                        }
                        is NhentaiResult.Error -> {
                            _uiState.value = _uiState.value.copy(actionMessage = res.message)
                        }
                    }
                }
            }
            SecretFavoritesFilterTab.LOCAL_FAVORITES -> {
                SecretFavoritesManager.setLocalFavorite(item, false)
                _uiState.value = _uiState.value.copy(actionMessage = "Đã bỏ #${item.id} khỏi yêu thích trên máy")
            }
            SecretFavoritesFilterTab.OFFLINE -> {
                SecretOfflineManager.deleteOfflineGallery(item.id)
                _uiState.value = _uiState.value.copy(actionMessage = "Đã xóa bản tải offline #${item.id}")
            }
            SecretFavoritesFilterTab.FAVORITE_ARTISTS -> Unit
            SecretFavoritesFilterTab.READING,
            SecretFavoritesFilterTab.PLAN_TO_READ,
            SecretFavoritesFilterTab.COMPLETED -> {
                SecretFavoritesManager.setStatus(item, null)
                _uiState.value = _uiState.value.copy(actionMessage = "Đã xóa trạng thái đọc của #${item.id}")
            }
        }
    }

    fun addFavoriteArtist(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        if (!SecretFavoritesManager.isFavoriteArtist(clean)) {
            SecretFavoritesManager.toggleFavoriteArtist(0L, clean)
            _uiState.value = _uiState.value.copy(actionMessage = "Đã lưu tác giả \"$clean\"")
        } else {
            _uiState.value = _uiState.value.copy(actionMessage = "Tác giả \"$clean\" đã có trong danh sách")
        }
    }

    fun removeFavoriteArtist(name: String) {
        SecretFavoritesManager.removeFavoriteArtist(name)
        _uiState.value = _uiState.value.copy(actionMessage = "Đã xóa tác giả \"$name\"")
    }

    fun pickRandomCloudFavorite(onSuccess: (Long) -> Unit) {
        if (!_uiState.value.isLoggedIn || _uiState.value.isPickingRandom) return
        _uiState.value = _uiState.value.copy(isPickingRandom = true)
        viewModelScope.launch {
            when (val res = NhentaiRepository.getRandomFavoriteId()) {
                is NhentaiResult.Success -> {
                    _uiState.value = _uiState.value.copy(isPickingRandom = false)
                    onSuccess(res.data)
                }
                is NhentaiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isPickingRandom = false,
                        actionMessage = res.message
                    )
                }
            }
        }
    }

    fun clearActionMessage() {
        _uiState.value = _uiState.value.copy(actionMessage = null)
    }
}
