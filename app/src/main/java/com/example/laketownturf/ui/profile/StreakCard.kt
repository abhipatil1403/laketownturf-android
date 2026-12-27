package com.example.laketownturf.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
    val protected = stats.recentWeeks.any { it.state == WeekState.PROTECTED }
    val label = when (last.state) {
        WeekState.PLAYED -> "This week counts. See you next week!"
        WeekState.PROTECTED -> "Week protected. Your streak stays where it is."
        else -> if (stats.currentStreak == 0) "Finish a match this week to start your streak."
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                stats.recentWeeks.forEach { week ->
                    val (icon, color) = when (week.state) {
                        WeekState.PLAYED -> Icons.Rounded.Check to mint
                        WeekState.PROTECTED -> Icons.Rounded.Shield to gold
                        WeekState.CURRENT -> Icons.Rounded.Schedule to Color.White
                        WeekState.MISSED -> Icons.Rounded.Remove to Color.White.copy(alpha = .55f)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, week.state.name.lowercase(), tint = color,
                            modifier = Modifier.size(30.dp).background(color.copy(alpha = .14f), CircleShape).padding(5.dp))
                        Spacer(Modifier.height(5.dp))
                        Text(if (week == last) "Now" else week.start.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)),
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (protected) Text("Shield · A protected week keeps your streak without adding a week.",
                style = MaterialTheme.typography.bodySmall, color = gold)
        }
    }
}
