package com.example.oculus.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.oculus.data.SavedScore
import com.example.oculus.ui.components.NavActions
import com.example.oculus.ui.components.OculusDialog
import com.example.oculus.ui.components.OculusTopBar
import com.example.oculus.ui.theme.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HistoryScreen(
    items: List<SavedScore>,
    nav: NavActions,
    onOpen: (SavedScore) -> Unit,
    onEdit: (SavedScore) -> Unit,
    onDelete: (SavedScore) -> Unit
) {
    val fmt = remember { DateTimeFormatter.ofPattern("d MMM yyyy") }
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var jiggle by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<SavedScore?>(null) }
    BackHandler(enabled = jiggle) { jiggle = false }

    val filtered = items.filter {
        query.isBlank() || it.score.piece.title.contains(query, true) || it.score.piece.composer.contains(query, true)
    }
    val order = remember(filtered) { filtered.mapIndexed { i, s -> s.id to i }.toMap() }
    val grouped = filtered.groupBy { Instant.ofEpochMilli(it.createdAt).atZone(ZoneId.systemDefault()).toLocalDate() }

    val transition = rememberInfiniteTransition(label = "jiggle")
    val angle by transition.animateFloat(
        -1.5f, 1.5f,
        infiniteRepeatable(tween(120, easing = LinearEasing), RepeatMode.Reverse),
        label = "angle"
    )

    Column(Modifier.fillMaxSize().background(Background).statusBarsPadding().navigationBarsPadding()) {
        OculusTopBar(nav, tint = Base)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SearchBox(query, { query = it }, Modifier.weight(1f))
            if (jiggle) {
                TextButton(onClick = { jiggle = false }) { Text("Done", color = Darker, fontWeight = FontWeight.Bold) }
            }
        }
        if (items.isEmpty()) {
            Text("No scans yet. Swipe to Scan, or swipe left from Scan to type notes.", color = TextSoft, modifier = Modifier.padding(24.dp))
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            grouped.forEach { (date, list) ->
                item(key = "h$date") {
                    Text(
                        date.format(fmt), style = MaterialTheme.typography.titleMedium, color = TextSoft,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                    )
                }
                items(list, key = { it.id }) { s ->
                    val sign = if ((order[s.id] ?: 0) % 2 == 0) 1f else -1f
                    HistoryRow(
                        s = s,
                        jiggle = jiggle,
                        rotation = { if (jiggle) angle * sign else 0f },
                        onClick = { if (jiggle) jiggle = false else onOpen(s) },
                        onLongPress = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            jiggle = true
                        },
                        onDelete = { toDelete = s },
                        onEdit = { jiggle = false; onEdit(s) }
                    )
                }
            }
        }
    }

    toDelete?.let { s ->
        OculusDialog("Delete \"${s.score.piece.title}\"?", onDismiss = { toDelete = null }, confirmText = null) {
            Text(
                "This removes the scan and its notes.",
                style = MaterialTheme.typography.bodyMedium, color = Lighter, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { toDelete = null }) { Text("Cancel", color = Lighter) }
                TextButton(onClick = {
                    onDelete(s)
                    toDelete = null
                    if (items.size <= 1) jiggle = false
                }) { Text("Delete", color = Color(0xFFFF8A8A), fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun SearchBox(query: String, onQuery: (String) -> Unit, modifier: Modifier) {
    // Idle: purple gradient pill. Focused or typing: soft neumorphic pill.
    var focused by remember { mutableStateOf(false) }
    val active = focused || query.isNotEmpty()
    val shape = CircleShape
    val surface = if (active) modifier.neu(shape, 4.dp)
    else modifier
        .dropShadow(shape, Shadow(radius = 10.dp, color = Darker.copy(alpha = 0.45f), offset = DpOffset(0.dp, 4.dp)))
        .background(Brush.horizontalGradient(listOf(Darker, Base)), shape)
    Row(
        surface.padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!active) {
            Icon(Icons.Rounded.Search, null, tint = Color.White)
            Spacer(Modifier.width(8.dp))
        }
        Box(Modifier.weight(1f)) {
            if (!active) Text("Search", color = Color.White, style = MaterialTheme.typography.titleMedium)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = Darker),
                cursorBrush = SolidColor(Darker),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
            )
        }
        if (query.isNotEmpty()) {
            Icon(Icons.Rounded.Close, "Clear", tint = TextSoft, modifier = Modifier.clickable { onQuery("") })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(
    s: SavedScore,
    jiggle: Boolean,
    rotation: () -> Float,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit
) {
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).graphicsLayer { rotationZ = rotation() }) {
        Row(
            Modifier.fillMaxWidth().padding(6.dp)
                .neu(RoundedCornerShape(16.dp), 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(onClick = onClick, onLongClick = onLongPress)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    s.score.piece.title, style = MaterialTheme.typography.titleMedium, color = Emphasis,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    s.score.piece.composer.ifBlank { if (s.score.sourceNotation == "typed") "Typed" else "Unknown composer" },
                    style = MaterialTheme.typography.bodySmall, color = TextSoft
                )
            }
            Box(Modifier.size(40.dp).neu(CircleShape, 3.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.GraphicEq, "Open", tint = Base)
            }
        }
        if (jiggle) {
            CornerBadge(Icons.Rounded.Close, "Delete", Emphasis, Modifier.align(Alignment.TopStart), onDelete)
            CornerBadge(Icons.Rounded.Edit, "Edit", Base, Modifier.align(Alignment.TopEnd).offset(x = 18.dp), onEdit)
        }
    }
}

@Composable
private fun CornerBadge(icon: ImageVector, desc: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    // 48dp touch area around a 30dp badge
    Box(
        modifier.offset(x = (-9).dp, y = (-9).dp).size(48.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Icon(icon, desc, tint = Color.White, modifier = Modifier.size(17.dp))
        }
    }
}
