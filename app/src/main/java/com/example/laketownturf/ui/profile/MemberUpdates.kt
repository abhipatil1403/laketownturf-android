package com.example.laketownturf.ui.profile

import androidx.compose.foundation.background
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.laketownturf.data.api.ApiClient
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

internal class FeedbackCache(val scope: kotlinx.coroutines.CoroutineScope) {
    var sending by mutableStateOf(false)
    var result by mutableStateOf<String?>(null)
    var revision by mutableIntStateOf(0)
    var fetchedAt = -1L
    var entries by mutableStateOf<List<JSONObject>?>(null)
}

@Composable
internal fun FeedbackHistory(thread: String?, cache: FeedbackCache) {
    val items = remember(cache.entries, thread) {
        cache.entries?.sortedByDescending { it.optString("id") == thread }
    }
    var failure by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt, thread, cache, cache.revision) {
        failure = null
        if (thread == null && attempt == 0 && cache.entries != null && cache.fetchedAt >= 0 &&
            android.os.SystemClock.elapsedRealtime() - cache.fetchedAt < 15_000) return@LaunchedEffect
        try {
            val data = ApiClient.memberRequest("history").getJSONArray("items")
            cache.entries = List(data.length()) { data.getJSONObject(it) }
            cache.fetchedAt = android.os.SystemClock.elapsedRealtime()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = com.example.laketownturf.utils.ErrorMessageHelper.getFriendlyMessage(e)
        }
    }
    if (failure != null) TextButton(onClick = { attempt++ }) { Text("$failure Retry") }
    else if (items == null) com.example.laketownturf.ui.components.ShimmerLoadingList(2)
    else if (items.isNullOrEmpty()) Text("Your feedback and office replies will appear here.")
    items?.forEach { item ->
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.optString("category"), style = MaterialTheme.typography.titleMedium)
                val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                if (item.optLong("createdAt") > 0) Text(date.format(Date(item.optLong("createdAt"))), style = MaterialTheme.typography.bodySmall)
                Text(item.getString("message"))
                HorizontalDivider()
                if (item.optString("reply").isBlank()) Text("Awaiting office reply", color = MaterialTheme.colorScheme.onSurfaceVariant)
                else {
                    Text("Office reply", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                    Text(item.getString("reply"))
                    if (item.optLong("repliedAt") > 0) Text(date.format(Date(item.optLong("repliedAt"))), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private data class AlertOption(val key: String, val title: String)

private val alertOptions = listOf(
    AlertOption("opening", "Favourite slot openings"),
    AlertOption("deadline", "Cancellation deadlines"),
    AlertOption("match", "Match reminders"),
    AlertOption("activity", "Badges, streaks and milestones"),
    AlertOption("engagement", "Monthly recaps and comeback reminders"),
    AlertOption("feedback", "Office replies")
)

// Owned by the signed-in navigation session so leaving this page does not cancel a save.
internal class NotificationSettings(private val uid: String?) {
    private val changes = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    private var confirmed by mutableStateOf<Map<String, Boolean>?>(null)
    private var edits by mutableStateOf<Map<String, Boolean>>(emptyMap())
    var failed by mutableStateOf(false)
        private set
    val ready get() = confirmed != null
    fun checked(key: String) = edits[key] ?: confirmed?.get(key) ?: (key != "opening")

    fun observe(values: Map<String, Boolean>) {
        confirmed = values
    }

    fun toggle(key: String, value: Boolean) {
        edits = edits + (key to value)
        failed = false
        changes.trySend(Unit)
    }

    suspend fun saveChanges() {
        if (uid == null) return
        for (signal in changes) {
            val pending = edits
            if (pending.isEmpty()) continue
            val values = alertOptions.associate { it.key to checked(it.key) }
            try {
                ApiClient.memberRequest("save", JSONObject(values), uid)
                confirmed = values
                failed = false
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                failed = true
            }
            edits = edits.filter { (key, value) -> pending[key] != value }
        }
    }
}

@Composable
internal fun ProfileSwitch(
    label: String, value: String, icon: ImageVector, checked: Boolean,
    enabled: Boolean = true, onChange: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Row(
            Modifier.fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(48.dp).background(cs.primary.copy(alpha = .10f), CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(24.dp), tint = cs.primary)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
            }
            PreferenceToggle(label, checked, enabled, onChange)
        }
    }
}

@Composable
private fun PreferenceToggle(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val squash = remember { androidx.compose.animation.core.Animatable(1f) }
    val initial = remember { mutableStateOf(checked) }
    LaunchedEffect(checked) {
        if (initial.value != checked) {
            initial.value = checked
            squash.animateTo(.87f, androidx.compose.animation.core.tween(75))
            squash.animateTo(1f, androidx.compose.animation.core.spring(.55f, 500f))
        }
    }
    Switch(checked = checked, modifier = Modifier.graphicsLayer {
        scaleY = squash.value
        scaleX = 1f + (1f - squash.value) / 2f
    }.semantics { contentDescription = label },
        onCheckedChange = onChange, enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = cs.primary, checkedTrackColor = cs.primary.copy(alpha = .3f),
            uncheckedThumbColor = cs.onSurfaceVariant, uncheckedTrackColor = cs.outline
        ))
}

@Composable
internal fun NotificationPreferences(settings: NotificationSettings, back: () -> Unit) {
    ProfilePage("Notification preferences", back) {
        if (settings.failed) Text("Couldn’t save your change. Check your connection and try again.",
            color = MaterialTheme.colorScheme.error)
        Surface(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                alertOptions.forEachIndexed { index, option ->
                    if (index > 0) HorizontalDivider()
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(option.title, Modifier.weight(1f).padding(end = 12.dp),
                            style = MaterialTheme.typography.titleMedium)
                        PreferenceToggle(option.title, settings.checked(option.key), settings.ready) {
                            settings.toggle(option.key, it)
                        }
                    }
                }
            }
        }
        Text("Payment, refund and closure alerts stay on. Android notification permissions still apply.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfilePage(title: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(topBar = {
        TopAppBar(title = { Text(title, style = MaterialTheme.typography.titleLarge) },
            navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
            content = content)
    }
}

@Composable
internal fun OfficeScreen(profile: ProfileViewModel, back: () -> Unit) {
    val state by profile.uiState.collectAsState()
    ProfilePage("Contact office", back) {
        OfficeContacts(state.settings.takeIf { state.settingsReady })
    }
}

@Composable
internal fun OfficeContacts(office: com.example.laketownturf.data.repository.AppSettings?) {
        val context = LocalContext.current
        if (office == null) com.example.laketownturf.ui.components.ShimmerLoadingList(2)
        else {
            val contacts = listOf("Phone" to office.officePhone, "Email" to office.officeEmail).filter { it.second.isNotBlank() }
            if (contacts.isEmpty()) Text("Office contact details haven’t been added yet. Please check back later.")
            else Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                Column {
                    contacts.forEachIndexed { index, (label, value) ->
                        val phone = label == "Phone"
                        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 20.dp))
                        Row(Modifier.fillMaxWidth().clickable {
                            val intent = if (phone) Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", value, null))
                                else Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", value, null))
                            try { context.startActivity(intent) } catch (_: android.content.ActivityNotFoundException) {
                                android.widget.Toast.makeText(context, "No compatible app installed.", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (phone) Icons.Outlined.Phone else Icons.Outlined.Email, null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.padding(start = 16.dp)) {
                                Text(label, style = MaterialTheme.typography.titleMedium)
                                Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
}
