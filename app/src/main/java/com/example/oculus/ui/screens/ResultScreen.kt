package com.example.oculus.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.oculus.data.AppSettings
import com.example.oculus.data.ExportFormat
import com.example.oculus.data.ExportUtils
import com.example.oculus.data.SavedScore
import com.example.oculus.model.Score
import com.example.oculus.music.AbcConverter
import com.example.oculus.music.MusicXmlConverter
import com.example.oculus.music.NotationConverter
import com.example.oculus.music.PlayTimeline
import com.example.oculus.player.AbcPlayer
import com.example.oculus.player.AbcWebView
import com.example.oculus.ui.components.NavActions
import com.example.oculus.ui.components.NotationView
import com.example.oculus.ui.components.OculusDialog
import com.example.oculus.ui.components.OculusTopBar
import com.example.oculus.ui.components.pinchToZoom
import com.example.oculus.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class ViewMode { STAFF, NUMBERS, LETTERS }

private val PillBg = Darker.copy(alpha = 0.4f)

@Composable
fun ResultScreen(
    saved: SavedScore,
    nav: NavActions,
    settings: AppSettings,
    onExport: (ExportFormat, ByteArray, String) -> Unit,
    onEdit: () -> Unit,
    onMessage: (String) -> Unit,
    onPillSeen: () -> Unit = {}
) {
    val score = saved.score
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { AbcPlayer() }
    DisposableEffect(Unit) { onDispose { player.release() } }

    var mode by rememberSaveable {
        mutableStateOf(runCatching { ViewMode.valueOf(settings.defaultView) }.getOrDefault(ViewMode.STAFF))
    }
    val handsAvailable = remember(score) { score.staves.map { it.hand }.distinct() }
    var hands by remember { mutableStateOf(handsAvailable.toSet()) }
    var tempo by remember { mutableIntStateOf(score.tempoBpm.coerceIn(40, 220)) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var showInfo by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var pendingImage by remember { mutableStateOf<ExportFormat?>(null) }

    val abc = remember(score, hands, tempo) { AbcConverter.convertWithMap(score, hands, tempo) }
    LaunchedEffect(abc) { player.render(abc.first, abc.second) }
    val playing by player.isPlaying.collectAsState()
    val measure by player.currentMeasure.collectAsState()
    // Light up the exact note being played: playback time → note, from the note lengths and tempo
    val timeline = remember(score, hands, tempo) { PlayTimeline.build(score, hands, tempo) }
    val playMs by player.currentMs.collectAsState()
    val playingNotes = remember(playMs, timeline) { PlayTimeline.at(timeline, playMs) }
    val jianpu = remember(score) { NotationConverter.jianpu(score) }
    val letters = remember(score) { NotationConverter.letters(score) }
    val header = remember(score, mode) { NotationConverter.header(score, mode == ViewMode.NUMBERS) }
    val beats = remember(score) { score.timeSignature.substringBefore("/").trim().toIntOrNull() ?: 4 }

    player.onMidi = { onExport(ExportFormat.MIDI, it, score.piece.title) }
    player.onPng = { png ->
        pendingImage?.let { f -> onExport(f, png, score.piece.title) }
        pendingImage = null
    }
    player.onError = { msg ->
        onMessage(
            if (msg == "offline") "Playback needs internet the first time to load the instrument sounds. Connect and try again."
            else "Couldn't play this piece ($msg)"
        )
    }

    // Pill: collapses to the current mode and fades out when the sheet isn't touched
    // First time: open the pill so people see the 123 / ABC switch
    var pillExpanded by remember { mutableStateOf(!settings.seenPillHint) }
    LaunchedEffect(Unit) { if (!settings.seenPillHint) onPillSeen() }
    var touchTick by remember { mutableIntStateOf(0) }
    var pillVisible by remember { mutableStateOf(true) }
    LaunchedEffect(touchTick, pillExpanded, settings.autoHidePill) {
        pillVisible = true
        delay(if (pillExpanded) 4000 else 2500)
        if (pillExpanded) pillExpanded = false
        else if (settings.autoHidePill) pillVisible = false
    }
    val pillAlpha by animateFloatAsState(if (pillVisible) 1f else 0f, label = "pill")

    fun export(f: ExportFormat) {
        when (f) {
            ExportFormat.MUSICXML -> onExport(f, MusicXmlConverter.convert(score).toByteArray(), score.piece.title)
            ExportFormat.MIDI -> player.exportMidi()
            ExportFormat.PNG, ExportFormat.PDF ->
                if (mode == ViewMode.STAFF) {
                    pendingImage = f
                    player.exportPng()
                } else scope.launch {
                    val png = withContext(Dispatchers.Default) {
                        ExportUtils.notationPng(
                            ctx, if (mode == ViewMode.NUMBERS) jianpu else letters,
                            hands, header, score.piece.title, score.piece.composer, tempo
                        )
                    }
                    onExport(f, png, score.piece.title)
                }
        }
    }

    Column(Modifier.fillMaxSize().background(Background).statusBarsPadding().navigationBarsPadding()) {
        OculusTopBar(nav, tint = Base)
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(16.dp)).background(Color.White)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                            touchTick++
                        }
                    }
                }
        ) {
            AbcWebView(player, Modifier.fillMaxSize())
            if (mode != ViewMode.STAFF) {
                NotationView(
                    staves = if (mode == ViewMode.NUMBERS) jianpu else letters,
                    hands = hands,
                    header = header,
                    playingMeasure = measure,
                    scale = zoom,
                    autoScroll = settings.autoScroll,
                    title = score.piece.title,
                    composer = score.piece.composer,
                    playingNotes = playingNotes,
                    tempo = tempo,
                    modifier = Modifier.fillMaxSize().background(Color.White)
                        .pinchToZoom { zoom = (zoom * it).coerceIn(0.6f, 3f) }
                )
            }
            if (pillAlpha > 0.01f) {
                Column(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).alpha(pillAlpha),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModePill(mode, pillExpanded, onExpand = { pillExpanded = true }) {
                        mode = it
                        pillExpanded = false
                    }
                    if (!pillExpanded) {
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(PillBg).clickable { showExport = true },
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Rounded.Download, "Download", tint = Color.White) }
                    }
                }
            }
        }

        if (handsAvailable.size > 1) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Both" to handsAvailable.toSet(), "Right" to setOf("right"), "Left" to setOf("left")).forEach { (label, set) ->
                    FilterChip(
                        selected = hands == set,
                        onClick = { hands = set },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Base, selectedLabelColor = Color.White)
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable { showInfo = true }) {
                Text(
                    score.piece.title, style = MaterialTheme.typography.headlineSmall, color = Darker,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    score.piece.composer.ifBlank { "Tap for details" },
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = Base
                )
            }
            Box(
                Modifier.size(62.dp).neu(CircleShape).padding(5.dp).clip(CircleShape)
                    .background(Darker).clickable { player.toggle(settings.metronome, beats, settings.autoScroll) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.GraphicEq,
                    if (playing) "Pause" else "Play",
                    tint = Color.White, modifier = Modifier.size(30.dp)
                )
            }
        }
    }

    if (showInfo) InfoSheet(score, tempo, { tempo = it }, onEdit = { showInfo = false; onEdit() }, onDismiss = { showInfo = false })
    if (showExport) ExportDialog(mode, onDismiss = { showExport = false }) { f ->
        showExport = false
        export(f)
    }
}

