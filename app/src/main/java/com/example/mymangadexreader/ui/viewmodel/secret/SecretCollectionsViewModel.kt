package com.example.mymangadexreader.ui.viewmodel.secret

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiResult
import com.example.mymangadexreader.data.secret.NhentaiTagDto
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretCollection
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class SecretCollectionsUiState(
    val collections: List<SecretCollection> = emptyList(),
    val selectedCollectionId: String? = null,
    val isLoggedIn: Boolean = !SecretAuthManager.getNhentaiToken().isNullOrBlank(),
    val blacklistTags: List<NhentaiTagDto> = emptyList(),
    val isLoadingBlacklist: Boolean = false,
    val blacklistError: String? = null,
    val actionMessage: String? = null
) {
    val selectedCollection: SecretCollection?
        get() = collections.firstOrNull { it.id == selectedCollectionId }
}

class SecretCollectionsViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SecretCollectionsUiState())
    val uiState: StateFlow<SecretCollectionsUiState> = _uiState.asStateFlow()

    init {
        SecretFavoritesManager.collectionsFlow
            .onEach { list ->
                _uiState.value = _uiState.value.copy(collections = list)
            }
            .launchIn(viewModelScope)

        SecretAuthManager.isNhentaiLoggedInFlow
            .onEach { loggedIn ->
                _uiState.value = _uiState.value.copy(isLoggedIn = loggedIn)
                if (loggedIn) {
                    loadBlacklist()
                } else {
                    _uiState.value = _uiState.value.copy(blacklistTags = emptyList(), blacklistError = null)
                }
            }
            .launchIn(viewModelScope)
    }

    fun openCollection(id: String?) {
        _uiState.value = _uiState.value.copy(selectedCollectionId = id)
    }

    fun createCollection(name: String, description: String) {
        val created = SecretFavoritesManager.createCollection(name, description)
        _uiState.value = _uiState.value.copy(actionMessage = "Đã tạo bộ sưu tập \"${created.name}\"")
    }

    fun updateCollection(collectionId: String, name: String, description: String) {
        SecretFavoritesManager.updateCollection(collectionId, name, description)
        _uiState.value = _uiState.value.copy(actionMessage = "Đã cập nhật bộ sưu tập")
    }

    fun deleteCollection(collectionId: String) {
        val nextSelected = if (_uiState.value.selectedCollectionId == collectionId) null
        else _uiState.value.selectedCollectionId
        SecretFavoritesManager.deleteCollection(collectionId)
        _uiState.value = _uiState.value.copy(
            selectedCollectionId = nextSelected,
            actionMessage = "Đã xóa bộ sưu tập"
        )
    }

    fun removeFromSelectedCollection(galleryId: Long) {
        val col = _uiState.value.selectedCollection ?: return
        val target = col.items.firstOrNull { it.id == galleryId } ?: return
        SecretFavoritesManager.toggleGalleryInCollection(col.id, target)
    }

    fun loadBlacklist() {
        if (!_uiState.value.isLoggedIn) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingBlacklist = true, blacklistError = null)
            when (val res = NhentaiRepository.getBlacklistTags()) {
                is NhentaiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        blacklistTags = res.data,
                        isLoadingBlacklist = false
                    )
                }
                is NhentaiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoadingBlacklist = false,
                        blacklistError = res.message
                    )
                }
            }
        }
    }

    fun addBlacklistTagById(tagId: Long) {
        viewModelScope.launch {
            when (val res = NhentaiRepository.addBlacklistTag(tagId)) {
                is NhentaiResult.Success -> {
                    _uiState.value = _uiState.value.copy(actionMessage = "Đã thêm tag #$tagId vào Blacklist")
                    loadBlacklist()
                }
                is NhentaiResult.Error -> {
                    _uiState.value = _uiState.value.copy(actionMessage = res.message)
                }
            }
        }
    }

    fun removeBlacklistTag(tagId: Long) {
        viewModelScope.launch {
            when (val res = NhentaiRepository.removeBlacklistTag(tagId)) {
                is NhentaiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        blacklistTags = _uiState.value.blacklistTags.filterNot { it.id == tagId },
                        actionMessage = "Đã xóa tag #$tagId khỏi Blacklist"
                    )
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
