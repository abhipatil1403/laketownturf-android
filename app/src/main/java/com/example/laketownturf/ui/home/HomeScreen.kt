package com.example.laketownturf.ui.home

import android.app.Activity
import com.example.laketownturf.utils.PaymentManager

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import com.example.laketownturf.theme.PrimaryGreen
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.laketownturf.data.model.Guest
import com.example.laketownturf.data.model.Pricing
import com.example.laketownturf.data.model.money
import com.example.laketownturf.data.model.percent
import com.example.laketownturf.data.model.Player
import com.example.laketownturf.data.model.Slot
import com.example.laketownturf.theme.*
import com.example.laketownturf.ui.components.LTTButton
import com.example.laketownturf.ui.components.LTTTextField
import com.example.laketownturf.utils.TimeUtils
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel = viewModel(),
    deepLinkDate: String? = null,
    deepLinkSlotId: String? = null
) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedSlotToBook by remember { mutableStateOf<Slot?>(null) }
    val cs = MaterialTheme.colorScheme
    
    val snackbarHostState = remember { SnackbarHostState() }
    var deepLinkHandled by androidx.compose.runtime.saveable.rememberSaveable(deepLinkDate, deepLinkSlotId) { mutableStateOf(false) }
    
    LaunchedEffect(deepLinkDate, deepLinkSlotId) {
        if (!deepLinkHandled && (deepLinkDate != null || deepLinkSlotId != null)) {
            viewModel.handleDeepLink(deepLinkDate, deepLinkSlotId)
            deepLinkHandled = true
        }
    }
    
    LaunchedEffect(uiState.deepLinkedSlot) {
        if (uiState.deepLinkedSlot != null) {
            selectedSlotToBook = uiState.deepLinkedSlot
            viewModel.clearDeepLinkedSlot()
        }
    }
    
    LaunchedEffect(uiState.minute, uiState.slots, uiState.isMaintenanceActive, selectedSlotToBook, uiState.isBooking) {
        val selected = selectedSlotToBook ?: return@LaunchedEffect
        val live = uiState.slots.find { it.slotId == selected.slotId }
        if (!uiState.isBooking && (uiState.isMaintenanceActive || selected.isPast(uiState.minute) ||
                live == null || live.isBooked || live.price != selected.price || live.endTime != selected.endTime)) {
            selectedSlotToBook = null
        }
    }
    
    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }
    
    val pendingRebook = com.example.laketownturf.utils.SharedBookingState.pendingRebookData
    LaunchedEffect(pendingRebook) {
        if (pendingRebook != null) {
            snackbarHostState.showSnackbar("Select an available slot to rebook your match")
        }
    }
    
    // Remove booking success snackbar, we will use a dialog instead.
    
    if (uiState.bookingSuccess) {
        val lottieComposition by com.airbnb.lottie.compose.rememberLottieComposition(
            com.airbnb.lottie.compose.LottieCompositionSpec.RawRes(com.example.laketownturf.R.raw.success_animation)
        )
        val lottieProgress by com.airbnb.lottie.compose.animateLottieCompositionAsState(
            composition = lottieComposition,
            iterations = 1,
            clipSpec = com.airbnb.lottie.compose.LottieClipSpec.Progress(0f, 0.80f) // Stopped earlier to avoid blur
        )

        AlertDialog(
            onDismissRequest = { /* Force user to click OK */ },
            icon = { 
                Box(modifier = Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                    com.airbnb.lottie.compose.LottieAnimation(
                        composition = lottieComposition,
                        progress = { lottieProgress },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            },
            title = { Text("Booking Successful!") },
            text = { Text("Your Cashfree payment was verified. Your booking is waiting for office verification. View it in My bookings.") },
            confirmButton = {
                TextButton(onClick = { 
                    selectedSlotToBook = null
                    viewModel.clearBookingSuccess() 
                }) {
                    Text("Awesome!")
                }
            },
            containerColor = cs.surface,
            titleContentColor = cs.onSurface,
            textContentColor = cs.onSurfaceVariant
        )
    }

    if (uiState.paymentError != null) {
        val failureLottieComposition by com.airbnb.lottie.compose.rememberLottieComposition(
            com.airbnb.lottie.compose.LottieCompositionSpec.RawRes(com.example.laketownturf.R.raw.failure_animation)
        )
        val failureLottieProgress by com.airbnb.lottie.compose.animateLottieCompositionAsState(
            composition = failureLottieComposition,
            iterations = 1,
            clipSpec = com.airbnb.lottie.compose.LottieClipSpec.Progress(0f, 0.80f)
        )

        AlertDialog(
            onDismissRequest = { viewModel.clearPaymentError() },
            icon = { 
                Box(modifier = Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                    com.airbnb.lottie.compose.LottieAnimation(
                        composition = failureLottieComposition,
                        progress = { failureLottieProgress },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            },
            title = { Text("Payment Failed") },
            text = { Text(uiState.paymentError ?: "An unknown error occurred during payment.") },
            confirmButton = {
                TextButton(onClick = { viewModel.clearPaymentError() }) {
                    Text("Try Again", color = MaterialTheme.colorScheme.error)
                }
            },
            containerColor = cs.surface,
            titleContentColor = cs.onSurface,
            textContentColor = cs.onSurfaceVariant
        )
    }

    val context = LocalContext.current
    LaunchedEffect(uiState.pendingPaymentOrder) {
        uiState.pendingPaymentOrder?.let { order ->
            selectedSlotToBook = null // Dismiss the booking dialog when payment launches
            
            var activityContext = context
            while (activityContext is android.content.ContextWrapper) {
                if (activityContext is Activity) break
                activityContext = activityContext.baseContext
            }
            
            val activity = activityContext as? Activity
            if (activity != null) {
                PaymentManager.startPayment(
                    activity = activity,
                    orderId = order.orderId,
                    paymentSessionId = order.paymentSessionId,
                )
            }
            viewModel.clearPendingPaymentOrder()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = cs.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { padding ->
        val pick = uiState.recommendedSlot?.takeIf { uiState.recommendationReason != null }
        val ordered = remember(uiState.slots, pick?.slotId) {
            uiState.slots.sortedByDescending { it.slotId == pick?.slotId }
        }
        val minute = uiState.minute
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(uiState.selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                    style = MaterialTheme.typography.titleMedium, color = cs.onBackground)
                Spacer(Modifier.height(10.dp))
                DateSelector(minute.toLocalDate(), uiState.selectedDate, viewModel::onDateSelected)
            }
            val listState = remember(uiState.selectedDate) { androidx.compose.foundation.lazy.LazyListState() }
            // The recommendation is calculated after slots arrive. If the list kept a
            // previous scroll offset, moving that slot to index 0 would put it above
            // the viewport. Return to the top when a recommendation is ready/changes.
            LaunchedEffect(pick?.slotId) {
                if (pick != null) listState.scrollToItem(0)
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when {
                    uiState.isLoading -> items(3) {
                        com.example.laketownturf.ui.components.ShimmerBox(height = 84.dp)
                    }
                    uiState.isMaintenanceActive -> item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .background(cs.errorContainer, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                                    .padding(24.dp)
                            ) {
                                androidx.compose.material.icons.Icons.Default.let {
                                    // Use standard alert icon
                                    androidx.compose.material3.Icon(
                                        imageVector = androidx.compose.material.icons.Icons.Default.Info,
                                        contentDescription = "Maintenance",
                                        tint = cs.onErrorContainer,
                                        modifier = Modifier.size(48.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Bookings Paused",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onErrorContainer
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = uiState.maintenanceMessage ?: "The turf is currently not accepting bookings. Please check back later.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onErrorContainer,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                    uiState.slots.isEmpty() -> item {
                        Surface(shape = MaterialTheme.shapes.large, color = cs.surface) {
                            Text("No slots available. Try another day.", Modifier.fillMaxWidth().padding(20.dp),
                                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                    }
                    else -> {
                        items(ordered, key = { it.slotId }) { slot ->
                            SlotCard(
                                pricing = uiState.pricing,
                                slot = slot,
                                isPast = remember(slot.date, slot.startTime, minute) { slot.isPast(minute) },
                                recommendation = uiState.recommendationReason.takeIf { slot.slotId == pick?.slotId },
                                currentUserId = uiState.currentUserId,
                                isTogglingWaitlist = uiState.togglingWaitlistForSlotId == slot.slotId,
                                onClick = { if (!slot.isBooked) selectedSlotToBook = slot },
                                onToggleWaitlist = { viewModel.toggleWaitlist(slot) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Booking Details Bottom Sheet
    if (selectedSlotToBook != null) {
        BookingDetailsSheet(
            slot = selectedSlotToBook!!,
            pricing = uiState.pricing,
            isBooking = uiState.isBooking,
            savedPlayers = uiState.savedPlayers,
            allActiveUsers = uiState.allActiveUsers,
            onSavePlayer = viewModel::savePlayer,
            onRemoveSavedPlayer = viewModel::removeSavedPlayer,
            onDismiss = { selectedSlotToBook = null },
            onConfirm = { players, guests, totalAmount ->
                viewModel.bookSlot(selectedSlotToBook!!, players, guests, totalAmount)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingDetailsSheet(
    slot: Slot,
    pricing: Pricing,
    isBooking: Boolean,
    savedPlayers: List<Player>,
    allActiveUsers: List<Player>,
    onSavePlayer: (Player) -> Unit,
    onRemoveSavedPlayer: (Player) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (List<Player>, List<Guest>, Double) -> Unit
) {
    val pendingRebook = com.example.laketownturf.utils.SharedBookingState.pendingRebookData
    
    var players by remember { mutableStateOf(pendingRebook?.players?.ifEmpty { listOf(Player("", "")) } ?: listOf(Player("", ""))) }
    var guests by remember { mutableStateOf(pendingRebook?.guests ?: listOf<Guest>()) }
    var policyAgreed by remember(pricing) { mutableStateOf(false) }
    var showSavedPlayersModal by remember { mutableStateOf(false) }
    var playerPendingRemoval by remember { mutableStateOf<Player?>(null) }
    val guestFee = pricing.guestPass
    val cs = MaterialTheme.colorScheme
    
    val quote = pricing.quote(slot.price, guests.size)
    val totalAmount = quote.total

    if (showSavedPlayersModal) {
        SavedPlayersModal(
            savedPlayers = savedPlayers,
            onDismiss = { showSavedPlayersModal = false },
            onPlayerSelected = { selectedPlayer ->
                showSavedPlayersModal = false
                val updated = players.toMutableList()
                val emptyIndex = updated.indexOfFirst { it.name.isBlank() && it.blockNo.isBlank() && it.flatNo.isBlank() }
                if (emptyIndex != -1) {
                    updated[emptyIndex] = selectedPlayer
                } else {
                    updated.add(selectedPlayer)
                }
                players = updated
            },
            onRemovePlayer = onRemoveSavedPlayer
        )
    }

    playerPendingRemoval?.let { player ->
        AlertDialog(
            onDismissRequest = { playerPendingRemoval = null },
            title = { Text("Remove favorite player?") },
            text = { Text("Remove ${player.name} from your favorite players?") },
            confirmButton = {
                TextButton(onClick = {
                    onRemoveSavedPlayer(player)
                    playerPendingRemoval = null
                }) { Text("Remove", color = cs.error) }
            },
            dismissButton = {
                TextButton(onClick = { playerPendingRemoval = null }) { Text("Cancel") }
            },
            containerColor = cs.surface,
            titleContentColor = cs.onSurface,
            textContentColor = cs.onSurfaceVariant
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.85f),
            shape = RoundedCornerShape(24.dp),
            color = cs.surfaceVariant
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Book Slot",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = cs.onSurface
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Add, contentDescription = "Close", modifier = Modifier.rotate(45f), tint = cs.onSurfaceVariant)
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
            
            // Slot Info Summary
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val formattedDate = try {
                    LocalDate.parse(slot.date).format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))
                } catch (e: Exception) { slot.date }
                Text(formattedDate, color = cs.onSurface)
                Text("${TimeUtils.formatTime12hr(slot.startTime)} - ${TimeUtils.formatTime12hr(slot.endTime)}", color = cs.onSurface, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(24.dp))

            // Players Section
            Text("Resident Players", color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(8.dp))
            
            players.forEachIndexed { index, player ->
                var nameDropdownExpanded by remember { mutableStateOf(false) }
                
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Player ${index + 1}", color = cs.onSurface, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        
                        val isSaved = savedPlayers.any { it.name.equals(player.name, ignoreCase = true) && it.blockNo == player.blockNo && it.flatNo == player.flatNo }
                        val isComplete = player.name.isNotBlank() && player.blockNo.isNotBlank() && player.flatNo.isNotBlank()
                        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            if (isComplete) {
                                IconButton(onClick = {
                                    if (isSaved) playerPendingRemoval = player else onSavePlayer(player)
                                }) {
                                    Icon(
                                        if (isSaved) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = if (isSaved) "Remove from saved" else "Save player",
                                        tint = if (isSaved) cs.primary else cs.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (players.size > 1) {
                            IconButton(onClick = {
                                val updated = players.toMutableList()
                                updated.removeAt(index)
                                players = updated
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    
                    var debouncedQuery by remember { mutableStateOf(player.name) }
                    
                    LaunchedEffect(player.name) {
                        kotlinx.coroutines.delay(300) // Debounce for 300ms
                        debouncedQuery = player.name
                    }

                    val allSuggestions = (savedPlayers + allActiveUsers).distinctBy { "${it.name.lowercase()}_${it.blockNo}_${it.flatNo}" }
                    val matchingPlayers = allSuggestions.filter { 
                        val query = debouncedQuery.trim()
                        (it.name.contains(query, ignoreCase = true) || 
                         it.blockNo.contains(query, ignoreCase = true) || 
                         it.flatNo.contains(query, ignoreCase = true)) && 
                        query.isNotBlank() && 
                        !it.name.equals(player.name, ignoreCase = true)
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        LTTTextField(
                            value = player.name,
                            onValueChange = { newName ->
                                val updated = players.toMutableList()
                                updated[index] = player.copy(name = newName)
                                players = updated
                                nameDropdownExpanded = true
                            },
                            label = "Full Name",
                            modifier = Modifier.fillMaxWidth()
                        )
                        androidx.compose.animation.AnimatedVisibility(
                            visible = nameDropdownExpanded && matchingPlayers.isNotEmpty()
                        ) {
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                                colors = CardDefaults.cardColors(containerColor = cs.surface)
                            ) {
                                Column {
                                    matchingPlayers.take(4).forEach { suggestion ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    val updated = players.toMutableList()
                                                    updated[index] = player.copy(
                                                        name = suggestion.name,
                                                        blockNo = suggestion.blockNo,
                                                        flatNo = suggestion.flatNo
                                                    )
                                                    players = updated
                                                    nameDropdownExpanded = false
                                                }
                                                .padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(suggestion.name, fontWeight = FontWeight.Bold, color = cs.onSurface)
                                                Text("Block ${suggestion.blockNo}, Flat ${suggestion.flatNo}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                            }
                                        }
                                        if (suggestion != matchingPlayers.take(4).last()) {
                                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        LTTTextField(
                            value = player.blockNo,
                            onValueChange = { newBlock ->
                                val updated = players.toMutableList()
                                updated[index] = player.copy(blockNo = newBlock)
                                players = updated
                            },
                            label = "Block",
                            placeholder = "e.g. D1",
                            keyboardCapitalization = KeyboardCapitalization.Characters,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        LTTTextField(
                            value = player.flatNo,
                            onValueChange = { newFlat ->
                                val updated = players.toMutableList()
                                updated[index] = player.copy(flatNo = newFlat)
                                players = updated
                            },
                            label = "Flat",
                            placeholder = "e.g. 101",
                            keyboardType = KeyboardType.Number,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { players = players + Player("", "") },
                    colors = ButtonDefaults.textButtonColors(contentColor = cs.primary)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Resident")
                }
                TextButton(
                    onClick = { showSavedPlayersModal = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = cs.primary)
                ) {
                    Icon(Icons.Default.Person, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("From Saved")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = cs.outline)
            Spacer(modifier = Modifier.height(16.dp))

            // Guests Section
            Text("Guest Passes (${guestFee.money()} each)", color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(8.dp))
            
            guests.forEachIndexed { index, guest ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    OutlinedTextField(
                        value = guest.name,
                        onValueChange = { newName ->
                            val updated = guests.toMutableList()
                            updated[index] = guest.copy(name = newName)
                            guests = updated
                        },
                        placeholder = { Text("Guest Name", color = cs.onSurfaceVariant.copy(alpha = 0.5f)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = cs.primary,
                            unfocusedBorderColor = cs.outline,
                            focusedTextColor = cs.onSurface,
                            unfocusedTextColor = cs.onSurface
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        val updated = guests.toMutableList()
                        updated.removeAt(index)
                        guests = updated
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            TextButton(
                onClick = { guests = guests + Guest("", guestFee) },
                enabled = guests.size < 10 && !isBooking,
                colors = ButtonDefaults.textButtonColors(contentColor = cs.primary)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Guest Pass")
            }

            Spacer(modifier = Modifier.height(24.dp))
            
            val lines = buildList {
                add("Slot" to slot.price)
                if (guests.isNotEmpty()) add("Guest passes × ${guests.size}" to quote.passes)
                if (pricing.gatewayPercent > 0) {
                    add("Gateway fee (${pricing.gatewayPercent.percent()})" to quote.fee)
                    add("GST on fee (${pricing.gstPercent.percent()})" to quote.tax)
                }
            }
            lines.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(label, Modifier.weight(1f), color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Text(value.money(), color = cs.onSurface, style = MaterialTheme.typography.bodyMedium)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp))
            // Total Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Total Amount", color = cs.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                Text(totalAmount.money(), color = cs.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = policyAgreed,
                    onCheckedChange = { policyAgreed = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = cs.primary,
                        uncheckedColor = cs.outline
                    )
                )
                Text(
                    text = "I agree to the cancellation policy (Cancel up to 4 hours before slot time).",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }

                val isFormValid = players.isNotEmpty() &&
                    players.all { it.name.isNotBlank() && it.blockNo.isNotBlank() && it.flatNo.isNotBlank() } &&
                    guests.all { it.name.isNotBlank() }

                LTTButton(
                    text = "Continue to Payment",
                    onClick = { 
                        onConfirm(players, guests.map { it.copy(fee = guestFee) }, totalAmount)
                    },
                    isLoading = isBooking,
                    enabled = policyAgreed && isFormValid,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
fun DateSelector(
    today: LocalDate,
    selectedDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit
) {
    val dates = remember(today) { List(7) { today.plusDays(it.toLong()) } }
    val dayFormatter = remember { DateTimeFormatter.ofPattern("EEE") }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd") }
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        dates.forEach { date ->
            val selected = date == selectedDate
            val fill = if (selected) cs.primary else cs.surface
            Surface(
                modifier = Modifier.weight(1f),
                selected = selected,
                onClick = { onDateSelected(date) },
                color = fill,
                contentColor = if (selected) cs.onPrimary else cs.onSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) cs.primary else cs.outline),
                shape = MaterialTheme.shapes.large
            ) {
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(date.format(dayFormatter), maxLines = 1, style = MaterialTheme.typography.labelSmall)
                    Text(date.format(dateFormatter), maxLines = 1, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
fun SlotCard(
    slot: Slot,
    pricing: Pricing,
    isPast: Boolean,
    currentUserId: String?,
    isTogglingWaitlist: Boolean = false,
    recommendation: String? = null,
    onClick: () -> Unit,
    onToggleWaitlist: () -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme

    val isUnavailable = slot.isBooked || isPast

    val mine = slot.isBooked && currentUserId != null && slot.bookedBy == currentUserId
    val waiting = currentUserId != null && currentUserId in slot.waitlistUsers
    val status = when {
        mine -> "Your booking"
        isPast -> "Ended"
        slot.isBooked -> "Booked"
        else -> "Available"
    }
    val featured = recommendation != null && !isUnavailable
    val accent = if (featured) PrimaryGreen else cs.primary
    val ink = if (featured) Color.White else cs.onSurface
    val panel = if (featured) Modifier.background(
        Brush.linearGradient(listOf(Color(0xFF073D30), Color(0xFF006044), Color(0xFF087451)))
    ) else Modifier
    Surface(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .clickable(enabled = !isUnavailable, onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = cs.surface,
        border = if (featured) null else androidx.compose.foundation.BorderStroke(1.dp, cs.outline)
    ) {
        Column(Modifier.fillMaxWidth().then(panel).padding(if (featured) 20.dp else 16.dp)) {
            if (featured) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Star, null, Modifier.size(17.dp), tint = AmberCTA)
                    Spacer(Modifier.width(7.dp))
                    Text("Recommended for you", style = MaterialTheme.typography.labelLarge, color = accent)
                }
                Spacer(Modifier.height(12.dp))
            }
            Text(
                "${TimeUtils.formatTime12hr(slot.startTime)} – ${TimeUtils.formatTime12hr(slot.endTime)}",
                style = MaterialTheme.typography.titleLarge,
                color = if (isUnavailable && !mine) cs.onSurfaceVariant else ink
            )
            if (featured) {
                Text(recommendation.orEmpty(), Modifier.padding(top = 4.dp, bottom = 10.dp),
                    color = Color(0xFFE1FFF0), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(pricing.quote(slot.price, 0).total.money(), style = MaterialTheme.typography.titleMedium, color = ink)
                    Text(status, style = MaterialTheme.typography.labelMedium,
                        color = if (mine || !isUnavailable) accent else cs.onSurfaceVariant)
                }
                if (!isUnavailable) {
                    val context = LocalContext.current
                    IconButton(
                        onClick = {
                            val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                val formattedDate = try { java.time.LocalDate.parse(slot.date).format(java.time.format.DateTimeFormatter.ofPattern("MMM dd, yyyy")) } catch (e: Exception) { slot.date }
                                val formattedTime = "${TimeUtils.formatTime12hr(slot.startTime)} - ${TimeUtils.formatTime12hr(slot.endTime)}"
                                val message = "Let's play at Lake Town Turf on $formattedDate at $formattedTime! \n\nBook the slot here: https://lake-town-turf-admin.netlify.app/invite?date=${slot.date}&slotId=${slot.slotId}"
                                putExtra(android.content.Intent.EXTRA_TEXT, message)
                            }
                            context.startActivity(android.content.Intent.createChooser(shareIntent, "Invite Friends"))
                        },
                    ) {
                        Icon(Icons.Default.Send, "Share slot", Modifier.size(20.dp), tint = if (featured) ink else cs.onSurfaceVariant)
                    }
                    Button(onClick = onClick, shape = MaterialTheme.shapes.medium,
                        colors = if (featured) ButtonDefaults.buttonColors(containerColor = PrimaryGreen,
                            contentColor = TextOnPrimary) else ButtonDefaults.buttonColors()) { Text("Book") }
                } else if (!mine && !isPast) {
                    OutlinedButton(onClick = onToggleWaitlist,
                        enabled = currentUserId != null && !isTogglingWaitlist,
                        shape = MaterialTheme.shapes.medium) {
                        if (isTogglingWaitlist) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Icon(if (waiting) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                            null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (waiting) "Stop alerts" else "Notify me")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedPlayersModal(
    savedPlayers: List<Player>,
    onDismiss: () -> Unit,
    onPlayerSelected: (Player) -> Unit,
    onRemovePlayer: (Player) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var playerPendingRemoval by remember { mutableStateOf<Player?>(null) }
    val filteredPlayers = savedPlayers.filter {
        it.name.contains(searchQuery, ignoreCase = true) ||
        it.blockNo.contains(searchQuery, ignoreCase = true) ||
        it.flatNo.contains(searchQuery, ignoreCase = true)
    }
    val cs = MaterialTheme.colorScheme
    
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
        contentColor = cs.onSurface
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).padding(bottom = 32.dp)) {
            Text("Saved Players", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = cs.primary)
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by name, block, or flat...") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = cs.primary,
                    unfocusedBorderColor = cs.outline,
                    focusedTextColor = cs.onSurface,
                    unfocusedTextColor = cs.onSurface
                ),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = cs.primary) }
            )
            Spacer(modifier = Modifier.height(16.dp))
            
            if (savedPlayers.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No saved players yet. Click the ⭐ next to a player to save them!", textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else if (filteredPlayers.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No players found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(filteredPlayers) { player ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onPlayerSelected(player) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = cs.primary)
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(player.name, fontWeight = FontWeight.SemiBold, color = cs.primary)
                                Text("${player.blockNo} - ${player.flatNo}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            IconButton(onClick = { onRemovePlayer(player) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    playerPendingRemoval?.let { player ->
        AlertDialog(
            onDismissRequest = { playerPendingRemoval = null },
            title = { Text("Remove favorite player?") },
            text = { Text("Remove ${player.name} from your favorite players?") },
            confirmButton = {
                TextButton(onClick = {
                    onRemovePlayer(player)
                    playerPendingRemoval = null
                }) { Text("Remove", color = cs.error) }
            },
            dismissButton = {
                TextButton(onClick = { playerPendingRemoval = null }) { Text("Cancel") }
            },
            containerColor = cs.surface,
            titleContentColor = cs.onSurface,
            textContentColor = cs.onSurfaceVariant
        )
    }
}
