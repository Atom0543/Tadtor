package app.tadtor.audio

import kotlin.math.max
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Dialog
import app.tadtor.BusyDialog
import app.tadtor.TYPE_AUDIO
import app.tadtor.TimelineView
import app.tadtor.pickProgress
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlin.math.min
import kotlin.math.roundToInt
import app.tadtor.KeyColor
import app.tadtor.LocalSettings
import app.tadtor.actionOf
import app.tadtor.SC_UNDO
import app.tadtor.SC_REDO
import app.tadtor.SC_REDO2
import app.tadtor.SC_PLAY
import app.tadtor.SC_SPLIT
import app.tadtor.SC_DELETE
import app.tadtor.SC_START
import app.tadtor.SC_END
import app.tadtor.SC_BACK
import app.tadtor.SC_NEXT
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tadtor.BackBar
import app.tadtor.compact
import app.tadtor.ON_ANDROID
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
import app.tadtor.fmtTime
import app.tadtor.json
import app.tadtor.mixArgs
import app.tadtor.pickFiles
import app.tadtor.pickSaveFile
import app.tadtor.probeMedia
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

// project saves go one at a time, in order: two at once could leave an older one on disk
private val saving = Dispatchers.IO.limitedParallelism(1)

/** Makes an audio project for cutting one song simply; the song itself comes in when the editor opens. */
fun createSimpleAudio(name: String): ProjectMeta {
    val meta = Store.createProject(TYPE_AUDIO, name)
    Store.writeProjectFile(meta, DOC_FILE, json.encodeToString(AudioDoc(mode = AUDIO_SIMPLE)))
    return meta
}

/** An audio project, in the editor its mode asks for. [startFiles] is the song picked for a new simple project. */
@Composable
fun AudioEditor(meta: ProjectMeta, startFiles: List<String>, onBack: () -> Unit, onRename: (String) -> Unit) {
    var initial by remember(meta.id) { mutableStateOf(Store.readProjectFile(meta.id, DOC_FILE)?.let { runCatching { json.decodeFromString<AudioDoc>(it) }.getOrNull() } ?: AudioDoc()) }
    val scope = rememberCoroutineScope()
    fun save(d: AudioDoc) { scope.launch(saving) { Store.writeProjectFile(meta, DOC_FILE, json.encodeToString(d)) } }
    if (initial.mode == AUDIO_SIMPLE) {
        SimpleAudio(meta, initial, startFiles, ::save, onBack, onRename, onAdvanced = { d ->
            val next = d.copy(mode = AUDIO_ADVANCED)
            save(next)
            initial = next
        })
    } else {
        AdvancedAudio(meta, initial, ::save, onBack, onRename)
    }
}

/** Asks how a new audio project is edited: cutting one song simply, or the full timeline. */
@Composable
fun NewAudioDialog(onClose: () -> Unit, onSimple: () -> Unit, onAdvanced: () -> Unit) {
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.raised).padding(20.dp)) {
            Text(tr("ตัดต่อเสียงแบบไหน", "How do you want to edit?"), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            ModeCard(
                Icons.Outlined.ContentCut, tr("ตัดเพลงแบบง่าย", "Quick trim"),
                tr("เลือกเพลงหนึ่งไฟล์ ตั้งจุดเริ่มกับจุดจบ ฟัง แล้วบันทึก", "Pick one song, set where it starts and ends, listen, save"), onSimple,
            )
            Spacer(Modifier.height(10.dp))
            ModeCard(
                Icons.Outlined.GraphicEq, tr("ตัดต่อแบบละเอียด", "Full editor"),
                tr("ไทม์ไลน์ ซูม ใส่หลายเสียง ตัดแบ่ง ปรับความดังทีละช่วง เฟด แก้แท็ก", "Timeline, zoom, several sounds, splits, volume keys, fades, tags"), onAdvanced,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = onClose) { Text(tr("ยกเลิก", "Cancel")) } }
        }
    }
}

