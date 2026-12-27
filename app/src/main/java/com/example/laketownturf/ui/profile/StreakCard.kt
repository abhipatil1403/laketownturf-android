package com.example.laketownturf.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun StreakCard(stats: UserStats, modifier: Modifier = Modifier) {
    val gold = Color(0xFFFFCB76)
    val mint = Color(0xFF91F4B7)
    val last = stats.recentWeeks.last()
    var selectedStart by remember(last.start) { mutableStateOf(last.start) }
    val selected = stats.recentWeeks.first { it.start == selectedStart }
    val shortDate = remember { DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH) }
    val styles = mapOf(
        WeekState.PLAYED to Triple(Icons.Rounded.Verified, mint, "Completed"),
        WeekState.PROTECTED to Triple(Icons.Rounded.Shield, gold, "Protected"),
        WeekState.CURRENT to Triple(Icons.Rounded.Flag, Color(0xFF99DAFF), "In progress"),
        WeekState.MISSED to Triple(Icons.Rounded.EventBusy, Color(0xFFC0CBC7), "No match")
    )
    val label = when (selected.state) {
        WeekState.PLAYED -> {
            val count = (0L..6L).sumOf { stats.daily[selected.start.plusDays(it)]?.matches ?: 0 }
            if (count == 1) "1 match completed. This week counts toward your streak."
            else "$count matches completed. This week counts once."
        }
        WeekState.PROTECTED -> "Your streak stayed safe without adding a week."
        WeekState.MISSED -> "No completed match was recorded for this week."
        WeekState.CURRENT -> if (stats.currentStreak == 0) "Finish a match by Sunday to start your streak."
            else "Finish a match by Sunday to keep your streak going."
    }
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, contentColor = Color.White) {
        Column(Modifier.background(Brush.linearGradient(listOf(Color(0xFF064C38), Color(0xFF102B29))))
            .padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = gold, modifier = Modifier.size(38.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Weekly streak", style = MaterialTheme.typography.labelLarge, color = mint)
                    Text("${stats.currentStreak} " + if (stats.currentStreak == 1) "week" else "weeks",
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Best", style = MaterialTheme.typography.labelMedium, color = gold)
                    Text(stats.bestStreak.toString(), style = MaterialTheme.typography.titleLarge)
                }
            }
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                stats.recentWeeks.forEach { week ->
                    val (icon, color, description) = styles.getValue(week.state)
                    val active = selected == week
                    val date = week.start.format(shortDate)
                    Column(
                        Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                            .selectable(active, role = Role.Tab) { selectedStart = week.start }
                            .semantics { contentDescription = "Week of $date, $description" }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val filled = week.state == WeekState.PLAYED
                        Box(Modifier.size(40.dp)
                            .then(if (active) Modifier.border(2.dp, color, CircleShape) else Modifier)
                            .padding(4.dp)
                            .background(if (filled) color else color.copy(alpha = .14f), CircleShape),
                            contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = if (filled) Color(0xFF064C38) else color,
                                modifier = Modifier.size(21.dp))
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(if (week == last) "Now" else date, style = MaterialTheme.typography.labelSmall,
                            color = if (active) color else Color.White, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = .16f))
            val (icon, color, status) = styles.getValue(selected.state)
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("$status · ${selected.start.format(shortDate)} – ${selected.start.plusDays(6).format(shortDate)}",
                        color = color, style = MaterialTheme.typography.labelLarge)
                }
                Text(label, style = MaterialTheme.typography.bodyMedium)
                Text("Tap a week for details", style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = .75f))
            }
        }
    }
}
