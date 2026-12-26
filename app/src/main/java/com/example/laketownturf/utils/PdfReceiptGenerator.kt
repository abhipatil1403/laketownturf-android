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
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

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
        val profileTask = db.collection("users").document(uid).get(Source.SERVER)
        val snap = db.collection("bookings").document(booking.bookingId).get(Source.SERVER).await()
        val profile = profileTask.await()
        val user = requireNotNull(profile.toObject(User::class.java)).copy(uid = profile.id)
        require(!snap.metadata.hasPendingWrites() && snap.getString("paymentStatus") == PaymentStatus.PAID)
        require(snap.getLong("timestamp") != null && auth.currentUser?.uid == uid)
        val current = requireNotNull(snap.toObject(Booking::class.java))
        require(current.bookingId == snap.id && current.razorpayPaymentId == booking.razorpayPaymentId)
        val data = receiptData(current, user)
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
        field(data.number, 351, 340, 933)
        field(data.issued, 1110, 340, 1392)
        field(data.name, 210, 498, 1375, 38)
        field(data.flat, 236, 606, 486)
        field(data.purpose, 611, 606, 910)
        // The original template has one long "For" line. Give time its own labelled field.
        pen.color = Color.WHITE
        canvas.drawRect(923f, 563f, 1058f, 634f, pen)
        pen.color = Color.rgb(0, 105, 134)
        field("Timing", 932, 619, 1050, 36)
        pen.color = Color.rgb(27, 43, 67)
        field(data.timing, 1064, 606, 1380, 34)
        pen.textSize = 33f
        val count = pen.breakText(data.words, true, 945f, null)
        val split = if (count == data.words.length) count else data.words.lastIndexOf(' ', count).coerceAtLeast(0)
        field(data.words.take(split), 424, 707, 1380, 33)
        if (split < data.words.length) field(data.words.drop(split), 78, 806, 968, 33)
        pen.typeface = Typeface.DEFAULT_BOLD
        field(data.amount, 209, 953, 580, 62)
    }
}
