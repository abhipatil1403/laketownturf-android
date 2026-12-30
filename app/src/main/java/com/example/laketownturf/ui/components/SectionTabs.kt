package com.example.laketownturf.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun SectionTabs(labels: List<String>, selected: String, onSelected: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    BoxWithConstraints(
        Modifier.fillMaxWidth().selectableGroup().padding(bottom = 10.dp).background(cs.surface, RoundedCornerShape(18.dp)).padding(3.dp)
    ) {
        val width = maxWidth / labels.size
        val offset = androidx.compose.animation.core.animateDpAsState(
            width * labels.indexOf(selected).coerceAtLeast(0), label = "Selected tab")
        Box(Modifier.matchParentSize().offset { androidx.compose.ui.unit.IntOffset(offset.value.roundToPx(), 0) }
            .wrapContentWidth(Alignment.Start).width(width).background(cs.primary.copy(alpha = .14f), RoundedCornerShape(15.dp)))
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { label ->
                val active = label == selected
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp)
                        .selectable(selected = active, role = Role.Tab, indication = null,
                            interactionSource = remember { MutableInteractionSource() }) { onSelected(label) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) cs.primary else cs.onSurfaceVariant)
                }
            }
        }
    }
}
