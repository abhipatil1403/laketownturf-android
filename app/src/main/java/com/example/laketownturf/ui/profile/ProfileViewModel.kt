package com.example.laketownturf.ui.profile

import com.example.laketownturf.utils.TurfClock
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.laketownturf.data.model.User
import com.example.laketownturf.data.model.UserStatus
import com.example.laketownturf.data.repository.AuthRepository
import com.example.laketownturf.data.repository.UserRepository
import com.example.laketownturf.utils.ErrorMessageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.laketownturf.data.repository.BookingRepository

data class ProfileUiState(
    val user: User? = null,
    val isLoading: Boolean = true,
    val isEditing: Boolean = false,
    val editName: String = "",
    val isSaving: Boolean = false,
    val error: String? = null,
    val isLoggedOut: Boolean = false,
    val photoUrl: String? = null,
    val settings: com.example.laketownturf.data.repository.AppSettings = com.example.laketownturf.data.repository.AppSettings(),
    val stats: UserStats = playingStats(emptyList()),
    val settingsReady: Boolean = false,
    val loadingStats: Boolean = true,
    val statsFailed: Boolean = false,
    val savedPlayers: List<com.example.laketownturf.data.model.Player> = emptyList()
)

class ProfileViewModel(
    private val authRepository: AuthRepository = AuthRepository(),
    private val userRepository: UserRepository = UserRepository(),
    private val bookingRepository: BookingRepository = BookingRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        loadUser()
    }

    private fun loadUser() {
        val currentUser = authRepository.currentUser
        val uid = currentUser?.uid ?: return
        val photoUrl = currentUser.photoUrl?.toString()
        
        viewModelScope.launch {
            // Recompute when a slot finishes or the date changes, without re-reading Firestore.
            combine(bookingRepository.getUserBookingsFlow(uid), TurfClock.minutes,
                com.example.laketownturf.data.repository.SettingsRepository().observeSettings()) { result, minute, settings ->
                _uiState.update { it.copy(settings = settings, settingsReady = true) }
                withContext(Dispatchers.Default) {
                    result.map { bookings -> playingStats(bookings, minute, settings) }
                }
            }.collect { result ->
                result.onSuccess { stats ->
                    _uiState.update { it.copy(stats = stats, loadingStats = false, statsFailed = false) }
                }.onFailure {
                    _uiState.update { it.copy(loadingStats = false, statsFailed = true) }
                }
            }
        }

        viewModelScope.launch {
            userRepository.observeUser(uid).collect { user ->
                _uiState.update {
                    it.copy(
                        user = user,
                        isLoading = false,
                        editName = if (it.isEditing) it.editName else user?.name ?: "",
                        photoUrl = photoUrl,
                        savedPlayers = user?.savedPlayers ?: emptyList()
                    )
                }
            }
        }
    }

    fun startEditing() {
        _uiState.update {
            it.copy(isEditing = true, editName = it.user?.name ?: "")
        }
    }

    fun onEditNameChange(name: String) {
        _uiState.update { it.copy(editName = name) }
    }

    fun cancelEditing() {
        _uiState.update { it.copy(isEditing = false) }
    }

    fun saveName() {
        if (_uiState.value.isSaving) return
        val uid = authRepository.currentUser?.uid ?: return
        val newName = _uiState.value.editName.trim()
        if (newName.isBlank()) return

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = userRepository.updateUser(uid, mapOf("name" to newName))
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isEditing = false, isSaving = false) }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(isSaving = false, error = ErrorMessageHelper.getFriendlyMessage(e))
                    }
                },
            )
        }
    }

    fun logout() {
        authRepository.signOut()
        _uiState.update { it.copy(isLoggedOut = true) }
    }

    fun removeSavedPlayer(player: com.example.laketownturf.data.model.Player) {
        val uid = authRepository.currentUser?.uid ?: return
        viewModelScope.launch {
            val updatedPlayers = _uiState.value.savedPlayers.filter { it.name != player.name }
            _uiState.update { it.copy(savedPlayers = updatedPlayers) }
            userRepository.removeSavedPlayer(uid, player)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

}
