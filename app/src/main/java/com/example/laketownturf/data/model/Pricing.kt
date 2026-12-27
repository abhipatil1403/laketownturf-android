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
        val gateway = BigDecimal.valueOf(gatewayPercent).movePointLeft(2)
        val netFraction = BigDecimal.ONE - gateway.multiply(BigDecimal.ONE + BigDecimal.valueOf(gstPercent).movePointLeft(2))
        val total = subtotal.divide(netFraction, 2, RoundingMode.HALF_UP)
        val fee = total.multiply(gateway).setScale(2, RoundingMode.HALF_UP)
        return Quote(passes.toDouble(), fee.toDouble(), (total - subtotal - fee).toDouble(), total.toDouble())
    }
}

data class Quote(val passes: Double, val fee: Double, val tax: Double, val total: Double)
