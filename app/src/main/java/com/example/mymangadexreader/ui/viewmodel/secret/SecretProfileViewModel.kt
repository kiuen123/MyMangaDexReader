package com.example.mymangadexreader.ui.viewmodel.secret

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.secret.NhentaiErrorKind
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiResult
import com.example.mymangadexreader.data.secret.NhentaiUserDto
import com.example.mymangadexreader.data.secret.SecretAuthManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class SecretProfileUiState(
    val isLoggedIn: Boolean = !SecretAuthManager.getNhentaiToken().isNullOrBlank(),
    val user: NhentaiUserDto? = null,
    val cachedUsername: String? = SecretAuthManager.getCachedUsername(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val isCloudflareBlocked: Boolean = false
)

class SecretProfileViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SecretProfileUiState())
    val uiState: StateFlow<SecretProfileUiState> = _uiState.asStateFlow()

    init {
        SecretAuthManager.isNhentaiLoggedInFlow
            .onEach { loggedIn ->
                if (loggedIn) {
                    loadProfile()
                } else {
                    _uiState.value = SecretProfileUiState(isLoggedIn = false, cachedUsername = null)
                }
            }
            .launchIn(viewModelScope)
    }

    fun loadProfile() {
        if (SecretAuthManager.getNhentaiToken().isNullOrBlank()) {
            _uiState.value = SecretProfileUiState(isLoggedIn = false)
            return
        }
        _uiState.value = _uiState.value.copy(
            isLoggedIn = true,
            isLoading = true,
            error = null,
            isCloudflareBlocked = false,
            cachedUsername = SecretAuthManager.getCachedUsername()
        )
        viewModelScope.launch {
            when (val res = NhentaiRepository.getCurrentUser()) {
                is NhentaiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoggedIn = true,
                        user = res.data,
                        cachedUsername = res.data.username ?: res.data.slug,
                        isLoading = false,
                        error = null,
                        isCloudflareBlocked = false
                    )
                }
                is NhentaiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoggedIn = !SecretAuthManager.getNhentaiToken().isNullOrBlank(),
                        isLoading = false,
                        error = res.message,
                        isCloudflareBlocked = res.kind == NhentaiErrorKind.CLOUDFLARE
                    )
                }
            }
        }
    }

    fun logoutNhentai() {
        SecretAuthManager.clearNhentaiAuth()
        NhentaiRepository.clearSessionCaches()
    }
}
