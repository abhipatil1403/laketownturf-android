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

    suspend fun refundCashfreePayment(orderId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token ?: return@withContext false
            val connection = (URL("$BASE_URL/refund-cashfree-payment").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
                connectTimeout = 15000
                readTimeout = 20000
                doOutput = true
            }
            connection.outputStream.use { it.write(JSONObject().put("order_id", orderId).toString().toByteArray(Charsets.UTF_8)) }
            connection.responseCode == HttpURLConnection.HTTP_OK
        } catch (_: Exception) { false }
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
            val url = URL("$BASE_URL/notify-waitlist")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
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
            val url = URL("$BASE_URL/notify")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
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
