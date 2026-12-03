package com.example.mymangadexreader.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LoginUiState(
    val username: String = TokenManager.savedUsername ?: "",
    val password: String = if (TokenManager.rememberLogin) TokenManager.savedPassword ?: "" else "",
    val rememberLogin: Boolean = TokenManager.rememberLogin && TokenManager.isSecureStorageAvailable,
    val clientId: String = TokenManager.customClientId ?: "",
    val clientSecret: String = TokenManager.customClientSecret ?: "",
    val hasDefaultClientConfig: Boolean = TokenManager.hasClientConfig(),
    val isSecureStorageAvailable: Boolean = TokenManager.isSecureStorageAvailable,
    val isLoading: Boolean = false,
    val isAutoLogin: Boolean = false,
    val error: String? = null,
    val loginSuccess: Boolean = false
)

class LoginViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        if (TokenManager.hasSavedCredentials() && !TokenManager.isLoggedIn()) {
            autoLogin()
        }
    }

    private fun autoLogin() {
        val username = TokenManager.savedUsername ?: return
        val password = TokenManager.savedPassword ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, isAutoLogin = true, error = null)
            when (MangaRepository.authenticate(username, password, remember = true)) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false, isAutoLogin = false, loginSuccess = true
                    )
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false, isAutoLogin = false, error = null
                    )
                }
                else -> {}
            }
        }
    }

    fun onUsernameChange(value: String) {
        _uiState.value = _uiState.value.copy(username = value, error = null)
    }

    fun onPasswordChange(value: String) {
        _uiState.value = _uiState.value.copy(password = value, error = null)
    }

    fun onRememberLoginChange(value: Boolean) {
        _uiState.value = _uiState.value.copy(rememberLogin = value)
    }

    fun onClientIdChange(value: String) {
        _uiState.value = _uiState.value.copy(clientId = value, error = null)
    }

    fun onClientSecretChange(value: String) {
        _uiState.value = _uiState.value.copy(clientSecret = value, error = null)
    }

    fun login() {
        val state = _uiState.value
        val username = state.username.trim()
        val password = state.password
        val remember = state.rememberLogin
        if (username.isBlank()) {
            _uiState.value = state.copy(error = "Vui lòng nhập tên đăng nhập")
            return
        }
        if (password.isBlank()) {
            _uiState.value = state.copy(error = "Vui lòng nhập mật khẩu")
            return
        }
        val cId = state.clientId.trim().takeIf { it.isNotEmpty() }
        val cSecret = state.clientSecret.trim().takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            when (val result = MangaRepository.authenticate(username, password, remember, cId, cSecret)) {
                is Result.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        loginSuccess = true,
                        hasDefaultClientConfig = TokenManager.hasClientConfig()
                    )
                }
                is Result.Error -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, error = result.message)
                }
                else -> {}
            }
        }
    }

    fun resetLoginSuccess() {
        _uiState.value = _uiState.value.copy(loginSuccess = false)
    }
}
