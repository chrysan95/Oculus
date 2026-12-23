package com.example.oculus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.example.oculus.ui.theme.Darker

/** Gradient from the Figma "glowy" specs (stops 0 / 26 / 50 / 74 / 100 %). */
val SaberBrush = Brush.horizontalGradient(
    0f to Color(0xFFFFEAEB).copy(alpha = 0.84f),
    0.26f to Color(0xFFFFFADD),
    0.5f to Color(0xFFF2F2F2),
    0.74f to Color(0xFFEEFFF6),
    1f to Color(0xFFD5E7FF).copy(alpha = 0.84f)
)

val SaberOff = Color(0xFF2C3557)

/** Glowy lightsaber: drop shadow X-2 blur 11.5 #FFFFFF 56 %, inner shadow Y1 blur 2 #5A56B2. */
@Composable
fun Lightsaber(lit: Boolean, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val shape = CircleShape
    if (lit) {
        Box(
            modifier.height(height)
                .dropShadow(shape, Shadow(radius = 11.5.dp, color = Color.White.copy(alpha = 0.56f), offset = DpOffset((-2).dp, 0.dp)))
                .background(SaberBrush, shape)
                .innerShadow(shape, Shadow(radius = 2.dp, color = Darker, offset = DpOffset(0.dp, 1.dp)))
        )
    } else {
        Box(modifier.height(height).background(SaberOff, shape))
    }
}

/** Glowy dot: drop shadow blur 13.4 #FFFFFF 28 %, inner shadow Y1 blur 3.6 #5A56B2. */
@Composable
fun GlowyDot(modifier: Modifier = Modifier, size: Dp = 10.dp) {
    val shape = CircleShape
    Box(
        modifier.size(size)
            .dropShadow(shape, Shadow(radius = 13.4.dp, color = Color.White.copy(alpha = 0.28f)))
            .background(SaberBrush, shape)
            .innerShadow(shape, Shadow(radius = 3.6.dp, color = Darker, offset = DpOffset(0.dp, 1.dp)))
    )
}
