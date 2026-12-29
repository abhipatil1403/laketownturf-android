package com.example.laketownturf.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import com.example.laketownturf.data.repository.SettingsRepository
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

@Composable
internal fun FeedbackHistory(thread: String?) {
    var items by remember(thread) { mutableStateOf<List<JSONObject>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt, thread) {
        failed = false
        try {
            val data = ApiClient.memberRequest("history").getJSONArray("items")
            items = List(data.length()) { data.getJSONObject(it) }.sortedByDescending { it.optString("id") == thread }
        } catch (_: Exception) { failed = true }
    }
    if (failed) TextButton(onClick = { attempt++ }) { Text("Couldn’t load feedback. Retry") }
    else if (items == null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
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

private data class AlertOption(val key: String, val title: String, val icon: ImageVector)

private val alertOptions = listOf(
    AlertOption("opening", "Favourite slot openings", Icons.Outlined.Star),
    AlertOption("deadline", "Cancellation deadlines", Icons.Outlined.Schedule),
    AlertOption("match", "Match reminders", Icons.Outlined.Event),
    AlertOption("activity", "Badges, streaks and milestones", Icons.Outlined.EmojiEvents),
    AlertOption("engagement", "Monthly recaps and comeback reminders", Icons.Outlined.Insights),
    AlertOption("feedback", "Office replies", Icons.Outlined.ChatBubbleOutline)
)

// Owned by the signed-in navigation session so leaving this page does not cancel a save.
internal class NotificationSettings(private val uid: String?) {
    private val changes = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    private var confirmed by mutableStateOf<Map<String, Boolean>?>(null)
    private var edits by mutableStateOf<Map<String, Boolean>>(emptyMap())
    var failed by mutableStateOf(false)
        private set
    val ready get() = confirmed != null
    fun checked(key: String) = edits[key] ?: confirmed?.get(key) ?: true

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
            Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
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
            Switch(checked = checked, onCheckedChange = null, enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = cs.primary, checkedTrackColor = cs.primary.copy(alpha = .3f),
                    uncheckedThumbColor = cs.onSurfaceVariant, uncheckedTrackColor = cs.outline
                ))
        }
    }
}

@Composable
internal fun NotificationPreferences(settings: NotificationSettings, back: () -> Unit) {
    ProfilePage("Notification preferences", back) {
        if (settings.failed) Text("Couldn’t save your change. Check your connection and try again.",
            color = MaterialTheme.colorScheme.error)
        alertOptions.forEach { option ->
            val checked = settings.checked(option.key)
            ProfileSwitch(option.title, if (checked) "On" else "Off", option.icon, checked, settings.ready) {
                settings.toggle(option.key, it)
            }
        }
        Text("Payment, refund and closure alerts stay on. Android notification permissions still apply.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfilePage(title: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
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
internal fun OfficeScreen(back: () -> Unit) {
    val context = LocalContext.current
    val settings by remember { SettingsRepository().observeSettings() }.collectAsState(initial = null)
    ProfilePage("Contact office", back) {
        val office = settings
        if (office == null) CircularProgressIndicator()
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
}
