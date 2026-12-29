package com.example.laketownturf.ui.bookings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.laketownturf.data.model.*
import com.example.laketownturf.utils.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun BookingsScreen(
    viewModel: BookingsViewModel = viewModel(),
    deepLinkBookingId: String? = null,
    onNavigateToReceipt: (Booking) -> Unit = {},
    onBookAgain: (Booking) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val cs = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    var openReceipt by rememberSaveable(deepLinkBookingId) { mutableStateOf(deepLinkBookingId?.startsWith("receipt:") == true) }
    if (openReceipt) uiState.bookings.firstOrNull { it.bookingId == deepLinkBookingId?.removePrefix("receipt:") && it.canIssueReceipt() }
        ?.let { ReceiptPreview(it) { openReceipt = false } }
    LaunchedEffect(deepLinkBookingId) { deepLinkBookingId?.let { viewModel.handleDeepLink(it.removePrefix("receipt:")) } }
    val application = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(application) { com.example.laketownturf.utils.PdfReceiptGenerator.warmTemplate(application) }
    LaunchedEffect(uiState.error) { uiState.error?.let { snackbarHostState.showSnackbar("Error: $it") } }
    // Firestore can remove the card before the cancellation write is acknowledged.
    var backgroundCancellation by remember(uiState.isCancelling) { mutableStateOf(false) }
    if (uiState.isCancelling && !backgroundCancellation) {
        var slow by remember { mutableStateOf(false) }
        var allowBackground by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(15000)
            slow = true
            // Firestore writes can wait indefinitely for connectivity.
            kotlinx.coroutines.delay(45000)
            allowBackground = true
        }
        AlertDialog(
            onDismissRequest = {},
            properties = androidx.compose.ui.window.DialogProperties(
                dismissOnBackPress = false, dismissOnClickOutside = false
            ),
            icon = { CircularProgressIndicator(Modifier.size(40.dp), color = cs.primary) },
            title = { Text("Cancelling booking") },
            text = { Text(if (allowBackground) "Confirmation is taking longer than usual. You can check Bookings later. Please don’t submit another request."
                else if (slow) "Still waiting for confirmation. Check your connection and keep this screen open."
                else "Please wait while we confirm your cancellation and refund request.") },
            confirmButton = {
                if (allowBackground) TextButton(onClick = { backgroundCancellation = true }) {
                    Text("Check later")
                }
            },
            containerColor = cs.surface,
            titleContentColor = cs.onSurface,
            textContentColor = cs.onSurfaceVariant
        )
    }
    uiState.cancelStatus?.let { initial ->
        val status = uiState.bookings.firstOrNull {
            uiState.cancelledOrderId != null && it.cashfreeOrderId == uiState.cancelledOrderId &&
                it.status == BookingStatus.CANCELLED
        }?.paymentStatus ?: initial
        com.example.laketownturf.ui.TransactionResultDialog(true, "Booking cancelled",
            if (status == "refund_failed") "Your refund failed. Please contact the office."
            else if (status == "refunded") "Your refund has been processed to your original payment method."
            else "Your refund request is pending. You can check its status in Bookings.",
            viewModel::clearCancelResult)
    }
    uiState.cancelError?.let { error ->
        com.example.laketownturf.ui.TransactionResultDialog(false, "Cancellation unsuccessful",
            error, viewModel::clearCancelResult)
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }, containerColor = cs.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(start = 16.dp, end = 16.dp, top = 10.dp)) {
            var selectedFilter by rememberSaveable { mutableStateOf("Upcoming") }
            when {
                uiState.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = cs.primary) }
                uiState.bookings.isEmpty() -> EmptyBookingsState()
                else -> {
                    val ordered = remember(uiState.bookings) { uiState.bookings.sortedWith(compareBy<Booking> {
                        runCatching { LocalDate.parse(it.date).atTime(LocalTime.parse(it.startTime)) }.getOrDefault(LocalDateTime.MAX)
                    }.thenBy { it.timestamp }) }
                    val now by TurfClock.minutes.collectAsState()
                    val groups = remember(ordered, now) { ordered.groupBy { it.filterName(now) } }
                    val filtered = groups[selectedFilter].orEmpty()
                    val tickets = remember(filtered, selectedFilter, now) {
                        if (selectedFilter != "Upcoming") filtered.asReversed()
                        else {
                            val (live, rest) = filtered.partition { it.liveStatus(now) == "IN PLAY" }
                            val (future, earlier) = rest.partition { it.startAt()?.isAfter(now) == true }
                            live + future + earlier.asReversed()
                        }
                    }
                    val link = uiState.deepLinkedBookingId
                    LaunchedEffect(link, selectedFilter, tickets) {
                        if (link != null) {
                            val target = ordered.find { it.bookingId == link || it.cashfreeOrderId == link } ?: return@LaunchedEffect
                            selectedFilter = target.filterName(now)
                            val index = tickets.indexOfFirst { it.bookingId == target.bookingId }
                            if (index >= 0) {
                                listState.scrollToItem(index)
                                viewModel.clearDeepLinkedBooking()
                            }
                        }
                    }
                    BookingFilterRow(selectedFilter) {
                        if (selectedFilter != it) {
                            listState.requestScrollToItem(0)
                            selectedFilter = it
                        }
                    }
                    val next = tickets.indexOfFirst { it.startAt()?.isAfter(now) == true }
                    fun heading(index: Int): String? {
                        if (selectedFilter != "Upcoming" || index < 0) return null
                        val ticket = tickets[index]
                        return when {
                            ticket.liveStatus(now) == "IN PLAY" -> "Playing now"
                            index == next -> "Next booking"
                            ticket.startAt()?.isAfter(now) == false -> "Earlier · Awaiting approval"
                            else -> bookingGroupLabel(ticket, now.toLocalDate())
                        }
                    }
                    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (tickets.isEmpty()) item {
                            Text("No ${selectedFilter.lowercase()} bookings", Modifier.fillMaxWidth().padding(24.dp),
                                textAlign = TextAlign.Center, color = cs.onSurfaceVariant)
                        }
                        itemsIndexed(tickets, key = { _, ticket -> ticket.bookingId }) { index, ticket ->
                            Column {
                                val label = heading(index)
                                if (label != null && label != heading(index - 1)) BookingSectionHeader(label)
                                BookingCard(ticket, uiState.isCancelling, label == "Next booking",
                                    { viewModel.cancelBooking(it, application) }, onBookAgain)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookingSectionHeader(label: String) {
    Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
}

@Composable
private fun BookingFilterRow(selected: String, onSelected: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().selectableGroup().padding(bottom = 10.dp).background(cs.surface, RoundedCornerShape(18.dp)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf("Upcoming", "Completed", "Cancelled").forEach { label ->
            val active = label == selected
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).background(if (active) cs.primary.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(15.dp))
                    .selectable(selected = active, role = Role.Tab, indication = null,
                        interactionSource = remember { MutableInteractionSource() }) { onSelected(label) },
                contentAlignment = Alignment.Center
            ) {
                Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) cs.primary else cs.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookingCard(booking: Booking, isCancelling: Boolean, featured: Boolean = false,
    onCancel: (Booking) -> Unit, onBookAgain: (Booking) -> Unit = {}) {
    val cs = MaterialTheme.colorScheme
    val minute by TurfClock.minutes.collectAsState()
    val second by TurfClock.seconds.collectAsState()
    val liveStatus = remember(booking, minute) { booking.liveStatus(minute) }
    val deadline = remember(booking) { booking.cancellationDeadline() }
    val now = if (deadline != null) second else minute
    val canCancel = deadline?.isAfter(now) == true
    val timeRemaining = if (canCancel) formatCountdown(Duration.between(now, deadline)) else ""
    val parsedDate = runCatching { LocalDate.parse(booking.date) }.getOrNull()
    val isCancelled = booking.status == BookingStatus.CANCELLED
    val isConfirmed = booking.status == BookingStatus.CONFIRMED
    val statusColor = when { isCancelled -> cs.error; liveStatus in listOf("ENDED", "COMPLETED") -> cs.onSurfaceVariant; isConfirmed -> cs.primary; else -> cs.secondary }
    val statusLabel = when (liveStatus) { "IN PLAY" -> "In play"; "ENDED", "COMPLETED" -> "Completed"; "CANCELLED" -> "Cancelled"; "PENDING" -> "Pending"; else -> "Confirmed" }
    var showCancelDialog by remember(canCancel, isCancelling) { mutableStateOf(false) }
    if (showCancelDialog && canCancel) AlertDialog(onDismissRequest = { if (!isCancelling) showCancelDialog = false },
        title = { Text("Cancel booking?") }, text = { Text("Cancelling will request a refund to your original payment method. This cannot be undone.") },
        confirmButton = {
            TextButton(onClick = {
                showCancelDialog = false
                onCancel(booking)
            }, enabled = !isCancelling) {
                Text("Cancel booking", color = cs.error)
            }
        },
        dismissButton = { TextButton(onClick = { showCancelDialog = false }, enabled = !isCancelling) { Text("Keep booking") } },
        containerColor = cs.surface, titleContentColor = cs.onSurface, textContentColor = cs.onSurfaceVariant)

    val shape = MaterialTheme.shapes.large
    Card(Modifier.fillMaxWidth(), shape = shape,
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        border = if (featured) androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant) else null,
        elevation = CardDefaults.cardElevation(if (featured) 2.dp else 0.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (parsedDate != null) {
                    Surface(shape = MaterialTheme.shapes.medium,
                        color = if (featured) cs.inverseSurface else cs.surface) {
                        BookingDateBlock(parsedDate, featured)
                    }
                } else Text(booking.date, Modifier.width(54.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Box(Modifier.padding(horizontal = 14.dp).height(82.dp).width(1.dp).background(cs.outlineVariant.copy(alpha = 0.7f)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("${TimeUtils.formatTime12hr(booking.startTime)} – ${TimeUtils.formatTime12hr(booking.endTime)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = cs.onSurface)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Outlined.Timer, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                        Text(durationLabel(booking), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
                Text(booking.amount.money(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = cs.primary, textAlign = TextAlign.End, modifier = Modifier.padding(start = 8.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(if (isConfirmed) Icons.Outlined.CheckCircle else if (isCancelled) Icons.Outlined.ErrorOutline else Icons.Outlined.Schedule, null, Modifier.size(17.dp), tint = statusColor)
                Text(statusLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, color = statusColor)
                Text("· ${booking.paymentStatus.replace('_', ' ').replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            if (isCancelled) {
                val (label, tint) = when (booking.paymentStatus) {
                    "refunded" -> "Refund processed" to cs.primary
                    "refund_pending" -> "Refund pending" to cs.onSurfaceVariant
                    "refund_failed" -> "Refund failed. Contact the office." to cs.error
                    else -> "Refund status unavailable" to cs.onSurfaceVariant
                }
                Spacer(Modifier.height(6.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = tint)
            }
            if (isCancelled && !booking.cancellationReason.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp)); Text("Cancellation reason: ${booking.cancellationReason}", style = MaterialTheme.typography.bodySmall, color = cs.error)
            }
            val context = androidx.compose.ui.platform.LocalContext.current
            val canShare = isConfirmed || booking.status == BookingStatus.COMPLETED
            val hasReceipt = booking.canIssueReceipt()
            var preview by rememberSaveable(booking.bookingId) { mutableStateOf(false) }
            if (preview && hasReceipt) ReceiptPreview(booking) { preview = false }
            HorizontalDivider(Modifier.padding(top = 10.dp), color = cs.outlineVariant.copy(alpha = 0.6f))
            FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (hasReceipt) BookingActionButton(Icons.Outlined.Description, "Receipt") { preview = true }
                if (canShare) BookingActionButton(Icons.Default.Share, "Share") {
                    val date = runCatching { LocalDate.parse(booking.date).format(DateTimeFormatter.ofPattern("d MMM yyyy")) }.getOrDefault(booking.date)
                    val message = "Hey! I've booked Lake Town Turf for $date at ${TimeUtils.formatTime12hr(booking.startTime)} - ${TimeUtils.formatTime12hr(booking.endTime)}.\n\nView details here: https://lake-town-turf-admin.netlify.app/booking/${booking.bookingId}"
                    val intent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, message) }
                    context.startActivity(Intent.createChooser(intent, "Share booking"))
                }
                BookingActionButton(Icons.Outlined.Repeat, "Book again") { onBookAgain(booking) }
            }
            if (canCancel) {
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = .6f))
                FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                        Column(Modifier.padding(horizontal = 8.dp)) {
                            Text("Cancellation closes in", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            Text(timeRemaining, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                color = cs.onSurface, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    TextButton(onClick = { showCancelDialog = true }, enabled = !isCancelling,
                        modifier = Modifier.heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.textButtonColors(contentColor = cs.error)) {
                        Text("Cancel booking", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun BookingDateBlock(date: LocalDate, featured: Boolean) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.width(54.dp).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(date.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)).uppercase(), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = if (featured) cs.inverseOnSurface else cs.primary)
        Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = if (featured) cs.inverseOnSurface else cs.onSurface)
        Text(date.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)).uppercase(), style = MaterialTheme.typography.bodySmall, color = if (featured) cs.inverseOnSurface else cs.onSurfaceVariant)
        if (date.year != LocalDate.now(TurfClock.zone).year) Text(date.year.toString(), style = MaterialTheme.typography.bodySmall, color = if (featured) cs.inverseOnSurface else cs.onSurfaceVariant)
    }
}

@Composable
private fun BookingActionButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 4.dp)) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(5.dp)); Text(label, style = MaterialTheme.typography.labelLarge) }
}

private fun durationLabel(booking: Booking): String {
    val minutes = runCatching { val start = LocalTime.parse(booking.startTime); val end = LocalTime.parse(booking.endTime); (Duration.between(start, end).toMinutes() + 1440) % 1440 }.getOrDefault(0L)
    return if (minutes > 0 && minutes % 60 == 0L) "${minutes / 60} hr session" else "$minutes min session"
}

private fun formatCountdown(duration: Duration): String {
    val seconds = duration.seconds.coerceAtLeast(0); val days = seconds / 86400; val hours = (seconds % 86400) / 3600; val minutes = (seconds % 3600) / 60; val remaining = seconds % 60
    return if (days > 0) "${days}d ${hours}h ${minutes.toString().padStart(2, '0')}m ${remaining.toString().padStart(2, '0')}s" else if (hours > 0) "${hours}h ${minutes.toString().padStart(2, '0')}m ${remaining.toString().padStart(2, '0')}s" else "${minutes}m ${remaining.toString().padStart(2, '0')}s"
}

private fun Booking.startAt() = runCatching { LocalDate.parse(date).atTime(LocalTime.parse(startTime)) }.getOrNull()

private fun Booking.filterName(now: LocalDateTime): String {
    if (status == BookingStatus.CANCELLED) return "Cancelled"
    if (status == BookingStatus.COMPLETED || liveStatus(now) == "ENDED") return "Completed"
    return "Upcoming"
}

private fun bookingGroupLabel(booking: Booking, today: LocalDate): String {
    val date = booking.startAt()?.toLocalDate() ?: return "Other bookings"
    val monday = today.minusDays(today.dayOfWeek.value - 1L)
    return when {
        date < today -> "Earlier"
        date == today -> "Today"
        date == today.plusDays(1) -> "Tomorrow"
        date < monday.plusWeeks(1) -> "Later this week"
        date < monday.plusWeeks(2) -> "Next week"
        YearMonth.from(date) == YearMonth.from(today) -> "Later this month"
        else -> date.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
    }
}

@Composable
fun EmptyBookingsState() {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        SubcomposeAsyncImage(
            model = "file:///android_asset/closures/no_bookings.webp",
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(190.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text("No bookings yet", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = cs.onBackground)
        Spacer(Modifier.height(12.dp))
        Text("Your upcoming and past turf games\nwill appear here once you book.", style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
