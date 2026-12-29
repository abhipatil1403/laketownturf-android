package com.example.laketownturf.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.*
import com.example.laketownturf.R

@Composable
fun TransactionResultDialog(
    success: Boolean?,
    title: String,
    message: String,
    pendingAction: String? = null,
    onRetry: (() -> Unit)? = null,
    onClose: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = { if (success == false) onClose() },
        properties = DialogProperties(
            dismissOnBackPress = success == false,
            dismissOnClickOutside = success == false
        )
    ) {
        // Size the window independently of the current animation, copy and actions.
        Surface(
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().height(264.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surface
        ) {
            Column(
                Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.fillMaxWidth().height(84.dp),
                    contentAlignment = Alignment.Center) {
                    if (success == null) {
                        CircularProgressIndicator(Modifier.size(44.dp))
                    } else key(success) {
                        val composition by rememberLottieComposition(
                            LottieCompositionSpec.RawRes(if (success) R.raw.success_animation else R.raw.failure_animation)
                        )
                        val progress by animateLottieCompositionAsState(
                            composition, iterations = 1, clipSpec = LottieClipSpec.Progress(0f, 0.80f)
                        )
                        if (composition == null) CircularProgressIndicator(Modifier.size(44.dp))
                        else LottieAnimation(composition, progress = { progress },
                            modifier = Modifier.requiredSize(if (success) 120.dp else 96.dp))
                    }
                }
                key(title, message) {
                    Column(
                        Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(title, style = MaterialTheme.typography.headlineSmall,
                            color = cs.onSurface, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        Text(message, style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
                val label = when (success) {
                    true -> "Done"
                    false -> "Close"
                    null -> pendingAction
                }
                if (label != null) {
                    Row(Modifier.fillMaxWidth().height(48.dp),
                        horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onClose) {
                            Text(label, color = if (success == false && onRetry == null) cs.error else cs.primary)
                        }
                        if (onRetry != null) {
                            Button(onClick = onRetry) { Text("Retry payment") }
                        }
                    }
                }
            }
        }
    }
}
