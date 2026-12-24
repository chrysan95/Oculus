package com.example.oculus.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.oculus.ui.components.Lightsaber
import com.example.oculus.ui.theme.Base
import com.example.oculus.ui.theme.Emphasis
import com.example.oculus.ui.theme.Lighter
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding

@Composable
fun ScanningScreen(image: Bitmap, onCancel: () -> Unit) {
    val bmp = remember(image) { image.asImageBitmap() }
    val t = rememberInfiniteTransition(label = "scan")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "saber")

    Box(Modifier.fillMaxSize().background(Emphasis), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth(0.75f), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(4.dp))) {
                Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(listOf(Base.copy(alpha = 0.85f), Lighter.copy(alpha = 0.4f), Color.White.copy(alpha = 0.1f)))
                    )
                )
            }
            Spacer(Modifier.height(16.dp))
            // Base track with a glowing lightsaber sliding along it
            BoxWithConstraints(Modifier.fillMaxWidth().height(8.dp).background(Base, CircleShape)) {
                val segment = maxWidth * 0.3f
                Lightsaber(lit = true, modifier = Modifier.width(segment).offset(x = (maxWidth - segment) * phase))
            }
            Spacer(Modifier.height(12.dp))
            Text("Reading your sheet…", color = Lighter, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(28.dp))
            Box(
                Modifier.clip(CircleShape).border(1.5.dp, Base, CircleShape)
                    .clickable(onClick = onCancel)
                    .padding(horizontal = 28.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text("Cancel", color = Base, style = MaterialTheme.typography.titleMedium) }
        }
    }
}
