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

object PdfReceiptGenerator {
    suspend fun generateAndGetUri(context: Context, booking: Booking): Uri = withContext(Dispatchers.IO) {
        val auth = FirebaseAuth.getInstance()
        val uid = requireNotNull(auth.currentUser?.uid)
        require(uid == booking.uid && booking.canIssueReceipt())
        val db = FirebaseFirestore.getInstance()
        // The template already carries a PAID seal. Never infer paid status from model defaults.
        val profile = db.collection("users").document(uid).get(Source.SERVER).await()
        val user = requireNotNull(profile.toObject(User::class.java)).copy(uid = profile.id)
        val snap = db.collection("bookings").document(booking.bookingId).get(Source.SERVER).await()
        require(!snap.metadata.hasPendingWrites() && snap.getString("paymentStatus") == PaymentStatus.PAID)
        require(snap.getLong("timestamp") != null && auth.currentUser?.uid == uid)
        val current = requireNotNull(snap.toObject(Booking::class.java))
        require(current.bookingId == snap.id && current.razorpayPaymentId == booking.razorpayPaymentId)
        val data = receiptData(current, user)
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File.createTempFile("Turf_", ".pdf", dir)
        try {
            val pdf = PdfDocument()
            try {
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(728, 540, 1).create())
                try {
                    draw(context, page.canvas, data)
                } finally {
                    pdf.finishPage(page)
                }
                file.outputStream().use { pdf.writeTo(it) }
            } finally {
                pdf.close()
            }
            FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    private fun draw(context: Context, canvas: Canvas, data: ReceiptData) {
        val template = context.assets.open("receipt.webp").use { requireNotNull(BitmapFactory.decodeStream(it)) }
        // Coordinates are in the supplied 1456 x 1080 template's native space.
        canvas.scale(.5f, .5f)
        canvas.drawBitmap(template, null, Rect(0, 0, 1456, 1080), Paint(Paint.FILTER_BITMAP_FLAG))
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            color = Color.rgb(27, 43, 67)
        }
        fun field(text: String, x: Int, baseline: Int, right: Int, size: Int = 34) {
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
        field(data.purpose, 611, 606, 1378)
        pen.textSize = 33f
        val count = pen.breakText(data.words, true, 945f, null)
        val split = if (count == data.words.length) count else data.words.lastIndexOf(' ', count).coerceAtLeast(0)
        field(data.words.take(split), 424, 707, 1380, 33)
        if (split < data.words.length) field(data.words.drop(split), 78, 806, 968, 33)
        pen.typeface = Typeface.DEFAULT_BOLD
        field(data.amount, 209, 953, 580, 62)
    }
}
