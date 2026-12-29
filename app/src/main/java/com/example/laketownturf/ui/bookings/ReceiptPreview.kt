package com.example.laketownturf.ui.bookings

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.example.laketownturf.utils.TimeUtils
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.laketownturf.data.model.Booking
import com.example.laketownturf.utils.PdfReceiptGenerator
import com.example.laketownturf.utils.ReceiptFormat
import kotlinx.coroutines.*

@Composable
internal fun ReceiptPreview(booking: Booking, dismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var sharing by remember { mutableStateOf(false) }
    var destination by rememberSaveable { mutableStateOf<Uri?>(null) }
    var selected by rememberSaveable { mutableStateOf(ReceiptFormat.PNG) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == android.app.Activity.RESULT_OK) destination = it.data?.data
    }
    fun notifyUser(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    LaunchedEffect(booking, retry) {
        failed = false
        image = null
        try {
            image = PdfReceiptGenerator.preview(context, booking)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }

    LaunchedEffect(destination, image) {
        val uri = destination ?: return@LaunchedEffect
        val bitmap = image ?: return@LaunchedEffect
        try {
            withContext(Dispatchers.IO) {
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                    PdfReceiptGenerator.write(bitmap, selected, it)
                }
            }
            notifyUser("Receipt saved")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            notifyUser("Couldn’t save receipt. Try another folder.")
        } finally {
            destination = null
        }
    }

    Dialog(onDismissRequest = dismiss, properties = androidx.compose.ui.window.DialogProperties(
        usePlatformDefaultWidth = false
    )) {
        val cs = MaterialTheme.colorScheme
        val bitmap = image
        Surface(
            modifier = Modifier.safeDrawingPadding().padding(12.dp).widthIn(max = 680.dp).fillMaxWidth(),
            color = cs.surface, shape = RoundedCornerShape(24.dp)
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Booking receipt", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        val day = remember(booking.date) {
                            runCatching { java.time.LocalDate.parse(booking.date).format(
                                java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy")) }.getOrDefault(booking.date)
                        }
                        Text("$day  ·  ${TimeUtils.formatTime12hr(booking.startTime)}",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    IconButton(onClick = dismiss) { Icon(Icons.Rounded.Close, "Close receipt") }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = cs.outlineVariant)
                if (bitmap == null) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        if (failed) {
                            Icon(Icons.Rounded.ErrorOutline, null, tint = cs.error, modifier = Modifier.size(32.dp))
                            Text("Receipt unavailable", style = MaterialTheme.typography.titleMedium)
                            Text("We couldn’t verify this receipt. Check your connection and try again.",
                                textAlign = TextAlign.Center, color = cs.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = { retry++ }) { Text("Try again") }
                        } else {
                            Text("Verifying your booking…", style = MaterialTheme.typography.bodyMedium)
                            LinearProgressIndicator(Modifier.fillMaxWidth(.72f), color = cs.primary, trackColor = cs.primary.copy(alpha = .12f))
                        }
                    }
                } else {
                    Image(bitmap.asImageBitmap(), "Paid receipt for ${booking.date}, ₹${booking.amount}",
                        Modifier.fillMaxWidth().aspectRatio(1456f / 1080f))
                    HorizontalDivider(color = cs.outlineVariant)
                    Spacer(Modifier.height(12.dp))
                    val ready = !sharing && destination == null
                    if (!ready) LinearProgressIndicator(Modifier.fillMaxWidth(), color = cs.primary, trackColor = cs.primary.copy(alpha = .12f))
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ReceiptAction(Modifier.weight(1f), ready, false) { format ->
                            selected = format
                            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = format.mime
                                putExtra(Intent.EXTRA_TITLE, "LakeTown-${booking.date}-${booking.startTime.replace(":", "")}${format.suffix}")
                            }
                            try {
                                picker.launch(intent)
                            } catch (e: android.content.ActivityNotFoundException) {
                                notifyUser("No file picker available")
                            }
                        }
                        ReceiptAction(Modifier.weight(1f), ready, true) { format ->
                            sharing = true
                            scope.launch {
                                try {
                                    val uri = withContext(Dispatchers.IO) {
                                        PdfReceiptGenerator.shareUri(context, bitmap, format)
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = format.mime
                                        clipData = ClipData.newRawUri("Receipt", uri)
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share receipt"))
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    notifyUser("Couldn’t share receipt. Please try again.")
                                } finally {
                                    sharing = false
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptAction(modifier: Modifier, enabled: Boolean, share: Boolean, choose: (ReceiptFormat) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Button(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(8.dp),
            colors = if (share) ButtonDefaults.filledTonalButtonColors()
                     else ButtonDefaults.buttonColors()) {
            Icon(if (share) Icons.Rounded.Share else Icons.Rounded.Download, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (share) "Share" else "Download")
        }
        DropdownMenu(expanded = open && enabled, onDismissRequest = { open = false }) {
            ReceiptFormat.entries.forEach { format ->
                DropdownMenuItem(text = { Text(format.label) },
                    leadingIcon = { Icon(if (format == ReceiptFormat.PNG) Icons.Rounded.Image else Icons.Rounded.PictureAsPdf, null) },
                    onClick = {
                        open = false
                        choose(format)
                    })
            }
        }
    }
}
