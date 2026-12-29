package com.example.laketownturf.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.example.laketownturf.ui.components.LTTButton
import com.example.laketownturf.ui.components.SectionTabs
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.laketownturf.data.repository.FeedbackRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FeedbackScreen(cache: FeedbackCache, onNavigateBack: () -> Unit, thread: String? = null) {
    var history by rememberSaveable(thread) { mutableStateOf(thread != null) }
    val categories = listOf("Suggestion", "Issue", "Booking", "Other")
    var category by rememberSaveable { mutableStateOf(categories.first()) }
    var message by rememberSaveable { mutableStateOf("") }
    var sending by cache::sending
    var result by cache::result
    var slow by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(sending) {
        slow = false
        if (sending) {
            kotlinx.coroutines.delay(5000)
            slow = true
        }
    }
    val repository = remember { FeedbackRepository() }

    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(androidx.compose.ui.res.stringResource(com.example.laketownturf.R.string.feedback), fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        val tabs = listOf("Send feedback", "My feedback")
        val formScroll = rememberScrollState()
        val historyScroll = rememberScrollState()
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).padding(top = 10.dp)) {
            SectionTabs(tabs, if (history) tabs.last() else tabs.first()) { selected ->
                focus.clearFocus()
                history = selected == tabs.last()
            }
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .verticalScroll(if (history) historyScroll else formScroll).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) content@{
                if (history) {
                    FeedbackHistory(thread, cache)
                    return@content
                }
                Text("Help us improve Lake Town Turf. Your feedback goes directly to the admin team.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("What is it about?", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    categories.forEach { item ->
                        FilterChip(
                            enabled = !sending,
                            selected = category == item,
                            onClick = { category = item; result = null },
                            label = { Text(item) },
                        )
                    }
                }
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it.take(2000); result = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Your feedback") },
                    placeholder = { Text("Tell us what happened or what could be better…") },
                    colors = com.example.laketownturf.ui.components.lttFieldColors(),
                    minLines = 5,
                    shape = MaterialTheme.shapes.medium,
                    readOnly = sending,
                    isError = message.isNotEmpty() && message.trim().length < 5,
                    supportingText = {
                        Text(if (message.isNotEmpty() && message.trim().length < 5) "Enter at least 5 characters."
                            else "${message.length}/2000")
                    },
                )
                if (slow && sending) Text("Waiting for confirmation. You can leave this page without sending again.")
                result?.let { Text(it, color = if (it.startsWith("Thanks")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
                LTTButton(
                    text = "Send feedback",
                    isLoading = sending,
                    onClick = {
                        if (cache.sending) return@LTTButton
                        focus.clearFocus()
                        sending = true
                        result = null
                        cache.scope.launch {
                            try {
                                val response = repository.submit(category, message)
                                if (response.isSuccess) {
                                    cache.fetchedAt = -1L
                                    cache.revision++
                                    message = ""
                                    result = "Thanks — your feedback has been sent."
                                } else {
                                    result = com.example.laketownturf.utils.ErrorMessageHelper.getFriendlyMessage(response.exceptionOrNull())
                                }
                            } catch (_: Exception) {
                                result = "Could not send feedback. Please check your connection and try again."
                            } finally {
                                sending = false
                            }
                        }
                    },
                    enabled = !sending && message.trim().length >= 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
