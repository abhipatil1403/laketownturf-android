package com.example.laketownturf.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun TurfBreak(state: HomeUiState, select: (LocalDate) -> Unit) {
    val date = state.selectedDate
    val calendar = state.calendar
    val special = calendar.dateOverrides[date.toString()]
    val kind = when {
        calendar.isMaintenanceActiveForDate(date) -> "maintenance"
        special == null -> "weekly"
        special.kind == "event" -> "event"
        else -> "holiday"
    }
    val (symbol, title, caption) = when (kind) {
        "event" -> Triple("🎪", "It’s society time!", "The turf is hosting a community event on this day.")
        "holiday" -> Triple("🪁", "Happy holiday!", "The turf is taking the day off. Enjoy the break!")
        "maintenance" -> Triple("🌱", "A little turf care", "We’re getting the pitch ready for your next match.")
        else -> Triple("😴", "Even the turf needs a rest", "It’s our weekly day off. Let’s plan your next game.")
    }
    val message = if (kind == "maintenance") calendar.maintenanceMessage else special?.message.orEmpty()
    val today = state.minute.toLocalDate()
    val next = (1L..6L).map { date.plusDays(it) }.firstOrNull {
        it < today.plusDays(7) && !calendar.isClosed(it) && !calendar.isMaintenanceActiveForDate(it)
    }
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surface, shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SubcomposeAsyncImage(model = "file:///android_asset/closures/$kind.webp",
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.widthIn(max = 312.dp).fillMaxWidth().aspectRatio(3f / 2f),
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Surface(color = colors.primaryContainer, shape = androidx.compose.foundation.shape.CircleShape) {
                            Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                                Text(symbol, fontSize = 54.sp, lineHeight = 64.sp)
                            }
                        }
                    }
                })
            Text(title, style = MaterialTheme.typography.titleLarge, color = colors.onSurface, textAlign = TextAlign.Center)
            Text(message.ifBlank { caption }, style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            if (next != null) {
                FilledTonalButton(onClick = { select(next) }) {
                    Text("View " + next.format(DateTimeFormatter.ofPattern("EEE, d MMM")) + " slots")
                }
            }
        }
    }
}
