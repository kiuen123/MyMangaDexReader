package com.example.mymangadexreader.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.model.UserData
import com.example.mymangadexreader.data.model.UserResponse
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import kotlinx.coroutines.Job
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
) {
    /** Only the account part depends on the profile; settings, statistics and logout are always there. */
    val accountSection: AccountSection
        get() = when {
            !isLoggedIn -> AccountSection.GUEST
            isLoading -> AccountSection.LOADING
            error != null -> AccountSection.ERROR
            else -> AccountSection.INFO
        }
}

enum class AccountSection { GUEST, LOADING, ERROR, INFO }

class ProfileViewModel(
    private val fetchProfile: suspend () -> Result<UserResponse> = { MangaRepository.getUserProfile() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()
    private var profileJob: Job? = null

    init {
        TokenManager.isLoggedInFlow
            .onEach { loggedIn ->
                if (loggedIn) {
                    loadProfile()
                } else {
                    profileJob?.cancel()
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
        profileJob?.cancel()
        profileJob = viewModelScope.launch {
            when (val result = fetchProfile()) {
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
