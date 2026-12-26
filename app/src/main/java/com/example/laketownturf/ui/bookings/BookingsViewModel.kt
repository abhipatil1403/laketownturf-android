package com.example.laketownturf.ui.bookings

import com.example.laketownturf.utils.TurfClock
import com.example.laketownturf.utils.cancellationDeadline
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.laketownturf.data.model.Booking
import com.example.laketownturf.data.repository.AuthRepository
import com.example.laketownturf.data.repository.BookingRepository
import com.example.laketownturf.utils.ErrorMessageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BookingsUiState(
    val bookings: List<Booking> = emptyList(),
    val isLoading: Boolean = true,
    val isCancelling: Boolean = false,
    val error: String? = null,
    val cancelError: String? = null,
    val deepLinkedBookingId: String? = null
)

class BookingsViewModel(
    private val bookingRepository: BookingRepository = BookingRepository(),
    private val authRepository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(BookingsUiState())
    val uiState: StateFlow<BookingsUiState> = _uiState.asStateFlow()

    init {
        fetchUserBookings()
    }

    private fun fetchUserBookings() {
        val uid = authRepository.currentUser?.uid
        if (uid == null) {
            _uiState.update { it.copy(isLoading = false, error = "User not logged in") }
            return
        }

        _uiState.update { it.copy(isLoading = true, error = null) }
        
        viewModelScope.launch {
            bookingRepository.getUserBookingsFlow(uid).collect { result ->
                result.fold(
                    onSuccess = { bookings ->
                        _uiState.update { it.copy(bookings = bookings, isLoading = false) }
                    },
                    onFailure = { e ->
                        _uiState.update { it.copy(error = ErrorMessageHelper.getFriendlyMessage(e), isLoading = false) }
                    }
                )
            }
        }
    }

    fun clearCancelError() {
        _uiState.update { it.copy(cancelError = null) }
    }
    
    fun handleDeepLink(bookingId: String?) {
        if (bookingId != null) {
            _uiState.update { it.copy(deepLinkedBookingId = bookingId) }
        }
    }
    
    fun clearDeepLinkedBooking() {
        _uiState.update { it.copy(deepLinkedBookingId = null) }
    }

    fun cancelBooking(booking: Booking) {
        val current = _uiState.value.bookings.find { it.bookingId == booking.bookingId }
        if (current != booking || booking.cancellationDeadline()?.isAfter(TurfClock.now()) != true) {
            _uiState.update { it.copy(cancelError = "This booking can no longer be cancelled.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCancelling = true, cancelError = null) }
            val result = bookingRepository.cancelBooking(booking)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isCancelling = false) }
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isCancelling = false, cancelError = ErrorMessageHelper.getFriendlyMessage(e)) }
                }
            )
        }
    }
}
