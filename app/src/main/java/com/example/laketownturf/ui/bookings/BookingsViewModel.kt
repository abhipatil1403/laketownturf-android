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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

data class BookingsUiState(
    val bookings: List<Booking> = emptyList(),
    val isLoading: Boolean = true,
    val isCancelling: Boolean = false,
    val error: String? = null,
    val cancelledOrderId: String? = null,
    val cancelStatus: String? = null,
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
        viewModelScope.launch {
            authRepository.observeAuthState().map { it?.uid }.distinctUntilChanged().collectLatest { uid ->
                _uiState.value = BookingsUiState(isLoading = uid != null,
                    deepLinkedBookingId = _uiState.value.deepLinkedBookingId)
                if (uid == null) return@collectLatest
                bookingRepository.getUserBookingsFlow(uid).collect { result ->
                    if (authRepository.currentUser?.uid != uid) return@collect
                    _uiState.update { previous ->
                        previous.copy(bookings = result.getOrNull().orEmpty(), isLoading = false,
                            error = result.exceptionOrNull()?.let { ErrorMessageHelper.getFriendlyMessage(it) })
                    }
                }
            }
        }
    }

    fun clearCancelResult() {
        _uiState.update { it.copy(cancelError = null, cancelStatus = null, cancelledOrderId = null) }
    }
    
    fun handleDeepLink(bookingId: String?) {
        if (bookingId != null) {
            _uiState.update { it.copy(deepLinkedBookingId = bookingId) }
        }
    }
    
    fun clearDeepLinkedBooking() {
        _uiState.update { it.copy(deepLinkedBookingId = null) }
    }

    fun cancelBooking(booking: Booking, application: android.content.Context) {
        if (_uiState.value.isCancelling) return
        val current = _uiState.value.bookings.find { it.bookingId == booking.bookingId }
        if (booking.uid != authRepository.currentUser?.uid || current != booking || booking.cancellationDeadline()?.isAfter(TurfClock.now()) != true) {
            _uiState.update { it.copy(cancelError = "This booking can no longer be cancelled.") }
            return
        }
        _uiState.update { it.copy(isCancelling = true, cancelError = null, cancelStatus = null) }
        viewModelScope.launch {
            val result = bookingRepository.cancelBooking(booking)
            if (result.isSuccess) {
                // Waitlist delivery is independent of the committed cancellation.
                viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    com.example.laketownturf.data.api.ApiClient.notifyWaitlist(
                        booking.slotId, booking.date, booking.startTime, booking.endTime
                    )
                }
            }
            if (authRepository.currentUser?.uid != booking.uid) return@launch
            result.fold(
                onSuccess = { status ->
                    _uiState.update { it.copy(isCancelling = false, cancelStatus = status, cancelledOrderId = booking.cashfreeOrderId) }
                    val refund = if (status == "refunded") "Refund processed." else "Refund pending."
                    val target = booking.cashfreeOrderId?.takeIf { it.isNotBlank() } ?: booking.bookingId
                    com.example.laketownturf.service.showTurfNotification(
                        application, "Booking cancelled",
                        "${booking.date} at ${booking.startTime} · $refund",
                        "laketownturf://bookings?bookingId=" + android.net.Uri.encode(target),
                        "cancel:$target".hashCode()
                    )
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isCancelling = false, cancelError = ErrorMessageHelper.getFriendlyMessage(e)) }
                }
            )
        }
    }
}
