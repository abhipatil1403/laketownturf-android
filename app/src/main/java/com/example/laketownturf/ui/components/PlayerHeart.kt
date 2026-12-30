package com.example.laketownturf.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp

@Composable
internal fun PlayerHeart(saved: Boolean) {
    val fill by androidx.compose.animation.core.animateFloatAsState(if (saved) 1f else 0f,
        androidx.compose.animation.core.tween(380), label = "Heart level")
    val color = MaterialTheme.colorScheme.primary
    Box(Modifier.size(24.dp).drawBehind {
        if (fill > .65f && fill < 1f) {
            val t = (fill - .65f) / .35f
            for (x in listOf(.22f, .72f)) drawCircle(color, 2.dp.toPx() * (1 - t),
                androidx.compose.ui.geometry.Offset(size.width*x, size.height*(.25f - .55f*t)))
        }
    }) {
        Icon(Icons.Outlined.FavoriteBorder, if (saved) "Remove from favorites" else "Add to favorites",
            tint = if (saved) color else MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Filled.Favorite, null, Modifier.drawWithContent {
            clipRect(top = size.height * (1f - fill)) { this@drawWithContent.drawContent() }
        }, tint = color)
    }
}
