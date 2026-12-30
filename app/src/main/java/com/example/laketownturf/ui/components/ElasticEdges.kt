package com.example.laketownturf.ui.components

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// Android 12+ already stretches scrollable Compose content at the boundary.
@Composable
internal fun Modifier.elasticEdges(): Modifier {
    if (android.os.Build.VERSION.SDK_INT >= 31) return this
    val limit = with(LocalDensity.current) { 22.dp.toPx() }
    var pull by remember { mutableFloatStateOf(0f) }
    val offset = animateFloatAsState(pull, spring(.72f, 560f), label = "Edge return")
    LaunchedEffect(pull) {
        if (pull != 0f) { delay(95); pull = 0f }
    }
    val connection = remember(limit) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f)
                    pull = (pull + available.y * .2f).coerceIn(-limit, limit)
                return Offset.Zero
            }
        }
    }
    return nestedScroll(connection).graphicsLayer { translationY = offset.value }
}