@Composable
private fun ModeCard(icon: ImageVector, title: String, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 76.dp).clip(RoundedCornerShape(12.dp)).background(Palette.panel).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Palette.audio.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(24.dp), tint = Palette.audio)
        }
        Gap(14)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = Palette.textFaint)
    }
}

/** The full audio editor: sounds on a timeline, each with its own volume, volume keys and fades. */
@Composable
private fun AdvancedAudio(meta: ProjectMeta, initial: AudioDoc, save: (AudioDoc) -> Unit, onBack: () -> Unit, onRename: (String) -> Unit) {
    val history = remember(meta.id) { History(initial) }
    val doc = history.current
    val settings = LocalSettings.current
    var selected by remember { mutableStateOf<String?>(null) }
    var playhead by remember { mutableStateOf(0.0) }
    val playback = remember { Playback() }
    val peaks = remember { mutableStateMapOf<String, FloatArray>() }
    var error by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf(false) }
    var tagsOpen by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    val export = remember { ExportJob() }
    var format by remember { mutableStateOf(FMT_MP3) }
    var pickJob by remember { mutableStateOf<Job?>(null) }
    val view = remember { TimelineView() }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val total = doc.clips.maxOfOrNull { it.end } ?: 0.0
    val pickTitle = tr("เพิ่มเสียง", "Add sound")
    val saveTitle = tr("บันทึกไฟล์เสียง", "Save sound file")
    val notSound = tr("ไฟล์นี้ไม่มีเสียง: ", "No sound in: ")

    DisposableEffect(Unit) { onDispose { playback.stop() } }
    LaunchedEffect(doc.clips.map { it.src }.toSet()) {
        for (a in doc.clips.distinctBy { it.src }) {
            if (a.src !in peaks) Peaks.of(meta.id, a.src, a.srcLen) { peaks[a.src] = it }?.let { peaks[a.src] = it }
        }
    }
    // the whole project in view when it opens and when the first sound comes in
    LaunchedEffect(total > 0) {
        if (total <= 0) return@LaunchedEffect
        snapshotFlow { view.width }.first { it > 0f }
        view.fit(total)
    }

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
    // while the playhead is dragged the sound waits, and plays on from where the drag rests (not once per step of it)
    var resume by remember { mutableStateOf<Job?>(null) }
    fun seek(t: Double) {
        val was = playback.playing || resume?.isActive == true
        playback.stop()
        resume?.cancel()
        playhead = t
        if (was) resume = scope.launch { delay(150); play() }
    }
    // the sound changed while playing (volume, keys, fades, mute, moves): carry on from here with the new mix
    val mix = remember(doc) { doc.clips.mixParts(meta.id, mutableListOf()) }
    LaunchedEffect(mix) { if (playback.playing) { delay(120); seek(playhead) } }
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
        pickJob = scope.launch {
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
                // a new project takes its tags from the first song added (as ffmpeg read them: the file itself is never loaded whole)
                if (d.title.isEmpty() && d.artist.isEmpty()) d = d.copy(title = info.title, artist = info.artist)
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
                // a sound has no frames: back and forward step a tenth of a second
                val a = settings.actionOf(e)
                if (a == SC_UNDO) { undo(); true }
                else if (a == SC_REDO || a == SC_REDO2) { redo(); true }
                else if (a == SC_PLAY) { toggle(); true }
                else if (a == SC_SPLIT) { split(); true }
                else if (a == SC_DELETE) { delete(); true }
                else if (a == SC_START) { seek(0.0); true }
                else if (a == SC_END) { seek(total); true }
                else if (a == SC_BACK) { seek(max(0.0, playhead - .1)); true }
                else if (a == SC_NEXT) { seek(min(total, playhead + .1)); true }
                else false
            },
    ) {
        val touch = if (ON_ANDROID) 44 else 34
        BackBar(meta.name, onBack, dot = typeColor(meta.type), onTitle = { renaming = true }) {
            ToolButton(Icons.AutoMirrored.Outlined.Undo, tr("ย้อนกลับ (Ctrl+Z)", "Undo (Ctrl+Z)"), ::undo, enabled = history.canUndo, size = touch)
            ToolButton(Icons.AutoMirrored.Outlined.Redo, tr("ทำซ้ำ (Ctrl+Y)", "Redo (Ctrl+Y)"), ::redo, enabled = history.canRedo, size = touch)
            Gap(12)
            Button(onClick = { playback.stop(); exportOpen = true }, enabled = doc.clips.isNotEmpty()) { Text(tr("ส่งออก", "Export")) }
            Gap(8)
        }
        if (error.isNotEmpty()) ErrorStrip(error) { error = "" }
        // the sounds and their timeline
        val work = @Composable { m: Modifier, phone: Boolean ->
            Column(m) {
                Transport(
                    playing = playback.playing, playhead = playhead, total = total, phone = phone,
                    onAdd = ::importSounds, onToStart = { seek(0.0) }, onPlay = ::toggle, onSplit = ::split, onDelete = ::delete,
                    canDelete = selected != null, onZoom = { view.zoom(it, playhead) }, onFit = { view.fit(total) },
                )
                val lanes = (doc.clips.maxOfOrNull { it.lane } ?: -1) + 2
                Timeline(
                    lanes = List(lanes) { i ->
                        TLane(0, tr("เสียง ${i + 1}", "Sound ${i + 1}"), 76.dp, doc.clips.filter { it.lane == i }.map { it.toItem(Palette.audio, peaks[it.src]) })
                    },
                    playhead = playhead, selected = setOfNotNull(selected), view = view, modifier = Modifier.fillMaxSize(),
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
        }
        // the selected sound, or the file tags
        val side = @Composable { m: Modifier ->
            Column(m.background(Palette.panel).verticalScroll(rememberScrollState())) {
                val clip = doc.clips.firstOrNull { it.id == selected }
                if (clip != null) {
                    AudioClipPanel(clip, playhead - clip.at, { f -> preview(clip.id, f) }, { f -> change(clip.id, f) }, ::seek, ::delete)
                } else {
                    Text(tr("แท็กของไฟล์", "File tags"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, top = 14.dp))
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TagField(tr("ชื่อเพลง", "Title"), doc.title) { commit(history.current.copy(title = it)) }
                        TagField(tr("ศิลปิน", "Artist"), doc.artist) { commit(history.current.copy(artist = it)) }
                        TagField(tr("อัลบั้ม", "Album"), doc.album) { commit(history.current.copy(album = it)) }
                    }
                    PanelDivider()
                    Text(
                        if (ON_ANDROID) tr(
                            "แตะท่อนเสียงเพื่อปรับเสียงดังและเฟด ลากเพื่อย้าย ลากขอบเพื่อตัดหัวท้าย",
                            "Tap a clip for volume and fades. Drag to move, drag its edges to trim.",
                        ) else tr(
                            "คลิกท่อนเสียงเพื่อปรับเสียงดังและเฟด ลากเพื่อย้าย ลากขอบเพื่อตัดหัวท้าย กด S เพื่อตัดที่เส้นเวลา Space เล่น/หยุด",
                            "Click a clip for volume and fades. Drag to move, drag its edges to trim. S cuts at the playhead, Space plays/pauses.",
                        ),
                        style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (compact) Column(Modifier.fillMaxSize()) {
                // a phone: the timeline on top; under it the selected sound's settings, or one line of help and the tags
                work(Modifier.weight(1f).fillMaxWidth(), true)
                Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
                val clip = doc.clips.firstOrNull { it.id == selected }
                if (clip != null) Column(Modifier.weight(1f).fillMaxWidth().background(Palette.panel)) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("ท่อนที่เลือก", "Selected clip"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim, modifier = Modifier.weight(1f))
                        ToolButton(Icons.Outlined.Close, tr("ปิด", "Close"), { selected = null }, size = 44)
                    }
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        AudioClipPanel(clip, playhead - clip.at, { f -> preview(clip.id, f) }, { f -> change(clip.id, f) }, ::seek, ::delete)
                    }
                } else Row(
                    Modifier.fillMaxWidth().background(Palette.panel).padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (doc.clips.isEmpty()) tr("กด \"เพิ่มเสียง\" เพื่อเริ่ม", "Press \"Add sound\" to begin")
                        else tr("แตะท่อนเสียงเพื่อปรับและตัด ลากขอบเพื่อตัดหัวท้าย สองนิ้วถ่างเพื่อซูม", "Tap a clip to adjust or cut it, drag its edges to trim, pinch to zoom"),
                        style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.weight(1f),
                    )
                    Gap(8)
                    OutlinedButton(onClick = { tagsOpen = true }, modifier = Modifier.height(44.dp)) { Text(tr("แท็กเพลง", "Tags")) }
                }
            } else Row(Modifier.fillMaxSize()) {
                work(Modifier.weight(1f).fillMaxHeight(), false)
                Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                side(Modifier.width(280.dp).fillMaxHeight())
            }
        }
    }
    if (renaming) RenameDialog(meta.name, onDismiss = { renaming = false }, onConfirm = { onRename(it); renaming = false })
    if (tagsOpen) TagsDialog(doc, onDone = { commit(it); tagsOpen = false }, onClose = { tagsOpen = false })
    if (pickProgress >= 0f) {
        // the phone copying what was picked, before it can be read
        BusyDialog(tr("กำลังคัดลอกไฟล์… ${(pickProgress * 100).toInt()}%", "Copying the file… ${(pickProgress * 100).toInt()}%"), pickProgress) { pickJob?.cancel() }
    }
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

