package com.example.laketownturf.ui.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.laketownturf.R
import com.example.laketownturf.theme.*

@Composable
fun TurfLanding(onStart: () -> Unit) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(680)) }
    val night = Color(0xFF0C0D10)
    Box(Modifier.fillMaxSize().background(night)) {
        Box(Modifier.matchParentSize().graphicsLayer {
            scaleX = 1f + .055f * (1 - reveal.value)
            scaleY = scaleX
        }) {
            PitchArtwork()
            AsyncImage(model = "file:///android_asset/turf_hero.webp", contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to night.copy(alpha = .82f), .23f to Color.Transparent,
            .40f to night.copy(alpha = .12f), .65f to night.copy(alpha = .9f), .91f to night
        )))
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val available = maxHeight
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = available).padding(horizontal = 24.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(painterResource(R.drawable.logo), null, Modifier.size(68.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Lake Town Turf", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = Color.White)
                }
                Column(Modifier.fillMaxWidth().padding(top = 76.dp).graphicsLayer {
                    translationY = (1f - reveal.value) * 24.dp.toPx()
                    alpha = .45f + .55f * reveal.value
                }, horizontalAlignment = Alignment.CenterHorizontally) {
                    val title = MaterialTheme.typography.displayLarge.copy(
                        fontSize = if (available < 650.dp) 43.sp else 50.sp,
                        lineHeight = if (available < 650.dp) 48.sp else 55.sp, letterSpacing = (-1.8).sp)
                    Text("Your squad.", style = title, color = Color.White)
                    Text("Your turf.", style = title, color = PrimaryGreen)
                    Spacer(Modifier.height(12.dp))
                    Text("Pick a slot, invite your team and meet on the pitch.",
                        style = MaterialTheme.typography.bodyLarge, color = Color(0xFFE1E2E5),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(max = 330.dp))
                    Spacer(Modifier.height(28.dp))
                    Button(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp),
                        shape = MaterialTheme.shapes.large,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen, contentColor = night)) {
                        Text("Get started", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null)
                    }
                }
            }
        }
    }
}

@Composable
private fun PitchArtwork() {
    Canvas(Modifier.fillMaxSize()) {
        val pitch = Offset(size.width * .55f, size.height * .34f)
        val w = size.width.coerceAtMost(size.height * .82f) * .87f
        val h = w * 1.55f
        val line = Color(0xFFBCFFDB).copy(alpha = .67f)
        val stroke = Stroke(1.5.dp.toPx())
        drawRect(Brush.radialGradient(listOf(Color(0xFF46494E), Color(0xFF141519)), pitch, w))
        rotate(-24f, pitch) {
            for (i in -8..8 step 2) {
                drawRect(Color.White.copy(alpha = .045f), pitch + Offset(-w, h * i / 12), Size(w * 2, h / 12))
            }
            drawRect(line, pitch - Offset(w / 2, h / 2), Size(w, h), style = stroke)
            drawLine(line, pitch - Offset(w / 2, 0f), pitch + Offset(w / 2, 0f), stroke.width)
            drawCircle(line, w * .16f, pitch, style = stroke)
            drawCircle(line, 3.dp.toPx(), pitch)
            for (side in listOf(-1f, 1f)) {
                val y = if (side < 0) -h / 2 else h / 2 - h * .16f
                drawRect(line, pitch + Offset(-w * .29f, y), Size(w * .58f, h * .16f), style = stroke)
            }
            val players = listOf(-.29f to .16f, .21f to .08f, -.10f to -.08f,
                .34f to -.17f, -.32f to -.23f, .05f to -.28f, .06f to .25f)
            players.forEachIndexed { index, (x, y) ->
                val point = pitch + Offset(w * x, h * y)
                drawCircle(Color.Black.copy(alpha = .32f), 9.dp.toPx(), point + Offset(1f, 6f))
                drawCircle(if (index % 2 == 0) PrimaryGreen else AmberCTA, 8.dp.toPx(), point)
                drawCircle(Color.White, 8.dp.toPx(), point, style = stroke)
            }
            val route = Path().apply {
                moveTo(pitch.x - w * .10f, pitch.y - h * .08f)
                quadraticBezierTo(pitch.x - w * .12f, pitch.y - h * .26f, pitch.x + w * .05f, pitch.y - h * .28f)
            }
            drawPath(route, Color.White, style = Stroke(2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))))
        }
    }
}
