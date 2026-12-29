package com.example.laketownturf.ui.profile

import androidx.compose.foundation.clickable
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
internal fun NotificationPreferences() {
    var open by remember { mutableStateOf(false) }
    Text("Notification preferences", style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 20.dp, vertical = 16.dp))
    if (!open) return
    val options = mapOf("opening" to "Favourite slot openings", "deadline" to "Cancellation deadlines",
        "match" to "Match reminders", "activity" to "Badges, streaks and milestones",
        "engagement" to "Monthly recaps and comeback reminders", "feedback" to "Office replies")
    var values by remember { mutableStateOf<Map<String, Boolean>?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        try {
            val prefs = ApiClient.memberRequest("preferences").getJSONObject("preferences")
            values = options.keys.associateWith { prefs.optBoolean(it, true) }
        } catch (_: Exception) { error = true }
    }
    AlertDialog(onDismissRequest = { if (!saving) open = false }, title = { Text("Notification preferences") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (error) Text("Couldn’t sync settings. Check your connection.", color = MaterialTheme.colorScheme.error)
                if (values == null && !error) CircularProgressIndicator()
                values?.let { current ->
                    options.forEach { (key,label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f))
                            Switch(current.getValue(key), { values = current + (key to it) }, enabled = !saving)
                        }
                    }
                    Text("Payment, refund and closure alerts stay on. Android notification permissions still apply.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }, confirmButton = {
            TextButton(enabled = values != null && !saving, onClick = {
                saving = true
                scope.launch {
                    try {
                        ApiClient.memberRequest("save", JSONObject(values!!))
                        open = false
                    } catch (_: Exception) { error = true } finally { saving = false }
                }
            }) { if (saving) CircularProgressIndicator(Modifier.size(20.dp)) else Text("Save") }
        }, dismissButton = { TextButton(enabled = !saving, onClick = { open = false }) { Text("Cancel") } })
}
