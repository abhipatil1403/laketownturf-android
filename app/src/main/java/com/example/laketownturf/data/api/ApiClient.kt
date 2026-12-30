package com.example.laketownturf.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object ApiClient {
    private const val BASE_URL = "https://lake-town-turf-admin.netlify.app/.netlify/functions"

    suspend fun memberRequest(action: String, preferences: JSONObject? = null, expectedUid: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val auth = FirebaseAuth.getInstance()
        val user = auth.currentUser ?: error("Sign in required")
        check(expectedUid == null || user.uid == expectedUid)
        val token = user.getIdToken(false).await().token ?: error("Sign in required")
        val connection = URL("$BASE_URL/member-updates").openConnection() as HttpURLConnection
        try {
            connection.apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
                connectTimeout = 10000
                readTimeout = 15000
                doOutput = true
            }
            connection.outputStream.bufferedWriter().use {
                it.write(JSONObject().put("action", action).put("preferences", preferences).toString())
            }
            when (connection.responseCode) {
                401 -> error("Please sign in again.")
                403 -> error("Access denied. Check your account with the office.")
                409 -> error("Please resolve active bookings, payments or refunds first.")
                429 -> error("Please wait a minute and try again.")
            }
            val response = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            check(auth.currentUser?.uid == user.uid)
            response
        } finally { connection.disconnect() }
    }

    // Only the server can confirm the old checkout is no longer payable.
    suspend fun abandonCheckout(orderId: String, uid: String) = withContext(Dispatchers.IO) {
        val user = FirebaseAuth.getInstance().currentUser ?: return@withContext
        if (user.uid != uid) return@withContext
        val token = user.getIdToken(false).await().token ?: return@withContext
        val connection = URL("$BASE_URL/abandon-checkout").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.connectTimeout = 5000
            connection.readTimeout = 10000
            connection.doOutput = true
            connection.outputStream.bufferedWriter().use {
                it.write(JSONObject().put("order_id", orderId).toString())
            }
            check(connection.responseCode == 200)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun createCashfreeOrder(slotId: String, endTime: String, amount: Double, players: List<com.example.laketownturf.data.model.Player>, guests: List<com.example.laketownturf.data.model.Guest>): CashfreeOrder = withContext(Dispatchers.IO) {
        try {
            val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token ?: error("Sign in again to continue.")
            val connection = (URL("$BASE_URL/create-cashfree-order").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
                connectTimeout = 15000
                readTimeout = 20000
                doOutput = true
            }
            val payload = JSONObject().apply {
                put("slotId", slotId)
                put("endTime", endTime)
                put("amount", amount)
                put("players", org.json.JSONArray().also { array -> players.forEach { array.put(JSONObject().put("name", it.name).put("blockNo", it.blockNo).put("flatNo", it.flatNo)) } })
                put("guests", org.json.JSONArray().also { array -> guests.forEach { array.put(JSONObject().put("name", it.name).put("fee", it.fee)) } })
            }
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                val message = runCatching {
                    connection.errorStream?.bufferedReader()?.use { JSONObject(it.readText()).optString("error") }
                }.getOrNull()
                error(when {
                    status == 429 -> "Too many checkout attempts. Wait a minute before trying again."
                    status == 401 -> "Please sign in again."
                    status == 403 -> "An active player account is required."
                    status in listOf(400,404,409,422) && !message.isNullOrBlank() -> message.take(180)
                    else -> "Checkout service unavailable (HTTP $status). Try again shortly."
                })
            }
            val response = connection.inputStream.bufferedReader().use { it.readText() }
            JSONObject(response).let { CashfreeOrder(it.getString("order_id"), it.getString("payment_session_id")) }
        } catch (_: java.net.SocketTimeoutException) {
            error("Checkout timed out. Check Bookings before retrying.")
        } catch (_: java.io.IOException) {
            error("Could not reach checkout. Check your internet connection.")
        } catch (_: org.json.JSONException) {
            error("The payment service returned an incomplete response.")
        }
    }

    suspend fun verifyCashfreePayment(orderId: String): CashfreeVerification? = withContext(Dispatchers.IO) {
        try {
            val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token ?: return@withContext null
            val connection = (URL("$BASE_URL/verify-cashfree-payment").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
                connectTimeout = 15000
                readTimeout = 20000
                doOutput = true
            }
            connection.outputStream.use { it.write(JSONObject().put("order_id", orderId).toString().toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val response = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            CashfreeVerification(response.getString("payment_id"), response.getString("receipt_token"))
        } catch (_: Exception) { null }
    }

    suspend fun getReceiptToken(bookingId: String): String? = withContext(Dispatchers.IO) {
        try {
            val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token ?: return@withContext null
            val connection = (URL("$BASE_URL/get-receipt-token").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
                connectTimeout = 15000
                readTimeout = 20000
                doOutput = true
            }
            connection.outputStream.use { it.write(JSONObject().put("booking_id", bookingId).toString().toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getString("receipt_token")
        } catch (_: Exception) { null }
    }

    suspend fun refundCashfreePayment(orderId: String): String = withContext(Dispatchers.IO) {
        val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
            ?: error("Sign in again to request a refund.")
        val connection = URL("$BASE_URL/refund-cashfree-payment").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.doOutput = true
            connection.outputStream.use { it.write(JSONObject().put("order_id", orderId).toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                val reason = connection.errorStream?.bufferedReader()?.use { it.readText() }
                    ?.let { runCatching { JSONObject(it).optString("reason") }.getOrNull() }
                error(when (reason) {
                    "gateway_ip" -> "Cashfree blocked the refund server. Please contact the office."
                    "gateway_auth" -> "Cashfree credentials need an office check."
                    "environment" -> "Payment environment changed. Contact the office."
                    "rejected" -> "Cashfree declined the refund. Contact the office."
                    "review" -> "Refund needs review. Please contact the office."
                    "deadline" -> "The cancellation window has closed."
                    else -> when (code) {
                        401 -> "Sign in again before cancelling."
                        403 -> "Only the booking owner can cancel."
                        404 -> "Payment record missing. Contact the office."
                        else -> "Refund unconfirmed (HTTP $code). Check Bookings before retrying."
                    }
                })
            }
            val response = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            when (response.optString("refund_status")) {
                "SUCCESS" -> "refunded"
                "PENDING", "PENDING_APPROVAL", "ONHOLD", "ACTIVE" -> "refund_pending"
                else -> error("Cashfree did not confirm the refund. Contact the office.")
            }
        } catch (_: java.io.IOException) {
            error("Refund response interrupted. Check Bookings before retrying.")
        } finally {
            connection.disconnect()
        }
    }

    suspend fun createRazorpayOrder(amount: Int): String? = withContext(Dispatchers.IO) {
        try {
            val url = URL("$BASE_URL/create-razorpay-order")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true

            val jsonParam = JSONObject()
            jsonParam.put("amount", amount)

            OutputStreamWriter(connection.outputStream).use { writer ->
                writer.write(jsonParam.toString())
                writer.flush()
            }

            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                val jsonObject = JSONObject(response)
                return@withContext jsonObject.getString("id")
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext null
    }

    suspend fun verifyRazorpayPayment(orderId: String, paymentId: String, signature: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val url = URL("$BASE_URL/verify-razorpay-payment")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true

            val jsonParam = JSONObject()
            jsonParam.put("razorpay_order_id", orderId)
            jsonParam.put("razorpay_payment_id", paymentId)
            jsonParam.put("razorpay_signature", signature)

            OutputStreamWriter(connection.outputStream).use { writer ->
                writer.write(jsonParam.toString())
                writer.flush()
            }

            return@withContext connection.responseCode == HttpURLConnection.HTTP_OK
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext false
    }

    suspend fun refundRazorpayPayment(paymentId: String, amount: Double): Boolean = withContext(Dispatchers.IO) {
        try {
            val url = URL("$BASE_URL/refund-razorpay-payment")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true

            val jsonParam = JSONObject()
            jsonParam.put("paymentId", paymentId)
            jsonParam.put("amount", amount)

            OutputStreamWriter(connection.outputStream).use { writer ->
                writer.write(jsonParam.toString())
                writer.flush()
            }

            return@withContext connection.responseCode == HttpURLConnection.HTTP_OK
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext false
    }

    suspend fun notifyWaitlist(slotId: String, date: String, startTime: String, endTime: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val bearer = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token ?: return@withContext false
            val url = URL("$BASE_URL/notify-waitlist")
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 10000
            connection.readTimeout = 15000
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $bearer")
            connection.doOutput = true

            val jsonParam = JSONObject()
            jsonParam.put("slotId", slotId)
            jsonParam.put("date", date)
            jsonParam.put("startTime", startTime)
            jsonParam.put("endTime", endTime)

            OutputStreamWriter(connection.outputStream).use { writer ->
                writer.write(jsonParam.toString())
                writer.flush()
            }

            return@withContext connection.responseCode == HttpURLConnection.HTTP_OK
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext false
    }
    suspend fun sendPushNotification(token: String, title: String, body: String, link: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val bearer = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token ?: return@withContext false
            val url = URL("$BASE_URL/notify")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $bearer")
            connection.doOutput = true

            val jsonParam = JSONObject()
            jsonParam.put("token", token)
            jsonParam.put("title", title)
            jsonParam.put("body", body)
            jsonParam.put("data", JSONObject().put("link", link))

            OutputStreamWriter(connection.outputStream).use { writer ->
                writer.write(jsonParam.toString())
                writer.flush()
            }

            return@withContext connection.responseCode == HttpURLConnection.HTTP_OK
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext false
    }
}

data class CashfreeOrder(val orderId: String, val paymentSessionId: String)
data class CashfreeVerification(val paymentId: String, val receiptToken: String)
