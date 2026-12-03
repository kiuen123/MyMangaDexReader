package com.example.mymangadexreader.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.model.UserData
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class ProfileUiState(
    val isLoggedIn: Boolean = TokenManager.isLoggedIn(),
    val user: UserData? = null,
    val isLoading: Boolean = false,
    val error: String? = null
)

class ProfileViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        TokenManager.isLoggedInFlow
            .onEach { loggedIn ->
                if (loggedIn) {
                    loadProfile()
                } else {
                    _uiState.value = ProfileUiState(isLoggedIn = false)
                }
            }
            .launchIn(viewModelScope)
    }

    fun loadProfile() {
        if (!TokenManager.isLoggedIn()) {
            _uiState.value = ProfileUiState(isLoggedIn = false)
            return
        }
        _uiState.value = ProfileUiState(isLoggedIn = true, isLoading = true)
        viewModelScope.launch {
            when (val result = MangaRepository.getUserProfile()) {
                is Result.Success -> {
                    _uiState.value = ProfileUiState(isLoggedIn = true, user = result.data.data)
                }
                is Result.Error -> {
                    _uiState.value = ProfileUiState(isLoggedIn = TokenManager.isLoggedIn(), error = result.message)
                }
                else -> {}
            }
        }
    }
}
