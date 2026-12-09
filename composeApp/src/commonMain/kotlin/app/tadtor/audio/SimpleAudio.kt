package app.tadtor.audio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tadtor.BackBar
import app.tadtor.BusyDialog
import app.tadtor.ChoiceRow
import app.tadtor.ErrorStrip
import app.tadtor.ExportDialog
import app.tadtor.ExportJob
import app.tadtor.Gap
import app.tadtor.History
import app.tadtor.LocalSettings
import app.tadtor.MixPart
import app.tadtor.Palette
import app.tadtor.PanelDivider
import app.tadtor.ProjectMeta
import app.tadtor.RenameDialog
import app.tadtor.SC_PLAY
import app.tadtor.SC_REDO
import app.tadtor.SC_REDO2
import app.tadtor.SC_UNDO
import app.tadtor.SoundPlayer
import app.tadtor.Store
import app.tadtor.ToolButton
import app.tadtor.actionOf
import app.tadtor.compact
import app.tadtor.fmtTime
import app.tadtor.mixArgs
import app.tadtor.pickFiles
import app.tadtor.pickProgress
import app.tadtor.pickSaveFile
import app.tadtor.probeMedia
import app.tadtor.runFfmpeg
import app.tadtor.tr
import app.tadtor.typeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

// what is playing: the song as it is (to find where to cut), or the cut with its fades
private const val PLAY_SOURCE = 0
private const val PLAY_RESULT = 1

// the cut point being worked on
private const val POINT_START = 0
private const val POINT_END = 1

// seconds shown around a cut point in the close-up, and the shortest cut
private const val FINE_SPAN = 12.0
private const val MIN_LEN = .1

private val fadeChoices = listOf(0.0, 1.0, 2.0, 3.0)

/** Seconds as m:ss.cc: cut points move by hundredths. */
private fun fmtFine(t: Double): String {
    val cs = (max(t, 0.0) * 100).roundToLong()
    val s = cs / 100
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}.${(cs % 100).toString().padStart(2, '0')}"
}

/** The clip with fades that fit inside it (a cut shorter than its fades shares the time between them). */
private fun AudioClip.fitFades(): AudioClip {
    val len = outS - inS
    val sum = fadeIn + fadeOut
    return if (sum <= len) this else copy(fadeIn = fadeIn * len / sum, fadeOut = fadeOut * len / sum)
}

/**
 * Cuts one song at its head and tail: set where it starts and ends (drag, nudge, or "here" while it plays), listen, save.
 * The song is the project's only clip, sitting at 0, so [onAdvanced] can carry on with the same project in the full editor.
 * [startFiles] is the song picked when the project was made.
 */
