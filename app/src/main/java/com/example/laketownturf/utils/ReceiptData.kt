package com.example.laketownturf.utils

import com.example.laketownturf.data.model.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ReceiptData(val number: String, val issued: String, val name: String, val flat: String,
    val purpose: String, val bookingDate: String, val timing: String, val words: String, val amount: String,
    val verificationToken: String)

private val units = "Zero One Two Three Four Five Six Seven Eight Nine Ten Eleven Twelve Thirteen Fourteen Fifteen Sixteen Seventeen Eighteen Nineteen".split(' ')
private val tens = "Zero Ten Twenty Thirty Forty Fifty Sixty Seventy Eighty Ninety".split(' ')

private fun words(n: Long): String {
    if (n < 20) return units[n.toInt()]
    if (n < 100) return tens[(n / 10).toInt()] + if (n % 10 == 0L) "" else " " + words(n % 10)
    val (scale, label) = when {
        n >= 10000000 -> 10000000L to "Crore"
        n >= 100000 -> 100000L to "Lakh"
        n >= 1000 -> 1000L to "Thousand"
        else -> 100L to "Hundred"
    }
    return words(n / scale) + " " + label + if (n % scale == 0L) "" else " " + words(n % scale)
}

fun Booking.canIssueReceipt() = status in setOf(BookingStatus.CONFIRMED, BookingStatus.COMPLETED) &&
    paymentStatus == PaymentStatus.PAID && amount.isFinite() && amount > 0 &&
    (!cashfreePaymentId.isNullOrBlank() || !razorpayPaymentId.isNullOrBlank()) && timestamp > 0 && bookingId.isNotBlank()

fun receiptData(booking: Booking, user: User): ReceiptData {
    require(booking.canIssueReceipt() && booking.uid.isNotBlank() && booking.uid == user.uid && user.name.isNotBlank())
    val total = BigDecimal.valueOf(booking.amount).setScale(2, RoundingMode.UNNECESSARY)
    val paise = total.movePointRight(2).longValueExact()
    val rupees = paise / 100
    val fraction = paise % 100
    val amountWords = words(rupees) + (if (rupees == 1L) " Rupee" else " Rupees") +
        (if (fraction == 0L) "" else " and " + words(fraction) + if (fraction == 1L) " Paisa" else " Paise") + " Only"
    val formatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
    val issued = Instant.ofEpochMilli(booking.timestamp).atZone(ZoneId.of("Asia/Kolkata")).format(formatter)
    val date = LocalDate.parse(booking.date).format(formatter)
    val times = listOf(booking.startTime, booking.endTime).joinToString(" – ") {
        TimeUtils.formatTime12hr(LocalTime.parse(it).toString().take(5))
    }
    val amount = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(total)
    return ReceiptData(booking.cashfreePaymentId ?: booking.razorpayPaymentId!!, issued, user.name.trim(), user.flatNo.ifBlank { "N/A" },
        "Turf booking", date, times, amountWords, amount, requireNotNull(booking.receiptVerificationToken))
}
