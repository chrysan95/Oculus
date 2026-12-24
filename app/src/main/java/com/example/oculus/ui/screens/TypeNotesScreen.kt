package com.example.oculus.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.oculus.data.SavedScore
import com.example.oculus.model.Score
import com.example.oculus.model.Staff
import com.example.oculus.music.NoteTokens
import com.example.oculus.music.PitchUtils
import com.example.oculus.music.Tok
import com.example.oculus.music.TypedNotesParser
import com.example.oculus.music.TypedNotesParser.Mode
import com.example.oculus.music.TypedNotesWriter
import com.example.oculus.ui.components.GuideDialog
import com.example.oculus.ui.components.Lightsaber
import com.example.oculus.ui.components.NoteGrid
import com.example.oculus.ui.components.NoteKeypad
import com.example.oculus.ui.components.PadAction
import com.example.oculus.ui.components.PadKey
import com.example.oculus.ui.components.WarnRed
import com.example.oculus.ui.components.WheelPicker
import com.example.oculus.ui.theme.*

private val KEYS = listOf("C", "G", "D", "A", "E", "B", "F#", "F", "Bb", "Eb", "Ab", "Db")
private val TIMES = listOf("2/4", "3/4", "4/4", "2/2", "3/8", "6/8", "9/8", "12/8", "5/4")

private val NUMBER_GUIDE = listOf(
    "1–7" to "Notes (scale degrees)",
    "0" to "Rest (silence)",
    "♭ / #" to "Lower / raise pitch",
    "↑ / ↓" to "Octave up / down",
    "- / ·" to "Tap to hold (+1 beat)\nDouble-tap for dot (1.5× length)",
    "♪ / ♬" to "Beam into eighths / sixteenths",
    "Empty cell" to "♭ # ↑ ↓ ♪ ♬ go onto the next note you type",
    "← / →" to "Move cursor",
    "⌫" to "Delete",
    "⌄" to "Hide keypad"
)

private val LETTER_GUIDE = listOf(
    "C–B" to "Notes (note names)",
    "R" to "Rest (silence)",
    "♭ / #" to "Lower / raise pitch",
    "↑ / ↓" to "Octave up / down",
    "- / ·" to "Tap to hold (+1 beat)\nDouble-tap for dot (1.5× length)",
    "♪ / ♬" to "Beam into eighths / sixteenths",
    "Empty cell" to "♭ # ↑ ↓ ♪ ♬ go onto the next note you type",
    "← / →" to "Move cursor",
    "⌫" to "Delete",
    "⌄" to "Hide keypad"
)

/**
 * 4-step "add your own music" flow; also used to edit a saved score.
 * The top back arrow calls [onExit] (scan page for new notes, History for edits).
 */
