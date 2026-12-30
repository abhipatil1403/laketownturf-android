package com.example.laketownturf.utils

import android.app.Activity
import com.example.laketownturf.service.CheckoutTaskService
import com.cashfree.pg.api.CFPaymentGatewayService
import com.cashfree.pg.core.api.CFSession
import com.cashfree.pg.core.api.CFSession.Environment
import com.cashfree.pg.core.api.webcheckout.CFWebCheckoutPayment
import com.cashfree.pg.core.api.webcheckout.CFWebCheckoutTheme
import com.cashfree.pg.core.api.exception.CFException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed class PaymentResult {
    data class Success(val orderId: String) : PaymentResult()
    data class Error(val orderId: String?, val description: String?) : PaymentResult()
}

object PaymentManager {
    private val _paymentResult = MutableSharedFlow<PaymentResult>(extraBufferCapacity = 1)
    val paymentResult = _paymentResult.asSharedFlow()

    fun startPayment(activity: Activity, orderId: String, paymentSessionId: String) {
        try {
            val session = CFSession.CFSessionBuilder()
                .setEnvironment(if (com.example.laketownturf.BuildConfig.CASHFREE_PRODUCTION) Environment.PRODUCTION else Environment.SANDBOX)
                .setOrderId(orderId)
                .setPaymentSessionID(paymentSessionId)
                .build()
            val payment = CFWebCheckoutPayment.CFWebCheckoutPaymentBuilder()
                .setSession(session)
                .setCFWebCheckoutUITheme(CFWebCheckoutTheme.CFWebCheckoutThemeBuilder()
                    .setNavigationBarBackgroundColor("#0AB95D")
                    .setNavigationBarTextColor("#FFFFFF")
                    .build())
                .build()
            CheckoutTaskService.watch(activity, orderId)
            CFPaymentGatewayService.getInstance().doPayment(activity, payment)
        } catch (e: Exception) {
            CheckoutTaskService.finish(activity, orderId)
            _paymentResult.tryEmit(PaymentResult.Error(orderId, e.message))
        }
    }

    fun handleSuccess(orderId: String) {
        _paymentResult.tryEmit(PaymentResult.Success(orderId))
    }

    fun handleError(orderId: String?, description: String?) {
        _paymentResult.tryEmit(PaymentResult.Error(orderId, description))
    }
}
