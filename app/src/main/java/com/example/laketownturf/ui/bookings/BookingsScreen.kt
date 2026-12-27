package com.example.laketownturf.ui.bookings

import com.example.laketownturf.utils.TurfClock
import com.example.laketownturf.utils.cancellationDeadline
import com.example.laketownturf.utils.liveStatus
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.example.laketownturf.utils.canIssueReceipt
import com.example.laketownturf.data.model.money
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.laketownturf.data.model.Booking
import com.example.laketownturf.data.model.BookingStatus
import com.example.laketownturf.ui.components.LTTButton
import com.example.laketownturf.utils.TimeUtils
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun BookingsScreen(
    viewModel: BookingsViewModel = viewModel(),
    deepLinkBookingId: String? = null,
    onNavigateToReceipt: (Booking) -> Unit = {},
    onBookAgain: (Booking) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = androidx.compose.runtime.remember { SnackbarHostState() }
    val cs = MaterialTheme.colorScheme
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    var openReceipt by androidx.compose.runtime.saveable.rememberSaveable(deepLinkBookingId) {
        androidx.compose.runtime.mutableStateOf(deepLinkBookingId?.startsWith("receipt:") == true)
    }
    if (openReceipt) {
        uiState.bookings.firstOrNull { it.bookingId == deepLinkBookingId?.removePrefix("receipt:") && it.canIssueReceipt() }
            ?.let { ReceiptPreview(it) { openReceipt = false } }
    }
    LaunchedEffect(deepLinkBookingId) {
        if (deepLinkBookingId != null) {
            viewModel.handleDeepLink(deepLinkBookingId.removePrefix("receipt:"))
        }
    }
    
    LaunchedEffect(uiState.deepLinkedBookingId, uiState.bookings) {
        val deepLinkedId = uiState.deepLinkedBookingId
        if (deepLinkedId != null && uiState.bookings.isNotEmpty()) {
            val index = uiState.bookings.indexOfFirst { it.bookingId == deepLinkedId }
            if (index != -1) {
                listState.animateScrollToItem(index)
                viewModel.clearDeepLinkedBooking()
            }
        }
    }

    val application = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(application) {
        com.example.laketownturf.utils.PdfReceiptGenerator.warmTemplate(application)
    }

    
    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar("Error: $it")
        }
    }

    LaunchedEffect(uiState.cancelError) {
        uiState.cancelError?.let {
            snackbarHostState.showSnackbar("Cancellation Error: $it")
            viewModel.clearCancelError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = cs.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = cs.primary)
                }
            } else if (uiState.bookings.isEmpty()) {
                EmptyBookingsState()
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(uiState.bookings, key = { it.bookingId }) { booking ->
                        BookingCard(
                            booking = booking,
                            isCancelling = uiState.isCancelling,
                            onCancel = { viewModel.cancelBooking(it) },
                            onBookAgain = onBookAgain
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BookingCard(
    booking: Booking,
    isCancelling: Boolean,
    onCancel: (Booking) -> Unit,
    onBookAgain: (Booking) -> Unit = {}
) {
    val formatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
    val parsedDate = try {
        LocalDate.parse(booking.date).format(formatter)
    } catch (e: Exception) {
        booking.date
    }
    val cs = MaterialTheme.colorScheme

    val isConfirmed = booking.status == BookingStatus.CONFIRMED
    val isCancelled = booking.status == BookingStatus.CANCELLED

    val statusColor = when {
        isConfirmed -> cs.primary
        isCancelled -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.secondary
    }
    
    val minute by TurfClock.minutes.collectAsState()
    val statusText = remember(booking, minute) { booking.liveStatus(minute) }
    val deadline = remember(booking) { booking.cancellationDeadline() }
    val currentTime = if (deadline != null && minute < deadline) {
        TurfClock.seconds.collectAsState().value
    } else minute
    val canCancel = deadline != null && currentTime < deadline
    val timeRemainingString = if (canCancel) {
        val duration = java.time.Duration.between(currentTime, deadline)
        val totalSeconds = duration.seconds + if (duration.nano == 0) 0 else 1
        val days = totalSeconds / 86400
        val hours = (totalSeconds % 86400) / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60

        if (days > 0) {
            String.format(java.util.Locale.getDefault(), "%dd %02d:%02d:%02d", days, hours, minutes, seconds)
        } else if (hours > 0) {
            String.format(java.util.Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(java.util.Locale.getDefault(), "%02d:%02d", minutes, seconds)
        }
    } else ""

    var showCancelDialog by remember { mutableStateOf(false) }

    LaunchedEffect(canCancel) { if (!canCancel) showCancelDialog = false }
    if (showCancelDialog && canCancel) {
        var wasCancelling by remember { mutableStateOf(false) }
        
        LaunchedEffect(isCancelling) {
            if (isCancelling) {
                wasCancelling = true
            } else if (wasCancelling) {
                showCancelDialog = false
                wasCancelling = false
            }
        }
        
        AlertDialog(
            onDismissRequest = { if (!isCancelling) showCancelDialog = false },
            title = { Text("Cancel Booking?") },
            text = { Text("Are you sure you want to cancel this booking? A refund will be processed immediately to your original payment method. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = { onCancel(booking) },
                    enabled = !isCancelling
                ) {
                    if (isCancelling) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Yes, Cancel", color = if (isCancelling) MaterialTheme.colorScheme.error.copy(alpha = 0.5f) else MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCancelDialog = false },
                    enabled = !isCancelling
                ) {
                    Text("No, Keep it")
                }
            },
            containerColor = cs.surface,
            titleContentColor = cs.onSurface,
            textContentColor = cs.onSurfaceVariant
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = parsedDate,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = cs.onSurface
                )

                Box(
                    modifier = Modifier
                        .background(statusColor.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(20.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text("Time", color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "${TimeUtils.formatTime12hr(booking.startTime)} - ${TimeUtils.formatTime12hr(booking.endTime)}", 
                        color = cs.onSurface, 
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                Column(horizontalAlignment = Alignment.End) {
                    Text("Total Paid", color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        booking.amount.money(), 
                        color = cs.primary, 
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            
            if (isCancelled && !booking.cancellationReason.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Column {
                        Text(
                            text = "Cancellation Reason",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = booking.cancellationReason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurface
                        )
                    }
                }
            }
            
            val context = androidx.compose.ui.platform.LocalContext.current
            val canShare = isConfirmed || booking.status == BookingStatus.COMPLETED
            val hasReceipt = booking.canIssueReceipt()
            var preview by androidx.compose.runtime.saveable.rememberSaveable(booking.razorpayPaymentId) {
                mutableStateOf(false)
            }
            if (preview && hasReceipt) ReceiptPreview(booking) { preview = false }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasReceipt) {
                    Button(onClick = { preview = true }, modifier = Modifier.weight(1.1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                        ActionText("View receipt")
                    }
                }
                if (canShare) {
                    FilledTonalButton(
                        onClick = {
                            val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                val formattedDate = try { java.time.LocalDate.parse(booking.date).format(java.time.format.DateTimeFormatter.ofPattern("MMM dd, yyyy")) } catch (e: Exception) { booking.date }
                                val formattedTime = "${com.example.laketownturf.utils.TimeUtils.formatTime12hr(booking.startTime)} - ${com.example.laketownturf.utils.TimeUtils.formatTime12hr(booking.endTime)}"
                                val message = "Hey! I've booked Lake Town Turf for $formattedDate at $formattedTime. \n\nView details here: https://lake-town-turf-admin.netlify.app/booking/${booking.bookingId}"
                                putExtra(android.content.Intent.EXTRA_TEXT, message)
                            }
                            context.startActivity(android.content.Intent.createChooser(shareIntent, "Share Booking"))
                        },
                        modifier = (if (hasReceipt) Modifier.width(48.dp) else Modifier.weight(1f)).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        Icon(Icons.Default.Share, if (hasReceipt) "Share booking" else null, Modifier.size(19.dp))
                        if (!hasReceipt) {
                            Spacer(Modifier.width(6.dp))
                            ActionText("Share")
                        }
                    }
                }
                OutlinedButton(onClick = { onBookAgain(booking) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                    ActionText("Book again")
                }
            }
            if (canCancel) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showCancelDialog = true },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Cancel Booking ($timeRemainingString)", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ActionText(label: String) {
    androidx.compose.foundation.text.BasicText(
        text = label, maxLines = 1, softWrap = false,
        style = MaterialTheme.typography.labelLarge.copy(color = LocalContentColor.current),
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 14.sp)
    )
}

@Composable
fun EmptyBookingsState() {
    val cs = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .background(
                    color = cs.primary.copy(alpha = 0.05f),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .background(
                        color = cs.primary.copy(alpha = 0.1f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = cs.primary,
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = "No Bookings Yet",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = cs.onBackground,
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Your upcoming and past turf games\nwill appear here once you book.",
            style = MaterialTheme.typography.bodyLarge,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = MaterialTheme.typography.bodyLarge.lineHeight,
        )
    }
}
