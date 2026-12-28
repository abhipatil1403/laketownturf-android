package com.example.laketownturf.ui.profile

import androidx.compose.ui.res.stringResource as appString

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import java.time.LocalDate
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
private val pitch = Color(0xFF1E2025)
private val pale = Color(0xFFCDD0D8)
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
        TopAppBar(title = { Text(appString(com.example.laketownturf.R.string.my_activity), fontWeight = FontWeight.Bold) },
            navigationIcon = { IconButton(onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background))
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).wrapContentWidth().widthIn(max = 520.dp).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (state.loadingStats || state.statsFailed) {
                Text(if (state.statsFailed) "Couldn’t load your bookings. Reopen activity to retry." else "Loading activity…")
                return@Column
            }
            StreakCard(stats)
            ActivityChart(stats)
            Text("All time", style = MaterialTheme.typography.titleLarge)
            Surface(shape = MaterialTheme.shapes.large, color = cs.surface) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val life = stats.lifetime
                    Metrics("Matches" to life.matches.toString(), "Pitch time" to life.duration)
                    Metrics("Guests" to life.guests.toString(), "Spent" to money(life.spent))
                    HorizontalDivider(color = cs.outlineVariant)
                    Metrics("Favorite day" to life.day, "Usual start" to life.time)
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
            BadgeGrid(badges)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ActivityChart(stats: UserStats) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val lastMonth = java.time.YearMonth.from(stats.today).minusMonths(page * 3L)
    val months = listOf(lastMonth.minusMonths(2), lastMonth.minusMonths(1), lastMonth)
    val start = months.first().atDay(1)
    val end = minOf(lastMonth.atEndOfMonth(), stats.today)
    val days = stats.daily.filterKeys { it in start..end }
    var picked by rememberSaveable(page, stats.today) { mutableStateOf<String?>(null) }
    val selected = picked?.let { LocalDate.parse(it) }?.takeIf { it in start..end }
        ?: days.keys.maxOrNull() ?: end
    val detail = days[selected]
    val shades = listOf(Color(0xFF383B43), Color(0xFF388665), Color(0xFF52BE88),
        Color(0xFF80E99D), Color(0xFFCEFF92))
    val short = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
    val full = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
    val total = days.values.sumOf { it.matches }
    Surface(shape = RoundedCornerShape(24.dp), color = pitch, contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${start.format(short)} – ${end.format(short)}",
                        color = pale, style = MaterialTheme.typography.labelMedium)
                    Text("$total " + if (total == 1) "match" else "matches",
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("${days.size} active " + if (days.size == 1) "day" else "days",
                        color = pale, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { page++ }, enabled = page < 3 || stats.daily.keys.any { it < start }) {
                    Icon(Icons.Rounded.ChevronLeft, "Previous three months")
                }
                IconButton(onClick = { page-- }, enabled = page > 0) {
                    Icon(Icons.Rounded.ChevronRight, "Next three months")
                }
            }
            Spacer(Modifier.height(18.dp))
            val monthName = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
            // Each month owns its partial weeks. A gap always separates adjacent months.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val gap = 6.dp
                val monthWeeks = months.associateWith { (it.atDay(1).dayOfWeek.value - 1 + it.lengthOfMonth() + 6) / 7 }
                // Keep seven rows at the same height even when a month needs a sixth week.
                val density = androidx.compose.ui.platform.LocalDensity.current
                val available = constraints.maxWidth - with(density) { gap.roundToPx() } * (months.size - 1)
                val rowHeight = with(density) { (available / 15).coerceAtLeast(1).toDp() }
                val cellSize = with(density) {
                    (available / monthWeeks.values.sum().coerceAtLeast(15)).coerceAtLeast(1).toDp()
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)) {
                    months.forEach { month ->
                        val offset = month.atDay(1).dayOfWeek.value - 1
                        val weeks = monthWeeks.getValue(month)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            repeat(7) { weekday ->
                                Row(Modifier.height(rowHeight), verticalAlignment = Alignment.CenterVertically) {
                                    repeat(weeks) { week ->
                                        val number = week * 7 + weekday + 1 - offset
                                        val cell = Modifier.size(cellSize)
                                        if (number !in 1..month.lengthOfMonth() || month.atDay(number) > end) {
                                            Spacer(cell)
                                        } else {
                                            val date = month.atDay(number)
                                            val count = days[date]?.matches ?: 0
                                            val active = date == selected
                                            val shape = RoundedCornerShape(3.dp)
                                            Box(cell.selectable(selected = active, onClick = { picked = date.toString() })
                                                .semantics { contentDescription = "${date.format(full)}, $count matches" }
                                                .padding(1.25.dp).background(shades[count.coerceAtMost(4)], shape)
                                                .then(if (active) Modifier.border(1.5.dp, Color.White, shape) else Modifier))
                                        }
                                    }
                                }
                            }
                            Text(month.format(monthName), Modifier.padding(top = 6.dp),
                                style = MaterialTheme.typography.labelMedium, color = pale, maxLines = 1)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
                Text("0", color = pale, style = MaterialTheme.typography.labelSmall)
                shades.forEach { Box(Modifier.size(11.dp).background(it, RoundedCornerShape(3.dp))) }
                Text("4+ matches", color = pale, style = MaterialTheme.typography.labelSmall)
            }
            HorizontalDivider(color = Color.White.copy(alpha = .14f))
            Spacer(Modifier.height(12.dp))
            Text(selected.format(full), style = MaterialTheme.typography.titleSmall, color = Color.White)
            Text(if (detail == null) "No finished matches" else
                "${detail.matches} ${if (detail.matches == 1) "match" else "matches"}  ·  ${detail.duration}  ·  ${money(detail.spent)}",
                style = MaterialTheme.typography.bodyMedium, color = pale)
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
private fun BadgeGrid(badges: List<Achievement>) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        badges.chunked(4).forEach { group ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.forEach { badge ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .clickable { selected = badge.asset }
                        .clearAndSetSemantics {
                            contentDescription = badge.title + if (badge.unlocked) ", earned" else ", ${badge.value} of ${badge.target}"
                            onClick("View badge") { selected = badge.asset; true }
                        }.padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        BadgeArt(badge, Modifier.fillMaxWidth().aspectRatio(1f).alpha(if (badge.unlocked) 1f else .6f))
                        Spacer(Modifier.height(9.dp))
                        LinearProgressIndicator(progress = { badge.progress },
                            modifier = Modifier.fillMaxWidth(.84f).height(4.dp).clip(CircleShape),
                            color = cs.primary, trackColor = cs.outlineVariant, drawStopIndicator = {})
                    }
                }
                repeat(4 - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    badges.find { it.asset == selected }?.let { badge ->
        Dialog(onDismissRequest = { selected = null }) {
            Surface(shape = RoundedCornerShape(28.dp), color = cs.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = { selected = null }, modifier = Modifier.align(Alignment.End)) {
                        Icon(Icons.Rounded.Close, "Close badge")
                    }
                    BadgeArt(badge, Modifier.size(156.dp))
                    Spacer(Modifier.height(20.dp))
                    Text(badge.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center)
                    Text(badge.goal, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(20.dp))
                    LinearProgressIndicator(progress = { badge.progress }, modifier = Modifier.fillMaxWidth(.8f),
                        color = cs.primary, trackColor = cs.outlineVariant, drawStopIndicator = {})
                    Text(if (badge.unlocked) "Earned" else "${badge.value} / ${badge.target}",
                        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, color = cs.primary)
                }
            }
        }
    }
}

@Composable
private fun BadgeArt(badge: Achievement, modifier: Modifier) {
    SubcomposeAsyncImage(model = "file:///android_asset/badges/${badge.asset}.webp",
            contentDescription = null, modifier = modifier,
            error = { Icon(Icons.Rounded.EmojiEvents, null, tint = MaterialTheme.colorScheme.primary) })
}
