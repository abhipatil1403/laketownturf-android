package com.example.laketownturf.ui.profile

import com.example.laketownturf.data.model.Booking
import com.example.laketownturf.data.model.BookingStatus
import com.example.laketownturf.data.model.PaymentStatus
import com.example.laketownturf.utils.TimeUtils
import com.example.laketownturf.data.repository.AppSettings
import java.time.*
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

data class Achievement(val asset: String, val title: String, val goal: String, val value: Int, val target: Int) {
    val progress get() = (value.toFloat() / target).coerceIn(0f, 1f)
    val unlocked get() = value >= target
}

data class PeriodStats(
    val matches: Int, val minutes: Long, val guests: Int, val spent: Double,
    val day: String, val time: String
) {
    val duration get() = when {
        minutes % 60 == 0L -> "${minutes / 60}h"
        minutes < 60 -> "${minutes}m"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }
}

enum class WeekState { PLAYED, PROTECTED, MISSED, CURRENT }
data class StreakWeek(val start: LocalDate, val state: WeekState)

data class UserStats(
    val lifetime: PeriodStats, val months: Map<YearMonth, PeriodStats>,
    val currentStreak: Int, val badges: List<Achievement>,
    val today: LocalDate, val daily: Map<LocalDate, PeriodStats>,
    val recentWeeks: List<StreakWeek>, val bestStreak: Int
) {
    val totalMatches get() = lifetime.matches
    val unlockedBadges get() = badges.filter { it.unlocked }
}

private data class Session(val booking: Booking, val date: LocalDate, val start: LocalTime, val minutes: Long)
private fun List<Session>.summary(): PeriodStats {
    val day = groupingBy { it.date.dayOfWeek }.eachCount().maxByOrNull { it.value }?.key
    val time = groupingBy { it.start }.eachCount().maxByOrNull { it.value }?.key
    return PeriodStats(size, sumOf { it.minutes }, sumOf { it.booking.guests.size },
        sumOf { if (it.booking.paymentStatus == PaymentStatus.PAID) it.booking.amount else 0.0 },
        day?.getDisplayName(TextStyle.FULL, Locale.ENGLISH) ?: "—",
        time?.let { TimeUtils.formatTime12hr(it.toString()) } ?: "—")
}

fun playingStats(bookings: List<Booking>, now: LocalDateTime = LocalDateTime.now(ZoneId.of("Asia/Kolkata")), settings: AppSettings = AppSettings()): UserStats {
    val sessions = bookings.mapNotNull { b ->
        if (b.status != BookingStatus.CONFIRMED && b.status != BookingStatus.COMPLETED) return@mapNotNull null
        val date = runCatching { LocalDate.parse(b.date) }.getOrNull() ?: return@mapNotNull null
        val start = runCatching { LocalTime.parse(b.startTime) }.getOrNull() ?: return@mapNotNull null
        val end = runCatching { LocalTime.parse(b.endTime) }.getOrNull() ?: return@mapNotNull null
        if (end == start) return@mapNotNull null
        val finish = date.atTime(end).let { if (end < start) it.plusDays(1) else it }
        if (finish > now) return@mapNotNull null
        Session(b, date, start, Duration.between(date.atTime(start), finish).toMinutes())
    }.sortedByDescending { it.date }
    val all = sessions.summary()
    val month = YearMonth.from(now)
    val history = sessions.groupBy { YearMonth.from(it.date) }
    val months = (5L downTo 0L).associate { offset ->
        val key = month.minusMonths(offset)
        key to history[key].orEmpty().summary()
    }
    val monday = TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)
    val weeks = sessions.map { it.date.with(monday) }.toSet()
    val current = now.toLocalDate().with(monday)
    val officeWeeks = bookings.filter { it.status == BookingStatus.CANCELLED && it.cancelledByOffice }
        .mapNotNull { runCatching { LocalDate.parse(it.date).with(monday) }.getOrNull() }.toSet()
    fun playable(day: LocalDate): Boolean {
        val key = day.toString()
        val today = now.toLocalDate()
        val observed = settings.streakDays[key]
        if (day < today && observed != null) return observed
        if (day == today && observed == true) return true
        // An undated pause must not rewrite the entire playing history.
        if (day < current && key !in settings.dateOverrides) {
            if (settings.maintenanceStartDate.isBlank() || settings.maintenanceEndDate.isBlank() ||
                !settings.isMaintenanceActiveForDate(day)) return true
        }
        return !settings.isClosed(day) && !settings.isMaintenanceActiveForDate(day)
    }
    var streak = 0
    var best = 0
    val recent = mutableListOf<StreakWeek>()
    val from = minOf(weeks.minOrNull() ?: current, current.minusWeeks(5))
    var cursor = from
    while (cursor <= current) {
        val state = when {
            cursor in weeks -> WeekState.PLAYED
            cursor in officeWeeks || (0L..6L).none { playable(cursor.plusDays(it)) } -> WeekState.PROTECTED
            cursor == current -> WeekState.CURRENT
            else -> WeekState.MISSED
        }
        if (state == WeekState.PLAYED) streak++
        if (state == WeekState.MISSED) streak = 0
        best = maxOf(best, streak)
        if (cursor >= current.minusWeeks(5)) recent.add(StreakWeek(cursor, state))
        cursor = cursor.plusWeeks(1)
    }
    val approved = bookings.count { it.status == BookingStatus.CONFIRMED || it.status == BookingStatus.COMPLETED }
    val milestones = listOf(5 to "High Five", 10 to "Perfect Ten", 25 to "Quarter Century",
        50 to "Golden Fifty", 100 to "Century Booker", 250 to "Turf Legend")
    val bookingBadges = milestones.map { (count, name) ->
        Achievement("bookings_$count", name, "Confirm $count bookings", approved, count)
    }
    return UserStats(all, months, streak, listOf(
        Achievement("first_booking", "First Booking", "Confirm a booking", approved, 1),
        Achievement("weekend_warrior", "Weekend Warrior", "Play 10 weekend matches", sessions.count { it.date.dayOfWeek.value >= 6 }, 10),
        Achievement("early_bird", "Early Bird", "Play 10 before noon", sessions.count { it.start.hour < 12 }, 10),
        Achievement("night_owl", "Night Owl", "Play 10 from 6 pm", sessions.count { it.start.hour >= 18 }, 10),
        Achievement("team_captain", "Team Captain", "Bring 10 guests", all.guests, 10),
        Achievement("regular_player", "Regular Player", "Play 50 matches", all.matches, 50)
    ) + bookingBadges, now.toLocalDate(), sessions.groupBy { it.date }.mapValues { it.value.summary() }, recent, best)
}