@Composable
fun TypeNotesScreen(
    editing: SavedScore? = null,
    onSave: (Score) -> Unit,
    onExit: () -> Unit,
    active: Boolean = true
) {
    val original = editing?.score
    val keyMode = original?.mode ?: "major"
    val staffList = original?.staves.orEmpty()
    fun refOct(i: Int) = staffList.getOrNull(i)?.let {
        if (it.hand == "left" || it.clef == "bass") 3 else 4
    } ?: if (i == 1) 3 else 4

    var step by rememberSaveable { mutableIntStateOf(if (original != null) 3 else 0) }
    var mode by rememberSaveable { mutableStateOf(Mode.NUMBERS) }
    var tokMode by remember { mutableStateOf(Mode.NUMBERS) }
    var title by rememberSaveable { mutableStateOf(original?.piece?.title ?: "") }
    var composer by rememberSaveable { mutableStateOf(original?.piece?.composer ?: "") }
    var key by rememberSaveable { mutableStateOf(original?.key?.let { PitchUtils.normKey(it) } ?: "C") }
    var time by rememberSaveable { mutableStateOf(original?.timeSignature ?: "4/4") }
    var tempo by rememberSaveable { mutableStateOf((original?.tempoBpm ?: 100).toString()) }

    var twoHands by rememberSaveable { mutableStateOf(staffList.size > 1) }
    val staffToks = remember {
        List(maxOf(2, staffList.size)) { i ->
            mutableStateListOf<Tok>().apply {
                staffList.getOrNull(i)?.let { st ->
                    addAll(NoteTokens.fromText(TypedNotesWriter.write(st.measures, Mode.NUMBERS, key, keyMode, refOct(i)), true))
                }
            }
        }
    }
    var staffIdx by remember { mutableIntStateOf(0) }
    var cursor by remember { mutableIntStateOf(staffToks[0].size) }
    var padVisible by remember { mutableStateOf(true) }
    var showGuide by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }
    var lastHold by remember { mutableLongStateOf(0L) }
    var lastTyped by remember { mutableStateOf<Int?>(null) }
    var pAcc by remember { mutableIntStateOf(0) }
    var pOct by remember { mutableIntStateOf(0) }
    var pBeam by remember { mutableIntStateOf(0) }
    val numbers = mode == Mode.NUMBERS
    val keyOptions = remember(key) { if (key in KEYS) KEYS else KEYS + key }

    fun convertTokens() {
        if (tokMode == mode) return
        staffToks.forEachIndexed { i, list ->
            if (list.isEmpty()) return@forEachIndexed
            val converted = runCatching {
                val ms = TypedNotesParser.parseMeasures(NoteTokens.toText(list, tokMode == Mode.NUMBERS), tokMode, key, keyMode, time, refOct(i))
                NoteTokens.fromText(TypedNotesWriter.write(ms, mode, key, keyMode, refOct(i)), mode == Mode.NUMBERS)
            }.getOrDefault(emptyList())
            list.clear()
            list.addAll(converted)
        }
        tokMode = mode
        cursor = staffToks[staffIdx].size
    }

    // cursor = selected cell: 0 until size = an existing note, size = the next empty cell.
    // On an existing note, ♭ # ↑ ↓ ♪ ♬ change that note.
    // On the empty cell, they are queued (shown in the cell) and go onto the next note you type.
    fun clearPending() { pAcc = 0; pOct = 0; pBeam = 0 }

    fun applyKey(k: PadKey) {
        val toks = staffToks[staffIdx]
        val n = toks.size
        cursor = cursor.coerceIn(0, n)
        error = null
        info = null
        val sel = toks.getOrNull(cursor) // null = the empty cell

        fun put(t: Tok) {
            if (cursor < toks.size) toks[cursor] = t else toks.add(t)
            lastTyped = cursor
            cursor++
            clearPending()
        }

        when (k.action) {
            PadAction.NOTE -> put(
                when {
                    k.value == "0" || k.value == "R" -> Tok.Rest(pBeam)
                    numbers -> Tok.N(k.value, pAcc, pOct.coerceIn(-3, 3), pBeam)
                    else -> {
                        val baseOct = (toks.take(cursor).lastOrNull { it is Tok.N } as? Tok.N)?.oct ?: 4
                        Tok.N(k.value, pAcc, (baseOct + pOct).coerceIn(1, 7), pBeam)
                    }
                }
            )
            PadAction.FLAT, PadAction.SHARP -> {
                val a = if (k.action == PadAction.FLAT) -1 else 1
                when (sel) {
                    is Tok.N -> toks[cursor] = sel.copy(acc = if (sel.acc == a) 0 else a)
                    null -> pAcc = if (pAcc == a) 0 else a
                    else -> Unit
                }
            }
            PadAction.UP, PadAction.DOWN -> {
                val d = if (k.action == PadAction.UP) 1 else -1
                when (sel) {
                    is Tok.N -> toks[cursor] = sel.copy(oct = if (numbers) (sel.oct + d).coerceIn(-3, 3) else (sel.oct + d).coerceIn(1, 7))
                    null -> pOct = (pOct + d).coerceIn(-3, 3)
                    else -> Unit
                }
            }
            PadAction.HOLD -> {
                val now = SystemClock.uptimeMillis()
                val li = lastTyped
                val before = li?.let { toks.getOrNull(it - 1) }
                if (li != null && li == cursor - 1 && toks.getOrNull(li) == Tok.Hold &&
                    now - lastHold < 350 && (before is Tok.N || before is Tok.Rest)
                ) {
                    toks[li] = Tok.Dot
                } else if (cursor > 0) {
                    put(Tok.Hold)
                }
                lastHold = now
            }
            PadAction.EIGHTH, PadAction.SIXTEENTH -> {
                val b = if (k.action == PadAction.EIGHTH) 1 else 2
                when (sel) {
                    is Tok.N -> toks[cursor] = sel.copy(beam = if (sel.beam == b) 0 else b)
                    is Tok.Rest -> toks[cursor] = sel.copy(beam = if (sel.beam == b) 0 else b)
                    null -> pBeam = if (pBeam == b) 0 else b
                    else -> Unit
                }
            }
            PadAction.LEFT -> { cursor = (cursor - 1).coerceAtLeast(0); lastTyped = null; clearPending() }
            PadAction.RIGHT -> { cursor = (cursor + 1).coerceAtMost(n); lastTyped = null; clearPending() }
            PadAction.BACK -> {
                if (sel != null) {
                    toks.removeAt(cursor)
                } else if (cursor > 0) {
                    toks.removeAt(cursor - 1)
                    cursor--
                }
                lastTyped = null
                clearPending()
            }
            PadAction.HIDE -> padVisible = false
        }
    }

    fun save() {
        runCatching {
            val bpm = (tempo.toIntOrNull() ?: 100).coerceIn(40, 220)
            val texts = staffToks.map { NoteTokens.toText(it, numbers) }
            if (original == null) {
                val base = TypedNotesParser.parse(texts[0], mode, key, time, bpm, title, composer)
                if (twoHands && texts[1].isNotBlank()) {
                    val rightMeasures = TypedNotesParser.parseMeasures(texts[0], mode, key, keyMode, time, 4)
                    val leftMeasures = TypedNotesParser.parseMeasures(texts[1], mode, key, keyMode, time, 3)
                    base.copy(
                        staves = listOf(
                            Staff(hand = "right", clef = "treble", measures = rightMeasures),
                            Staff(hand = "left", clef = "bass", measures = leftMeasures)
                        )
                    )
                } else {
                    base
                }
            } else {
                val updatedStaves = staffList.mapIndexed { i, st ->
                    st.copy(measures = TypedNotesParser.parseMeasures(texts[i], mode, key, keyMode, time, refOct(i)))
                } + if (staffList.size == 1 && twoHands && texts[1].isNotBlank()) {
                    listOf(Staff("left", "bass", TypedNotesParser.parseMeasures(texts[1], mode, key, keyMode, time, 3)))
                } else {
                    emptyList()
                }
                original.copy(
                    piece = original.piece.copy(title = title.ifBlank { original.piece.title }, composer = composer),
                    key = key,
                    timeSignature = time,
                    tempoBpm = bpm,
                    staves = updatedStaves
                )
            }
        }.onSuccess(onSave).onFailure { error = it.message }
    }

    fun next() {
        when (step) {
            0 -> { convertTokens(); step = 1 }
            1, 2 -> step++
            else -> save()
        }
    }

    BackHandler(enabled = active) {
        when {
            showGuide -> showGuide = false
            step == 3 && padVisible -> padVisible = false
            step > 0 -> step--
            else -> onExit()
        }
    }

    Column(
        Modifier.fillMaxSize().background(Emphasis).statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Base) }
            Row(Modifier.weight(1f).padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(4) { i -> Lightsaber(lit = i <= step, modifier = Modifier.weight(1f)) }
            }
        }

        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
            contentAlignment = if (step == 3) Alignment.TopStart else Alignment.CenterStart
        ) {
            when (step) {
                0 -> StepNotation(mode) { mode = it }
                1 -> StepTitle(title, { title = it }, composer, { composer = it })
                2 -> StepKeyTime(keyOptions, key, { key = it }, time, { time = it }, tempo, { tempo = it.filter(Char::isDigit).take(3) })
                else -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 48.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (original == null) "Write your heart out!" else "Edit your notes",
                            color = Base, fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 28.sp
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.AutoMirrored.Rounded.HelpOutline, "Keyboard guide", tint = Base,
                            modifier = Modifier.size(26.dp).clip(CircleShape).clickable { showGuide = true }
                        )
                    }
                    Row(
                        Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (twoHands) {
                            val count = maxOf(2, staffList.size)
                            for (i in 0 until count) {
                                val label = staffList.getOrNull(i)?.hand?.let {
                                    when (it) { "right" -> "Right hand"; "left" -> "Left hand"; else -> "Staff ${i + 1}" }
                                } ?: if (i == 0) "Right hand" else "Left hand"
                                FilterChip(
                                    selected = staffIdx == i,
                                    onClick = { staffIdx = i; cursor = staffToks[i].size; lastTyped = null; clearPending() },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Base, selectedLabelColor = Color.White, labelColor = Lighter
                                    )
                                )
                            }
                            FilterChip(
                                selected = false,
                                onClick = {
                                    twoHands = false
                                    staffToks[1].clear()
                                    staffIdx = 0
                                    cursor = staffToks[0].size
                                    lastTyped = null
                                    clearPending()
                                },
                                label = { Text("Remove left hand") },
                                colors = FilterChipDefaults.filterChipColors(labelColor = Color(0xFFFF8A8A)),
                                border = FilterChipDefaults.filterChipBorder(enabled = true, selected = false, borderColor = Color(0xFFFF8A8A))
                            )
                        } else {
                            FilterChip(
                                selected = false,
                                onClick = { twoHands = true; staffIdx = 1; cursor = staffToks[1].size; lastTyped = null; clearPending() },
                                label = { Text("+ Add left hand") },
                                colors = FilterChipDefaults.filterChipColors(labelColor = Lighter)
                            )
                        }
                    }
                    // Copy / paste through the system clipboard (plain text like "1 2 3 4 | 5 6 - -")
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClipChip("Copy", Icons.Rounded.ContentCopy) {
                            val text = NoteTokens.toText(staffToks[staffIdx], numbers)
                            if (text.isBlank()) {
                                error = "Nothing to copy yet"
                            } else {
                                clipboard.setPrimaryClip(ClipData.newPlainText("Oculus notes", text))
                                error = null
                                info = "Notes copied"
                            }
                        }
                        ClipChip("Paste", Icons.Rounded.ContentPaste) {
                            val toks = staffToks[staffIdx]
                            val clipText = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            val parsed = NoteTokens.fromText(clipText, numbers)
                            if (parsed.isEmpty()) {
                                info = null
                                error = if (numbers) "No 1 2 3 notes found in the clipboard" else "No A B C notes found in the clipboard"
                            } else {
                                val at = cursor.coerceIn(0, toks.size)
                                toks.addAll(at, parsed)
                                cursor = at + parsed.size
                                lastTyped = null
                                clearPending()
                                error = null
                                info = "Pasted ${parsed.size} notes"
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    NoteGrid(
                        toks = staffToks[staffIdx],
                        cursor = cursor.coerceIn(0, staffToks[staffIdx].size),
                        numbers = numbers,
                        measureBeats = PitchUtils.measureBeats(time),
                        editing = padVisible,
                        pending = buildString {
                            if (pAcc < 0) append("♭")
                            if (pAcc > 0) append("#")
                            if (pOct > 0) append("↑".repeat(pOct))
                            if (pOct < 0) append("↓".repeat(-pOct))
                            if (pBeam == 1) append("♪")
                            if (pBeam == 2) append("♬")
                        },
                        onCursor = { cursor = it; lastTyped = null; clearPending(); padVisible = true },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                    )
                    val over = NoteTokens.overfull(staffToks[staffIdx], PitchUtils.measureBeats(time))
                    if (over.isNotEmpty()) {
                        Text(
                            "Bar ${over.joinToString(", ")} has more beats than $time allows",
                            color = WarnRed, fontFamily = Barlow, fontSize = 14.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    error?.let { Text(it, color = Color(0xFFFF8A8A), modifier = Modifier.padding(top = 8.dp)) }
                    info?.let { Text(it, color = Lighter, fontFamily = Barlow, modifier = Modifier.padding(top = 8.dp)) }
                }
            }
        }

        if (step == 3 && padVisible) {
            val toksNow = staffToks[staffIdx]
            val c = cursor.coerceIn(0, toksNow.size)
            val selNow = toksNow.getOrNull(c)
            val enabledKeys = buildSet {
                add(PadAction.NOTE); add(PadAction.HIDE)
                if (selNow == null || selNow is Tok.N) addAll(listOf(PadAction.FLAT, PadAction.SHARP, PadAction.UP, PadAction.DOWN))
                if (selNow == null || selNow is Tok.N || selNow is Tok.Rest) addAll(listOf(PadAction.EIGHTH, PadAction.SIXTEENTH))
                if (c > 0) add(PadAction.HOLD)
                if (c > 0) add(PadAction.LEFT)
                if (c < toksNow.size) add(PadAction.RIGHT)
                if (toksNow.isNotEmpty()) add(PadAction.BACK)
            }
            val litKeys = buildSet {
                if (pAcc < 0) add(PadAction.FLAT)
                if (pAcc > 0) add(PadAction.SHARP)
                if (pOct > 0) add(PadAction.UP)
                if (pOct < 0) add(PadAction.DOWN)
                if (pBeam == 1) add(PadAction.EIGHTH)
                if (pBeam == 2) add(PadAction.SIXTEENTH)
            }
            NoteKeypad(numbers = numbers, onKey = ::applyKey, enabled = enabledKeys, highlighted = litKeys)
        } else {
            Row(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step > 0) OutlinePill("Back", Modifier.weight(0.45f)) { step-- }
                GradientPill(if (step == 3) "Save" else "Continue", Modifier.weight(1f)) { next() }
            }
        }
    }

    if (showGuide) GuideDialog("Keyboard Guide", if (numbers) NUMBER_GUIDE else LETTER_GUIDE, dark = false) { showGuide = false }
}

