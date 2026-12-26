package com.example.laketownturf.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.laketownturf.data.repository.FeedbackRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackScreen(onNavigateBack: () -> Unit) {
    val categories = listOf("Suggestion", "Issue", "Booking", "Other")
    var category by remember { mutableStateOf(categories.first()) }
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val repository = remember { FeedbackRepository() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Send feedback") },
                navigationIcon = { IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Help us improve Lake Town Turf. Your feedback goes directly to the admin team.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("What is it about?", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                categories.forEachIndexed { index, item ->
                    SegmentedButton(
                        selected = category == item,
                        onClick = { category = item },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = categories.size),
                    ) { Text(item) }
                }
            }
            OutlinedTextField(
                value = message,
                onValueChange = { message = it.take(2000); result = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Your feedback") },
                placeholder = { Text("Tell us what happened or what could be better…") },
                minLines = 5,
                supportingText = { Text("${message.length}/2000") },
            )
            result?.let { Text(it, color = if (it.startsWith("Thanks")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
            Button(
                onClick = {
                    sending = true
                    result = null
                    scope.launch {
                        val response = repository.submit(category, message)
                        sending = false
                        if (response.isSuccess) { message = ""; result = "Thanks — your feedback has been sent." }
                        else result = response.exceptionOrNull()?.message ?: "Could not send feedback. Please try again."
                    }
                },
                enabled = !sending && message.trim().length >= 5,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (sending) { CircularProgressIndicator(modifier = Modifier.height(20.dp), strokeWidth = 2.dp) }
                else { Text("Send feedback") }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
