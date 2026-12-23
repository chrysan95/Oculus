package com.example.oculus.ui.theme

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

// ini buat yg raised ndelep look gitu lah pokoke
fun Modifier.neu(shape: Shape, elevation: Dp = 6.dp): Modifier = this
    .dropShadow(shape, Shadow(radius = elevation * 2, color = Color.White, offset = DpOffset(-elevation, -elevation)))
    .dropShadow(shape, Shadow(radius = elevation * 2, color = Darker.copy(alpha = 0.25f), offset = DpOffset(elevation, elevation)))
    .background(Background, shape)

fun Modifier.neuPressed(shape: Shape): Modifier = this
    .background(Background, shape)
    .innerShadow(shape, Shadow(radius = 6.dp, color = Darker.copy(alpha = 0.25f), offset = DpOffset(3.dp, 3.dp)))
    .innerShadow(shape, Shadow(radius = 6.dp, color = Color.White, offset = DpOffset((-3).dp, (-3).dp)))