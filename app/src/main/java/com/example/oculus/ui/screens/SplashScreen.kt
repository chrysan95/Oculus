package com.example.oculus.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.oculus.BuildConfig
import com.example.oculus.R
import com.example.oculus.ui.components.GlowyDot
import com.example.oculus.ui.theme.Base
import com.example.oculus.ui.theme.Emphasis
import com.example.oculus.ui.theme.Lighter

@Composable
fun SplashScreen() {
    val t = rememberInfiniteTransition(label = "splash")
    val pulse by t.animateFloat(0.94f, 1.04f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse")
    val active by t.animateFloat(0f, 5f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "dots")

    Box(Modifier.fillMaxSize().background(Emphasis)) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painterResource(R.drawable.ic_oculus_mark), "Oculus",
                Modifier.size(130.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(5) { i ->
                    if (i == active.toInt() % 5) GlowyDot(size = 10.dp)
                    else Box(Modifier.size(7.dp).background(Lighter.copy(alpha = 0.35f), CircleShape))
                }
            }
        }
        Text(
            "v.${BuildConfig.VERSION_NAME}",
            color = Base,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp)
        )
    }
}
