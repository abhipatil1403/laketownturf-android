package com.example.laketownturf.ui.profile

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

@Composable
internal fun NotificationPreferences(back: () -> Unit) {
    val options = mapOf("opening" to "Favourite slot openings", "deadline" to "Cancellation deadlines",
        "match" to "Match reminders", "activity" to "Badges, streaks and milestones",
        "engagement" to "Monthly recaps and comeback reminders", "feedback" to "Office replies")
    var values by remember { mutableStateOf<Map<String, Boolean>?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        error = false
        try {
            val prefs = ApiClient.memberRequest("preferences").getJSONObject("preferences")
            values = options.keys.associateWith { prefs.optBoolean(it, true) }
        } catch (_: Exception) { error = true }
    }
    androidx.activity.compose.BackHandler(enabled = saving) {}
    ProfilePage("Notification preferences", { if (!saving) back() }) {
        if (error) Text("Couldn’t sync settings. Check your connection.", color = MaterialTheme.colorScheme.error)
        if (values == null) {
            if (error) TextButton(onClick = { attempt++ }) { Text("Retry") }
            else CircularProgressIndicator()
        }
        values?.let { current ->
            Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                    options.forEach { (key,label) ->
                        if (key != options.keys.first()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
                        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.titleMedium)
                            Switch(current.getValue(key), { values = current + (key to it) }, enabled = !saving)
                        }
                    }
                }
            }
            Text("Payment, refund and closure alerts stay on. Android notification permissions still apply.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !saving, onClick = {
                saving = true
                scope.launch {
                    try {
                        ApiClient.memberRequest("save", JSONObject(current))
                        back()
                    } catch (_: Exception) { error = true } finally { saving = false }
                }
            }) {
                if (saving) CircularProgressIndicator(Modifier.size(20.dp)) else Text("Save preferences")
            }
        }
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