/** Add, play, zoom and cut controls above a timeline; on a phone ([phone]) in two rows. Buttons are finger-sized on Android. */
@Composable
fun Transport(
    playing: Boolean,
    playhead: Double,
    total: Double,
    phone: Boolean,
    onAdd: () -> Unit,
    onToStart: () -> Unit,
    onPlay: () -> Unit,
    onSplit: () -> Unit,
    onDelete: () -> Unit,
    canDelete: Boolean,
    onZoom: (Float) -> Unit,
    onFit: () -> Unit,
) {
    val size = if (ON_ANDROID) 44 else 34
    val add = @Composable {
        TextButton(onClick = onAdd) {
            Icon(Icons.Outlined.LibraryMusic, null, Modifier.size(17.dp))
            Gap(6)
            Text(tr("เพิ่มเสียง", "Add sound"))
        }
    }
    val time = @Composable { m: Modifier -> Text("${fmtTime(playhead)} / ${fmtTime(total)}", style = MaterialTheme.typography.labelLarge, color = Palette.textDim, modifier = m, maxLines = 1) }
    val play = @Composable {
        ToolButton(Icons.Outlined.SkipPrevious, tr("ไปต้น", "To start"), onToStart, size = size)
        ToolButton(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (playing) tr("หยุด (Space)", "Pause (Space)") else tr("เล่น (Space)", "Play (Space)"), onPlay, selected = playing, size = size)
    }
    val zoom = @Composable {
        ToolButton(Icons.Outlined.ZoomOut, tr("ย่อ เห็นได้ยาวขึ้น (Ctrl+ล้อเมาส์)", "Zoom out (Ctrl+wheel)"), { onZoom(1 / 1.5f) }, size = size)
        ToolButton(Icons.Outlined.ZoomIn, tr("ขยาย เห็นละเอียดขึ้น (Ctrl+ล้อเมาส์)", "Zoom in (Ctrl+wheel)"), { onZoom(1.5f) }, size = size)
        ToolButton(Icons.Outlined.FitScreen, tr("เห็นทั้งหมด", "Fit all"), onFit, size = size)
    }
    val edit = @Composable {
        ToolButton(Icons.Outlined.ContentCut, tr("ตัดที่เส้นเวลา (S)", "Cut at playhead (S)"), onSplit, size = size)
        ToolButton(Icons.Outlined.Delete, tr("ลบ (Delete)", "Delete (Delete)"), onDelete, enabled = canDelete, size = size)
    }
    if (phone) Column(Modifier.fillMaxWidth().background(Palette.panel).padding(horizontal = 6.dp)) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            add()
            Spacer(Modifier.weight(1f))
            time(Modifier.padding(end = 8.dp))
        }
        Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
            play()
            Spacer(Modifier.weight(1f))
            zoom()
            Spacer(Modifier.weight(1f))
            edit()
        }
    } else Row(
        Modifier.fillMaxWidth().height(48.dp).background(Palette.panel).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        add()
        Spacer(Modifier.weight(1f))
        play()
        Gap(8)
        time(Modifier.width(120.dp))
        Spacer(Modifier.weight(1f))
        zoom()
        Gap(12)
        edit()
    }
}

