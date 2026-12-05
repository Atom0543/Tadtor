package app.tadtor.audio

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tadtor.BackBar
import app.tadtor.ChoiceRow
import app.tadtor.ErrorStrip
import app.tadtor.ExportDialog
import app.tadtor.ExportJob
import app.tadtor.Gap
import app.tadtor.History
import app.tadtor.NumberField
import app.tadtor.Palette
import app.tadtor.PanelDivider
import app.tadtor.PanelSection
import app.tadtor.ProjectMeta
import app.tadtor.RenameDialog
import app.tadtor.SoundPlayer
import app.tadtor.Store
import app.tadtor.TLane
import app.tadtor.Timeline
import app.tadtor.ToolButton
import app.tadtor.audioPeaks
import app.tadtor.cover.readTags
import app.tadtor.fmtTime
import app.tadtor.json
import app.tadtor.mixArgs
import app.tadtor.pickFiles
import app.tadtor.pickSaveFile
import app.tadtor.probeMedia
import app.tadtor.readBytes
import app.tadtor.runFfmpeg
import app.tadtor.tr
import app.tadtor.typeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString

private const val DOC_FILE = "audio.json"

// export formats
const val FMT_MP3 = 0
const val FMT_WAV = 1
const val FMT_M4A = 2

/** Codec arguments and file extension for an audio export format. */
fun audioCodec(format: Int): Pair<List<String>, String> =
    if (format == FMT_WAV) listOf("-c:a", "pcm_s16le") to "wav"
    else if (format == FMT_M4A) listOf("-c:a", "aac", "-b:a", "192k") to "m4a"
    else listOf("-c:a", "libmp3lame", "-q:a", "2", "-id3v2_version", "3") to "mp3"

/** Plays a timeline's sound from a second onward and moves the playhead with it. */
class Playback {
    var player by mutableStateOf<SoundPlayer?>(null)
    val playing get() = player != null
    fun stop() { player?.stop(); player = null }
}