@Composable
private fun ClipChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, fontFamily = Barlow, fontWeight = FontWeight.SemiBold) },
        leadingIcon = { Icon(icon, null, modifier = Modifier.size(18.dp)) },
        colors = AssistChipDefaults.assistChipColors(labelColor = Lighter, leadingIconContentColor = Base),
        border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = Base)
    )
}

@Composable
private fun StepTitleText(text: String) {
    Text(text, color = Base, fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 30.sp)
}

@Composable
private fun StepNotation(mode: Mode, onMode: (Mode) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            StepTitleText("Add your own music")
            Text("Pick your own way to write the notes", color = Lighter, fontFamily = Barlow, fontSize = 17.sp)
        }
        NotationCard("Letter Notation", "A", "B", "C", mode == Mode.LETTERS) { onMode(Mode.LETTERS) }
        NotationCard("Numbered Musical Notation", "1", "2", "3", mode == Mode.NUMBERS) { onMode(Mode.NUMBERS) }
    }
}

@Composable
private fun NotationCard(label: String, a: String, b: String, c: String, selected: Boolean, onClick: () -> Unit) {
    val color = if (selected) Base else Lighter
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().height(68.dp).clip(shape).border(1.dp, color, shape)
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            val style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = color)
            Text(a, style = style)
            Text(b, style = style, modifier = Modifier.offset(y = (-12).dp))
            Text(c, style = style)
        }
        Text(
            label, color = color, fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 17.sp,
            textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StepTitle(title: String, onTitle: (String) -> Unit, composer: String, onComposer: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepTitleText("Title your work")
        DarkField(title, onTitle, "Title")
        DarkField(composer, onComposer, "Composer (Optional)")
    }
}

