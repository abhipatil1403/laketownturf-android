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
import androidx.compose.ui.graphics.Color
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
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().safeDrawingPadding()
            .verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            val bitmap = image
            Box(Modifier.fillMaxWidth().aspectRatio(1456f / 1080f),
                contentAlignment = Alignment.Center) {
                if (bitmap != null) {
                    Image(bitmap.asImageBitmap(), "Paid receipt for ${booking.date}, ₹${booking.amount}",
                        Modifier.fillMaxSize())
                } else if (failed) {
                    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Couldn’t verify payment. Check your connection and try again.", color = Color.White)
                        TextButton(onClick = { retry++ }) { Text("Retry") }
                    }
                } else CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            }
            Spacer(Modifier.height(16.dp))
            val ready = image != null && !sharing && destination == null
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
                    val bitmap = image ?: return@ReceiptAction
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

@Composable
private fun ReceiptAction(modifier: Modifier, enabled: Boolean, share: Boolean, choose: (ReceiptFormat) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Button(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(8.dp),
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
