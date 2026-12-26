package com.example.laketownturf.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.laketownturf.theme.PrimaryGreen

@Composable
fun TurfHeader(title: String, kicker: String = "LAKE TOWN TURF") {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
            .background(Brush.horizontalGradient(listOf(Color(0xFF103B2D), Color(0xFF08734F))))
            .drawBehind {
                val pivot = Offset(size.width * .88f, size.height * .52f)
                val ink = PrimaryGreen.copy(alpha = .27f)
                val stroke = 1.5.dp.toPx()
                val unit = 32.dp.toPx()
                rotate(-24f, pivot) {
                    drawRect(ink, pivot - Offset(unit * 2, unit * 3), Size(unit * 4, unit * 6), style = Stroke(stroke))
                    drawLine(ink, pivot - Offset(unit * 2, 0f), pivot + Offset(unit * 2, 0f), stroke)
                    drawCircle(ink, unit, pivot, style = Stroke(stroke))
                    drawCircle(PrimaryGreen, 3.dp.toPx(), pivot)
                }
            }.padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Text(kicker, style = MaterialTheme.typography.labelMedium, letterSpacing = 1.6.sp, color = PrimaryGreen)
        Spacer(Modifier.height(4.dp))
        Text(title, style = MaterialTheme.typography.headlineLarge, color = Color.White)
    }
}