@Composable
private fun ModePill(mode: ViewMode, expanded: Boolean, onExpand: () -> Unit, onPick: (ViewMode) -> Unit) {
    Column(
        Modifier.animateContentSize().clip(CircleShape).background(PillBg).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        val shown = if (expanded) ViewMode.entries else listOf(mode)
        shown.forEach { m ->
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(if (m == mode) Base else Color.Transparent)
                    .clickable { if (expanded) onPick(m) else onExpand() },
                contentAlignment = Alignment.Center
            ) { ModeIcon(m) }
        }
    }
}

@Composable
private fun ModeIcon(m: ViewMode) {
    when (m) {
        ViewMode.STAFF -> Icon(Icons.Rounded.MusicNote, "Staff", tint = Color.White)
        ViewMode.NUMBERS -> Text("123", color = Color.White, fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        ViewMode.LETTERS -> Text("ABC", color = Color.White, fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun ExportDialog(mode: ViewMode, onDismiss: () -> Unit, onPick: (ExportFormat) -> Unit) {
    val view = when (mode) {
        ViewMode.STAFF -> "staff"
        ViewMode.NUMBERS -> "123"
        ViewMode.LETTERS -> "ABC"
    }
    OculusDialog("Download as", onDismiss, confirmText = "Cancel") {
        Text(
            "PNG and PDF use the $view view",
            style = MaterialTheme.typography.bodySmall, color = TextMuted, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
        )
        ExportFormat.entries.forEach { f ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(f) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    when (f) {
                        ExportFormat.PNG -> Icons.Rounded.Image
                        ExportFormat.PDF -> Icons.Rounded.PictureAsPdf
                        ExportFormat.MUSICXML -> Icons.Rounded.Code
                        ExportFormat.MIDI -> Icons.Rounded.MusicNote
                    },
                    null, tint = Base
                )
                Spacer(Modifier.width(12.dp))
                Text(f.label, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InfoSheet(score: Score, tempo: Int, onTempo: (Int) -> Unit, onEdit: () -> Unit, onDismiss: () -> Unit) {
    var sliderValue by remember { mutableFloatStateOf(tempo.toFloat()) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Background) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text(score.piece.title, style = MaterialTheme.typography.headlineSmall, color = Darker)
            if (score.piece.composer.isNotBlank()) {
                Text(score.piece.composer, style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic), color = Base)
            }
            if (score.sourceNotation != "typed") {
                Text("Match confidence ${(score.piece.confidence * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall, color = TextSoft)
            }
            Spacer(Modifier.height(16.dp))
            InfoRow("Key", "${score.key} ${score.mode}")
            InfoRow("Time", score.timeSignature)
            InfoRow("Read from", score.sourceNotation)
            Spacer(Modifier.height(12.dp))
            Text("Tempo: ${sliderValue.roundToInt()} BPM", style = MaterialTheme.typography.titleMedium, color = Emphasis)
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it },
                onValueChangeFinished = { onTempo(sliderValue.roundToInt()) },
                valueRange = 40f..220f,
                colors = SliderDefaults.colors(thumbColor = Darker, activeTrackColor = Base)
            )
            Button(
                onClick = onEdit,
                colors = ButtonDefaults.buttonColors(containerColor = Darker, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Edit, null)
                Spacer(Modifier.width(8.dp))
                Text("Edit notes")
            }
            if (score.terms.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text("Terms on this sheet", style = MaterialTheme.typography.titleMedium, color = Emphasis)
                score.terms.forEach { t ->
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp)
                            .neu(RoundedCornerShape(14.dp), 4.dp).padding(14.dp)
                    ) {
                        Text(t.term, style = MaterialTheme.typography.titleMedium, color = Darker)
                        Text(t.meaning, style = MaterialTheme.typography.bodyMedium, color = TextSoft)
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, Modifier.weight(1f), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
        Text(value, color = Emphasis, style = MaterialTheme.typography.bodyMedium)
    }
}
