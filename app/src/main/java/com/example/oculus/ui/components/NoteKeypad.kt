package com.example.oculus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.oculus.ui.theme.Barlow
import com.example.oculus.ui.theme.Base
import com.example.oculus.ui.theme.Darker
import com.example.oculus.ui.theme.Emphasis

enum class PadAction { NOTE, FLAT, SHARP, UP, DOWN, HOLD, EIGHTH, SIXTEENTH, LEFT, RIGHT, BACK, HIDE }

data class PadKey(val label: String, val action: PadAction, val value: String = "")

private val PadBg = Color(0xFFEEF1FA)
private val SoftKey = Color(0xFFD3CEFC)
private val DeleteKey = Color(0xFF8379D6)

@Composable
fun NoteKeypad(
    numbers: Boolean,
    onKey: (PadKey) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Set<PadAction> = PadAction.entries.toSet(),
    highlighted: Set<PadAction> = emptySet()
) {
    val notes = if (numbers) listOf("1", "2", "3", "4", "5", "6", "7", "0")
    else listOf("C", "D", "E", "F", "G", "A", "B", "R")
    fun n(i: Int) = PadKey(notes[i], PadAction.NOTE, notes[i])
    val grid = listOf(
        listOf(n(0), n(1), n(2), PadKey("♭", PadAction.FLAT), PadKey("↑", PadAction.UP)),
        listOf(n(3), n(4), n(5), PadKey("#", PadAction.SHARP), PadKey("↓", PadAction.DOWN)),
        listOf(n(6), n(7), PadKey("-/·", PadAction.HOLD), PadKey("♪", PadAction.EIGHTH), PadKey("♬", PadAction.SIXTEENTH))
    )
    Column(
        modifier.fillMaxWidth().background(PadBg).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PadButton(PadKey("←", PadAction.LEFT), SoftKey, Base, onKey, enabled, highlighted, Icons.AutoMirrored.Rounded.ArrowBack)
            PadButton(PadKey("→", PadAction.RIGHT), SoftKey, Base, onKey, enabled, highlighted, Icons.AutoMirrored.Rounded.ArrowForward)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.weight(1f))
            PadButton(PadKey("⌫", PadAction.BACK), DeleteKey, Color.White, onKey, enabled, highlighted, Icons.AutoMirrored.Outlined.Backspace)
        }
        grid.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { k -> PadButton(k, PadBg, if (k.action == PadAction.NOTE) Emphasis else Darker, onKey, enabled, highlighted) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(4) { Spacer(Modifier.weight(1f)) }
            PadButton(PadKey("⌄", PadAction.HIDE), SoftKey, Base, onKey, enabled, highlighted, Icons.Rounded.KeyboardArrowDown)
        }
    }
}

@Composable
private fun RowScope.PadButton(
    k: PadKey, bg: Color, fg: Color, onKey: (PadKey) -> Unit,
    enabled: Set<PadAction>, highlighted: Set<PadAction>, icon: ImageVector? = null
) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(12.dp)
    val on = k.action in enabled
    val lit = k.action in highlighted
    Box(
        Modifier.weight(1f).height(50.dp)
            .alpha(if (on) 1f else 0.35f)
            .dropShadow(shape, Shadow(radius = 6.dp, color = Color.White, offset = DpOffset((-3).dp, (-3).dp)))
            .dropShadow(shape, Shadow(radius = 6.dp, color = Darker.copy(alpha = 0.22f), offset = DpOffset(3.dp, 3.dp)))
            .background(if (lit) SoftKey else bg, shape)
            .clip(shape)
            .clickable(enabled = on) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onKey(k)
            },
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) Icon(icon, k.label, tint = fg)
        else Text(
            k.label, color = fg, fontFamily = Barlow, fontWeight = FontWeight.Bold,
            fontSize = if (k.action == PadAction.NOTE) 24.sp else 21.sp
        )
    }
}
