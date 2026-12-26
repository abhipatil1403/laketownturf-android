package com.example.laketownturf.utils

import com.example.laketownturf.data.model.Booking
import com.example.laketownturf.data.model.BookingStatus
import java.time.*
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object TurfClock {
    val zone = ZoneId.of("Asia/Kolkata")
    fun now(): LocalDateTime = LocalDateTime.now(zone)
    private val secondState = MutableStateFlow(now())
    private val minuteState = MutableStateFlow(secondState.value.truncatedTo(ChronoUnit.MINUTES))
    val seconds = secondState.asStateFlow()
    val minutes = minuteState.asStateFlow()

    // Re-read wall time on every wake, including after sleep and clock corrections.
    suspend fun runWhileVisible() {
        while (true) {
            val time = now()
            minuteState.value = time.truncatedTo(ChronoUnit.MINUTES)
            secondState.value = time
            delay(1000L - time.nano / 1_000_000)
        }
    }

    fun selection(selected: LocalDate, previousDay: LocalDate, today: LocalDate): LocalDate =
        if (selected == previousDay || selected < today || selected > today.plusDays(6)) today else selected
}

fun Booking.cancellationDeadline(): LocalDateTime? {
    if (status != BookingStatus.CONFIRMED && status != BookingStatus.PENDING_VERIFICATION) return null
    return runCatching {
        val start = LocalDate.parse(date).atTime(LocalTime.parse(startTime))
        val booked = Instant.ofEpochMilli(timestamp).atZone(TurfClock.zone).toLocalDateTime()
        minOf(start, maxOf(start.minusHours(4), booked.plusMinutes(15)))
    }.getOrNull()
}

fun Booking.liveStatus(now: LocalDateTime): String {
    if (status == BookingStatus.PENDING_VERIFICATION) return "PENDING"
    if (status != BookingStatus.CONFIRMED) return status.uppercase()
    return runCatching {
        val start = LocalDate.parse(date).atTime(LocalTime.parse(startTime))
        val finish = start.with(LocalTime.parse(endTime)).let { if (it < start) it.plusDays(1) else it }
        when {
            finish <= start || now < start -> "CONFIRMED"
            now < finish -> "IN PLAY"
            else -> "ENDED"
        }
    }.getOrDefault("CONFIRMED")
}
