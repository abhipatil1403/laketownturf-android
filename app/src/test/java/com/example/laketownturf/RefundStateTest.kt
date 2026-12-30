package com.example.laketownturf

import com.example.laketownturf.data.model.Booking
import org.junit.Assert.assertEquals
import org.junit.Test

class RefundStateTest {
    @Test fun refundPrecedence() {
        for (status in listOf("pending_verification", "confirmed", "completed", "cancelled")) {
            val b = Booking(status = status, amount = 204.71)
            for (payment in listOf("refunded", "refund_pending")) {
                val result = b.copy(paymentStatus = payment).resolved()
                assertEquals("cancelled", result.status)
                assertEquals(result, result.resolved())
            }
            assertEquals(status, b.copy(refundStatus="SUCCESS", refundAmount=10.0).resolved().status)
            assertEquals("cancelled", b.copy(refundStatus="SUCCESS", refundAmount=b.amount).resolved().status)
            assertEquals(status, b.copy(paymentStatus="refund_failed").resolved().status)
        }
    }
}