@Composable
fun SimpleAudio(
    meta: ProjectMeta,
    initial: AudioDoc,
    startFiles: List<String>,
    save: (AudioDoc) -> Unit,
    onBack: () -> Unit,
    onRename: (String) -> Unit,
    onAdvanced: (AudioDoc) -> Unit,
) {
    var history by remember(meta.id) { mutableStateOf(History(initial)) }
    val doc = history.current
    val clip = doc.clips.firstOrNull()
    val settings = LocalSettings.current
    var playhead by remember { mutableStateOf(clip?.inS ?: 0.0) }
    val playback = remember { Playback() }
    var playing by remember { mutableStateOf(PLAY_SOURCE) }
    // what played before a drag along the song stopped it, to carry on after (-1: nothing)
    var resume by remember { mutableStateOf(-1) }
    var peaks by remember { mutableStateOf<FloatArray?>(null) }
    var point by remember { mutableStateOf(POINT_START) }
    var error by remember { mutableStateOf("") }
    var opening by remember { mutableStateOf(false) }
    var pickJob by remember { mutableStateOf<Job?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    val export = remember { ExportJob() }
    var format by remember { mutableStateOf(-1) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val pickTitle = tr("เลือกเพลงที่จะตัด", "Choose a song to trim")
    val saveTitle = tr("บันทึกเพลงที่ตัดแล้ว", "Save the trimmed song")
    val notSound = tr("เปิดไม่ได้ ไฟล์นี้ไม่มีเสียง: ", "Can't open, no sound in: ")

    DisposableEffect(Unit) { onDispose { playback.stop() } }
    LaunchedEffect(clip?.src) {
        val c = clip ?: return@LaunchedEffect
        peaks = null
        Peaks.of(meta.id, c.src, c.srcLen) { peaks = it }?.let { peaks = it }
    }

    fun commit(d: AudioDoc) { history.commit(d); save(history.current) }
    fun undo() { history.undo(); save(history.current) }
    fun redo() { history.redo(); save(history.current) }

    fun play(kind: Int, from: Double) {
        val c = history.current.clips.firstOrNull()?.fitFades() ?: return
        playback.stop()
        // both kinds count in the song's own seconds: the cut starts at its start point
        val start = if (kind == PLAY_RESULT) c.inS else 0.0
        val end = if (kind == PLAY_RESULT) c.outS else c.srcLen
        val part = if (kind == PLAY_RESULT) MixPart(0, c.inS, c.outS, 0.0, 1f, c.fadeIn, c.fadeOut) else MixPart(0, 0.0, c.srcLen, 0.0)
        val f = from.coerceIn(start, max(start, end - .05))
        val p = SoundPlayer(mixArgs(listOf(Store.assetPath(meta.id, c.src)), listOf(part), f - start, end - start))
        playing = kind
        playback.player = p
        playhead = f
        scope.launch {
            while (playback.player === p) {
                playhead = f + p.position
                if (playhead >= end) { playback.stop(); playhead = end }
                delay(30)
            }
        }
    }
    fun toggle() {
        val c = history.current.clips.firstOrNull() ?: return
        if (playback.playing) playback.stop() else play(PLAY_SOURCE, if (playhead >= c.srcLen - .05) 0.0 else playhead)
    }
    // a drag along the song stops the sound while it moves and starts it again where it ends
    fun seek(t: Double, done: Boolean) {
        val c = history.current.clips.firstOrNull() ?: return
        if (playback.playing) { resume = playing; playback.stop() }
        playhead = t.coerceIn(0.0, c.srcLen)
        if (done && resume >= 0) { resume = -1; play(PLAY_SOURCE, playhead) }
    }
    // moves cut point [which] to song second [t]. Dragged, it stops short of the other point; set with a button ([push]),
    // a start past the end sends the end to the song's end, and an end before the start sends the start to its beginning
    fun setCut(which: Int, t: Double, push: Boolean, done: Boolean) {
        val d = history.current
        val c = d.clips.firstOrNull() ?: return
        val s = t.coerceIn(0.0, c.srcLen)
        val next = if (which == POINT_START) {
            if (s <= c.outS - MIN_LEN) c.copy(inS = s)
            else if (push && s <= c.srcLen - MIN_LEN) c.copy(inS = s, outS = c.srcLen)
            else c.copy(inS = max(0.0, c.outS - MIN_LEN))
        } else {
            if (s >= c.inS + MIN_LEN) c.copy(outS = s)
            else if (push && s >= MIN_LEN) c.copy(inS = 0.0, outS = s)
            else c.copy(outS = min(c.srcLen, c.inS + MIN_LEN))
        }
        point = which
        val nd = d.copy(clips = listOf(next))
        if (done) commit(nd) else history.preview(nd)
    }
    fun setFade(fadeIn: Double, fadeOut: Double) {
        val c = history.current.clips.firstOrNull() ?: return
        commit(history.current.copy(clips = listOf(c.copy(fadeIn = fadeIn, fadeOut = fadeOut))))
    }
    // the cut changed while it plays: hear the new one from here
    LaunchedEffect(clip) { if (playback.playing && playing == PLAY_RESULT) { delay(150); play(PLAY_RESULT, playhead) } }

    fun open(path: String) {
        opening = true
        scope.launch {
            try {
                val file = path.substringAfterLast('\\').substringAfterLast('/')
                val name = withContext(Dispatchers.IO) { runCatching { Store.importAsset(meta.id, path) }.getOrNull() }
                val info = name?.let { probeMedia(Store.assetPath(meta.id, it)) }
                if (name == null || info == null || !info.hasAudio || info.duration <= MIN_LEN) { error = notSound + file; return@launch }
                val d = AudioDoc(listOf(AudioClip(newId(), name, file.substringBeforeLast('.'), 0.0, info.duration, info.duration, 0.0)), info.title, info.artist, mode = AUDIO_SIMPLE)
                history = History(d)
                save(d)
                playhead = 0.0
                point = POINT_START
                error = ""
            } finally {
                opening = false
            }
        }
    }
    fun pick() {
        pickJob = scope.launch {
            val files = pickFiles(pickTitle, soundExts, multiple = false)
            if (files.isNotEmpty()) open(files.first())
        }
    }
    LaunchedEffect(Unit) { if (history.current.clips.isEmpty() && startFiles.isNotEmpty()) open(startFiles.first()) }

    // the formats [c] can be saved in (with fades, a compressed song cannot be copied as it is), and the one chosen (at first the first)
    fun formats(c: AudioClip): List<Int> =
        ((if (c.src.substringAfterLast('.').lowercase() in copyExts) listOf(FMT_ORIGINAL) else emptyList()) + listOf(FMT_MP3, FMT_M4A, FMT_WAV))
            .filter { canFade(c.src, it, c.fadeIn, c.fadeOut) }
    fun chosen(c: AudioClip): Int = formats(c).let { if (format in it) format else it.first() }
    fun startExport() {
        export.error = ""
        export.job = scope.launch {
            val c = history.current.clips.firstOrNull()?.fitFades() ?: return@launch
            val src = Store.assetPath(meta.id, c.src)
            val f = chosen(c)
            val out = pickSaveFile(saveTitle, c.name, trimExt(src, f)) ?: return@launch
            export.progress = 0f
            try {
                val info = probeMedia(src)
                val err = runFfmpeg(trimArgs(src, c.inS, c.outS, c.fadeIn, c.fadeOut, f, info?.cover == true, out, info?.audioCodec.orEmpty())) { t ->
                    export.progress = (t / (c.outS - c.inS)).toFloat().coerceIn(0f, 1f)
                }
                if (err == null) export.done = out else export.error = err
            } finally {
                export.progress = -1f
            }
        }
    }

    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier.fillMaxSize().background(Palette.ground).focusRequester(focus).focusable()
            .onKeyEvent { e ->
                val a = settings.actionOf(e)
                if (a == SC_UNDO) { undo(); true }
                else if (a == SC_REDO || a == SC_REDO2) { redo(); true }
                else if (a == SC_PLAY) { toggle(); true }
                else false
            },
    ) {
        BackBar(meta.name, onBack, dot = typeColor(meta.type), onTitle = { renaming = true }) {
            ToolButton(Icons.AutoMirrored.Outlined.Undo, tr("ย้อนกลับ (Ctrl+Z)", "Undo (Ctrl+Z)"), ::undo, enabled = history.canUndo, size = 44)
            ToolButton(Icons.AutoMirrored.Outlined.Redo, tr("ทำซ้ำ (Ctrl+Y)", "Redo (Ctrl+Y)"), ::redo, enabled = history.canRedo, size = 44)
            Gap(8)
            Button(onClick = { playback.stop(); exportOpen = true }, enabled = clip != null) { Text(tr("บันทึกไฟล์", "Save file")) }
            Gap(8)
        }
        if (error.isNotEmpty()) ErrorStrip(error) { error = "" }
        if (clip == null) {
            // nothing opened yet (or it could not be read): choose a song
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(Modifier.widthIn(max = 420.dp).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.LibraryMusic, null, Modifier.size(44.dp), tint = Palette.audio)
                    Spacer(Modifier.height(12.dp))
                    Text(tr("เลือกเพลงที่จะตัด", "Choose a song to trim"), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = ::pick, enabled = !opening, modifier = Modifier.height(48.dp)) { Text(tr("เลือกไฟล์เพลง", "Choose a song")) }
                }
            }
        } else BoxWithConstraints(Modifier.fillMaxSize()) {
            val phone = compact
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(clip.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        tr("ทั้งเพลง ${fmtTime(clip.srcLen)} · เหลือหลังตัด ${fmtTime(clip.outS - clip.inS)}", "Whole song ${fmtTime(clip.srcLen)} · after trimming ${fmtTime(clip.outS - clip.inS)}"),
                        style = MaterialTheme.typography.bodySmall, color = Palette.textDim,
                    )
                    Spacer(Modifier.height(12.dp))
                    Overview(
                        peaks, clip.srcLen, clip.inS, clip.outS, playhead, point, Modifier.fillMaxWidth().height(if (phone) 112.dp else 132.dp),
                        onSeek = ::seek, onCut = { w, t, done -> setCut(w, t, false, done) }, onPoint = { point = it },
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                        Text("0:00", style = MaterialTheme.typography.labelSmall, color = Palette.textFaint)
                        Spacer(Modifier.weight(1f))
                        if (peaks == null) Text(tr("กำลังอ่านคลื่นเสียง…", "Reading the waveform…"), style = MaterialTheme.typography.labelSmall, color = Palette.textFaint)
                        Spacer(Modifier.weight(1f))
                        Text(fmtTime(clip.srcLen), style = MaterialTheme.typography.labelSmall, color = Palette.textFaint)
                    }
                    Spacer(Modifier.height(8.dp))
                    // play the song as it is, to hear where to cut
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        ToolButton(Icons.Outlined.SkipPrevious, tr("ไปที่จุดเริ่ม", "Go to the start point"), { seek(clip.inS, true) }, size = 48)
                        Gap(12)
                        val on = playback.playing && playing == PLAY_SOURCE
                        Box(
                            Modifier.size(60.dp).clip(CircleShape).background(Palette.accent).clickable(onClickLabel = tr("เล่น/หยุด", "Play/pause")) { toggle() },
                            contentAlignment = Alignment.Center,
                        ) { Icon(if (on) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (on) tr("หยุด", "Pause") else tr("เล่น", "Play"), Modifier.size(32.dp), tint = Palette.ground) }
                        Gap(12)
                        Text(fmtTime(playhead), style = MaterialTheme.typography.titleMedium, color = Palette.text, modifier = Modifier.width(72.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    // the two cut points: pick one, then move it
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PointChip(tr("จุดเริ่ม", "Start"), clip.inS, point == POINT_START, Modifier.weight(1f)) { point = POINT_START }
                        PointChip(tr("จุดจบ", "End"), clip.outS, point == POINT_END, Modifier.weight(1f)) { point = POINT_END }
                    }
                    Spacer(Modifier.height(10.dp))
                    Fine(
                        peaks, clip.srcLen, clip.inS, clip.outS, playhead, point, Modifier.fillMaxWidth().height(if (phone) 92.dp else 104.dp),
                        onSeek = ::seek, onCut = { w, t, done -> setCut(w, t, false, done) },
                    )
                    Text(
                        if (point == POINT_START) tr("ลากเส้นกลางเพื่อเลื่อนจุดเริ่มทีละนิด แตะเพื่อเล่นจากตรงนั้น", "Drag the middle line to move the start a little; tap to play from there")
                        else tr("ลากเส้นกลางเพื่อเลื่อนจุดจบทีละนิด แตะเพื่อเล่นจากตรงนั้น", "Drag the middle line to move the end a little; tap to play from there"),
                        style = MaterialTheme.typography.labelSmall, color = Palette.textFaint, modifier = Modifier.padding(top = 4.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    val at = if (point == POINT_START) clip.inS else clip.outS
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((label, d) in listOf(tr("−1 วิ", "−1 s") to -1.0, "−0.1" to -.1, "+0.1" to .1, tr("+1 วิ", "+1 s") to 1.0)) {
                            OutlinedButton(onClick = { setCut(point, at + d, false, true) }, Modifier.weight(1f).height(46.dp), contentPadding = PaddingValues(0.dp)) { Text(label) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { setCut(point, playhead, true, true) }, Modifier.fillMaxWidth().height(48.dp)) {
                        Text(
                            if (point == POINT_START) tr("ตั้งจุดเริ่มตรงที่เล่นอยู่ (${fmtTime(playhead)})", "Start here (${fmtTime(playhead)})")
                            else tr("ตั้งจุดจบตรงที่เล่นอยู่ (${fmtTime(playhead)})", "End here (${fmtTime(playhead)})"),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    PanelDivider()
                    Spacer(Modifier.height(14.dp))
                    // the result, with its fades
                    Text(tr("ฟังเพลงที่ตัดแล้ว", "Hear the result"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val on = playback.playing && playing == PLAY_RESULT
                        OutlinedButton(onClick = { if (on) playback.stop() else play(PLAY_RESULT, clip.inS) }, Modifier.weight(1f).height(46.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(if (on) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, null, Modifier.size(18.dp))
                            Gap(4)
                            Text(tr("ตั้งแต่ต้น", "From the start"), maxLines = 1)
                        }
                        OutlinedButton(onClick = { play(PLAY_RESULT, max(clip.inS, clip.outS - 3.0)) }, Modifier.weight(1f).height(46.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp))
                            Gap(4)
                            Text(tr("3 วิสุดท้าย", "Last 3 s"), maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    val names = listOf(tr("ไม่มี", "None"), tr("1 วิ", "1 s"), tr("2 วิ", "2 s"), tr("3 วิ", "3 s"))
                    val fadeIn = @Composable { m: Modifier ->
                        Box(m) { ChoiceRow(tr("ค่อยๆ ดังตอนต้น (เฟดเข้า)", "Fade in"), names, fadeChoices.indexOfFirst { abs(it - clip.fadeIn) < 1e-6 }) { setFade(fadeChoices[it], clip.fadeOut) } }
                    }
                    val fadeOut = @Composable { m: Modifier ->
                        Box(m) { ChoiceRow(tr("ค่อยๆ เบาตอนจบ (เฟดออก)", "Fade out"), names, fadeChoices.indexOfFirst { abs(it - clip.fadeOut) < 1e-6 }) { setFade(clip.fadeIn, fadeChoices[it]) } }
                    }
                    if (phone) {
                        fadeIn(Modifier.fillMaxWidth())
                        Spacer(Modifier.height(12.dp))
                        fadeOut(Modifier.fillMaxWidth())
                    } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        fadeIn(Modifier.weight(1f))
                        fadeOut(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(18.dp))
                    PanelDivider()
                    TextButton(onClick = { playback.stop(); onAdvanced(history.current) }, modifier = Modifier.padding(top = 6.dp)) {
                        Text(tr("ต้องการมากกว่านี้? เปิดในโหมดละเอียด", "Need more? Open in the full editor"))
                    }
                    Text(
                        tr("โหมดละเอียดมีไทม์ไลน์ ซูม ใส่หลายเสียง ตัดแบ่ง และปรับความดังทีละช่วง (โปรเจกต์นี้จะเปิดในโหมดละเอียดจากนั้นไป)",
                            "The full editor has a timeline, zoom, several sounds, splits and volume keys (this project then stays in it)"),
                        style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
    if (renaming) RenameDialog(meta.name, onDismiss = { renaming = false }, onConfirm = { onRename(it); renaming = false })
    if (pickProgress >= 0f) {
        // the phone copying the picked song before it can be read
        BusyDialog(tr("กำลังคัดลอกไฟล์… ${(pickProgress * 100).toInt()}%", "Copying the file… ${(pickProgress * 100).toInt()}%"), pickProgress) { pickJob?.cancel() }
    } else if (opening) {
        BusyDialog(tr("กำลังเปิดเพลง…", "Opening the song…"), -1f) {}
    }
    val c = clip
    if (exportOpen && c != null) {
        val src = c.src
        val ext = src.substringAfterLast('.').lowercase()
        val options = formats(c)
        val f = chosen(c)
        ExportDialog(tr("บันทึกเพลงที่ตัด", "Save the trimmed song"), export, onStart = ::startExport, onClose = { exportOpen = false; export.done = ""; export.error = "" }) {
            ChoiceRow(
                tr("รูปแบบไฟล์", "Format"),
                options.map { if (it == FMT_ORIGINAL) tr("เหมือนต้นฉบับ (.$ext)", "Same as original (.$ext)") else if (it == FMT_WAV) "WAV" else if (it == FMT_M4A) "M4A" else "MP3" },
                options.indexOf(f),
            ) { format = options[it] }
            val note = if (f == FMT_ORIGINAL && ext in losslessExts) tr("เขียนไฟล์แบบเดิมโดยไม่ลดคุณภาพ ตัดตรงจุดพอดี", "Written again without any loss, cut exactly")
                else if (f == FMT_ORIGINAL) tr("ไม่เข้ารหัสใหม่ เสียงไม่ลดคุณภาพและบันทึกเร็ว แต่จุดตัดอาจคลาดราว 0.03 วินาที และต้นไฟล์อาจเงียบเสี้ยววินาที (นานขึ้นถ้าไฟล์คุณภาพต่ำ) อยากได้พอดีเป๊ะให้เลือก MP3 หรือ M4A", "Not encoded again: no quality lost and quick, but the cut may land about 0.03 s off and the very start may be silent for a split second (longer in low-quality files). For an exact cut pick MP3 or M4A")
                else if (f == FMT_WAV) tr("ไฟล์ไม่บีบอัด ขนาดใหญ่ ตัดตรงจุดพอดี", "Uncompressed, large, cut exactly")
                else tr("เข้ารหัสใหม่ ตัดตรงจุดพอดี", "Encoded again, cut exactly")
            Text(note, style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
            Text(
                (if (ext in copyExts && FMT_ORIGINAL !in options) tr("มีเฟดเสียง จึงต้องเข้ารหัสใหม่ ", "Fades need encoding again. ") else "") +
                    (if (trimExt(src, f) == "wav") "" else tr("เก็บชื่อเพลง ศิลปิน และปกไว้ด้วย ", "Title, artist and cover are kept. ")) +
                    tr("ยาว ${fmtTime(c.outS - c.inS)}", "Length ${fmtTime(c.outS - c.inS)}"),
                style = MaterialTheme.typography.bodySmall, color = Palette.textFaint,
            )
        }
    }
}

/** One of the two cut points, as a big button showing its time; [on] when it is the one being moved. */
@Composable
private fun PointChip(label: String, time: Double, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).background(if (on) Palette.accent.copy(alpha = .14f) else Palette.raised)
            .border(1.5.dp, if (on) Palette.accent else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (on) Palette.accent else Palette.textDim)
        Text(fmtFine(time), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Start)
    }
}

/**
 * A sideways drag or a tap: [onBegin] gets where the finger went down once it moves sideways, [onDrag] how far it has gone
 * (and at the end, done), [onTap] where a touch that did not move was. An up-and-down swipe is left to the page, so it still scrolls.
 */
private suspend fun PointerInputScope.sideways(onBegin: (Float) -> Unit, onDrag: (Float, Boolean) -> Unit, onTap: (Float) -> Unit) {
    val slop = viewConfiguration.touchSlop / 2
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var dragging = false
        var dx = 0f
        while (true) {
            val e = awaitPointerEvent()
            val c = e.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (!c.pressed) {
                c.consume()
                if (dragging) onDrag(dx, true) else onTap(down.position.x)
                return@awaitEachGesture
            }
            val d = c.position - down.position
            if (!dragging) {
                if (abs(d.y) > slop * 2 && abs(d.y) > abs(d.x)) return@awaitEachGesture
                if (abs(d.x) <= slop) continue
                dragging = true
                onBegin(down.position.x)
            }
            c.consume()
            dx = d.x
            onDrag(dx, false)
        }
    }
}

/**
 * The loudness outline of [peaks] from second [t0] to [t1], drawn across [x0]..[x1] between [top] and [top] + [h],
 * a column every 2 pixels holding the loudest value under it, coloured by [color] at that second.
 */
private fun DrawScope.wave(peaks: FloatArray?, t0: Double, t1: Double, x0: Float, x1: Float, top: Float, h: Float, color: (Double) -> Color) {
    if (peaks == null || x1 - x0 < 1f || t1 <= t0) return
    val mid = top + h / 2
    val amp = h / 2 * .94f
    val spp = (t1 - t0) / (x1 - x0)
    var x = x0
    var i0 = (t0 * PEAKS_PER_SEC).toInt()
    while (x < x1) {
        val i1 = max(i0 + 1, ((t0 + (x + 2f - x0) * spp) * PEAKS_PER_SEC).toInt())
        var v = 0f
        for (i in max(0, i0) until min(peaks.size, i1)) if (peaks[i] > v) v = peaks[i]
        val y = max(v * amp, .75f)
        drawLine(color(t0 + (x - x0) * spp), Offset(x, mid - y), Offset(x, mid + y), 1.5f)
        x += 2f
        i0 = i1
    }
}

/**
 * The whole song with its two cut points as handles: drag a handle to move it, tap or drag anywhere else to move the playhead.
 * [onSeek] and [onCut] get a second and whether the drag is over.
 */
@Composable
private fun Overview(
    peaks: FloatArray?, len: Double, inS: Double, outS: Double, playhead: Double, point: Int, modifier: Modifier,
    onSeek: (Double, Boolean) -> Unit, onCut: (Int, Double, Boolean) -> Unit, onPoint: (Int) -> Unit,
) {
    val cut by rememberUpdatedState(inS to outS)
    val active by rememberUpdatedState(point)
    val seek by rememberUpdatedState(onSeek)
    val move by rememberUpdatedState(onCut)
    val pick by rememberUpdatedState(onPoint)
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Palette.panel)) {
        Canvas(Modifier.fillMaxSize().pointerInput(len) {
            // room at the sides, so a handle at either end can still be taken
            val pad = 14.dp.toPx()
            val grab = 26.dp.toPx()
            // read each time: the view changes size when the phone turns
            fun w() = size.width - 2 * pad
            fun tOf(x: Float) = ((x - pad) / w() * len).coerceIn(0.0, len)
            fun xOf(t: Double) = pad + (t / len * w()).toFloat()
            // the handle under [x]: the nearer one, or when they sit together the one being worked on; -1 for none
            fun handleAt(x: Float): Int {
                val (a, b) = cut
                val da = abs(x - xOf(a))
                val db = abs(x - xOf(b))
                return if (min(da, db) > grab) -1 else if (abs(da - db) < 2f) active else if (da < db) POINT_START else POINT_END
            }
            var which = -1
            var t0 = 0.0
            var x0 = 0f
            sideways(
                onBegin = { x ->
                    which = handleAt(x)
                    t0 = if (which == POINT_START) cut.first else cut.second
                    x0 = x
                },
                onDrag = { dx, done -> if (which < 0) seek(tOf(x0 + dx), done) else move(which, t0 + dx / w() * len, done) },
                onTap = { x -> val h = handleAt(x); if (h >= 0) pick(h) else seek(tOf(x), true) },
            )
        }) {
            if (len <= 0) return@Canvas
            val pad = 14.dp.toPx()
            val gripH = 22.dp.toPx()
            val w = size.width - 2 * pad
            fun xOf(t: Double) = pad + (t / len * w).toFloat()
            val xa = xOf(inS)
            val xb = xOf(outS)
            val waveTop = 6.dp.toPx()
            val waveH = size.height - gripH - waveTop - 4.dp.toPx()
            drawRect(Palette.audio.copy(alpha = .10f), Offset(xa, 0f), Size(xb - xa, size.height - gripH))
            val cutAway = Palette.textFaint.copy(alpha = .45f)
            wave(peaks, 0.0, len, pad, pad + w, waveTop, waveH) { t -> if (t >= inS && t <= outS) Palette.audio else cutAway }
            for ((x, which) in listOf(xa to POINT_START, xb to POINT_END)) {
                val c = if (which == point) Palette.accent else Palette.accent.copy(alpha = .55f)
                drawLine(c, Offset(x, 0f), Offset(x, size.height - gripH), (if (which == point) 2.5f else 1.5f) * density)
                val gw = 18.dp.toPx()
                drawRoundRect(c, Offset(x - gw / 2, size.height - gripH), Size(gw, gripH - 2.dp.toPx()), CornerRadius(5.dp.toPx()))
                for (k in listOf(-2.5f, 2.5f)) drawLine(Palette.ground, Offset(x + k * density, size.height - gripH + 6.dp.toPx()), Offset(x + k * density, size.height - 8.dp.toPx()), density)
            }
        }
        // the playhead on its own layer: it moves all the time while playing, the waveform does not
        Canvas(Modifier.fillMaxSize()) {
            if (len <= 0) return@Canvas
            val pad = 14.dp.toPx()
            val x = pad + (playhead / len * (size.width - 2 * pad)).toFloat()
            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height - 22.dp.toPx()), 1.5f * density)
        }
    }
}

/**
 * A close-up of [FINE_SPAN] seconds around the cut point being worked on, which sits on the middle line: drag to move it
 * finely (the view holds still while dragging, then centres on it again), tap to move the playhead there.
 */
@Composable
private fun Fine(
    peaks: FloatArray?, len: Double, inS: Double, outS: Double, playhead: Double, point: Int, modifier: Modifier,
    onSeek: (Double, Boolean) -> Unit, onCut: (Int, Double, Boolean) -> Unit,
) {
    val at = if (point == POINT_START) inS else outS
    // while dragging, the view stays where the drag began
    var held by remember { mutableStateOf<Double?>(null) }
    val center = held ?: at
    val span = min(FINE_SPAN, max(len, 1.0))
    val atNow by rememberUpdatedState(at)
    val pointNow by rememberUpdatedState(point)
    val seek by rememberUpdatedState(onSeek)
    val move by rememberUpdatedState(onCut)
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Palette.panel)) {
        Canvas(Modifier.fillMaxSize().pointerInput(len) {
            fun pps() = size.width / span
            var c0 = 0.0
            var which = POINT_START
            sideways(
                onBegin = { c0 = atNow; which = pointNow; held = c0 },
                onDrag = { dx, done ->
                    move(which, c0 + dx / pps(), done)
                    if (done) held = null
                },
                onTap = { x -> seek(atNow + (x - size.width / 2) / pps(), true) },
            )
        }) {
            val pps = size.width / span
            fun xOf(t: Double) = size.width / 2 + ((t - center) * pps).toFloat()
            val t0 = max(0.0, center - span / 2)
            val t1 = min(len, center + span / 2)
            val top = 12.dp.toPx()
            val h = size.height - top - 4.dp.toPx()
            val ka = xOf(inS).coerceIn(0f, size.width)
            val kb = xOf(outS).coerceIn(0f, size.width)
            drawRect(Palette.audio.copy(alpha = .10f), Offset(ka, 0f), Size(kb - ka, size.height))
            // a tick each second, longer every five
            var s = ceil(t0)
            while (s <= t1) {
                val x = xOf(s)
                val long = (s.roundToLong() % 5L) == 0L
                drawLine(Palette.textFaint.copy(alpha = .6f), Offset(x, 0f), Offset(x, (if (long) 9 else 5).dp.toPx()), density)
                s += 1.0
            }
            val cutAway = Palette.textFaint.copy(alpha = .45f)
            wave(peaks, t0, t1, xOf(t0), xOf(t1), top, h) { t -> if (t >= inS && t <= outS) Palette.audio else cutAway }
            val other = if (point == POINT_START) outS else inS
            if (abs(other - center) < span / 2) drawLine(Palette.accent.copy(alpha = .55f), Offset(xOf(other), 0f), Offset(xOf(other), size.height), 1.5f * density)
            if (abs(playhead - center) < span / 2) drawLine(Color.White, Offset(xOf(playhead), 0f), Offset(xOf(playhead), size.height), 1.5f * density)
            val x = xOf(at)
            drawLine(Palette.accent, Offset(x, 0f), Offset(x, size.height), 2.5f * density)
            val tri = Path().apply { moveTo(x - 7.dp.toPx(), 0f); lineTo(x + 7.dp.toPx(), 0f); lineTo(x, 9.dp.toPx()); close() }
            drawPath(tri, Palette.accent)
        }
    }
}
