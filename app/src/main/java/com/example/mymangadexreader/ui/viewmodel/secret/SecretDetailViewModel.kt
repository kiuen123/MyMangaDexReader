package com.example.mymangadexreader.ui.viewmodel.secret

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.secret.NhentaiCommentDto
import com.example.mymangadexreader.data.secret.NhentaiErrorKind
import com.example.mymangadexreader.data.secret.NhentaiGalleryDto
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiResult
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretCollection
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.data.secret.SecretReadingHistoryManager
import com.example.mymangadexreader.data.secret.SecretReadingStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class SecretDetailUiState(
    val gallery: NhentaiGalleryDto? = null,
    val relatedGalleries: List<NhentaiGalleryDto> = emptyList(),
    val comments: List<NhentaiCommentDto> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val isCloudflareBlocked: Boolean = false,
    val isLoggedIn: Boolean = !SecretAuthManager.getNhentaiToken().isNullOrBlank(),
    val isLocalFavorite: Boolean = false,
    val isRemoteFavorite: Boolean = false,
    val readingStatus: SecretReadingStatus? = null,
    val savedPage: Int = 0,
    val collections: List<SecretCollection> = emptyList(),
    val isTogglingFavorite: Boolean = false,
    val isPostingComment: Boolean = false,
    val actionMessage: String? = null
) {
    val isFavorite: Boolean
        get() = if (isLoggedIn) (isRemoteFavorite || isLocalFavorite) else isLocalFavorite
}

class SecretDetailViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SecretDetailUiState())
    val uiState: StateFlow<SecretDetailUiState> = _uiState.asStateFlow()

    private var currentGalleryId: Long? = null

    init {
        combine(
            SecretAuthManager.isNhentaiLoggedInFlow,
            SecretFavoritesManager.localFavoritesFlow,
            SecretFavoritesManager.statusEntriesFlow,
            SecretFavoritesManager.collectionsFlow,
            NhentaiRepository.remoteFavoriteIdsFlow
        ) { loggedIn, localFavs, statuses, collections, remoteIds ->
            val gid = currentGalleryId
            val isLocal = gid != null && localFavs.any { it.id == gid }
            val isRemote = gid != null && gid in remoteIds
            val status = gid?.let { statuses[it]?.status }
            _uiState.value = _uiState.value.copy(
                isLoggedIn = loggedIn,
                isLocalFavorite = isLocal,
                isRemoteFavorite = isRemote,
                readingStatus = status,
                collections = collections
            )
        }.launchIn(viewModelScope)

        SecretReadingHistoryManager.entriesFlow
            .onEach { entries ->
                val gid = currentGalleryId ?: return@onEach
                val page = entries.firstOrNull { it.galleryId == gid }?.currentPage ?: 0
                _uiState.value = _uiState.value.copy(savedPage = page)
            }
            .launchIn(viewModelScope)
    }

    fun loadGallery(galleryId: Long, forceRefresh: Boolean = false) {
        if (!forceRefresh && currentGalleryId == galleryId && _uiState.value.gallery != null) return
        currentGalleryId = galleryId
        _uiState.value = _uiState.value.copy(
            isLoading = true,
            error = null,
            isCloudflareBlocked = false,
            isLocalFavorite = SecretFavoritesManager.isLocalFavorite(galleryId),
            isRemoteFavorite = galleryId in NhentaiRepository.remoteFavoriteIdsFlow.value,
            readingStatus = SecretFavoritesManager.getStatus(galleryId),
            savedPage = SecretReadingHistoryManager.getSavedPage(galleryId),
            collections = SecretFavoritesManager.collectionsFlow.value
        )

        viewModelScope.launch {
            when (val res = NhentaiRepository.getGalleryDetail(galleryId, forceRefresh)) {
                is NhentaiResult.Success -> {
                    val gallery = res.data
                    _uiState.value = _uiState.value.copy(
                        gallery = gallery,
                        comments = gallery.comments.orEmpty(),
                        isRemoteFavorite = gallery.isFavorited ?: (galleryId in NhentaiRepository.remoteFavoriteIdsFlow.value),
                        isLoading = false,
                        error = null,
                        isCloudflareBlocked = false
                    )
                    loadRelated(galleryId)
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

    private fun loadRelated(galleryId: Long) {
        viewModelScope.launch {
            val res = NhentaiRepository.getRelatedGalleries(galleryId)
            if (res is NhentaiResult.Success) {
                _uiState.value = _uiState.value.copy(relatedGalleries = res.data)
            }
        }
    }

    fun toggleFavorite() {
        val gallery = _uiState.value.gallery ?: return
        val summary = gallery.toSummary()
        val currentlyFav = _uiState.value.isFavorite
        val targetFav = !currentlyFav

        SecretFavoritesManager.setLocalFavorite(summary, targetFav)

        if (!_uiState.value.isLoggedIn) {
            _uiState.value = _uiState.value.copy(
                actionMessage = if (targetFav) "Đã thêm vào Yêu thích trên máy" else "Đã bỏ khỏi Yêu thích trên máy"
            )
            return
        }

        _uiState.value = _uiState.value.copy(isTogglingFavorite = true)
        viewModelScope.launch {
            when (val res = NhentaiRepository.toggleFavorite(gallery.id, currentlyFavorited = currentlyFav)) {
                is NhentaiResult.Success -> {
                    val finalState = res.data
                    SecretFavoritesManager.setLocalFavorite(summary, finalState)
                    _uiState.value = _uiState.value.copy(
                        isTogglingFavorite = false,
                        isRemoteFavorite = finalState,
                        actionMessage = if (finalState) "Đã đồng bộ Yêu thích lên nHentai" else "Đã bỏ Yêu thích trên nHentai"
                    )
                }
                is NhentaiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isTogglingFavorite = false,
                        actionMessage = "Đã lưu trên máy; lỗi đồng bộ server: ${res.message}"
                    )
                }
            }
        }
    }

    fun setReadingStatus(status: SecretReadingStatus?) {
        val gallery = _uiState.value.gallery ?: return
        SecretFavoritesManager.setStatus(gallery.toSummary(), status)
        _uiState.value = _uiState.value.copy(
            actionMessage = status?.let { "Đã đặt trạng thái: ${it.display}" } ?: "Đã xóa trạng thái đọc"
        )
    }

    fun toggleInCollection(collectionId: String) {
        val gallery = _uiState.value.gallery ?: return
        val added = SecretFavoritesManager.toggleGalleryInCollection(collectionId, gallery.toSummary())
        _uiState.value = _uiState.value.copy(
            actionMessage = if (added) "Đã thêm vào bộ sưu tập" else "Đã bỏ khỏi bộ sưu tập"
        )
    }

    fun createAndAddCollection(name: String) {
        val gallery = _uiState.value.gallery ?: return
        val col = SecretFavoritesManager.createCollection(name)
        SecretFavoritesManager.toggleGalleryInCollection(col.id, gallery.toSummary())
        _uiState.value = _uiState.value.copy(actionMessage = "Đã tạo & thêm vào \"${col.name}\"")
    }

    fun postComment(body: String) {
        val galleryId = currentGalleryId ?: return
        val clean = body.trim()
        if (clean.isBlank() || _uiState.value.isPostingComment) return
        _uiState.value = _uiState.value.copy(isPostingComment = true)
        viewModelScope.launch {
            when (val res = NhentaiRepository.postComment(galleryId, clean)) {
                is NhentaiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        comments = listOf(res.data) + _uiState.value.comments,
                        isPostingComment = false,
                        actionMessage = "Đã gửi bình luận"
                    )
                }
                is NhentaiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isPostingComment = false,
                        actionMessage = res.message
                    )
                }
            }
        }
    }

    fun addTagToBlacklist(tagId: Long, tagName: String) {
        if (!_uiState.value.isLoggedIn) {
            _uiState.value = _uiState.value.copy(actionMessage = "Cần nhập Auth Token để đồng bộ Blacklist")
            return
        }
        viewModelScope.launch {
            when (val res = NhentaiRepository.addBlacklistTag(tagId)) {
                is NhentaiResult.Success -> {
                    _uiState.value = _uiState.value.copy(actionMessage = "Đã thêm \"$tagName\" vào Blacklist")
                }
                is NhentaiResult.Error -> {
                    _uiState.value = _uiState.value.copy(actionMessage = res.message)
                }
            }
        }
    }

    fun clearActionMessage() {
        _uiState.value = _uiState.value.copy(actionMessage = null)
    }
}
