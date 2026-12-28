package com.example.laketownturf

import com.example.laketownturf.data.model.*
import com.example.laketownturf.ui.profile.playingStats
import com.example.laketownturf.utils.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class ActivityReceiptTest {
    private val now = LocalDateTime.parse("2026-01-10T19:00")
    private val player = User(uid = "user", name = "Test Player", flatNo = "B-201")
    private val paid = Booking(bookingId = "slot", uid = player.uid, date = "2026-01-10",
        startTime = "07:00", endTime = "08:30", amount = 325.50, status = BookingStatus.CONFIRMED,
        paymentStatus = PaymentStatus.PAID, razorpayPaymentId = "pay_test", timestamp = 1767225600000,
        receiptVerificationToken = "test-receipt-token")

    @Test fun receiptUsesBookerAndPaymentReference() {
        val data = receiptData(paid.copy(players = listOf(Player("Other"))), player)
        assertEquals("Test Player", data.name)
        assertEquals("B-201", data.flat)
        assertEquals("pay_test", data.number)
        assertEquals("01 Jan 2026", data.issued)
        assertEquals("Turf booking", data.purpose)
        assertEquals("10 Jan 2026", data.bookingDate)
        assertEquals("7:00 AM – 8:30 AM", data.timing)
        assertEquals("325.50", data.amount)
        assertEquals("Three Hundred Twenty Five Rupees and Fifty Paise Only", data.words)
        assertEquals("One Lakh One Thousand One Rupees Only", receiptData(paid.copy(amount = 101001.0), player).words)
    }

    @Test fun rejectsUnpaidOrMismatchedReceipts() {
        assertTrue(paid.copy(status = BookingStatus.COMPLETED).canIssueReceipt())
        assertTrue(runCatching { receiptData(paid, player.copy(uid = "other")) }.isFailure)
        for (invalid in listOf(paid.copy(status = BookingStatus.PENDING_VERIFICATION),
            paid.copy(status = BookingStatus.CANCELLED), paid.copy(paymentStatus = "refunded"),
            paid.copy(paymentStatus = PaymentStatus.PENDING), paid.copy(razorpayPaymentId = null),
            paid.copy(amount = 0.0))) assertFalse(invalid.canIssueReceipt())
    }

    @Test fun excludesFutureCancelledAndMalformedSlots() {
        val stats = playingStats(listOf(paid, paid.copy(date = "bad"), paid.copy(startTime = "bad"),
            paid.copy(status = BookingStatus.CANCELLED), paid.copy(date = "2026-01-11"),
            paid.copy(startTime = "18:00", endTime = "19:30")), now)
        assertEquals(1, stats.totalMatches)
        assertEquals("1h 30m", stats.lifetime.duration)
        assertEquals(6, stats.months.size)
        assertEquals(1, stats.months.values.last().matches)
        assertEquals(1, stats.currentStreak)
    }

    @Test fun measuresStreakAndOvernightSlotsAcrossYearBoundary() {
        val stats = playingStats(listOf(paid, paid.copy(date = "2025-12-31", startTime = "23:30",
            endTime = "00:30"), paid.copy(date = "2025-12-25")), now)
        assertEquals(3, stats.currentStreak)
        assertEquals(240L, stats.lifetime.minutes)
        assertEquals(2, stats.months.values.toList()[4].matches)
    }

    @Test fun heatmapGroupsByStartDayAndOmitsUnfinishedSlots() {
        val stats = playingStats(listOf(paid, paid.copy(startTime = "10:00", endTime = "11:00"),
            paid.copy(status = BookingStatus.CANCELLED), paid.copy(date = "2026-01-11"),
            paid.copy(date = "2026-01-09", startTime = "23:30", endTime = "00:30")), now)
        assertEquals(2, stats.daily.size)
        assertEquals(2, stats.daily.getValue(stats.today).matches)
        assertEquals(150L, stats.daily.getValue(stats.today).minutes)
        assertEquals(60L, stats.daily.getValue(stats.today.minusDays(1)).minutes)
        assertEquals(1f, stats.badges.first().progress, 0f)
        assertEquals(0.8f, stats.badges.single { it.asset == "bookings_5" }.progress, 0f)
    }

    @Test fun badgeThresholdsAndEmptyHistory() {
        val stats = playingStats(List(10) { paid.copy(guests = listOf(Guest("Guest"))) }, now)
        assertEquals(setOf("first_booking", "weekend_warrior", "early_bird", "team_captain", "bookings_5", "bookings_10"),
            stats.unlockedBadges.map { it.asset }.toSet())
        assertEquals(0, playingStats(emptyList(), now).unlockedBadges.size)
        assertEquals(12, playingStats(emptyList(), now).badges.size)
    }

    @Test fun bookingMilestonesCountApprovedReservationsIncludingUpcomingSlots() {
        val excluded = listOf(paid.copy(status = BookingStatus.CANCELLED),
            paid.copy(status = BookingStatus.PENDING_VERIFICATION))
        for (target in listOf(5, 10, 25, 50, 100, 250)) {
            val before = List(target - 1) { paid.copy(bookingId = "upcoming$it", date = "2026-02-01") } + excluded
            val key = "bookings_$target"
            assertFalse(playingStats(before, now).badges.single { it.asset == key }.unlocked)
            val after = playingStats(before + paid.copy(status = BookingStatus.COMPLETED), now)
            assertTrue(after.badges.single { it.asset == key }.unlocked)
            assertEquals(1, after.totalMatches)
        }
    }

    @Test fun dayRollsAtMidnightAndKeepsChosenFutureDate() {
        val today = now.toLocalDate()
        val tomorrow = today.plusDays(1)
        assertEquals(tomorrow, TurfClock.selection(today, today, tomorrow))
        assertEquals(today.plusDays(4), TurfClock.selection(today.plusDays(4), today, tomorrow))
        assertEquals(today.plusDays(9), TurfClock.selection(tomorrow, today, today.plusDays(9)))
        val slot = Slot(date = paid.date, startTime = "07:00")
        val start = today.atTime(7, 0)
        assertFalse(slot.isPast(start.minusSeconds(1)))
        assertTrue(slot.isPast(start))
    }

    @Test fun timeAloneUpdatesMatchStateAndProfileAcrossMonthBoundary() {
        val cross = paid.copy(date = "2026-01-31", startTime = "23:30", endTime = "00:30")
        val midnight = LocalDateTime.parse("2026-02-01T00:00")
        assertEquals("CONFIRMED", cross.liveStatus(midnight.minusMinutes(31)))
        assertEquals("IN PLAY", cross.liveStatus(midnight))
        assertEquals("ENDED", cross.liveStatus(midnight.plusMinutes(30)))
        assertEquals(0, playingStats(listOf(cross), midnight).totalMatches)
        val after = playingStats(listOf(cross), midnight.plusMinutes(30))
        assertEquals(midnight.toLocalDate(), after.today)
        assertEquals(1, after.daily.getValue(midnight.toLocalDate().minusDays(1)).matches)
        assertEquals(0, after.months.values.last().matches)
    }

    @Test fun cancellationUsesVenueTimeAndNeverExtendsPastKickoff() {
        val start = now.toLocalDate().atTime(7, 0)
        fun booked(minutes: Long) = paid.copy(timestamp =
            start.minusMinutes(minutes).atZone(TurfClock.zone).toInstant().toEpochMilli())
        assertEquals(start.minusHours(4), booked(600).cancellationDeadline())
        assertEquals(start.minusMinutes(15), booked(30).cancellationDeadline())
        assertEquals(start, booked(5).cancellationDeadline())
        assertNull(paid.copy(status = BookingStatus.CANCELLED).cancellationDeadline())
    }
}
