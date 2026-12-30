package com.example.laketownturf.ui.profile

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.laketownturf.data.api.ApiClient
import com.example.laketownturf.ui.components.LTTDangerButton
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.*

@Composable
internal fun DeleteAccount(onDeleted: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LTTDangerButton(
        text = "Delete account",
        onClick = { error = null; open = true },
        modifier = Modifier.fillMaxWidth(),
    )
    if (!open) return
    val uid = remember { FirebaseAuth.getInstance().currentUser?.uid } ?: return
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    AlertDialog(onDismissRequest = { if (!busy) open = false },
        title = { Text("Delete your account?") },
        text = {
            Column {
                Text("Deleting your account permanently removes your profile, favorites and feedback. This cannot be undone. Financial records may be retained for reconciliation.")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Press and hold the red “Delete permanently” button below for 3 seconds to continue.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { if (busy) 1f else progress.value },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                )
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { open = false }) { Text("Cancel") } },
        confirmButton = {
            Text(if (busy) "Deleting…" else "Delete permanently", color = MaterialTheme.colorScheme.error,
                modifier = Modifier.pointerInput(uid, busy) {
                    if (!busy) detectTapGestures(onPress = {
                        coroutineScope {
                            val hold = launch {
                                // Device animation speed must never shorten the destructive hold.
                                val start = android.os.SystemClock.elapsedRealtime()
                                while (true) {
                                    val elapsed = android.os.SystemClock.elapsedRealtime() - start
                                    if (elapsed >= 3000L) break
                                    progress.snapTo(elapsed / 3000f)
                                    delay(25L)
                                }
                                ensureActive()
                                scope.launch {
                                    busy = true
                                    try {
                                        ApiClient.memberRequest("deleteSelf", expectedUid = uid)
                                        open = false
                                        onDeleted()
                                    } catch (e: CancellationException) { throw e }
                                    catch (e: Exception) { error = if (e is IllegalStateException) e.message else "Could not confirm deletion. Check your connection." }
                                    finally { busy = false; progress.snapTo(0f) }
                                }
                            }
                            try { tryAwaitRelease() } finally { hold.cancelAndJoin(); progress.snapTo(0f) }
                        }
                    })
                }.padding(14.dp))
        },
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
