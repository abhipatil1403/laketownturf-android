package com.example.laketownturf.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.*
import com.example.laketownturf.R

@Composable
fun TransactionResultDialog(success: Boolean?, title: String, message: String, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (success == false) onClose() },
        icon = {
            if (success == null) {
                CircularProgressIndicator(Modifier.size(44.dp), color = cs.primary)
            } else key(success) {
                val composition by rememberLottieComposition(
                    LottieCompositionSpec.RawRes(if (success) R.raw.success_animation else R.raw.failure_animation)
                )
                val progress by animateLottieCompositionAsState(
                    composition, iterations = 1, clipSpec = LottieClipSpec.Progress(0f, 0.80f)
                )
                if (composition == null) CircularProgressIndicator(Modifier.size(44.dp))
                else LottieAnimation(composition, progress = { progress },
                    modifier = Modifier.size(if (success) 120.dp else 96.dp))
            }
        },
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            if (success != null) TextButton(onClick = onClose) {
                Text(if (success) "Done" else "Close", color = if (success) cs.primary else cs.error)
            }
        },
        containerColor = cs.surface,
        titleContentColor = cs.onSurface,
        textContentColor = cs.onSurfaceVariant
    )
}
