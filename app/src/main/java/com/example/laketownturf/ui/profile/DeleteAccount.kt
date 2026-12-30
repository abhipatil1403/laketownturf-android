package com.example.laketownturf.ui.profile

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.laketownturf.data.api.ApiClient
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.*

@Composable
internal fun DeleteAccount(onDeleted: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    TextButton(onClick = { error = null; open = true }, modifier = Modifier.fillMaxWidth()) {
        Text("Delete account", color = MaterialTheme.colorScheme.error)
    }
    if (!open) return
    val uid = remember { FirebaseAuth.getInstance().currentUser?.uid } ?: return
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    AlertDialog(onDismissRequest = { if (!busy) open = false },
        title = { Text("Delete your account?") },
        text = {
            Column {
                Text("This permanently removes your profile, favorites and feedback. Financial records are retained for reconciliation. Sign in again first if your session is older than 10 minutes.")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.height(12.dp))
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator(progress = { progress.value }, modifier = Modifier.fillMaxWidth())
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { open = false }) { Text("Cancel") } },
        confirmButton = {
            Text(if (busy) "Deleting…" else "Hold 2s to delete", color = MaterialTheme.colorScheme.error,
                modifier = Modifier.pointerInput(uid, busy) {
                    if (!busy) detectTapGestures(onPress = {
                        coroutineScope {
                            val hold = launch {
                                // Device animation speed must never shorten the destructive hold.
                                val start = android.os.SystemClock.elapsedRealtime()
                                while (true) {
                                    val elapsed = android.os.SystemClock.elapsedRealtime() - start
                                    if (elapsed >= 2000L) break
                                    progress.snapTo(elapsed / 2000f)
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
        })
}
