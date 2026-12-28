package com.example.laketownturf.utils

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.laketownturf.data.model.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.example.laketownturf.data.api.ApiClient

enum class ReceiptFormat(val label: String, val mime: String, val suffix: String) {
    PNG("Image (PNG)", "image/png", ".png"),
    PDF("PDF document", "application/pdf", ".pdf")
}

object PdfReceiptGenerator {
    // Only cache the blank artwork. Every filled receipt still needs a fresh payment check.
    @Volatile private var blank: Bitmap? = null
    private fun template(context: Context): Bitmap = blank ?: synchronized(this) {
        blank ?: context.assets.open("receipt.webp").use {
            requireNotNull(BitmapFactory.decodeStream(it))
        }.also { blank = it }
    }
    suspend fun warmTemplate(context: Context) = withContext(Dispatchers.IO) {
        try { template(context) } catch (_: java.io.IOException) { /* retry on demand */ }
        Unit
    }

    suspend fun preview(context: Context, booking: Booking): Bitmap = withContext(Dispatchers.IO) {
        val auth = FirebaseAuth.getInstance()
        val uid = requireNotNull(auth.currentUser?.uid)
        require(uid == booking.uid && booking.canIssueReceipt())
        val db = FirebaseFirestore.getInstance()
        // The template already carries a PAID seal. Never infer paid status from model defaults.
        val code = async { ApiClient.getReceiptToken(booking.bookingId) }
        val profileTask = db.collection("users").document(uid).get(Source.SERVER)
        val snap = db.collection("bookings").document(booking.bookingId).get(Source.SERVER).await()
        val profile = profileTask.await()
        val user = requireNotNull(profile.toObject(User::class.java)).copy(uid = profile.id)
        require(!snap.metadata.hasPendingWrites() && snap.getString("paymentStatus") == PaymentStatus.PAID)
        require(snap.getLong("timestamp") != null && auth.currentUser?.uid == uid)
        val current = requireNotNull(snap.toObject(Booking::class.java))
        require(current.bookingId == snap.id &&
            (current.cashfreePaymentId ?: current.razorpayPaymentId) == (booking.cashfreePaymentId ?: booking.razorpayPaymentId))
        val receiptToken = requireNotNull(code.await()) { "Verified receipt code is unavailable" }
        require(auth.currentUser?.uid == uid)
        val data = receiptData(current.copy(receiptVerificationToken = receiptToken), user)
        Bitmap.createBitmap(1456, 1080, Bitmap.Config.ARGB_8888).also {
            draw(context, Canvas(it), data)
        }
    }

    fun shareUri(context: Context, image: Bitmap, format: ReceiptFormat): Uri {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 86_400_000L
        dir.listFiles()?.filter { it.isFile && it.lastModified() < cutoff }?.forEach { it.delete() }
        val file = File.createTempFile("Turf_", format.suffix, dir)
        try {
            file.outputStream().use { write(image, format, it) }
            return FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    fun write(image: Bitmap, format: ReceiptFormat, output: java.io.OutputStream) {
        if (format == ReceiptFormat.PNG) {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, output))
            return
        }
        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(728, 540, 1).create())
            try {
                page.canvas.drawBitmap(image, null, Rect(0, 0, 728, 540), Paint(Paint.FILTER_BITMAP_FLAG))
            } finally {
                pdf.finishPage(page)
            }
            pdf.writeTo(output)
        } finally {
            pdf.close()
        }
    }

    private fun draw(context: Context, canvas: Canvas, data: ReceiptData) {
        val template = template(context)
        canvas.drawBitmap(template, null, Rect(0, 0, 1456, 1080), Paint(Paint.FILTER_BITMAP_FLAG))
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            color = Color.rgb(27, 43, 67)
        }
        fun field(text: String, x: Int, baseline: Int, right: Int, size: Int = 36) {
            val clean = text.replace(Regex("\\s+"), " ").trim()
            pen.textSize = size.toFloat()
            val width = pen.measureText(clean)
            if (width > right - x) pen.textSize *= (right - x) / width
            canvas.drawText(clean, x.toFloat(), baseline.toFloat(), pen)
        }
        field(data.number, 350, 346, 945, 38)
        field(data.issued, 1115, 346, 1390, 38)
        field(data.bookingDate, 362, 428, 698, 38)
        field(data.timing, 1044, 428, 1384, 36)
        field(data.name, 209, 526, 1384, 40)
        field(data.flat, 236, 633, 490, 38)
        field(data.purpose, 617, 633, 1384, 38)
        field(data.words, 421, 750, 1384, 36)
        pen.typeface = Typeface.DEFAULT_BOLD
        field(data.amount, 209, 953, 580, 62)
        val verifyUrl = "https://lake-town-turf-admin.netlify.app/.netlify/functions/verify-receipt?token=${Uri.encode(data.verificationToken)}"
        val matrix = QRCodeWriter().encode(verifyUrl, BarcodeFormat.QR_CODE, 480, 480,
            mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M))
        val qr = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            qr.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
        }
        canvas.drawBitmap(qr, null, Rect(1194, 805, 1384, 997), Paint(Paint.FILTER_BITMAP_FLAG))
        qr.recycle()
    }
}
