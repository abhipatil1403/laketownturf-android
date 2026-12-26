package com.example.laketownturf.ui.profile

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.SubcomposeAsyncImage
import com.example.laketownturf.theme.PrimaryGreen
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.text.NumberFormat

private val mint = PrimaryGreen
private val pitch = Color(0xFF103D31)
private val pale = Color(0xFFCEE7DE)
private fun money(value: Double) = NumberFormat.getCurrencyInstance(Locale("en","IN")).apply {
    if (value % 1.0 == 0.0) maximumFractionDigits = 0
}.format(value)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(onNavigateBack: () -> Unit, viewModel: ProfileViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsState()
    val stats = state.stats
    val cs = MaterialTheme.colorScheme
    Scaffold(topBar = {
        TopAppBar(title = { Text("My activity", fontWeight = FontWeight.Bold) },
            navigationIcon = { IconButton(onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background))
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (state.loadingStats || state.statsFailed) {
                Text(if (state.statsFailed) "Couldn’t load your bookings. Reopen activity to retry." else "Loading activity…")
                return@Column
            }
            ActivityChart(stats)
            Text("All time", style = MaterialTheme.typography.titleLarge)
            Surface(shape = MaterialTheme.shapes.large, color = cs.surface) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val life = stats.lifetime
                    Metrics("Matches" to life.matches.toString(), "Pitch time" to life.duration)
                    Metrics("Guests" to life.guests.toString(), "Spent" to money(life.spent))
                    HorizontalDivider(color = cs.outlineVariant)
                    Metrics("Favourite day" to life.day, "Usual start" to life.time)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocalFireDepartment, null, tint = cs.secondary)
                        Spacer(Modifier.width(6.dp))
                        Text(if (stats.currentStreak == 0) "Play this week to start a streak"
                            else "${stats.currentStreak}-week streak", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            Text("Matches count once a confirmed slot ends. Attendance isn’t tracked.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Badges", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Text("${stats.unlockedBadges.size} / ${stats.badges.size} earned",
                    color = cs.primary, style = MaterialTheme.typography.labelLarge)
            }
            val badges = stats.badges.sortedWith(compareByDescending<Achievement> { it.unlocked }
                .thenByDescending { it.value.toFloat() / it.target })
            badges.forEach { BadgeRow(it) }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ActivityChart(stats: UserStats) {
    val months = stats.months.keys.toList()
    var selected by rememberSaveable { mutableIntStateOf(5) }
    val month = months[selected]
    val period = stats.months.getValue(month)
    val peak = stats.months.values.maxOf { it.matches }.coerceAtLeast(1)
    val full = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
    val short = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
    Surface(shape = RoundedCornerShape(24.dp), color = pitch, contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text(month.format(full), color = mint, style = MaterialTheme.typography.labelLarge)
            Text("${period.matches} " + if (period.matches == 1) "match" else "matches",
                style = MaterialTheme.typography.displayMedium)
            Text("${period.duration} on the pitch   ·   ${money(period.spent)} spent",
                color = pale, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                months.forEachIndexed { i, key ->
                    val count = stats.months.getValue(key).matches
                    val fraction by animateFloatAsState(count.toFloat() / peak, label = "Monthly matches")
                    val active = selected == i
                    val color = if (active) mint else pale
                    Column(Modifier.weight(1f).selectable(selected = active, onClick = { selected = i })
                        .semantics(mergeDescendants = true) { contentDescription = "${key.format(full)}, $count matches" },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$count", style = MaterialTheme.typography.labelMedium, color = color)
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.width(17.dp).height((3 + 70 * fraction).dp)
                            .background(if (active) mint else Color(0xFF528773), CircleShape))
                        Spacer(Modifier.height(8.dp))
                        Text(key.format(short), style = MaterialTheme.typography.labelSmall, color = color)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(if (period.matches == 0) "No finished matches this month. Tap a month to explore."
                else "Top day: ${period.day}   ·   ${period.guests} guest visits",
                color = pale, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Metrics(first: Pair<String, String>, second: Pair<String, String>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(first, second).forEach { (label, value) ->
            Column(Modifier.weight(1f)) {
                Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BadgeRow(badge: Achievement) {
    val cs = MaterialTheme.colorScheme
    val earned = badge.unlocked
    Surface(shape = MaterialTheme.shapes.large, color = if (earned) cs.primaryContainer else cs.surface) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            SubcomposeAsyncImage(model = "file:///android_asset/badges/${badge.asset}.webp",
                contentDescription = null, modifier = Modifier.size(68.dp).alpha(if (earned) 1f else .52f),
                error = {
                    val symbol = when (badge.asset) {
                        "first_booking" -> Icons.Rounded.SportsSoccer
                        "weekend_warrior" -> Icons.Rounded.CalendarMonth
                        "early_bird" -> Icons.Rounded.WbSunny
                        "night_owl" -> Icons.Rounded.NightsStay
                        "team_captain" -> Icons.Rounded.Groups
                        "regular_player" -> Icons.Rounded.MilitaryTech
                        else -> Icons.Rounded.EmojiEvents
                    }
                    Box(Modifier.fillMaxSize().background(pitch, CircleShape), contentAlignment = Alignment.Center) {
                        if (badge.asset.startsWith("bookings_")) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.ConfirmationNumber, null, Modifier.size(20.dp), tint = mint)
                                Text(badge.target.toString(), color = mint, fontWeight = FontWeight.Black,
                                    style = MaterialTheme.typography.titleLarge)
                            }
                        } else Icon(symbol, null, Modifier.size(34.dp), tint = mint)
                    }
                })
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(badge.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(badge.goal, style = MaterialTheme.typography.bodySmall)
                if (earned) {
                    Text("Earned", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LinearProgressIndicator(progress = { badge.value.toFloat() / badge.target },
                            modifier = Modifier.weight(1f), color = cs.primary, trackColor = cs.surfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Text("${badge.value}/${badge.target}", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
