package com.example.oculus.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.oculus.ui.theme.Barlow
import com.example.oculus.ui.theme.Base
import com.example.oculus.ui.theme.Darker
import com.example.oculus.ui.theme.Emphasis
import com.example.oculus.ui.theme.Lighter

/** Card-style guide used by "How Oculus works" (dark) and "Keyboard Guide" (light). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideDialog(title: String, rows: List<Pair<String, String>>, dark: Boolean, onDismiss: () -> Unit) {
    val bg = if (dark) Emphasis else Lighter
    val fg = if (dark) Lighter else Darker
    val line = if (dark) Base else Darker
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(16.dp), color = bg) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    title,
                    color = fg, fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 30.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                )
                rows.forEach { (k, d) ->
                    Row(
                        Modifier.fillMaxWidth()
                            .border(1.dp, line, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            k, color = fg, fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                            modifier = Modifier.widthIn(min = 56.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            d, color = fg, fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                            textAlign = TextAlign.End, modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