/** The file tags in a box of their own (on a phone, where there is no side panel); saved together as one undo step. */
@Composable
private fun TagsDialog(doc: AudioDoc, onDone: (AudioDoc) -> Unit, onClose: () -> Unit) {
    var title by remember { mutableStateOf(doc.title) }
    var artist by remember { mutableStateOf(doc.artist) }
    var album by remember { mutableStateOf(doc.album) }
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.raised).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(tr("แท็กของไฟล์", "File tags"), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(title, { title = it }, label = { Text(tr("ชื่อเพลง", "Title")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(artist, { artist = it }, label = { Text(tr("ศิลปิน", "Artist")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(album, { album = it }, label = { Text(tr("อัลบั้ม", "Album")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onClose) { Text(tr("ยกเลิก", "Cancel")) }
                Gap(8)
                Button(onClick = { onDone(doc.copy(title = title.trim(), artist = artist.trim(), album = album.trim())) }) { Text(tr("บันทึก", "Save")) }
            }
        }
    }
}

/**
 * Settings of one sound clip: where it starts, how loud (also as volume points that slide up or down), fades, mute.
 * [t] is the playhead in seconds from the clip's start; [onSeek] moves the playhead to a timeline second.
 */
@Composable
fun AudioClipPanel(
    clip: AudioClip,
    t: Double,
    onPreview: ((AudioClip) -> AudioClip) -> Unit,
    onChange: ((AudioClip) -> AudioClip) -> Unit,
    onSeek: (Double) -> Unit,
    onDelete: () -> Unit,
) {
    val inside = t >= 0 && t <= clip.length
    val rt = t.coerceIn(0.0, clip.length)
    val at = clip.volKeyAt(rt)
    Text(clip.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp))
    Text(tr("ยาว ${fmtTime(clip.length)}", "Length ${fmtTime(clip.length)}"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(start = 16.dp))
    PanelSection(tr("เริ่มที่", "Starts at")) {
        NumberField(tr("วินาที", "Sec"), clip.at.toFloat(), { v -> onPreview { it.copy(at = v.toDouble()) } }, { v -> onChange { it.copy(at = v.toDouble()) } }, Modifier.fillMaxWidth(), suffix = "s", step = .05f, min = 0f, decimals = 2)
    }
    // easier than dragging an edge with a finger: cut away what is before or after the playhead
    PanelSection(tr("ตัดตรงเส้นเวลา", "Trim at the playhead")) {
        val can = t > .05 && t < clip.length - .05
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onChange { it.trimmed(t, 0.0) } }, Modifier.weight(1f).height(44.dp), enabled = can, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text(tr("ตัดส่วนหน้าทิ้ง", "Cut before"), maxLines = 1)
            }
            OutlinedButton(onClick = { onChange { it.trimmed(0.0, t - clip.length) } }, Modifier.weight(1f).height(44.dp), enabled = can, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text(tr("ตัดส่วนหลังทิ้ง", "Cut after"), maxLines = 1)
            }
        }
        if (!can) Text(tr("เลื่อนเส้นเวลาไปไว้บนท่อนนี้ก่อน", "Put the playhead on this clip first"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(top = 4.dp))
    }
    PanelSection(tr("ความดัง", "Volume")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // with points, only the point under the playhead can be set; between points the level just shows
            if (clip.vol.isEmpty() || at >= 0) {
                NumberField(
                    tr("ดัง", "Vol"), clip.volumeAt(rt) * 100f, { v -> onPreview { it.setVolumeAt(rt, v / 100f) } }, { v -> onChange { it.setVolumeAt(rt, v / 100f) } },
                    Modifier.weight(1f), suffix = "%", min = 0f, max = 400f,
                )
            } else {
                Text(
                    tr("ตรงนี้ดัง ${(clip.volumeAt(rt) * 100).roundToInt()}%", "Here: ${(clip.volumeAt(rt) * 100).roundToInt()}%"),
                    style = MaterialTheme.typography.bodyMedium, color = Palette.textDim, modifier = Modifier.weight(1f),
                )
            }
            Gap(8)
            ToolButton(
                if (clip.muted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                if (clip.muted) tr("เปิดเสียง", "Unmute") else tr("ปิดเสียง", "Mute"),
                { onChange { it.copy(muted = !it.muted) } }, selected = clip.muted,
            )
        }
    }
    PanelSection(tr("คีย์เสียง (ค่อยๆ ดัง/เบา)", "Volume keys (slide up/down)")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ToolButton(Icons.Outlined.ChevronLeft, tr("คีย์ก่อนหน้า", "Previous key"), { clip.vol.lastOrNull { clip.volT(it) < rt - 1e-3 }?.let { onSeek(clip.at + clip.volT(it)) } })
            ToolButton(Icons.Outlined.AddCircleOutline, tr("เพิ่มคีย์เสียงที่เส้นเวลา", "Add volume key at playhead"), { onChange { it.addVolKey(rt) } }, enabled = inside && at < 0)
            ToolButton(Icons.Outlined.RemoveCircleOutline, tr("ลบคีย์นี้", "Remove this key"), { onChange { it.removeVolKey(rt) } }, enabled = at >= 0)
            ToolButton(Icons.Outlined.ChevronRight, tr("คีย์ถัดไป", "Next key"), { clip.vol.firstOrNull { clip.volT(it) > rt + 1e-3 }?.let { onSeek(clip.at + clip.volT(it)) } })
        }
        Text(
            if (clip.vol.isEmpty()) tr("วางเส้นเวลาตรงที่จะเริ่มเปลี่ยน กด + แล้วเลื่อนไปอีกจุด กด + แล้วตั้งความดัง เสียงจะค่อยๆ ไล่ระหว่างสองจุด", "Put the playhead where the change starts, press +, move on, press + and set the volume there: it slides between the two.")
            else if (at >= 0) tr("อยู่ที่คีย์ ${at + 1} จาก ${clip.vol.size} · ตั้งความดังด้านบนได้เลย", "On key ${at + 1} of ${clip.vol.size} · set its volume above")
            else tr("ระหว่างคีย์ · กด + เพื่อเพิ่มคีย์ตรงนี้", "Between keys · press + to add one here"),
            style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(top = 4.dp),
        )
        clip.vol.forEachIndexed { i, k ->
            val on = i == at
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (on) Palette.accent.copy(alpha = .16f) else Palette.ground.copy(alpha = 0f))
                    .clickable { onSeek(clip.at + clip.volT(k)) }.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("◆", color = if (on) Palette.accent else KeyColor, style = MaterialTheme.typography.bodySmall)
                Gap(6)
                Text(tr("คีย์ ${i + 1}", "Key ${i + 1}"), style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(44.dp))
                Text(fmtTime(clip.at + clip.volT(k)), style = MaterialTheme.typography.bodySmall, color = Palette.textDim, modifier = Modifier.width(52.dp))
                Text("${(k.v * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
            }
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