@Composable
fun AudioEditor(meta: ProjectMeta, onBack: () -> Unit, onRename: (String) -> Unit) {
    val initial = remember(meta.id) { Store.readProjectFile(meta.id, DOC_FILE)?.let { runCatching { json.decodeFromString<AudioDoc>(it) }.getOrNull() } ?: AudioDoc() }
    val history = remember(meta.id) { History(initial) }
    val doc = history.current
    var selected by remember { mutableStateOf<String?>(null) }
    var playhead by remember { mutableStateOf(0.0) }
    val playback = remember { Playback() }
    val peaks = remember { mutableStateMapOf<String, FloatArray>() }
    var error by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    val export = remember { ExportJob() }
    var format by remember { mutableStateOf(FMT_MP3) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val total = doc.clips.maxOfOrNull { it.end } ?: 0.0
    val pickTitle = tr("เพิ่มเสียง", "Add sound")
    val saveTitle = tr("บันทึกไฟล์เสียง", "Save sound file")
    val notSound = tr("ไฟล์นี้ไม่มีเสียง: ", "No sound in: ")

    DisposableEffect(Unit) { onDispose { playback.stop() } }
    LaunchedEffect(doc.clips.map { it.src }.toSet()) {
        for (src in doc.clips.map { it.src }.distinct()) {
            if (src !in peaks) audioPeaks(Store.assetPath(meta.id, src), PEAKS_PER_SEC)?.let { peaks[src] = it }
        }
    }

    fun save(d: AudioDoc) = scope.launch(Dispatchers.IO) { Store.writeProjectFile(meta, DOC_FILE, json.encodeToString(d)) }
    fun commit(d: AudioDoc) { history.commit(d); save(history.current) }
    fun undo() { history.undo(); save(history.current) }
    fun redo() { history.redo(); save(history.current) }
    fun change(id: String, f: (AudioClip) -> AudioClip) = commit(history.current.copy(clips = history.current.clips.update(id, f)))
    fun preview(id: String, f: (AudioClip) -> AudioClip) = history.preview(history.current.copy(clips = history.current.clips.update(id, f)))

    fun play() {
        val d = history.current
        val end = d.clips.maxOfOrNull { it.end } ?: return
        if (playhead >= end - .05) playhead = 0.0
        val inputs = mutableListOf<String>()
        val parts = d.clips.mixParts(meta.id, inputs)
        val from = playhead
        val p = SoundPlayer(mixArgs(inputs, parts, from, end))
        playback.player = p
        scope.launch {
            while (playback.player === p) {
                playhead = from + p.position
                if (playhead >= end) { playback.stop(); playhead = end }
                delay(30)
            }
        }
    }
    fun toggle() { if (playback.playing) playback.stop() else play() }
    fun seek(t: Double) {
        val was = playback.playing
        playback.stop()
        playhead = t
        if (was) play()
    }
    fun split() {
        val (list, right) = history.current.clips.splitAt(playhead, selected) ?: return
        commit(history.current.copy(clips = list))
        selected = right
    }
    fun delete() {
        val id = selected ?: return
        commit(history.current.copy(clips = history.current.clips.filter { it.id != id }))
        selected = null
    }
    fun importSounds() {
        scope.launch {
            val paths = pickFiles(pickTitle, soundExts, multiple = true)
            if (paths.isEmpty()) return@launch
            var d = history.current
            val failed = mutableListOf<String>()
            for (p in paths) {
                val file = p.substringAfterLast('\\').substringAfterLast('/')
                val name = withContext(Dispatchers.IO) { runCatching { Store.importAsset(meta.id, p) }.getOrNull() }
                val info = name?.let { probeMedia(Store.assetPath(meta.id, it)) }
                if (name == null || info == null || !info.hasAudio) { failed += file; continue }
                val at = d.clips.filter { it.lane == 0 }.maxOfOrNull { it.end } ?: 0.0
                d = d.copy(clips = d.clips + AudioClip(newId(), name, file.substringBeforeLast('.'), 0.0, info.duration, info.duration, at))
                // a new project takes its tags from the first song added
                if (d.title.isEmpty() && d.artist.isEmpty()) {
                    val tags = withContext(Dispatchers.IO) { runCatching { readTags(readBytes(p), file.substringAfterLast('.').lowercase()) }.getOrNull() }
                    if (tags != null) d = d.copy(title = tags.title, artist = tags.artist)
                }
            }
            error = if (failed.isEmpty()) "" else notSound + failed.joinToString(", ")
            if (d !== history.current) commit(d)
        }
    }
    fun startExport() {
        export.error = ""
        export.job = scope.launch {
            val d = history.current
            val end = d.clips.maxOfOrNull { it.end } ?: return@launch
            val (codec, ext) = audioCodec(format)
            val out = pickSaveFile(saveTitle, d.title.ifBlank { meta.name }, ext) ?: return@launch
            export.progress = 0f
            val inputs = mutableListOf<String>()
            val parts = d.clips.mixParts(meta.id, inputs)
            val tags = listOf("title" to d.title, "artist" to d.artist, "album" to d.album).filter { it.second.isNotBlank() }
                .flatMap { listOf("-metadata", "${it.first}=${it.second}") }
            try {
                val err = runFfmpeg(mixArgs(inputs, parts, 0.0, end) + codec + tags + out) { t -> export.progress = (t / end).toFloat().coerceIn(0f, 1f) }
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
                if (e.type != KeyEventType.KeyDown) false
                else if (e.isCtrlPressed && e.key == Key.Z && !e.isShiftPressed) { undo(); true }
                else if (e.isCtrlPressed && (e.key == Key.Y || (e.key == Key.Z && e.isShiftPressed))) { redo(); true }
                else if (e.key == Key.Spacebar) { toggle(); true }
                else if (e.key == Key.S && !e.isCtrlPressed) { split(); true }
                else if (e.key == Key.Delete) { delete(); true }
                else false
            },
    ) {
        BackBar(meta.name, onBack, dot = typeColor(meta.type), onTitle = { renaming = true }) {
            ToolButton(Icons.AutoMirrored.Outlined.Undo, tr("ย้อนกลับ (Ctrl+Z)", "Undo (Ctrl+Z)"), ::undo, enabled = history.canUndo)
            ToolButton(Icons.AutoMirrored.Outlined.Redo, tr("ทำซ้ำ (Ctrl+Y)", "Redo (Ctrl+Y)"), ::redo, enabled = history.canRedo)
            Gap(12)
            Button(onClick = { playback.stop(); exportOpen = true }, enabled = doc.clips.isNotEmpty()) { Text(tr("ส่งออก", "Export")) }
            Gap(8)
        }
        if (error.isNotEmpty()) ErrorStrip(error) { error = "" }
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Transport(
                    playing = playback.playing, playhead = playhead, total = total,
                    onAdd = ::importSounds, onToStart = { seek(0.0) }, onPlay = ::toggle, onSplit = ::split, onDelete = ::delete,
                    canDelete = selected != null,
                )
                val lanes = (doc.clips.maxOfOrNull { it.lane } ?: -1) + 2
                Timeline(
                    lanes = List(lanes) { i ->
                        TLane(0, tr("เสียง ${i + 1}", "Sound ${i + 1}"), 76.dp, doc.clips.filter { it.lane == i }.map { it.toItem(Palette.audio, peaks[it.src]) })
                    },
                    playhead = playhead, selected = setOfNotNull(selected), modifier = Modifier.fillMaxSize(),
                    onSeek = ::seek,
                    onSelect = { id, _ -> selected = id; focus.requestFocus() },
                    onMove = { id, start, lane, done ->
                        val next = history.committed.copy(clips = history.committed.clips.update(id) { it.copy(at = start, lane = lane) })
                        if (done) commit(next) else history.preview(next)
                    },
                    onReorder = { _, _ -> },
                    onTrim = { id, dl, dr, done ->
                        val next = history.committed.copy(clips = history.committed.clips.update(id) { it.trimmed(dl, dr) })
                        if (done) commit(next) else history.preview(next)
                    },
                )
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
            Column(Modifier.width(280.dp).fillMaxHeight().background(Palette.panel).verticalScroll(rememberScrollState())) {
                val clip = doc.clips.firstOrNull { it.id == selected }
                if (clip != null) {
                    AudioClipPanel(clip, { f -> preview(clip.id, f) }, { f -> change(clip.id, f) }, ::delete)
                } else {
                    Text(tr("แท็กของไฟล์", "File tags"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, top = 14.dp))
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TagField(tr("ชื่อเพลง", "Title"), doc.title) { commit(history.current.copy(title = it)) }
                        TagField(tr("ศิลปิน", "Artist"), doc.artist) { commit(history.current.copy(artist = it)) }
                        TagField(tr("อัลบั้ม", "Album"), doc.album) { commit(history.current.copy(album = it)) }
                    }
                    PanelDivider()
                    Text(
                        tr(
                            "คลิกท่อนเสียงเพื่อปรับเสียงดังและเฟด ลากเพื่อย้าย ลากขอบเพื่อตัดหัวท้าย กด S เพื่อตัดที่เส้นเวลา Space เล่น/หยุด",
                            "Click a clip for volume and fades. Drag to move, drag its edges to trim. S cuts at the playhead, Space plays/pauses.",
                        ),
                        style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
    if (renaming) RenameDialog(meta.name, onDismiss = { renaming = false }, onConfirm = { onRename(it); renaming = false })
    if (exportOpen) {
        ExportDialog(tr("ส่งออกเสียง", "Export sound"), export, onStart = ::startExport, onClose = { exportOpen = false; export.done = ""; export.error = "" }) {
            ChoiceRow(tr("รูปแบบไฟล์", "Format"), listOf("MP3", "WAV", "M4A"), format) { format = it }
            Text(
                tr("ใส่แท็กชื่อเพลง/ศิลปินให้ด้วย ยาว ${fmtTime(total)}", "Tags (title/artist) are included. Length ${fmtTime(total)}"),
                style = MaterialTheme.typography.bodySmall, color = Palette.textFaint,
            )
        }
    }
}

/** Add, play and cut controls above a timeline. */
@Composable
fun Transport(
    playing: Boolean,
    playhead: Double,
    total: Double,
    onAdd: () -> Unit,
    onToStart: () -> Unit,
    onPlay: () -> Unit,
    onSplit: () -> Unit,
    onDelete: () -> Unit,
    canDelete: Boolean,
    addLabel: String = tr("เพิ่มเสียง", "Add sound"),
    extra: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).background(Palette.panel).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onAdd) {
            Icon(Icons.Outlined.LibraryMusic, null, Modifier.size(17.dp))
            Gap(6)
            Text(addLabel)
        }
        extra()
        Spacer(Modifier.weight(1f))
        ToolButton(Icons.Outlined.SkipPrevious, tr("ไปต้น", "To start"), onToStart)
        ToolButton(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (playing) tr("หยุด (Space)", "Pause (Space)") else tr("เล่น (Space)", "Play (Space)"), onPlay, selected = playing)
        Gap(8)
        Text("${fmtTime(playhead)} / ${fmtTime(total)}", style = MaterialTheme.typography.labelLarge, color = Palette.textDim, modifier = Modifier.width(120.dp))
        Spacer(Modifier.weight(1f))
        ToolButton(Icons.Outlined.ContentCut, tr("ตัดที่เส้นเวลา (S)", "Cut at playhead (S)"), onSplit)
        ToolButton(Icons.Outlined.Delete, tr("ลบ (Delete)", "Delete (Delete)"), onDelete, enabled = canDelete)
    }
}

/** Settings of one sound clip: where it starts, how loud, fades, mute. */
@Composable
fun AudioClipPanel(clip: AudioClip, onPreview: ((AudioClip) -> AudioClip) -> Unit, onChange: ((AudioClip) -> AudioClip) -> Unit, onDelete: () -> Unit) {
    Text(clip.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp))
    Text(tr("ยาว ${fmtTime(clip.length)}", "Length ${fmtTime(clip.length)}"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(start = 16.dp))
    PanelSection(tr("เริ่มที่", "Starts at")) {
        NumberField(tr("วินาที", "Sec"), clip.at.toFloat(), { v -> onPreview { it.copy(at = v.toDouble()) } }, { v -> onChange { it.copy(at = v.toDouble()) } }, Modifier.fillMaxWidth(), suffix = "s", step = .05f, min = 0f, decimals = 2)
    }
    PanelSection(tr("ความดัง", "Volume")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberField(tr("ดัง", "Vol"), clip.volume * 100f, { v -> onPreview { it.copy(volume = v / 100f) } }, { v -> onChange { it.copy(volume = v / 100f) } }, Modifier.weight(1f), suffix = "%", min = 0f, max = 400f)
            Gap(8)
            ToolButton(
                if (clip.muted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                if (clip.muted) tr("เปิดเสียง", "Unmute") else tr("ปิดเสียง", "Mute"),
                { onChange { it.copy(muted = !it.muted) } }, selected = clip.muted,
            )
        }
    }
    PanelSection(tr("เฟด", "Fades")) {
        Row {
            NumberField(tr("เข้า", "In"), clip.fadeIn.toFloat(), { v -> onPreview { it.copy(fadeIn = v.toDouble()) } }, { v -> onChange { it.copy(fadeIn = v.toDouble()) } }, Modifier.weight(1f), suffix = "s", step = .02f, min = 0f, max = clip.length.toFloat(), decimals = 2)
            Gap(8)
            NumberField(tr("ออก", "Out"), clip.fadeOut.toFloat(), { v -> onPreview { it.copy(fadeOut = v.toDouble()) } }, { v -> onChange { it.copy(fadeOut = v.toDouble()) } }, Modifier.weight(1f), suffix = "s", step = .02f, min = 0f, max = clip.length.toFloat(), decimals = 2)
        }
    }
    PanelDivider()
    Box(Modifier.padding(16.dp)) {
        OutlinedButton(onClick = onDelete) {
            Icon(Icons.Outlined.Delete, null, Modifier.size(16.dp), tint = Palette.danger)
            Gap(6)
            Text(tr("ลบท่อนนี้", "Delete clip"), color = Palette.danger)
        }
    }
}

/** A text box that saves when you press Enter or leave it, so typing makes one undo step. */
@Composable
fun TagField(label: String, value: String, onCommit: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    OutlinedTextField(
        text, { text = it }, label = { Text(label) }, singleLine = true,
        modifier = Modifier.fillMaxWidth().onFocusChanged { if (focused && !it.isFocused && text != value) onCommit(text.trim()); focused = it.isFocused },
        keyboardActions = KeyboardActions(onDone = { if (text != value) onCommit(text.trim()) }),
    )
}