@Composable
private fun DarkField(value: String, onValue: (String) -> Unit, hint: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        placeholder = { Text(hint, color = Lighter, fontFamily = Barlow, fontWeight = FontWeight.SemiBold) },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        textStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Base,
            unfocusedBorderColor = Lighter,
            focusedTextColor = Lighter,
            unfocusedTextColor = Lighter,
            cursorColor = Base
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun StepKeyTime(
    keys: List<String>, key: String, onKey: (String) -> Unit,
    time: String, onTime: (String) -> Unit,
    tempo: String, onTempo: (String) -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StepTitleText("Key")
            WheelPicker(keys, keys.indexOf(key).coerceAtLeast(0), { onKey(keys[it]) })
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StepTitleText("Time")
            WheelPicker(TIMES, TIMES.indexOf(time).coerceAtLeast(0), { onTime(TIMES[it]) })
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StepTitleText("Tempo")
            BasicTextField(
                value = tempo,
                onValueChange = onTempo,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                textStyle = TextStyle(
                    fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 26.sp,
                    color = Lighter, textAlign = TextAlign.Center
                ),
                cursorBrush = SolidColor(Base),
                modifier = Modifier.width(76.dp).border(1.dp, Lighter, RoundedCornerShape(8.dp)).padding(vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun GradientPill(text: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(52.dp)
            .dropShadow(CircleShape, Shadow(radius = 12.dp, color = Color.Black.copy(alpha = 0.45f), offset = DpOffset(0.dp, 4.dp)))
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(Darker, Base)))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 20.sp) }
}

@Composable
private fun OutlinePill(text: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(52.dp).clip(CircleShape).border(1.5.dp, Base, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Base, fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 20.sp) }
}