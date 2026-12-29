package com.example.laketownturf.ui.home

import com.example.laketownturf.utils.TurfClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.laketownturf.data.model.Booking
import com.example.laketownturf.data.model.BookingStatus
import com.example.laketownturf.data.model.Player
import com.example.laketownturf.data.model.Guest
import com.example.laketownturf.data.model.Slot
import com.example.laketownturf.data.repository.AuthRepository
import com.example.laketownturf.data.repository.BookingRepository
import com.example.laketownturf.data.repository.SettingsRepository
import com.example.laketownturf.data.repository.UserRepository
import com.example.laketownturf.data.api.ApiClient
import com.example.laketownturf.utils.ErrorMessageHelper
import com.example.laketownturf.utils.PaymentManager
import com.example.laketownturf.utils.PaymentResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import java.time.LocalDate
import com.example.laketownturf.data.repository.WeeklySchedule

data class PaymentOrderInfo(
    val orderId: String,
    val paymentSessionId: String
)

data class PendingBooking(
    val slot: Slot,
    val players: List<Player>,
    val guests: List<Guest>,
    val totalAmount: Double
)

data class HomeUiState(
    val calendar: com.example.laketownturf.data.repository.AppSettings = com.example.laketownturf.data.repository.AppSettings(),
    val pricing: com.example.laketownturf.data.model.Pricing = com.example.laketownturf.data.model.Pricing(),
    val minute: java.time.LocalDateTime = TurfClock.minutes.value,
    val selectedDate: LocalDate = minute.toLocalDate(),
    val slots: List<Slot> = emptyList(),
    val isLoading: Boolean = true,
    val isBooking: Boolean = false,
    val bookingSuccess: Boolean = false,
    val error: String? = null,
    val paymentError: String? = null,
    val retryBooking: PendingBooking? = null,
    val isMaintenanceActive: Boolean = false,
    val maintenanceMessage: String? = null,
    val pendingPaymentOrder: PaymentOrderInfo? = null,
    val ownBookings: Map<String, Booking> = emptyMap(),
    val currentUserId: String? = null,
    val togglingWaitlistForSlotId: String? = null,
    val savedPlayers: List<Player> = emptyList(),
    val recommendedSlot: Slot? = null,
    val recommendationReason: String? = null,
    val deepLinkedSlot: Slot? = null
)

