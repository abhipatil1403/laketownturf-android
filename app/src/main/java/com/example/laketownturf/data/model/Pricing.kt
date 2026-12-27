package com.example.laketownturf.data.model

import java.math.BigDecimal
import java.math.RoundingMode

fun Double.money() = "₹" + BigDecimal.valueOf(this).setScale(2, RoundingMode.HALF_UP).toPlainString()
fun Double.percent() = BigDecimal.valueOf(this).stripTrailingZeros().toPlainString() + "%"

data class Pricing(
    val gatewayPercent: Double = 1.95,
    val gstPercent: Double = 18.0,
    val guestPass: Double = 100.0
) {
    fun quote(price: Double, guests: Int): Quote {
        val base = BigDecimal.valueOf(price).setScale(2, RoundingMode.HALF_UP)
        val passes = BigDecimal.valueOf(guestPass).multiply(guests.toBigDecimal())
        val subtotal = base + passes
        val fee = subtotal.multiply(BigDecimal.valueOf(gatewayPercent)).movePointLeft(2)
        val tax = fee.multiply(BigDecimal.valueOf(gstPercent)).movePointLeft(2)
        val charge = (fee + tax).setScale(2, RoundingMode.HALF_UP)
        val displayedFee = fee.setScale(2, RoundingMode.HALF_UP)
        return Quote(passes.toDouble(), displayedFee.toDouble(), (charge - displayedFee).toDouble(), (subtotal + charge).toDouble())
    }
}

data class Quote(val passes: Double, val fee: Double, val tax: Double, val total: Double)