class HomeViewModel(
    private val bookingRepository: BookingRepository = BookingRepository(),
    private val authRepository: AuthRepository = AuthRepository(),
    private val settingsRepository: SettingsRepository = SettingsRepository(),
    private val userRepository: UserRepository = UserRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var fetchJob: Job? = null
    private var observedToken: Pair<String, String?>? = null
    private var watched = emptyMap<LocalDate, WeeklySchedule>()
    private var week = emptyMap<LocalDate, List<Slot>>()
    private var pendingBooking: PendingBooking? = null
    private var activeOrderId: String? = null
    private var releasingLock: Job? = null

    private var currentSettings: com.example.laketownturf.data.repository.AppSettings? = null
    private data class Preferences(
        val dates: Set<LocalDate>,
        val byDay: Map<java.time.DayOfWeek, Map<String, Int>>,
        val byTime: Map<String, Int>
    )
    private var preferences: Preferences? = null

    private fun preferencesFor(bookings: List<Booking>): Preferences {
        val valid = bookings.mapNotNull { booking ->
            if (booking.status !in setOf(BookingStatus.CONFIRMED, BookingStatus.COMPLETED)) return@mapNotNull null
            runCatching { LocalDate.parse(booking.date) to java.time.LocalTime.parse(booking.startTime).toString() }.getOrNull()
        }.distinct()
        val today = TurfClock.now().toLocalDate()
        val history = valid.filter { it.first < today }
        return Preferences(
            valid.map { it.first }.toSet(),
            history.groupBy { it.first.dayOfWeek }.mapValues { (_, times) -> times.groupingBy { it.second }.eachCount() },
            history.groupingBy { it.second }.eachCount()
        )
    }

    init {
        val uid = authRepository.currentUser?.uid
        _uiState.update { it.copy(currentUserId = uid) }
        
        if (uid != null) {
            viewModelScope.launch {
                bookingRepository.getUserBookingsFlow(uid).collect { result ->
                    val bookings = result.getOrNull() ?: emptyList()
                    preferences = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        preferencesFor(bookings)
                    }
                    val own = bookings.filter { it.uid == uid && it.status != BookingStatus.CANCELLED }
                        .associateBy { it.slotId }
                    _uiState.update { it.copy(ownBookings = own).withRecommendation() }
                }
            }
        }
        
        viewModelScope.launch {
            TurfClock.minutes.collect { minute ->
                val previous = _uiState.value
                val day = minute.toLocalDate()
                val selected = TurfClock.selection(previous.selectedDate, previous.minute.toLocalDate(), day)
                _uiState.update { it.copy(minute = minute).withRecommendation() }
                if (selected != previous.selectedDate) {
                    targetDeepLinkSlotId = null
                    onDateSelected(selected)
                } else if (day != previous.minute.toLocalDate()) refreshWeek(selected)
            }
        }
        observeSettings()
        listenToPaymentResults()
    }

    val activePlayers = userRepository.observeActiveUsers().map { users ->
        users.map { user ->
            val rawFlat = user.flatNo
            val block = if (user.type == com.example.laketownturf.data.model.UserType.SOCIETY && rawFlat.contains("-")) {
                rawFlat.substringBefore("-").trim()
            } else {
                ""
            }
            val flat = if (user.type == com.example.laketownturf.data.model.UserType.SOCIETY && rawFlat.contains("-")) {
                rawFlat.substringAfter("-").trim()
            } else {
                rawFlat.trim()
            }
            Player(name = user.name, blockNo = block, flatNo = flat)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), emptyList())

    private fun listenToPaymentResults() {
        viewModelScope.launch {
            PaymentManager.paymentResult.collect { result ->
                val active = activeOrderId ?: return@collect
                when (result) {
                    is PaymentResult.Success -> {
                        if (result.orderId != active) return@collect
                        activeOrderId = null
                        verifyAndBook(result.orderId)
                    }
                    is PaymentResult.Error -> {
                        if (!result.orderId.isNullOrBlank() && result.orderId != active) return@collect
                        activeOrderId = null
                        val booking = pendingBooking
                        pendingBooking = null
                        val uid = authRepository.currentUser?.uid
                        if (booking != null && uid != null) {
                            releasingLock = viewModelScope.launch {
                                try {
                                    ApiClient.abandonCheckout(active, uid)
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    // The signed webhook can finish cleanup. Never unlock an uncertain payment locally.
                                    android.util.Log.w("Checkout", "Awaiting server confirmation of checkout closure")
                                }
                            }
                        }
                        _uiState.update { it.copy(isBooking = false, retryBooking = booking,
                            paymentError = "Payment wasn’t confirmed. If money was deducted, check Bookings before retrying.") }
                    }
                }
            }
        }
    }

    private fun releaseReservation(slotId: String, uid: String) {
        releasingLock = viewModelScope.launch { bookingRepository.releaseSlotLock(slotId, uid) }
    }

    fun retryPayment() {
        val state = _uiState.value
        val booking = state.retryBooking ?: return
        clearPaymentError()
        if (state.currentUserId != authRepository.currentUser?.uid) return
        bookSlot(booking.slot, booking.players, booking.guests, booking.totalAmount)
    }

    fun clearPaymentError() {
        _uiState.update { it.copy(paymentError = null, retryBooking = null) }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsRepository.observeSettings().collect { settings ->
                val selected = _uiState.value.selectedDate
                currentSettings = settings
                _uiState.update { currentState ->
                    val isMaintenance = settings.isMaintenanceActiveForDate(currentState.selectedDate)
                    currentState.copy(
                        isMaintenanceActive = isMaintenance || settings.isClosed(currentState.selectedDate),
                        calendar = settings,
                        pricing = settings.pricing,
                        maintenanceMessage = if (settings.isClosed(currentState.selectedDate)) "The turf is closed on this day." else if (isMaintenance) settings.maintenanceMessage else null
                    ).withRecommendation()
                }
                refreshWeek(selected)
            }
        }
        
        val uid = authRepository.currentUser?.uid
        if (uid != null) {
            viewModelScope.launch {
                userRepository.observeUser(uid).collect { user ->
                    observedToken = uid to user?.fcmToken
                    _uiState.update { it.copy(savedPlayers = user?.savedPlayers ?: emptyList()) }
                }
            }
        }
    }

    fun savePlayer(player: Player) {
        val uid = authRepository.currentUser?.uid ?: return
        viewModelScope.launch {
            userRepository.addSavedPlayer(uid, player)
        }
    }

    fun removeSavedPlayer(player: Player) {
        val uid = authRepository.currentUser?.uid ?: return
        viewModelScope.launch {
            userRepository.removeSavedPlayer(uid, player)
        }
    }

    fun onDateSelected(date: LocalDate) {
        if (date != _uiState.value.selectedDate) targetDeepLinkSlotId = null
        refreshWeek(date)
    }

    private fun refreshWeek(date: LocalDate) {
        val settings = currentSettings
        val today = _uiState.value.minute.toLocalDate()
        val dates = (0L..6L).map { today.plusDays(it) } + date
        val schedules = if (settings == null) emptyMap() else dates.distinct()
            .filterNot { settings.isClosed(it) || settings.isMaintenanceActiveForDate(it) }
            .associateWith { settings.scheduleFor(it) }

        if (schedules != watched || fetchJob?.isActive != true) {
            fetchJob?.cancel()
            week = week.filterKeys { it in schedules && schedules[it] == watched[it] }
            watched = schedules
            if (schedules.isNotEmpty()) fetchJob = viewModelScope.launch {
                bookingRepository.watchWeek(schedules).collect { result ->
                    result.fold(onSuccess = { snapshot ->
                        week = snapshot
                        val selected = _uiState.value.selectedDate
                        val slots = snapshot[selected] ?: return@collect
                        _uiState.update { it.copy(slots = slots, isLoading = false).withRecommendation() }
                        checkDeepLinkSlot(slots)
                    }, onFailure = { error ->
                        week = emptyMap()
                        _uiState.update { it.copy(slots = emptyList(), isLoading = false,
                            error = ErrorMessageHelper.getFriendlyMessage(error)).withRecommendation() }
                    })
                }
            }
        }
        val closed = settings != null && date !in schedules
        val cached = week[date]
        _uiState.update {
            it.copy(selectedDate = date, slots = cached.orEmpty(), isLoading = !closed && cached == null,
                isMaintenanceActive = closed, maintenanceMessage = when {
                    settings?.isClosed(date) == true -> "The turf is closed on this day."
                    closed -> settings?.maintenanceMessage
                    else -> null
                }).withRecommendation()
        }
    }

    private fun HomeUiState.withRecommendation(): HomeUiState {
        val cleared = copy(recommendedSlot = null, recommendationReason = null)
        val prefs = preferences ?: return cleared
        if (isMaintenanceActive || selectedDate in prefs.dates) return cleared
        val available = slots.filter { !it.isBooked && !it.isPast(minute) }
        if (available.size < 2) return cleared

        // Require a repeated exact start time. Never use slot order to break a tie.
        fun favourite(counts: Map<String, Int>): Slot? {
            val matches = available.filter { (counts[it.startTime] ?: 0) >= 2 }
            val best = matches.maxOfOrNull { counts.getValue(it.startTime) } ?: return null
            return matches.singleOrNull { counts[it.startTime] == best }
        }
        val dayCounts = prefs.byDay[selectedDate.dayOfWeek].orEmpty()
        val dayMatch = favourite(dayCounts)
        val match = dayMatch ?: favourite(prefs.byTime) ?: return cleared
        val reason = if (dayMatch != null) {
            val day = selectedDate.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
            "You’ve booked this time on ${dayCounts.getValue(match.startTime)} ${day}s."
        } else {
            "You’ve booked this time on ${prefs.byTime.getValue(match.startTime)} different days."
        }
        return copy(recommendedSlot = match, recommendationReason = reason)
    }

    fun bookSlot(slot: Slot, players: List<Player>, guests: List<Guest>, totalAmount: Double) {
        val uid = authRepository.currentUser?.uid
        
        if (uid == null) {
            _uiState.update { it.copy(error = "Please sign in again.") }
            return
        }

        val state = _uiState.value
        if (state.isBooking) return
        if (slot.isPast() || state.isMaintenanceActive ||
            state.slots.none { it.slotId == slot.slotId && !it.isBooked && it.price == slot.price && it.endTime == slot.endTime }) {
            _uiState.update { it.copy(error = "This slot has changed. Please select an available time.") }
            return
        }
        _uiState.update { it.copy(isBooking = true, error = null, paymentError = null) }
        pendingBooking = PendingBooking(slot, players, guests, totalAmount)

        viewModelScope.launch {
            try {
                // A late release from a failed checkout must not delete the retry lock.
                releasingLock?.join()
                // Reserve the slot before the server creates a Cashfree order.
                val reserveResult = bookingRepository.reserveSlotForPayment(slot.slotId, uid)
                if (reserveResult.isFailure) {
                    _uiState.update { it.copy(isBooking = false, error = reserveResult.exceptionOrNull()?.message ?: "Failed to lock slot") }
                    pendingBooking = null
                    return@launch
                }
                if (slot.isPast() || _uiState.value.isMaintenanceActive) {
                    throw IllegalStateException("This time is no longer available.")
                }
                val order = ApiClient.createCashfreeOrder(slot.slotId, slot.endTime, totalAmount, players, guests)
                
                if (!slot.isPast() && !_uiState.value.isMaintenanceActive) {
                    activeOrderId = order.orderId
                    _uiState.update { it.copy(
                        pendingPaymentOrder = PaymentOrderInfo(
                            orderId = order.orderId,
                            paymentSessionId = order.paymentSessionId
                        )
                    ) }
                } else {
                    _uiState.update { it.copy(isBooking = false, paymentError = "This slot is no longer available. Please refresh.") }
                    pendingBooking = null
                    releaseReservation(slot.slotId, uid)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBooking = false, paymentError = "Failed to initiate payment: ${e.message}") }
                pendingBooking = null
                releaseReservation(slot.slotId, uid)
            }
        }
    }

    private var targetDeepLinkSlotId: String? = null

    fun handleDeepLink(dateStr: String?, slotId: String?) {
        if (dateStr != null) {
            try {
                val targetDate = LocalDate.parse(dateStr)
                if (targetDate != _uiState.value.selectedDate) {
                    onDateSelected(targetDate)
                }
            } catch (e: Exception) {
                // Invalid date
            }
        }
        if (slotId != null) {
            targetDeepLinkSlotId = slotId
            checkDeepLinkSlot(_uiState.value.slots)
        }
    }

    private fun checkDeepLinkSlot(slots: List<Slot>) {
        if (targetDeepLinkSlotId != null && slots.isNotEmpty()) {
            val slot = slots.find { it.slotId == targetDeepLinkSlotId }
            if (slot != null) {
                if (slot.isPast()) {
                    _uiState.update { it.copy(error = "This slot is in the past.") }
                } else if (slot.isBooked) {
                    _uiState.update { it.copy(error = "This slot has already been booked.") }
                } else {
                    _uiState.update { it.copy(deepLinkedSlot = slot) }
                }
                targetDeepLinkSlotId = null
            }
        }
    }
    
    fun clearDeepLinkedSlot() {
        _uiState.update { it.copy(deepLinkedSlot = null) }
    }

    private fun verifyAndBook(orderId: String) {
        val booking = pendingBooking
        if (booking == null) {
            _uiState.update { it.copy(isBooking = false, paymentError = "Check Bookings before trying again.") }
            return
        }

        val uid = authRepository.currentUser?.uid
        if (uid == null) {
            pendingBooking = null
            _uiState.update { it.copy(isBooking = false, paymentError = "Sign in and check Bookings before trying again.") }
            return
        }

        viewModelScope.launch {
            val verified = ApiClient.verifyCashfreePayment(orderId)
            if (verified != null) {
                _uiState.update { it.copy(isBooking = false, bookingSuccess = true) }
                com.example.laketownturf.utils.SharedBookingState.pendingRebookData = null
                refreshWeek(_uiState.value.selectedDate)
                viewModelScope.launch {
                    val userToken = observedToken?.takeIf { it.first == uid }?.second?.takeIf { it.isNotBlank() }
                        ?: userRepository.getUser(uid).getOrNull()?.fcmToken
                    if (!userToken.isNullOrBlank()) {
                        ApiClient.sendPushNotification(
                            token = userToken,
                            title = "Payment received",
                            body = "Your booking is pending office approval. Tap to view it in Bookings.",
                            link = "laketownturf://bookings?bookingId=" + android.net.Uri.encode("booking_${booking.slot.slotId}")
                        )
                    }
                }
            } else {
                _uiState.update { it.copy(isBooking = false, paymentError = "Cashfree has not confirmed this payment yet. Check Bookings before trying again.") }
            }
            pendingBooking = null
        }
    }

    fun clearPendingPaymentOrder() {
        _uiState.update { it.copy(pendingPaymentOrder = null) }
    }

    fun clearBookingSuccess() {
        _uiState.update { it.copy(bookingSuccess = false) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun toggleWaitlist(slot: Slot) {
        val uid = authRepository.currentUser?.uid ?: return
        if (slot.isPast()) return
        _uiState.update { it.copy(togglingWaitlistForSlotId = slot.slotId) }
        viewModelScope.launch {
            val result = bookingRepository.toggleWaitlist(slot, uid)
            _uiState.update { it.copy(togglingWaitlistForSlotId = null) }
            result.onFailure { e ->
                _uiState.update { it.copy(error = ErrorMessageHelper.getFriendlyMessage(e)) }
            }
        }
    }
}
