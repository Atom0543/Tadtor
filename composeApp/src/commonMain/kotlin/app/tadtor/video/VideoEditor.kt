package app.tadtor.video

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.ui.graphics.Brush
import app.tadtor.ON_ANDROID
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.CropPortrait
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FirstPage
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LastPage
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import app.tadtor.FrameReader
import app.tadtor.TimelineProbe
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key as KeyCode
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.tadtor.BackBar
import app.tadtor.SystemBack
import app.tadtor.compact
import app.tadtor.BusyDialog
import app.tadtor.CUTOUT_MODEL_URL
import app.tadtor.ChoiceRow
import app.tadtor.ColorRow
import app.tadtor.ErrorStrip
import app.tadtor.ExportDialog
import app.tadtor.ExportJob
import app.tadtor.Fonts
import app.tadtor.Gap
import app.tadtor.Isolated
import app.tadtor.History
import app.tadtor.OverlayArt
import app.tadtor.Palette
import app.tadtor.PanelSection
import app.tadtor.ProjectMeta
import app.tadtor.RenameDialog
import app.tadtor.SoundPlayer
import app.tadtor.Strip
import app.tadtor.videoStrip
import app.tadtor.Sticker
import app.tadtor.Store
import app.tadtor.Settings
import app.tadtor.writeTextSafely
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import app.tadtor.TItem
import app.tadtor.TJoin
import app.tadtor.TLane
import app.tadtor.TextSpec
import app.tadtor.Timeline
import app.tadtor.ToolButton
import app.tadtor.audio.AudioClip
import app.tadtor.audio.AudioClipPanel
import app.tadtor.audio.Peaks
import app.tadtor.audio.Playback
import app.tadtor.audio.newId
import app.tadtor.audio.soundExts
import app.tadtor.audio.splitAt
import app.tadtor.audio.toItem
import app.tadtor.audio.trimmed
import app.tadtor.audio.update
import app.tadtor.cutoutModelPath
import app.tadtor.cutoutModelReady
import app.tadtor.downloadFile
import app.tadtor.fmtTime
import app.tadtor.fontPickExts
import app.tadtor.importPicture
import app.tadtor.json
import app.tadtor.mixArgs
import app.tadtor.nowMillis
import app.tadtor.pickFiles
import app.tadtor.pickProgress
import app.tadtor.pickSaveFile
import app.tadtor.pictureExts
import app.tadtor.probeMedia
import app.tadtor.readBytes
import app.tadtor.toImageBitmap
import app.tadtor.releaseFrame
import app.tadtor.isFullScreen
import app.tadtor.setFullScreen
import app.tadtor.tr
import app.tadtor.typeColor
import app.tadtor.videoFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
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

private const val KIND_OVERLAY = 1
private const val KIND_MAIN = 2
private const val KIND_AUDIO = 3
private const val KIND_SUB = 4

private const val TAB_MEDIA = 0
private const val TAB_AUDIO = 1
private const val TAB_TEXT = 2
private const val TAB_STICKER = 3
private const val TAB_SUB = 4

private const val SHEET_NONE = 0
private const val SHEET_ADD = 1
private const val SHEET_EDIT = 2

private val textColor = Color(0xFF9B8CFF)
private val stickerColor = Color(0xFF4FC3F7)
private val subColor = Color(0xFFE8B04B)

/** Ready-made looks for the text tab. */
private val textPresets = listOf(
    TextSpec("ข้อความ", "Anuphan", 90f),
    TextSpec("ข้อความ", "Kanit", 96f, bold = true, stroke = 6f),
    TextSpec("ข้อความ", "Prompt", 80f, bg = 0xCC000000),
    TextSpec("ข้อความ", "Mitr", 100f, bold = true, color = 0xFFFFCC00, stroke = 6f),
    TextSpec("ข้อความ", "Kanit", 84f, bold = true, bg = 0xFFFF3B30),
    TextSpec("ข้อความ", "Itim", 96f, stroke = 5f, strokeColor = 0xFF5E5CE6),
    TextSpec("ข้อความ", "Sriracha", 96f, color = 0xFFFF2D78, stroke = 5f, strokeColor = 0xFFFFFFFF),
    TextSpec("ข้อความ", "Chakra Petch", 90f, bold = true, italic = true, color = 0xFF00C7BE),
)

private fun List<Overlay>.update(id: String, f: (Overlay) -> Overlay) = map { if (it.id == id) f(it) else it }
private fun List<VClip>.updateClip(id: String, f: (VClip) -> VClip) = map { if (it.id == id) f(it) else it }

/** First row with nothing between [from] and [to]. */
private fun freeLane(busy: List<Triple<Int, Double, Double>>, from: Double, to: Double): Int {
    var lane = 0
    while (busy.any { it.first == lane && it.second < to && it.third > from }) lane++
    return lane
}

/** The overlay with its text restyled; its size follows the new text's size. */
internal fun Overlay.restyled(spec: TextSpec, art: OverlayArt): Overlay {
    val old = text?.let { art.text(it) }
    val new = art.text(spec)
    if (old == null || new == null) return copy(text = spec)
    val sx = new.width.toFloat() / old.width
    val sy = new.height.toFloat() / old.height
    return copy(text = spec, name = spec.text.lines().first().take(30), keys = keys.map { it.copy(w = it.w * sx, h = it.h * sy) })
}

@Composable
fun VideoEditor(meta: ProjectMeta, startFiles: List<String>, onBack: () -> Unit, onRename: (String) -> Unit) {
    val initial = remember(meta.id) { Store.readProjectFile(meta.id, VIDEO_DOC)?.let { runCatching { json.decodeFromString<VideoDoc>(it) }.getOrNull() } ?: VideoDoc() }
    val history = remember(meta.id) { History(initial) }
    val doc = history.current
    var sel by remember { mutableStateOf(emptySet<String>()) }
    val selected = sel.singleOrNull()
    var playhead by remember { mutableStateOf(0.0) }
    val playback = remember { Playback() }
    var frame by remember { mutableStateOf<ImageBitmap?>(null) }
    // during a transition, the frame of the clip coming in
    var frameIn by remember { mutableStateOf<ImageBitmap?>(null) }
    // the clip and source frame (30ths of a second) playing left on screen in each slot: pausing keeps them
    var playedA by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var playedB by remember { mutableStateOf<Pair<String, Long>?>(null) }
    val images = remember { mutableStateMapOf<String, ImageBitmap>() }
    val thumbs = remember { mutableStateMapOf<String, ImageBitmap>() }
    // film strips of the videos on the timeline
    val strips = remember { mutableStateMapOf<String, Strip>() }
    val peaks = remember { mutableStateMapOf<String, FloatArray>() }
    val art = remember { OverlayArt() }
    var error by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    // a shelf item asked to be removed while the timeline still uses it
    var dropping by remember { mutableStateOf<MediaItem?>(null) }
    var exportOpen by remember { mutableStateOf(false) }
    // automatic subtitles: the dialog, the running job, and the listening choices kept in settings
    var autoSubOpen by remember { mutableStateOf(false) }
    val subJob = remember { SubJob() }
    var settings by remember { mutableStateOf(Store.loadSettings()) }
    var coverOpen by remember { mutableStateOf(false) }
    var coverImg by remember { mutableStateOf<ImageBitmap?>(null) }
    var tab by remember { mutableStateOf(TAB_MEDIA) }
    var shelfOpen by remember { mutableStateOf(true) }
    // on a phone held upright: which panel is slid up
    var sheet by remember { mutableStateOf(SHEET_NONE) }
    // the tool of the selection whose choices the panel shows
    var tool by remember { mutableStateOf(TOOL_NONE) }
    val vframes = remember { mutableStateMapOf<String, ImageBitmap>() }
    var dragItem by remember { mutableStateOf<MediaItem?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var previewBox by remember { mutableStateOf(Rect.Zero) }
    var timelineBox by remember { mutableStateOf(Rect.Zero) }
    val probe = remember { TimelineProbe() }
    var full by remember { mutableStateOf(false) }
    var windowWasFull by remember { mutableStateOf(false) }
    // how the preview is zoomed (1 fits the frame) and moved off its middle
    var viewZoom by remember { mutableStateOf(1f) }
    var viewPan by remember { mutableStateOf(Offset.Zero) }
    var addAt by remember { mutableStateOf<Offset?>(null) }
    var busyText by remember { mutableStateOf("") }
    var busyProgress by remember { mutableStateOf(-1f) }
    var busyJob by remember { mutableStateOf<Job?>(null) }
    val export = remember { ExportJob() }
    var resolution by remember { mutableStateOf(1) }
    var fpsChoice by remember { mutableStateOf(listOf(24, 25, 30, 60).indexOf(initial.fps).coerceAtLeast(2)) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val (cw, ch) = doc.canvas
    val (pw, ph) = doc.frameSize(if (full) 720 else 360)
    val total = doc.length
    val t = { s: String, e: String -> s to e }
    val txt = mapOf(
        "video" to t("เพิ่มวิดีโอ", "Add video"), "still" to t("เพิ่มรูปเต็มจอ", "Add full-screen picture"),
        "over" to t("เพิ่มรูปซ้อน / โลโก้", "Add overlay / logo"), "music" to t("เพิ่มเพลง / เสียง", "Add music / sound"),
        "noMedia" to t("เปิดเป็นวิดีโอหรือรูปไม่ได้: ", "Not a video or picture: "), "media" to t("นำเข้าวิดีโอ / รูปภาพ", "Import videos / pictures"),
        "noSound" to t("ไฟล์นี้ไม่มีเสียง: ", "No sound in: "), "save" to t("บันทึกวิดีโอ", "Save video"),
        "stopped" to t("หยุดการส่งออกแล้ว", "Export stopped"), "noProject" to t("เปิดโปรเจกต์รูปนี้ไม่ได้", "Could not open that image project"),
        "font" to t("เลือกไฟล์ฟอนต์", "Choose a font file"), "noFont" to t("ไฟล์นี้ไม่ใช่ฟอนต์", "That file is not a font"),
        "model" to t("กำลังโหลดตัวลบพื้นหลัง (ครั้งแรกครั้งเดียว ~170MB)…", "Downloading the background remover (first time only, ~170MB)…"),
        "noModel" to t("โหลดตัวลบพื้นหลังไม่สำเร็จ ลองใหม่อีกครั้ง", "Could not download the background remover, try again"),
        "cutting" to t("กำลังลบพื้นหลังทีละเฟรม…", "Removing the background frame by frame…"),
        "cutFail" to t("ลบพื้นหลังวิดีโอไม่สำเร็จ", "Could not remove the video background"),
        "importing" to t("กำลังนำเข้าไฟล์…", "Bringing the files in…"),
        "reversing" to t("กำลังทำคลิปเล่นย้อนกลับ…", "Making the clip play backwards…"),
        "revFail" to t("ทำคลิปเล่นย้อนกลับไม่สำเร็จ", "Could not reverse the clip"),
        "text" to t("ข้อความ", "Text"), "blank" to t("หน้าว่างสีพื้น", "Blank colour slide"),
        "noSpeech" to t("ไม่พบเสียงพูดในวิดีโอนี้", "No speech found in this video"), "srt" to t("บันทึกซับไตเติล", "Save subtitles"),
        "subLine" to t("ข้อความซับ", "Subtitle text"),
    ).mapValues { tr(it.value.first, it.value.second) }

    // full-screen viewing also takes the window full screen, and hands it back as it was
    fun enterFull() {
        windowWasFull = isFullScreen()
        full = true
        setFullScreen(true)
        focus.requestFocus()
    }
    fun leaveFull() {
        full = false
        if (!windowWasFull) setFullScreen(false)
        focus.requestFocus()
    }
    DisposableEffect(Unit) { onDispose { playback.stop(); busyJob?.cancel(); if (full && !windowWasFull) setFullScreen(false) } }
    // video frames are big and come 30 a second: free the one being replaced right away
    fun showFrame(f: ImageBitmap?) {
        val old = frame
        frame = f
        if (old != null && old !== f) releaseFrame(old)
    }
    fun showNext(f: ImageBitmap?) {
        val old = frameIn
        frameIn = f
        if (old != null && old !== f) releaseFrame(old)
    }
    fun showOverlayFrame(key: String, f: ImageBitmap) {
        val old = vframes[key]
        vframes[key] = f
        if (old != null && old !== f) releaseFrame(old)
    }
    // pictures for picture overlays and still clips, at full size
    val shelf = doc.shelf
    val pictureSrcs = (doc.overlays.filter { it.kind == OV_PICTURE }.map { it.src } + shelf.filter { it.kind == LIB_PICTURE }.map { it.src }).toSet()
    LaunchedEffect(pictureSrcs) {
        for (src in pictureSrcs) {
            if (src !in images) withContext(Dispatchers.IO) { runCatching { readBytes(Store.assetPath(meta.id, src)).toImageBitmap() }.getOrNull() }?.let { images[src] = it }
        }
        for (o in doc.overlays) o.group?.layers?.forEach { l ->
            if (l.src !in images) withContext(Dispatchers.IO) { runCatching { readBytes(Store.assetPath(meta.id, l.src)).toImageBitmap() }.getOrNull() }?.let { images[l.src] = it }
        }
    }
    val videoItems = shelf.filter { it.kind == LIB_VIDEO }
    LaunchedEffect(videoItems.map { it.src }.toSet()) {
        for (v in videoItems) {
            if (v.src !in thumbs) withContext(Dispatchers.IO) { videoFrame(Store.assetPath(meta.id, v.src), min(1.0, v.length / 2), 160, 90) }?.let { thumbs[v.src] = it }
        }
    }
    val stripSrcs = (doc.clips.filter { it.kind == CLIP_VIDEO }.map { it.src } + doc.overlays.filter { it.kind == OV_VIDEO }.map { it.src }).toSet()
    LaunchedEffect(stripSrcs) {
        for (src in stripSrcs) {
            if (src in strips) continue
            val path = Store.assetPath(meta.id, src)
            val info = probeMedia(path) ?: continue
            val w = (54 * info.width / info.height.coerceAtLeast(1)).coerceIn(8, 200) / 2 * 2
            videoStrip(path, info.duration, w, 54, 240)?.let { strips[src] = it }
        }
    }
    LaunchedEffect(doc.audio.map { it.src }.toSet()) {
        for (a in doc.audio.distinctBy { it.src }) {
            if (a.src !in peaks) Peaks.of(meta.id, a.src, a.srcLen) { peaks[a.src] = it }?.let { peaks[a.src] = it }
        }
    }
    // the frames under the playhead while paused (playback sets them itself), in a scope of their own: the playhead
    // moving re-runs only this, not the whole editor
    Isolated {
        // floating videos
        val floating = doc.overlays.filter { it.kind == OV_VIDEO && playhead >= it.at && playhead < it.end }
        LaunchedEffect(floating.map { it.id to ((it.inS + playhead - it.at) * 30).toLong() }, playback.playing) {
            if (playback.playing) return@LaunchedEffect
            delay(40)
            for (o in floating) {
                val (w, h) = o.decodeSize(480)
                withContext(Dispatchers.IO) { videoFrame(Store.assetPath(meta.id, o.src), o.inS + playhead - o.at, w, h) }?.let { showOverlayFrame(o.videoKey, it) }
            }
        }
        // the clip, and during a transition the one coming in
        val under = doc.mainAt(playhead)
        val srcT = under?.let { it.a.srcAt(playhead - it.aStart) }
        LaunchedEffect(under?.a?.id, under?.a?.src, under?.a?.cutout, srcT?.let { (it * 30).toLong() }, playback.playing, pw, ph) {
            if (playback.playing) return@LaunchedEffect
            val c = under?.a
            if (c == null || c.kind != CLIP_VIDEO || srcT == null) { showFrame(null); return@LaunchedEffect }
            // just paused on this frame: it is already showing (only once, so a change to the clip decodes it again)
            val kept = playedA == c.id to (srcT * 30).toLong()
            playedA = null
            if (kept) return@LaunchedEffect
            delay(40)
            showFrame(withContext(Dispatchers.IO) { clipFrame(meta.id, c, srcT, pw, ph) })
        }
        val inT = under?.b?.let { it.srcAt(playhead - under.bStart) }
        LaunchedEffect(under?.b?.id, under?.b?.src, under?.b?.cutout, inT?.let { (it * 30).toLong() }, playback.playing, pw, ph) {
            if (playback.playing) return@LaunchedEffect
            val c = under?.b
            if (c == null || c.kind != CLIP_VIDEO || inT == null) { showNext(null); return@LaunchedEffect }
            val kept = playedB == c.id to (inT * 30).toLong()
            playedB = null
            if (kept) return@LaunchedEffect
            delay(40)
            showNext(withContext(Dispatchers.IO) { clipFrame(meta.id, c, inT, pw, ph) })
        }
    }

    fun save(d: VideoDoc) = scope.launch(Dispatchers.IO) { Store.writeProjectFile(meta, VIDEO_DOC, json.encodeToString(d)) }
    fun commit(d: VideoDoc) { history.commit(d); save(history.current) }
    fun undo() { history.undo(); save(history.current) }
    fun redo() { history.redo(); save(history.current) }
    /** Clips, floating items and sounds on the timeline made from shelf item [m]. */
    fun usesOf(d: VideoDoc, m: MediaItem): Int =
        if (m.kind == LIB_SOUND) d.audio.count { it.src == m.src }
        else if (m.kind == LIB_VIDEO) d.clips.count { it.kind == CLIP_VIDEO && it.src == m.src } + d.overlays.count { it.kind == OV_VIDEO && it.src == m.src }
        else d.clips.count { it.kind == CLIP_IMAGE && it.src == m.src } + d.overlays.count { it.kind == OV_PICTURE && it.group == null && it.src == m.src }
    /** Takes shelf item [m] out of the project, with everything on the timeline made from it (undo brings it back). */
    fun unshelve(m: MediaItem) {
        val d = history.current
        val next = d.copy(
            library = d.library.filter { !(it.kind == m.kind && it.src == m.src) },
            clips = if (m.kind == LIB_SOUND) d.clips else d.clips.filter { !(it.src == m.src && (it.kind == CLIP_VIDEO) == (m.kind == LIB_VIDEO) && it.kind != CLIP_COLOR) },
            overlays = if (m.kind == LIB_SOUND) d.overlays else d.overlays.filter {
                !(it.src == m.src && ((m.kind == LIB_VIDEO && it.kind == OV_VIDEO) || (m.kind == LIB_PICTURE && it.kind == OV_PICTURE && it.group == null)))
            },
            audio = if (m.kind == LIB_SOUND) d.audio.filter { it.src != m.src } else d.audio,
        )
        val ids = next.clips.map { it.id } + next.overlays.map { it.id } + next.audio.map { it.id }
        sel = sel.filter { it in ids || it == BG_ID }.toSet()
        commit(next)
    }
    /** The shelf's remove button: asks first when the timeline uses [m]. */
    fun drop(m: MediaItem) { if (usesOf(history.current, m) > 0) dropping = m else unshelve(m) }
    fun live(d: VideoDoc, done: Boolean) { if (done) commit(d) else history.preview(d) }

    /** Picks [id] (its whole group), or adds/removes it with [additive]. */
    fun pick(id: String?, additive: Boolean) {
        val d = history.current
        val gid = d.overlays.firstOrNull { it.id == id }?.gid.orEmpty()
        val ids = if (id == null) emptySet() else if (gid.isNotEmpty()) d.overlays.filter { it.gid == gid }.map { it.id }.toSet() else setOf(id)
        sel = if (!additive) ids else if (id != null && id in sel) sel - ids else sel + ids
        focus.requestFocus()
    }

    // the playing run: its loops go on while this is the one in [playback]
    var run by remember { mutableStateOf<Any?>(null) }
    // what is playing, to tell a change of sound only from a change of picture
    var playingDoc by remember { mutableStateOf<VideoDoc?>(null) }
    fun soundOf(d: VideoDoc, from: Double): SoundPlayer {
        val inputs = mutableListOf<String>()
        return SoundPlayer(mixArgs(inputs, d.mixParts(meta.id, inputs), from, d.length))
    }
    fun play() {
        val d = history.current
        val end = d.length
        if (end <= 0) return
        if (playhead >= end - .05) playhead = 0.0
        val from = playhead
        val token = Any()
        run = token
        playingDoc = d
        playback.player = soundOf(d, from)
        val going = { run === token && playback.playing }
        val fps = min(d.fps, 30)
        val (w, h) = d.frameSize(if (full) 720 else 360)
        // the clock starts with the sound: it stands at [from] until the sound starts coming out, so the picture waits
        // for it instead of running ahead and jumping; then it runs on its own (the sound may be swapped while playing).
        // With no sound after 1.5 s, it starts anyway
        val sound = playback.player
        // the wall time (ms) when the clock was at [from]; found away from the window's thread, as asking the sound
        // where it is can wait while it is being fed
        val began = scope.async(Dispatchers.IO) {
            val t0 = nowMillis()
            var at = -1L
            while (at < 0) {
                val heard = sound?.position ?: 0.0
                if (heard > 0) at = nowMillis() - (heard * 1000).toLong()
                else if (nowMillis() - t0 >= 1500) at = nowMillis()
                else delay(5)
            }
            at
        }
        suspend fun clock() = if (began.isCompleted) from + (nowMillis() - began.await()) / 1000.0 else from
        // floating videos: a reader each while they show, read up to the clock
        scope.launch {
            val readers = mutableMapOf<String, FrameReader>()
            val began = mutableMapOf<String, Double>()
            val read = mutableMapOf<String, Int>()
            try {
                while (going()) {
                    val now = clock()
                    val showing = d.overlays.filter { it.kind == OV_VIDEO && now >= it.at && now < it.end }
                    for (id in readers.keys - showing.map { it.id }.toSet()) readers.remove(id)?.close()
                    for (o in showing) {
                        val r = readers.getOrPut(o.id) {
                            began[o.id] = now
                            read[o.id] = 0
                            withContext(Dispatchers.IO) { overlayReader(meta.id, o, now - o.at, 480, fps) }
                        }
                        var f: ImageBitmap? = null
                        while (began.getValue(o.id) + read.getValue(o.id) / fps.toDouble() <= now) {
                            val next = withContext(Dispatchers.IO) { r.next() } ?: break
                            f?.let { releaseFrame(it) } // caught up past it: never shown
                            f = next
                            read[o.id] = read.getValue(o.id) + 1
                        }
                        if (f != null) showOverlayFrame(o.videoKey, f)
                    }
                    delay(15)
                }
            } finally {
                readers.values.forEach { it.close() }
            }
        }
        // main clips: each video clip showing has a feed decoding its frames a few ahead of the clock, and the next
        // video clip to start is opened (seeked, first frames decoded) before it is due, so a cut or a transition
        // starts at once instead of stalling; during a transition the two clips' feeds run side by side
        scope.launch {
            val outer = this
            val starts = d.starts()
            val feeds = mutableMapOf<String, Feed>()
            val opening = mutableMapOf<String, Deferred<Feed>>()
            /** The feed of main clip [i] for timeline second [at]: the one opened ahead, unless [at] is well past its start. */
            suspend fun feedOf(i: Int, at: Double): Feed {
                val c = d.clips[i]
                feeds[c.id]?.let { return it }
                val ready = opening.remove(c.id)?.await()
                // a little late (the clock jumped past the start): skipping its first frames is quicker than opening again
                val f = if (ready != null && at - starts[i] < .5) ready else {
                    ready?.close()
                    withContext(Dispatchers.IO) { Feed(clipReader(meta.id, c, c.srcAt(at - starts[i]), w, h, fps), at, fps, outer) }
                }
                feeds[c.id] = f
                return f
            }
            /** Opens the next video clip to start after timeline second [t], and lets go of any other opened ahead. */
            fun openAhead(t: Double) {
                val i = d.clips.indices.firstOrNull { starts[it] > t + .001 && d.clips[it].kind == CLIP_VIDEO } ?: -1
                val next = d.clips.getOrNull(i)
                for (id in opening.keys - setOfNotNull(next?.id)) opening.remove(id)?.let { a -> if (a.isCompleted) launch { runCatching { a.await() }.getOrNull()?.close() } else a.cancel() }
                if (next == null || next.id in feeds || next.id in opening) return
                opening[next.id] = async(Dispatchers.IO) {
                    Feed(clipReader(meta.id, next, next.inS, w, h, fps), starts[i], fps, outer).also { if (!isActive) it.close() } // given up on while opening
                }
            }
            var k = 0
            try {
                while (going()) {
                    var ft = from + k / fps.toDouble()
                    val late = clock() - ft
                    // fallen behind (a slow seek or decode): jump to the clock rather than show old frames
                    if (late > .1) { k = ((clock() - from) * fps).toInt(); ft = from + k / fps.toDouble() }
                    else if (late < 0) { delay((-late * 1000).toLong().coerceIn(1L, 20L)); continue }
                    if (ft >= end) break
                    val m = d.mainAt(ft)
                    val want = listOfNotNull(m?.a, m?.b).filter { it.kind == CLIP_VIDEO }.map { it.id }.toSet()
                    for (id in feeds.keys - want) feeds.remove(id)?.close()
                    suspend fun pic(c: VClip?) = if (c == null || c.kind != CLIP_VIDEO) null else feedOf(d.clips.indexOfFirst { it.id == c.id }, ft).frameAt(ft)
                    val fa = pic(m?.a)
                    val fb = pic(m?.b)
                    // stopped while these were being read: what shows stays as it was when it stopped
                    if (!going()) { fa?.let(::releaseFrame); fb?.let(::releaseFrame); break }
                    // after taking this frame, so a clip that is due now has taken its feed first
                    openAhead(ft)
                    if (m?.a?.kind != CLIP_VIDEO) showFrame(null) else if (fa != null) showFrame(fa)
                    if (m?.b?.kind != CLIP_VIDEO) showNext(null) else if (fb != null) showNext(fb)
                    playedA = m?.a?.let { it.id to (it.srcAt(ft - m.aStart) * 30).toLong() }
                    playedB = m?.b?.let { it.id to (it.srcAt(ft - m.bStart) * 30).toLong() }
                    playhead = ft
                    k++
                }
                // played to the end: the playhead rests on the last frame, so playing again starts from the top
                if (going()) { playback.stop(); playhead = min(end, max(playhead, end - 1.0 / fps)) }
            } finally {
                withContext(NonCancellable) {
                    feeds.values.forEach { it.close() }
                    opening.values.forEach { a -> if (a.isCompleted) runCatching { a.await().close() } else a.cancel() }
                }
            }
        }
    }
    fun toggle() { if (playback.playing) playback.stop() else play() }
    fun seek(v: Double) {
        val was = playback.playing
        playback.stop()
        playhead = max(0.0, v)
        if (was) play()
    }
    // the sound changed while playing (volume, keys, fades, mute): only the sound starts again from here, the
    // picture keeps going; when the picture changed too (clips moved or trimmed), both start again
    val mix = remember(doc) { doc.mixParts(meta.id, mutableListOf()) }
    LaunchedEffect(mix) {
        if (!playback.playing) return@LaunchedEffect
        delay(120)
        val was = playingDoc ?: return@LaunchedEffect
        val d = history.current
        if (d.picture() == was.picture()) {
            val old = playback.player
            playback.player = soundOf(d, playhead)
            old?.stop()
            playingDoc = d
        } else seek(playhead)
    }

    /** Timeline start and end of item [id], wherever it lives. */
    fun span(id: String?): Pair<Double, Double>? {
        val d = history.current
        val i = d.clips.indexOfFirst { it.id == id }
        if (i >= 0) return d.starts()[i].let { it to it + d.clips[i].length }
        d.overlays.firstOrNull { it.id == id }?.let { return it.at to it.end }
        d.audio.firstOrNull { it.id == id }?.let { return it.at to it.end }
        return null
    }
    fun trim(id: String, dl: Double, dr: Double, done: Boolean) {
        val b = history.committed
        if (b.clips.any { it.id == id }) {
            live(b.copy(clips = b.clips.updateClip(id) { c ->
                val n = if (c.kind == CLIP_VIDEO) c.trimmedBy(dl, dr) else c.copy(outS = max(.1, c.outS + dr - dl))
                // keys count from the clip's start, so they move with a trimmed front and the animation stays put
                if (c.keys.size > 1) n.copy(keys = c.keys.map { k -> k.copy(t = k.t - dl) }) else n
            }), done)
        } else if (b.subs.any { it.id == id }) {
            live(b.copy(subs = b.subs.map { s -> if (s.id == id) s.copy(at = max(0.0, s.at + dl), length = max(.1, s.length - dl + dr)) else s }), done)
        } else if (b.overlays.any { it.id == id }) {
            live(b.copy(overlays = b.overlays.update(id) { o -> o.copy(at = o.at + dl, length = o.length - dl + dr, inS = if (o.kind == OV_VIDEO) o.inS + dl else o.inS, keys = o.keys.map { k -> k.copy(t = k.t - dl) }) }), done)
        } else {
            live(b.copy(audio = b.audio.update(id) { it.trimmed(dl, dr) }), done)
        }
    }
    /** Cuts the selected item at the playhead, dropping the part before it ([front]) or after it. */
    fun trimTo(front: Boolean) {
        val id = selected ?: return
        val (s, e) = span(id) ?: return
        if (playhead <= s + .05 || playhead >= e - .05) return
        if (front) trim(id, playhead - s, 0.0, true) else trim(id, 0.0, playhead - e, true)
        if (front && history.current.clips.any { it.id == id }) playhead = s
    }
    fun split() {
        val d = history.current
        val main = d.clipAt(playhead)
        val inMain = main != null && (main.first.id == selected || d.overlays.none { it.id == selected } && d.audio.none { it.id == selected })
        if (main != null && inMain && playhead - main.second > .05 && main.second + main.first.length - playhead > .05) {
            val (c, s) = main
            val (left, right) = if (c.kind == CLIP_VIDEO) c.cutAt(playhead - s, newId()) else c.copy(outS = playhead - s) to c.copy(id = newId(), outS = c.outS - (playhead - s))
            // keys and the camera move carry on in both halves: the right one starts where the cut is
            val rt = playhead - s
            val track = c.track(s, d.canvas.first, d.canvas.second)
            val keyed = c.keys.isNotEmpty()
            val l = if (keyed) left.copy(keys = c.keys.filter { it.t <= rt }.ifEmpty { listOf(track.stateAt(rt)) }) else left
            val r = if (keyed) right.copy(keys = (listOf(track.stateAt(rt)) + c.keys.filter { it.t > rt }).map { it.copy(t = it.t - rt) }.let { if (it.size > 1 && c.keys.size == 1) it.take(1) else it }) else right
            commit(d.copy(clips = d.clips.flatMap { if (it.id == c.id) listOf(l.copy(animOut = ANIM_NONE), r.copy(trans = TR_NONE, animIn = ANIM_NONE)) else listOf(it) }))
            sel = setOf(right.id)
            return
        }
        val o = d.overlays.firstOrNull { it.id == selected && playhead > it.at + .05 && playhead < it.end - .05 }
        if (o != null) {
            val rt = playhead - o.at
            val left = o.copy(length = rt, keys = o.keys.filter { it.t <= rt }.ifEmpty { listOf(o.stateAt(rt)) })
            val right = o.copy(id = newId(), at = playhead, length = o.length - rt, inS = if (o.kind == OV_VIDEO) o.inS + rt else o.inS, keys = (listOf(o.stateAt(rt)) + o.keys.filter { it.t > rt }).map { it.copy(t = it.t - rt) }.let { if (it.size > 1 && o.keys.size == 1) it.take(1) else it })
            commit(d.copy(overlays = d.overlays.flatMap { if (it.id == o.id) listOf(left, right) else listOf(it) }))
            sel = setOf(right.id)
            return
        }
        val (list, right) = d.audio.splitAt(playhead, selected) ?: return
        commit(d.copy(audio = list))
        sel = setOf(right)
    }
    fun delete() {
        if (sel.isEmpty()) return
        val d = history.current
        // a selected join loses its transition
        val joins = sel.filter { it.startsWith(JOIN) }.map { it.removePrefix(JOIN) }.toSet()
        commit(d.copy(clips = d.clips.filter { it.id !in sel }.map { if (it.id in joins) it.copy(trans = TR_NONE) else it }, overlays = d.overlays.filter { it.id !in sel }, audio = d.audio.filter { it.id !in sel }, subs = d.subs.filter { it.id !in sel }))
        sel = emptySet()
    }
    /** Listens to the project's sound with [s]'s choices and replaces the subtitles with what was said (one undo step). */
    fun autoSub(s: Settings) {
        if (subJob.busy) return
        subJob.error = ""
        subJob.stage = "mix"
        subJob.job = scope.launch {
            try {
                val (speech, err) = transcribe(history.current, meta.id, s.sttEngine, s.sttLang, s.sttModel, s.openAiKey) { subJob.stage = it }
                if (err != null) subJob.error = err
                else if (speech.isEmpty()) subJob.error = txt.getValue("noSpeech")
                else {
                    subJob.stage = "cues"
                    val cues = history.current.cuesFrom(speech)
                    commit(history.current.copy(subs = cues))
                    autoSubOpen = false
                    sel = setOf(cues.first().id)
                    seek(cues.first().at)
                }
            } finally {
                subJob.stage = ""
            }
        }
    }
    /** A subtitle line typed by hand: two seconds from the playhead. */
    fun addSub() {
        val s = Sub(newId(), playhead, 2.0, txt.getValue("subLine"))
        commit(history.current.copy(subs = history.current.subs + s))
        sel = setOf(s.id)
    }
    fun saveSrt() = scope.launch {
        val out = pickSaveFile(txt.getValue("srt"), meta.name, "srt") ?: return@launch
        withContext(Dispatchers.IO) { writeTextSafely(kotlinx.io.files.Path(out), history.current.subs.toSrt()) }
    }
    fun group() {
        val d = history.current
        val gid = newId()
        commit(d.copy(overlays = d.overlays.map { if (it.id in sel) it.copy(gid = gid) else it }))
    }
    fun ungroup() {
        val d = history.current
        val one = d.overlays.firstOrNull { it.id == selected }
        if (one != null && one.group != null && one.gid.isEmpty()) {
            val parts = ungroup(one, meta.id, images)
            commit(d.copy(overlays = d.overlays.flatMap { if (it.id == one.id) parts else listOf(it) }))
            sel = parts.map { it.id }.toSet()
            return
        }
        commit(d.copy(overlays = d.overlays.map { if (it.id in sel) it.copy(gid = "") else it }))
    }
    /** Copies [paths] into the project as shelf items: sounds when [sound], else videos and pictures. */
    suspend fun bring(paths: List<String>, sound: Boolean): List<MediaItem> {
        val got = mutableListOf<MediaItem>()
        val failed = mutableListOf<String>()
        busyText = txt.getValue("importing")
        busyProgress = -1f
        for (p in paths) {
            val file = p.substringAfterLast('\\').substringAfterLast('/')
            val title = file.substringBeforeLast('.')
            if (!sound && file.substringAfterLast('.').lowercase() in pictureExts) {
                val pic = withContext(Dispatchers.IO) { runCatching { importPicture(meta.id, p) }.getOrNull() }
                if (pic == null) failed += file else { images[pic.first] = pic.second; got += MediaItem(pic.first, title, LIB_PICTURE) }
                continue
            }
            val name = withContext(Dispatchers.IO) { runCatching { Store.importAsset(meta.id, p) }.getOrNull() }
            val info = name?.let { probeMedia(Store.assetPath(meta.id, it)) }
            if (name == null || info == null || (if (sound) !info.hasAudio else !info.hasVideo)) { failed += file; continue }
            got += MediaItem(name, title, if (sound) LIB_SOUND else LIB_VIDEO, info.duration, info.hasAudio)
        }
        error = if (failed.isEmpty()) "" else txt.getValue(if (sound) "noSound" else "noMedia") + failed.joinToString(", ")
        busyText = ""
        return got
    }
    /**
     * Puts shelf [items] in the project. Videos and pictures go into the video row (at [index], -1 for the end),
     * or with [over] float on top from second [at] on overlay row [lane] (-1: a free row), centred on canvas point [spot].
     * Sounds go to second [at] on sound row [lane] (-1: a free row).
     */
    suspend fun place(items: List<MediaItem>, over: Boolean = false, at: Double = playhead, lane: Int = -1, index: Int = -1, spot: Offset? = null) {
        if (items.isEmpty()) return
        var d = history.current.shelve(items)
        var last = ""
        for (m in items) {
            if (m.kind == LIB_SOUND) {
                val row = if (lane >= 0) lane else freeLane(d.audio.map { Triple(it.lane, it.at, it.end) }, at, at + m.length)
                val a = AudioClip(newId(), m.src, m.name, 0.0, m.length, m.length, at, row)
                d = d.copy(audio = d.audio + a)
                last = a.id
            } else if (!over) {
                // a project that follows its video takes the first one's shape
                if (m.kind == LIB_VIDEO && d.aspect == ASPECT_SOURCE) {
                    probeMedia(Store.assetPath(meta.id, m.src))?.let { i -> val (a, rw, rh) = shapeFor(i.width, i.height); d = d.reshaped(a, rw, rh) }
                }
                val c = if (m.kind == LIB_VIDEO) VClip(newId(), m.src, m.name, CLIP_VIDEO, 0.0, m.length, m.length, m.hasAudio)
                else VClip(newId(), m.src, m.name, CLIP_IMAGE, 0.0, 3.0, 3600.0)
                d = d.copy(clips = d.clips.toMutableList().apply { add(if (index < 0) size else index.coerceAtMost(size), c) })
                last = c.id
            } else {
                val video = m.kind == LIB_VIDEO
                val size = if (video) probeMedia(Store.assetPath(meta.id, m.src))?.let { it.width to it.height } else images[m.src]?.let { it.width to it.height }
                val length = if (video) m.length else 3.0
                val k = fitKey(size?.first ?: 16, size?.second ?: 9, cw, ch, if (video) .5f else .4f)
                val row = if (lane >= 0) lane else freeLane(d.overlays.map { Triple(it.lane, it.at, it.end) }, at, at + length)
                val o = Overlay(
                    newId(), m.src, m.name, at, length, listOf(if (spot != null) k.copy(x = spot.x, y = spot.y) else k), row,
                    kind = if (video) OV_VIDEO else OV_PICTURE, srcLen = if (video) m.length else 0.0, hasAudio = video && m.hasAudio,
                )
                d = d.copy(overlays = d.overlays + o)
                last = o.id
            }
        }
        commit(d)
        sel = setOf(last)
    }
    /** Overlay rows on the timeline, counted from the saved project so they stay put during a drag. */
    fun overlayRows() = (history.committed.overlays.maxOfOrNull { it.lane } ?: -1) + 2
    /** Shelf item [m] let go at [p] (window coordinates): on the frame it floats there; on the timeline it goes to that row and second. */
    fun drop(m: MediaItem, p: Offset) = scope.launch {
        if (previewBox.contains(p)) {
            val (scale, origin) = previewPlace(previewBox.width, previewBox.height, cw, ch, viewZoom, viewPan)
            place(listOf(m), over = true, spot = (p - previewBox.topLeft - origin) / scale)
            return@launch
        }
        if (!timelineBox.contains(p)) return@launch
        val (at, row) = probe.at(p - timelineBox.topLeft) ?: return@launch
        val oRows = overlayRows()
        if (m.kind == LIB_SOUND) {
            place(listOf(m), at = at, lane = if (row > oRows) row - oRows - 1 else -1)
        } else if (row < oRows) {
            place(listOf(m), over = true, at = at, lane = oRows - 1 - row)
        } else if (row == oRows) {
            val d = history.current
            val starts = d.starts()
            place(listOf(m), index = d.clips.indices.count { starts[it] + d.clips[it].length / 2 < at })
        }
    }
    /** Dragging shelf item [m] out of the panel; let go on the frame or the timeline to place it there. */
    fun grab(m: MediaItem) = Modifier.dragOut(m, { p -> dragItem = m; dragPos = p }, { dragPos += it }) { dropped ->
        if (dropped) drop(m, dragPos)
        dragItem = null
    }
    /** Picking and bringing files in: shown as busy (the copy of a big video takes a while) and stopped by its cancel. */
    fun importing(block: suspend () -> Unit) {
        busyJob = scope.launch {
            try {
                block()
            } finally {
                busyText = ""
                busyProgress = -1f
                busyJob = null
            }
        }
    }
    fun addVideos() = importing {
        val paths = pickFiles(txt.getValue("video"), videoExts, multiple = true)
        if (paths.isNotEmpty()) place(bring(paths, false))
    }
    fun addPictures(asClip: Boolean) = importing {
        val paths = pickFiles(txt.getValue(if (asClip) "still" else "over"), pictureExts, multiple = true)
        if (paths.isNotEmpty()) place(bring(paths, false), over = !asClip)
    }
    /** The shelf's +: files go onto the shelf only, to be placed later. */
    fun shelfImport(sound: Boolean) = importing {
        val paths = if (sound) pickFiles(txt.getValue("music"), soundExts, multiple = true) else pickFiles(txt.getValue("media"), videoExts + pictureExts, multiple = true)
        val got = if (paths.isEmpty()) emptyList() else bring(paths, sound)
        if (got.isNotEmpty()) commit(history.current.shelve(got))
    }
    fun addColorSlide() {
        val d = history.current
        val c = VClip(newId(), "", txt.getValue("blank"), CLIP_COLOR, 0.0, 3.0, 3600.0)
        commit(d.copy(clips = d.clips + c))
        sel = setOf(c.id)
    }
    fun addOverlay(o: Overlay) {
        val d = history.current
        val lane = freeLane(d.overlays.map { Triple(it.lane, it.at, it.end) }, o.at, o.end)
        commit(d.copy(overlays = d.overlays + o.copy(lane = lane)))
        sel = setOf(o.id)
    }
    fun addText(preset: TextSpec) {
        val spec = preset.copy(text = txt.getValue("text"))
        val img = art.text(spec) ?: return
        addOverlay(Overlay(newId(), "", spec.text, playhead, 3.0, listOf(Key(0.0, cw / 2f, ch / 2f, img.width.toFloat(), img.height.toFloat())), kind = OV_TEXT, text = spec))
    }
    fun addSticker(s: Sticker, loop: Int) {
        val img = art.sticker(s.id, s.color) ?: return
        val side = min(cw, ch) * .22f
        val k = Key(0.0, cw / 2f, ch / 2f, side * img.width / max(img.width, img.height), side * img.height / max(img.width, img.height))
        addOverlay(Overlay(newId(), "", s.name, playhead, 3.0, listOf(k), kind = OV_STICKER, sticker = s.id, tint = s.color, loop = loop))
    }
    fun addMusic() = importing {
        val paths = pickFiles(txt.getValue("music"), soundExts, multiple = true)
        if (paths.isNotEmpty()) place(bring(paths, true))
    }
    fun addFont(apply: (String) -> Unit) = scope.launch {
        val path = pickFiles(txt.getValue("font"), fontPickExts, multiple = false).firstOrNull() ?: return@launch
        val name = withContext(Dispatchers.IO) { runCatching { Fonts.add(path) }.getOrNull() }
        if (name == null) error = txt.getValue("noFont") else apply(name)
    }
    fun extractSound() {
        val d = history.current
        val i = d.clips.indexOfFirst { it.id == selected }
        if (i < 0) return
        val c = d.clips[i]
        val start = d.starts()[i]
        val lane = freeLane(d.audio.map { Triple(it.lane, it.at, it.end) }, start, start + c.length)
        val a = AudioClip(newId(), c.src, c.name, c.inS, c.outS, c.srcLen, start, lane, c.volume, speed = c.speed)
        commit(d.copy(audio = d.audio + a, clips = d.clips.updateClip(c.id) { it.copy(muted = true) }).shelve(listOf(MediaItem(c.src, c.name, LIB_SOUND, c.srcLen, true, extracted = true))))
        sel = setOf(a.id)
    }
    fun removeVideoBackground() {
        val c = history.current.clips.firstOrNull { it.id == selected && it.kind == CLIP_VIDEO } ?: return
        playback.stop()
        busyJob = scope.launch {
            try {
                if (!cutoutModelReady()) {
                    busyText = txt.getValue("model")
                    busyProgress = 0f
                    if (!downloadFile(CUTOUT_MODEL_URL, cutoutModelPath()) { busyProgress = it }) { error = txt.getValue("noModel"); return@launch }
                }
                busyText = txt.getValue("cutting")
                busyProgress = 0f
                val done = cutoutClip(meta.id, c, min(history.current.fps, 30), cutoutModelPath()) { busyProgress = it }
                if (done == null) { error = txt.getValue("cutFail"); return@launch }
                val d = history.current
                commit(d.copy(clips = d.clips.updateClip(c.id) { it.copy(cutout = done.cutout, cutFrom = done.cutFrom, cutFps = done.cutFps) }))
            } finally {
                busyText = ""
                busyJob = null
            }
        }
    }
    fun reverse() {
        val c = history.current.clips.firstOrNull { it.id == selected && it.kind == CLIP_VIDEO } ?: return
        playback.stop()
        busyJob = scope.launch {
            try {
                busyText = txt.getValue("reversing")
                busyProgress = 0f
                val done = reverseClip(meta.id, c) { busyProgress = it }
                if (done == null) { error = txt.getValue("revFail"); return@launch }
                val d = history.current
                commit(d.copy(clips = d.clips.updateClip(c.id) { it.copy(src = done.src, inS = done.inS, outS = done.outS, srcLen = done.srcLen, rev = done.rev, cutout = "") }))
            } finally {
                busyText = ""
                busyJob = null
            }
        }
    }
    fun startExport() {
        export.error = ""
        export.job = scope.launch {
            val d = history.current.copy(fps = listOf(24, 25, 30, 60)[fpsChoice])
            val out = pickSaveFile(txt.getValue("save"), meta.name, "mp4") ?: return@launch
            if (d != history.current) commit(d)
            export.progress = 0f
            try {
                val err = exportVideo(d, meta.id, out, EXPORT_SHORT[resolution], d.fps, images.toMap()) { export.progress = it }
                if (err == null) export.done = out else export.error = err
            } catch (e: kotlinx.coroutines.CancellationException) {
                export.error = txt.getValue("stopped")
            } finally {
                export.progress = -1f
            }
        }
    }

    // AI tools (MCP) work on this editor while it is open, through the same steps as the buttons
    DisposableEffect(meta.id) {
        Agent.link = EditorLink(
            meta, doc = { history.current }, commit = ::commit, undo = ::undo, seek = ::seek, select = { sel = it },
            import = { paths, where, at ->
                place(bring(paths, where == PLACE_SOUND), over = where == PLACE_OVER, at = if (at >= 0) at else playhead)
            },
            addText = { text, at, length ->
                val spec = textPresets[0].copy(text = text)
                val img = art.text(spec)
                val o = Overlay(newId(), "", text, at, length, listOf(Key(0.0, cw / 2f, ch / 2f, (img?.width ?: 100).toFloat(), (img?.height ?: 50).toFloat())), kind = OV_TEXT, text = spec)
                addOverlay(o)
                o.id
            },
            retext = { o, text -> o.restyled((o.text ?: textPresets[0]).copy(text = text), art).copy(name = text) },
            autoSub = ::autoSub, subJob = subJob, images = { images.toMap() },
        )
        onDispose { if (Agent.link?.meta?.id == meta.id) Agent.link = null }
    }
    LaunchedEffect(meta.id) {
        focus.requestFocus()
        if (startFiles.isNotEmpty() && history.current.clips.isEmpty()) place(bring(startFiles, false))
    }

    val selClip = doc.clips.firstOrNull { it.id == selected }
    val selOver = doc.overlays.firstOrNull { it.id == selected }
    // a tool stays open from one clip to the next when the next one has it too
    LaunchedEffect(selected) { if (tool !in toolsFor(selClip, selOver)) tool = TOOL_NONE }
    /** Opens tool [t] (or closes it when open); on a phone ([small]) its choices slide up over the timeline. */
    fun openTool(t: Int, small: Boolean) {
        tool = if (tool == t) TOOL_NONE else t
        if (small) sheet = if (tool == TOOL_NONE) SHEET_NONE else SHEET_EDIT
    }
    val selOverlays = doc.overlays.filter { it.id in sel }
    // whether the playhead is inside the selection, or over a main clip: derived, so the playhead moving changes
    // them (and redoes the tool bar) only when they flip
    val inside by remember { derivedStateOf { span(sel.singleOrNull())?.let { (s, e) -> playhead > s + .05 && playhead < e - .05 } ?: false } }
    val onClip by remember { derivedStateOf { history.current.mainAt(playhead) != null } }

    // in a scope of its own: the playhead and the playing frame change it many times a second
    @Composable
    fun preview(modifier: Modifier) = Isolated {
        val under = doc.mainAt(playhead)
        VideoPreview(
            doc, playhead, if (under?.a?.kind == CLIP_IMAGE) images[under.a.src] else frame, if (under?.b?.kind == CLIP_IMAGE) images[under.b.src] else frameIn, if (vframes.isEmpty()) images else images + vframes, art, if (full) emptySet() else sel,
            clip = if (full || selClip == null) null else doc.canvas.let { (cw, ch) -> selClip.track(doc.starts()[doc.clips.indexOf(selClip)], cw, ch) },
            zoom = viewZoom,
            pan = viewPan,
            modifier = modifier,
            onSelect = ::pick,
            onView = { z, p -> viewZoom = z; viewPan = p },
            onPreview = { list ->
                // a dragged main clip comes back as an overlay with its id
                val d = history.committed
                history.preview(d.copy(
                    overlays = d.overlays.map { o -> list.firstOrNull { it.id == o.id } ?: o },
                    clips = d.clips.map { c -> list.firstOrNull { it.id == c.id }?.let { o -> d.canvas.let { (cw, ch) -> c.fromTrack(o, cw, ch) } } ?: c },
                ))
            },
            onCommit = { history.commitPreview(); save(history.current) },
        )
    }

    val tabs = listOf(
        Triple(Icons.Outlined.VideoLibrary, tr("สื่อ", "Media"), TAB_MEDIA), Triple(Icons.Outlined.LibraryMusic, tr("เสียง", "Audio"), TAB_AUDIO),
        Triple(Icons.Outlined.TextFields, tr("ข้อความ", "Text"), TAB_TEXT), Triple(Icons.Outlined.Subtitles, tr("ซับ", "Subtitles"), TAB_SUB), Triple(Icons.Outlined.EmojiEmotions, tr("ไอคอน", "Icons"), TAB_STICKER),
    )

    /** What can be added, for the open [tab]. */
    @Composable
    fun shelfBody() {
        if (tab == TAB_STICKER) StickerShelf(::addSticker) else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val media = shelf.filter { it.kind != LIB_SOUND }
            val sounds = shelf.filter { it.kind == LIB_SOUND }
            if (tab == TAB_MEDIA && media.isEmpty()) {
                AddButton(Icons.Outlined.VideoLibrary, txt.getValue("video"), tr("ต่อท้ายแถววิดีโอ", "Goes to the end of the video row")) { addVideos() }
                AddButton(Icons.Outlined.Image, txt.getValue("still"), tr("รูปเป็นคลิปในแถววิดีโอ", "A picture as a clip on the video row")) { addPictures(true) }
                AddButton(Icons.Outlined.CropPortrait, txt.getValue("blank"), tr("หน้าสีล้วนไว้ใส่ข้อความ เปลี่ยนสีได้", "A plain page for text; pick its colour")) { addColorSlide() }
                AddButton(Icons.Outlined.AddPhotoAlternate, txt.getValue("over"), tr("วางทับวิดีโอ ย้าย ย่อ หมุนได้", "On top of the video; move, resize, rotate")) { addPictures(false) }
                AddButton(Icons.Outlined.Collections, tr("จากโปรเจกต์รูปภาพ", "From an image project"), tr("เข้ามาเป็นกลุ่ม แยกได้ทีหลัง", "Comes in as a group you can split")) { picking = true }
            } else if (tab == TAB_MEDIA) {
                Text(tr("สื่อในโปรเจกต์", "Project media"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
                for (row in (listOf<MediaItem?>(null) + media).chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (m in row) {
                        if (m == null) {
                            Box(Modifier.weight(1f).aspectRatio(1f)) {
                                var menu by remember { mutableStateOf(false) }
                                Box(
                                    Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).border(1.dp, Palette.line, RoundedCornerShape(8.dp)).clickable { menu = true },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Outlined.Add, tr("เพิ่มสื่อ", "Add media"), Modifier.size(28.dp), tint = Palette.accent) }
                                DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = Palette.raised) {
                                    DropdownMenuItem(text = { Text(txt.getValue("media")) }, leadingIcon = { Icon(Icons.Outlined.VideoLibrary, null, Modifier.size(18.dp)) }, onClick = { menu = false; shelfImport(false) })
                                    DropdownMenuItem(text = { Text(txt.getValue("blank")) }, leadingIcon = { Icon(Icons.Outlined.CropPortrait, null, Modifier.size(18.dp)) }, onClick = { menu = false; addColorSlide() })
                                    DropdownMenuItem(text = { Text(tr("จากโปรเจกต์รูปภาพ", "From an image project")) }, leadingIcon = { Icon(Icons.Outlined.Collections, null, Modifier.size(18.dp)) }, onClick = { menu = false; picking = true })
                                }
                            }
                        } else {
                            MediaTile(m, if (m.kind == LIB_VIDEO) thumbs[m.src] else images[m.src], Modifier.weight(1f).then(grab(m)), onOver = { scope.launch { place(listOf(m), over = true) } }, onRemove = { drop(m) }) { scope.launch { place(listOf(m)) } }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Text(tr("คลิกเพื่อต่อท้ายแถววิดีโอ · ปุ่มมุมรูปเพื่อวางซ้อน", "Click to add to the video row · corner button puts a picture on top"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
            } else if (tab == TAB_AUDIO && sounds.isEmpty()) {
                AddButton(Icons.Outlined.LibraryMusic, txt.getValue("music"), tr("วางที่เส้นเวลา ลากย้ายได้", "Placed at the playhead; drag to move")) { addMusic() }
                Text(
                    tr("แยกเสียงจากวิดีโอ: คลิกคลิปในแถววิดีโอ แล้วกด \"แยกเสียง\" บนแถบเครื่องมือเหนือไทม์ไลน์", "To pull sound out of a video: click the clip on the video row, then \"Extract audio\" on the bar above the timeline."),
                    style = MaterialTheme.typography.bodySmall, color = Palette.textFaint,
                )
            } else if (tab == TAB_AUDIO) {
                Row(
                    Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, Palette.line, RoundedCornerShape(8.dp)).clickable { shelfImport(true) },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(20.dp), tint = Palette.accent)
                    Gap(6)
                    Text(tr("นำเข้าเสียง", "Import sound"), style = MaterialTheme.typography.labelLarge, color = Palette.accent)
                }
                val brought = sounds.filter { !it.extracted }
                val pulled = sounds.filter { it.extracted }
                if (brought.isNotEmpty()) {
                    Text(tr("เสียงที่นำเข้า", "Imported sounds"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
                    for (m in brought) SoundRow(m, strong = true, grab(m), onRemove = { drop(m) }) { scope.launch { place(listOf(m)) } }
                }
                if (pulled.isNotEmpty()) {
                    Text(tr("เสียงที่แยกจากวิดีโอ", "Sound from videos"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
                    for (m in pulled) SoundRow(m, strong = false, grab(m), onRemove = { drop(m) }) { scope.launch { place(listOf(m)) } }
                }
                Text(tr("คลิกเพื่อวางที่เส้นเวลา", "Click to place at the playhead"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
            } else if (tab == TAB_TEXT) {
                Button(onClick = { addText(textPresets[0]) }, modifier = Modifier.fillMaxWidth()) { Text(tr("+ เพิ่มข้อความ", "+ Add text")) }
                Text(tr("แบบสำเร็จรูป", "Styles"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
                for (pair in textPresets.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (p in pair) {
                        val img = remember(p, Fonts.faces) { art.text(p.copy(text = "Aa ข้อความ", size = p.size * .55f)) }
                        Box(
                            Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2C33))
                                .clickable { addText(p) }.padding(8.dp),
                            contentAlignment = Alignment.Center,
                        ) { img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
                    }
                }
            } else if (tab == TAB_SUB) {
                AddButton(Icons.Outlined.Subtitles, tr("ซับอัตโนมัติจากเสียงพูด", "Auto subtitles from speech"), tr("ถอดเสียงพูดในวิดีโอแล้ววางเป็นซับตามเวลาให้", "Turns the speech into timed subtitles")) { autoSubOpen = true }
                OutlinedButton(onClick = ::addSub, modifier = Modifier.fillMaxWidth()) { Text(tr("+ พิมพ์ซับเอง", "+ Type a subtitle")) }
                if (doc.subs.isNotEmpty()) {
                    Text(tr("มีซับ ${doc.subs.size} บรรทัด อยู่ที่แถวซับบนไทม์ไลน์ คลิกบรรทัดเพื่อแก้คำ", "${doc.subs.size} lines on the subtitle row of the timeline; click one to fix it"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
                    TextButton(onClick = { saveSrt() }, modifier = Modifier.fillMaxWidth()) { Text(tr("บันทึกเป็นไฟล์ .srt", "Save as .srt")) }
                }
            }
        }
    }

    /** Settings of the selected thing, or of the project when nothing is selected. */
    @Composable
    fun inspector() {
        val over = doc.overlays.firstOrNull { it.id == selected }
        val sound = doc.audio.firstOrNull { it.id == selected }
        val subSel = doc.subs.firstOrNull { it.id == selected }
        val joinAt = doc.clips.indexOfFirst { JOIN + it.id == selected }
        if (subSel != null) {
            SubPanel(
                subSel, doc, art,
                onPreview = { history.preview(it) }, onChange = ::commit,
                onAddFont = { apply -> addFont(apply) },
                onGo = { s -> sel = setOf(s.id); seek(s.at) },
                onSrt = { saveSrt() }, onAuto = { autoSubOpen = true }, onDelete = ::delete,
            )
        } else if (joinAt > 0) {
            val c = doc.clips[joinAt]
            TransitionPanel(
                c, minOf(c.transDur, doc.clips[joinAt - 1].length / 2, c.length / 2),
                onPreview = { f -> history.preview(history.current.copy(clips = history.current.clips.updateClip(c.id, f))) },
                onChange = { f -> commit(history.current.copy(clips = history.current.clips.updateClip(c.id, f))) },
            )
        } else if (selClip != null) {
            val clipStart = doc.starts().getOrElse(doc.clips.indexOfFirst { it.id == selClip.id }) { 0.0 }
            val (cw, ch) = doc.canvas
            val onPreview = { f: (VClip) -> VClip -> history.preview(history.current.copy(clips = history.current.clips.updateClip(selClip.id, f))) }
            val onChange = { f: (VClip) -> VClip -> commit(history.current.copy(clips = history.current.clips.updateClip(selClip.id, f))) }
            val sample = if (selClip.kind == CLIP_VIDEO) thumbs[selClip.src] else images[selClip.src]
            if (tool == TOOL_SPEED) SpeedSection(selClip, onPreview, onChange)
            else if (tool == TOOL_SOUND) ClipSoundSection(selClip, onPreview, onChange)
            else if (tool == TOOL_FILTER) FilterSection(selClip.look, sample, { l -> onPreview { it.copy(look = l) } }, { l -> onChange { it.copy(look = l) } })
            else if (tool == TOOL_ADJUST) AdjustSection(selClip.look, { l -> onPreview { it.copy(look = l) } }, { l -> onChange { it.copy(look = l) } })
            else if (tool == TOOL_CHROMA) ChromaSection(selClip.look, sample, { l -> onPreview { it.copy(look = l) } }, { l -> onChange { it.copy(look = l) } })
            else if (tool == TOOL_ANIM) {
                EffectSection(selClip.animIn, selClip.animOut, selClip.animDur, false) { i, o, d -> onChange { it.copy(animIn = i, animOut = o, animDur = d) } }
                // the camera moves sit with the entrance and exit
                CameraSection(selClip.move, selClip.moveDur, selClip.length) { m, d -> onChange { it.copy(move = m, moveDur = d) } }
            }
            else if (tool == TOOL_KEYS) Isolated { ClipKeySections(selClip, clipStart, playhead - clipStart, cw, ch, onPreview, onChange, ::seek) }
            else ClipPanel(selClip, onPreview, onChange, ::delete)
        } else if (over != null) {
            val setO = { o: Overlay -> commit(history.current.copy(overlays = history.current.overlays.update(o.id) { o })) }
            val previewO = { o: Overlay -> history.preview(history.current.copy(overlays = history.current.overlays.update(o.id) { o })) }
            val spec = over.text
            val sample = if (over.kind == OV_VIDEO) thumbs[over.src] else images[over.src]
            if (tool == TOOL_TEXT && spec != null) {
                TextSection(
                    spec, art,
                    onPreview = { s -> history.preview(history.current.copy(overlays = history.current.overlays.update(over.id) { it.restyled(s, art) })) },
                    onChange = { s -> commit(history.committed.copy(overlays = history.committed.overlays.update(over.id) { it.restyled(s, art) })) },
                    onAddFont = { addFont { name -> commit(history.current.copy(overlays = history.current.overlays.update(over.id) { it.restyled(spec.copy(font = name), art) })) } },
                )
            }
            else if (tool == TOOL_FILTER) FilterSection(over.look, sample, { l -> previewO(over.copy(look = l)) }, { l -> setO(over.copy(look = l)) })
            else if (tool == TOOL_ADJUST) AdjustSection(over.look, { l -> previewO(over.copy(look = l)) }, { l -> setO(over.copy(look = l)) })
            else if (tool == TOOL_CHROMA) ChromaSection(over.look, sample, { l -> previewO(over.copy(look = l)) }, { l -> setO(over.copy(look = l)) })
            else if (tool == TOOL_ANIM) EffectSection(over.animIn, over.animOut, over.animDur, over.kind == OV_TEXT) { i, o, d -> setO(over.copy(animIn = i, animOut = o, animDur = d)) }
            else if (tool == TOOL_LOOP) MotionSection(over, setO)
            else if (tool == TOOL_KEYS) Isolated { KeySections(over, playhead - over.at, previewO, setO, ::seek, lockable = true) }
            else OverlayPanel(over, previewO, setO, onUngroup = ::ungroup, onDelete = ::delete) {
                if (over.kind == OV_STICKER) PanelSection(tr("สี", "Colour")) { ColorRow(over.tint, { setO(over.copy(tint = it)) }) }
            }
        } else if (sound != null) {
            Isolated { AudioClipPanel(
                sound,
                playhead - sound.at,
                { f -> history.preview(history.current.copy(audio = history.current.audio.update(sound.id, f))) },
                { f -> commit(history.current.copy(audio = history.current.audio.update(sound.id, f))) },
                ::seek,
                ::delete,
            ) }
        } else if (sel.size > 1) {
            PanelSection(tr("เลือกอยู่ ${sel.size} ชิ้น", "${sel.size} selected")) {
                Text(
                    tr("กด \"จัดกลุ่ม\" บนแถบเครื่องมือ เพื่อให้ย้ายไปด้วยกัน", "Press \"Group\" on the tool bar to move them together."),
                    style = MaterialTheme.typography.bodySmall, color = Palette.textFaint,
                )
            }
        } else {
            ProjectPanel(doc, BG_ID in sel, ::commit)
        }
    }

    /** Zooming the preview out and in; the percentage puts it back to fit. */
    @Composable
    fun zoomControls() {
        fun zoomBy(f: Float) {
            val z = (viewZoom * f).coerceIn(ZOOM_MIN, ZOOM_MAX)
            viewPan = viewPan * (z / viewZoom)
            viewZoom = z
        }
        ToolButton(Icons.Outlined.ZoomOut, tr("ย่อภาพ", "Zoom out"), { zoomBy(1 / 1.25f) }, viewZoom > ZOOM_MIN)
        Text(
            "${(viewZoom * 100).roundToInt()}%",
            Modifier.clip(RoundedCornerShape(6.dp)).clickable { viewZoom = 1f; viewPan = Offset.Zero }.padding(horizontal = 6.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelLarge, color = Palette.textDim,
        )
        ToolButton(Icons.Outlined.ZoomIn, tr("ขยายภาพ", "Zoom in"), { zoomBy(1.25f) }, viewZoom < ZOOM_MAX)
    }

    /** Back to the start, play, the time and full screen. */
    @Composable
    fun playControls() {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Gap(8)
            ToolButton(Icons.Outlined.SkipPrevious, tr("ไปต้น", "To start"), { seek(0.0) })
            ToolButton(if (playback.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, tr("เล่น / หยุด (Space)", "Play / pause (Space)"), ::toggle)
            Gap(6)
            Isolated { Text("${fmtTime(playhead)} / ${fmtTime(total)}", style = MaterialTheme.typography.labelLarge, color = Palette.textDim) }
            Gap(10)
            zoomControls()
            Gap(4)
            ToolButton(Icons.Outlined.Fullscreen, tr("ดูเต็มจอ", "Full screen"), ::enterFull)
        }
    }

    /** The tool bar above the timeline: cuts, then the selection's own tools, then (on a computer) playback. */
    @Composable
    fun toolBar(small: Boolean) {
        val bar = rememberScrollState()
        Row(Modifier.fillMaxWidth().height(if (small) 60.dp else 56.dp).background(Palette.panel), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                // the tools scroll sideways when the screen is too narrow for all of them
                Row(Modifier.fillMaxHeight().horizontalScroll(bar).padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ToolTile(Icons.Outlined.ContentCut, tr("แยก", "Split"), enabled = selected != null && inside || (selected == null && onClip)) { split() }
                    // only what applies to the selection shows
                    if (inside) {
                        ToolTile(Icons.Outlined.FirstPage, tr("ตัดหน้า", "Trim start")) { trimTo(true) }
                        ToolTile(Icons.Outlined.LastPage, tr("ตัดหลัง", "Trim end")) { trimTo(false) }
                    }
                    if (sel.isNotEmpty()) ToolTile(Icons.Outlined.Delete, tr("ลบ", "Delete")) { delete() }
                    val canGroup = selOverlays.size > 1 && selOverlays.map { it.gid }.toSet().let { it.size > 1 || it.first().isEmpty() }
                    val canUngroup = selOverlays.any { it.gid.isNotEmpty() } || (selOverlays.singleOrNull()?.group != null)
                    if (canGroup) ToolTile(Icons.Outlined.Link, tr("จัดกลุ่ม", "Group")) { group() }
                    if (canUngroup) ToolTile(Icons.Outlined.LinkOff, tr("แยกกลุ่ม", "Ungroup")) { ungroup() }
                    val tools = toolsFor(selClip, selOver)
                    if (tools.isNotEmpty()) {
                        Divider()
                        for (t in tools) ToolTile(toolIcon(t), toolName(t), on = tool == t) { openTool(t, small) }
                    }
                    if (selClip != null) {
                        // the join next to the clip: into it, or for the first clip out of it
                        val i = doc.clips.indexOfFirst { it.id == selClip.id }
                        val into = if (i > 0) doc.clips[i] else doc.clips.getOrNull(1)
                        if (into != null) ToolTile(Icons.Outlined.AutoAwesomeMotion, tr("ทรานซิชั่น", "Transition")) {
                            pick(JOIN + into.id, false)
                            if (small) sheet = SHEET_EDIT
                        }
                    }
                    if (selClip != null && selClip.kind == CLIP_VIDEO) {
                        Divider()
                        if (selClip.hasAudio && !selClip.muted && !selClip.curved) ToolTile(Icons.Outlined.GraphicEq, tr("แยกเสียง", "Extract audio")) { extractSound() }
                        ToolTile(Icons.Outlined.AutoFixHigh, tr("ลบพื้นหลัง", "Remove BG")) { removeVideoBackground() }
                        ToolTile(Icons.Outlined.SwapHoriz, if (selClip.rev == null) tr("ย้อนกลับ", "Reverse") else tr("เล่นปกติ", "Forwards")) { reverse() }
                    }
                    if (sel.isEmpty()) {
                        Divider()
                        Text(
                            if (ON_ANDROID) tr("แตะคลิปหรือของบนจอเพื่อดูเครื่องมือ", "Tap a clip or anything on screen for its tools")
                            else tr("คลิกคลิปหรือของบนจอเพื่อดูเครื่องมือ", "Click a clip or anything on screen for its tools"),
                            style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, maxLines = 1, modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                }
                // a fade at an edge says there are more tools that way
                if (bar.canScrollBackward) Box(Modifier.align(Alignment.CenterStart).width(28.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(Palette.panel, Palette.panel.copy(alpha = 0f)))))
                if (bar.canScrollForward) Box(Modifier.align(Alignment.CenterEnd).width(28.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(Palette.panel.copy(alpha = 0f), Palette.panel))))
            }
            if (!small) {
                Box(Modifier.width(1.dp).height(28.dp).background(Palette.line))
                playControls()
                Gap(8)
            }
        }
    }

    @Composable
    fun timeline(modifier: Modifier, narrow: Boolean) {
        // row counts come from the saved project, so they stay put while a drag previews another row
        val oLanes = overlayRows()
        val aLanes = (history.committed.audio.maxOfOrNull { it.lane } ?: -1) + 2
        val starts = doc.starts()
        // subtitles get a row on top once there are any
        val subRows = if (history.committed.subs.isNotEmpty()) 1 else 0
        val subLane = (0 until subRows).map {
            TLane(KIND_SUB, tr("ซับ", "Subs"), 34.dp, doc.subs.map { s -> TItem(s.id, s.at, s.length, subColor, s.text.replace('\n', ' '), leftRoom = s.at, rightRoom = 3600.0) })
        }
        val lanes = subLane + (oLanes - 1 downTo 0).map { i ->
            TLane(KIND_OVERLAY, tr("ชั้น ${i + 1}", "Layer ${i + 1}"), 40.dp, doc.overlays.filter { it.lane == i }.map { o ->
                TItem(
                    o.id, o.at, o.length, if (o.kind == OV_TEXT) textColor else if (o.kind == OV_STICKER) stickerColor else if (o.kind == OV_VIDEO) Palette.video else Palette.image,
                    (if (o.gid.isNotEmpty()) "🔗 " else "") + o.name,
                    leftRoom = if (o.kind == OV_VIDEO) min(o.at, o.inS) else o.at, rightRoom = if (o.kind == OV_VIDEO) o.srcLen - o.inS - o.length else 3600.0,
                    thumb = if (o.kind == OV_PICTURE) images[o.src] else if (o.kind == OV_VIDEO) thumbs[o.src] else null,
                    strip = if (o.kind == OV_VIDEO) strips[o.src] else null, srcFrom = o.inS,
                    marks = if (o.animated) o.keys.map { it.t }.filter { it >= 0 && it <= o.length } else emptyList(),
                )
            })
        } + TLane(KIND_MAIN, tr("ปก", "Cover"), 60.dp, doc.clips.mapIndexed { i, c ->
            TItem(
                c.id, starts[i], c.length, if (c.kind == CLIP_COLOR) Color(c.color.toInt()) else Palette.video, c.name,
                leftRoom = if (c.kind == CLIP_VIDEO) c.roomBefore() else 0.0,
                rightRoom = if (c.kind == CLIP_VIDEO) c.roomAfter() else 3600.0,
                thumb = if (c.kind == CLIP_VIDEO) thumbs[c.src] else if (c.kind == CLIP_IMAGE) images[c.src] else null, muted = c.muted && c.hasAudio,
                strip = if (c.kind == CLIP_VIDEO) strips[c.src] else null, srcFrom = c.inS, speed = c.speed, srcOf = if (c.curved) { t -> c.srcAt(t) } else null,
                marks = if (c.keyed && c.keys.size > 1) c.keys.map { it.t }.filter { it >= 0 && it <= c.length } else emptyList(),
            )
        }, magnetic = true, onAdd = { addAt = it }, head = coverImg, onHead = { coverOpen = true },
            joins = (1 until doc.clips.size).map { j -> TJoin(JOIN + doc.clips[j].id, starts[j] + doc.overlap(j) / 2, doc.clips[j].trans != TR_NONE) }) + (0 until aLanes).map { i ->
            TLane(KIND_AUDIO, tr("เสียง ${i + 1}", "Sound ${i + 1}"), 48.dp, doc.audio.filter { it.lane == i }.map { it.toItem(Palette.audio, peaks[it.src]) })
        }
        Box(modifier) {
            // in a scope of its own: the playhead moving redraws the timeline, not the editor around it
            Isolated { Timeline(
                lanes = lanes, playhead = playhead, selected = sel, probe = probe,
                modifier = Modifier.fillMaxSize().onGloballyPositioned { timelineBox = it.boundsInRoot() },
                onSeek = ::seek,
                // on a phone a join's choices slide up at once
                onSelect = { id, add -> pick(id, add); if (narrow && id?.startsWith(JOIN) == true) sheet = SHEET_EDIT },
                onMove = { id, start, lane, done ->
                    val b = history.committed
                    val o = b.overlays.firstOrNull { it.id == id }
                    if (b.subs.any { it.id == id }) {
                        live(b.copy(subs = b.subs.map { s -> if (s.id == id) s.copy(at = start) else s }), done)
                    } else if (o != null) {
                        val dt = start - o.at
                        live(b.copy(overlays = b.overlays.map { m ->
                            if (m.id == id) m.copy(at = start, lane = (oLanes - 1 - (lane - subRows)).coerceAtLeast(0))
                            else if (o.gid.isNotEmpty() && m.gid == o.gid) m.copy(at = max(0.0, m.at + dt))
                            else m
                        }), done)
                    } else {
                        live(b.copy(audio = b.audio.update(id) { it.copy(at = start, lane = (lane - subRows - oLanes - 1).coerceAtLeast(0)) }), done)
                    }
                },
                onReorder = { id, index ->
                    val b = history.current
                    val c = b.clips.first { it.id == id }
                    commit(b.copy(clips = b.clips.filter { it.id != id }.toMutableList().apply { add(index.coerceIn(0, size), c) }))
                },
                onTrim = ::trim,
            ) }
            addAt?.let { at ->
                Box(Modifier.offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }.size(1.dp)) {
                    DropdownMenu(true, onDismissRequest = { addAt = null }, containerColor = Palette.raised) {
                        DropdownMenuItem(
                            text = { Text(txt.getValue("video")) },
                            leadingIcon = { Icon(Icons.Outlined.VideoLibrary, null, Modifier.size(18.dp)) },
                            onClick = { addAt = null; addVideos() },
                        )
                        DropdownMenuItem(
                            text = { Text(tr("เพิ่มรูปภาพ (เป็นสไลด์)", "Add pictures (as slides)")) },
                            leadingIcon = { Icon(Icons.Outlined.Image, null, Modifier.size(18.dp)) },
                            onClick = { addAt = null; addPictures(true) },
                        )
                        DropdownMenuItem(
                            text = { Text(txt.getValue("blank")) },
                            leadingIcon = { Icon(Icons.Outlined.CropPortrait, null, Modifier.size(18.dp)) },
                            onClick = { addAt = null; addColorSlide() },
                        )
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Palette.ground).focusRequester(focus).focusable()
            .onKeyEvent { e ->
                val a = settings.actionOf(e)
                if (e.type != KeyEventType.KeyDown) false
                else if (e.key == KeyCode.Escape && full) { leaveFull(); true }
                else if (a == SC_UNDO) { undo(); true }
                else if (a == SC_REDO || a == SC_REDO2) { redo(); true }
                else if (a == SC_PLAY) { toggle(); true }
                else if (a == SC_SPLIT) { split(); true }
                else if (a == SC_DELETE) { delete(); true }
                else if (a == SC_START) { seek(0.0); true }
                else if (a == SC_END) { seek(doc.length); true }
                else if (a == SC_BACK) { seek(playhead - 1.0 / doc.fps); true }
                else if (a == SC_NEXT) { seek(min(doc.length, playhead + 1.0 / doc.fps)); true }
                else false
            },
    ) {
        // a phone: the preview on top, the timeline below it, and the panels slide up from a bar at the bottom
        val narrow = compact
        SystemBack(narrow && sheet != SHEET_NONE) { sheet = SHEET_NONE; tool = TOOL_NONE }
        SystemBack(full) { leaveFull() }
        Column(Modifier.fillMaxSize()) {
            BackBar(meta.name, onBack, dot = typeColor(meta.type), onTitle = { renaming = true }) {
                ToolButton(Icons.AutoMirrored.Outlined.Undo, tr("ย้อนกลับ (Ctrl+Z)", "Undo (Ctrl+Z)"), ::undo, enabled = history.canUndo)
                ToolButton(Icons.AutoMirrored.Outlined.Redo, tr("ทำซ้ำ (Ctrl+Y)", "Redo (Ctrl+Y)"), ::redo, enabled = history.canRedo)
                Gap(12)
                Button(onClick = { playback.stop(); exportOpen = true }, enabled = total > 0) { Text(tr("ส่งออก", "Export")) }
                Gap(8)
            }
            if (error.isNotEmpty()) ErrorStrip(error) { error = "" }
            if (narrow) {
                preview(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { previewBox = it.boundsInRoot() })
                Row(Modifier.fillMaxWidth().background(Palette.panel), horizontalArrangement = Arrangement.Center) { playControls() }
            }
            else Row(Modifier.weight(1f).fillMaxWidth()) {
                if (!shelfOpen) {
                    // folded: a rail of tabs; any of them opens the panel again
                    Column(Modifier.width(64.dp).fillMaxHeight().background(Palette.panel).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ToolButton(Icons.Outlined.ChevronRight, tr("กางแผง", "Open panel"), { shelfOpen = true })
                        for ((icon, label, id) in tabs) TabButton(icon, label, tab == id, Modifier.fillMaxWidth()) { tab = id; shelfOpen = true }
                    }
                } else Column(Modifier.width(300.dp).fillMaxHeight().background(Palette.panel)) {
                    Row(Modifier.fillMaxWidth().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        for ((icon, label, id) in tabs) TabButton(icon, label, tab == id, Modifier.weight(1f)) { tab = id }
                        ToolButton(Icons.Outlined.ChevronLeft, tr("พับเก็บแผง", "Fold panel"), { shelfOpen = false })
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
                    shelfBody()
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                preview(Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { previewBox = it.boundsInRoot() })
                Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                // right: the selected thing
                Column(Modifier.width(300.dp).fillMaxHeight().background(Palette.panel)) {
                    if (tool != TOOL_NONE) {
                        // a tool is open: its name, and back to the basics
                        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            ToolButton(Icons.Outlined.ChevronLeft, tr("กลับ", "Back"), { tool = TOOL_NONE })
                            Text(toolName(tool), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
                    }
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { inspector() }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
            if (narrow && sheet != SHEET_NONE) {
                // the slid-up panel takes the timeline's place, between the preview and the bar of tabs; a tool's choices
                // keep the tool bar above them, to move on to the next tool
                if (sheet == SHEET_EDIT) toolBar(true)
                Column(Modifier.weight(1.25f).fillMaxWidth().background(Palette.panel)) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (sheet == SHEET_EDIT) toolName(tool) else tabs.first { it.third == tab }.second, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        ToolButton(Icons.Outlined.Close, tr("ปิด", "Close"), { sheet = SHEET_NONE; tool = TOOL_NONE })
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
                    if (sheet == SHEET_ADD) shelfBody() else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { inspector() }
                }
            } else {
                // tool bar above the timeline
                toolBar(narrow)
                timeline(if (narrow) Modifier.fillMaxWidth().weight(1.25f) else Modifier.fillMaxWidth().height(250.dp), narrow)
            }
            if (narrow) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
                // a tab that is open closes again when tapped
                Row(Modifier.fillMaxWidth().background(Palette.panel).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((icon, label, id) in tabs) {
                        val on = sheet == SHEET_ADD && tab == id
                        TabButton(icon, label, on, Modifier.weight(1f)) { tab = id; tool = TOOL_NONE; sheet = if (on) SHEET_NONE else SHEET_ADD }
                    }
                    TabButton(Icons.Outlined.Tune, tr("ปรับแต่ง", "Adjust"), sheet == SHEET_EDIT && tool == TOOL_NONE, Modifier.weight(1f)) { val on = sheet == SHEET_EDIT && tool == TOOL_NONE; tool = TOOL_NONE; sheet = if (on) SHEET_NONE else SHEET_EDIT }
                }
            }
        }
        dragItem?.let { m ->
            // what is being dragged, under the pointer
            val thumb = if (m.kind == LIB_VIDEO) thumbs[m.src] else if (m.kind == LIB_PICTURE) images[m.src] else null
            Box(
                Modifier.offset { IntOffset(dragPos.x.roundToInt() - 40, dragPos.y.roundToInt() - 30) }.size(80.dp, 60.dp).alpha(.85f)
                    .clip(RoundedCornerShape(8.dp)).background(Palette.raised).border(2.dp, Palette.accent, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (thumb != null) Image(thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Icon(Icons.Outlined.LibraryMusic, null, Modifier.size(26.dp), tint = Palette.audio)
            }
        }
        if (full) {
            Column(Modifier.fillMaxSize().background(Color.Black)) {
                preview(Modifier.weight(1f).fillMaxWidth())
                Row(Modifier.fillMaxWidth().height(52.dp).background(Color(0xFF0C0D10)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ToolButton(Icons.Outlined.SkipPrevious, tr("ไปต้น", "To start"), { seek(0.0) })
                    ToolButton(if (playback.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, tr("เล่น / หยุด (Space)", "Play / pause (Space)"), ::toggle)
                    Gap(8)
                    Isolated { Text("${fmtTime(playhead)} / ${fmtTime(total)}", style = MaterialTheme.typography.labelLarge, color = Palette.textDim) }
                    Spacer(Modifier.weight(1f))
                    zoomControls()
                    Gap(10)
                    Text(tr("กด Esc เพื่อออก", "Press Esc to leave"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
                    Gap(10)
                    ToolButton(Icons.Outlined.FullscreenExit, tr("ออกจากเต็มจอ (Esc)", "Leave full screen (Esc)"), ::leaveFull)
                }
            }
        }
    }
    // the cover follows the project: redrawn a moment after it stops changing, for the home screen and the tile above
    LaunchedEffect(doc, images.size) {
        delay(800)
        coverImg = saveCover(meta, doc, images.toMap())
    }
    dropping?.let { m ->
        val n = usesOf(doc, m)
        AlertDialog(
            onDismissRequest = { dropping = null },
            title = { Text(tr("เอา \"${m.name}\" ออกจากโปรเจกต์?", "Remove \"${m.name}\" from the project?")) },
            text = { Text(tr("ไทม์ไลน์ใช้อยู่ $n ชิ้น จะถูกลบออกด้วย กดย้อนกลับ (Ctrl+Z) เพื่อเอาคืนได้", "The timeline uses it $n time(s); those go too. Undo (Ctrl+Z) brings them back.")) },
            confirmButton = { TextButton(onClick = { dropping = null; unshelve(m) }) { Text(tr("เอาออก", "Remove"), color = Palette.danger) } },
            dismissButton = { TextButton(onClick = { dropping = null }) { Text(tr("ยกเลิก", "Cancel")) } },
            containerColor = Palette.raised,
        )
    }
    if (autoSubOpen) {
        AutoSubDialog(settings, subJob, doc.subs.isNotEmpty(), onSettings = { settings = it; Store.saveSettings(it) }, onStart = ::autoSub, onClose = { autoSubOpen = false })
    }
    if (coverOpen) {
        CoverDialog(meta, doc, images.toMap(), playhead, onClose = { coverOpen = false }) { at, pic ->
            commit(history.current.copy(coverAt = at, coverPic = pic))
            coverOpen = false
        }
    }
    if (renaming) RenameDialog(meta.name, onDismiss = { renaming = false }, onConfirm = { onRename(it); renaming = false })
    if (picking) {
        ImageProjectPicker(meta.id, onClose = { picking = false }) { p ->
            picking = false
            scope.launch {
                val o = withContext(Dispatchers.Default) { runCatching { importImageProject(p, meta.id, cw, ch, images) }.getOrNull() }
                if (o == null) { error = txt.getValue("noProject"); return@launch }
                addOverlay(o.copy(at = playhead))
            }
        }
    }
    if (pickProgress >= 0f) {
        // the phone copying what was picked, before it can be read
        BusyDialog("${txt.getValue("importing")} ${(pickProgress * 100).toInt()}%", pickProgress) { busyJob?.cancel() }
    } else if (busyText.isNotEmpty()) {
        BusyDialog(if (busyProgress >= 0f) "$busyText ${(busyProgress * 100).toInt()}%" else busyText, busyProgress) { busyJob?.cancel() }
    }
    if (exportOpen) {
        ExportDialog(tr("ส่งออกวิดีโอ", "Export video"), export, onStart = ::startExport, onClose = { exportOpen = false; export.done = ""; export.error = "" }) {
            ChoiceRow(tr("ความละเอียด", "Resolution"), listOf("720p", "1080p", "2K", "4K"), resolution) { resolution = it }
            ChoiceRow(tr("เฟรมเรต", "Frame rate"), listOf("24", "25", "30", "60"), fpsChoice) { fpsChoice = it }
            val (ew, eh) = doc.frameSize(EXPORT_SHORT[resolution])
            Text(tr("ไฟล์ MP4 ขนาด $ew×$eh", "MP4 file, $ew×$eh"), color = Palette.textFaint)
        }
    }
}

@Composable
private fun TabButton(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(8.dp)).background(if (on) Palette.accent.copy(alpha = .14f) else Color.Transparent).clickable(onClick = onClick).padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (on) Palette.accent else Palette.textDim)
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (on) Palette.accent else Palette.textDim, textAlign = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun AddButton(icon: ImageVector, label: String, hint: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Palette.raised).border(1.dp, Palette.line, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = Palette.accent)
        Gap(12)
        Column {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
        }
    }
}

/** A shelf item: click places it in the video row; the corner button ([onOver]) floats it on top of the video instead. */
@Composable
private fun MediaTile(m: MediaItem, thumb: ImageBitmap?, modifier: Modifier, onOver: () -> Unit, onRemove: () -> Unit, onClick: () -> Unit) {
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2C33)).clickable(onClick = onClick)) {
        if (thumb != null) Image(thumb, m.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(if (m.kind == LIB_VIDEO) Icons.Outlined.VideoLibrary else Icons.Outlined.Image, null, Modifier.size(26.dp).align(Alignment.Center), tint = Palette.textFaint)
        Text(
            if (m.kind == LIB_VIDEO) fmtTime(m.length) else m.name, Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color.Black.copy(alpha = .55f)).padding(horizontal = 5.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1,
        )
        Box(
            Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = .6f)).clickable(onClick = onOver),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Layers, tr("วางลอยบนวิดีโอ", "Float it on top of the video"), Modifier.size(15.dp), tint = Color.White) }
        Box(
            Modifier.align(Alignment.TopStart).padding(4.dp).size(24.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = .6f)).clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Close, tr("เอาออกจากโปรเจกต์", "Remove from the project"), Modifier.size(15.dp), tint = Color.White) }
    }
}

/** Lets an item be dragged out: [onStart] gets the press point in window coordinates, [onMove] each step, [onEnd] whether it was let go (not cancelled). */
private fun Modifier.dragOut(key: Any, onStart: (Offset) -> Unit, onMove: (Offset) -> Unit, onEnd: (Boolean) -> Unit): Modifier = composed {
    var origin by remember { mutableStateOf(Offset.Zero) }
    // read before the scrolling panel sees the events, so a mostly-vertical drag still pulls the item out
    onGloballyPositioned { origin = it.positionInRoot() }.pointerInput(key) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var dragging = false
            while (true) {
                val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                if (c == null) { if (dragging) onEnd(false); break }
                if (!c.pressed) {
                    if (dragging) { c.consume(); onEnd(true) }
                    break
                }
                if (!dragging && (c.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    dragging = true
                    onStart(origin + down.position)
                    onMove(c.position - down.position)
                } else if (dragging) {
                    onMove(c.position - c.previousPosition)
                }
                if (dragging) c.consume()
            }
        }
    }
}

/** A shelf sound; [strong] for ones the user brought in, plain for ones pulled out of videos. */
@Composable
private fun SoundRow(m: MediaItem, strong: Boolean, modifier: Modifier, onRemove: () -> Unit, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (strong) Palette.raised else Color.Transparent)
            .border(1.dp, if (strong) Palette.audio.copy(alpha = .5f) else Palette.line, RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (strong) Icons.Outlined.LibraryMusic else Icons.Outlined.GraphicEq, null, Modifier.size(18.dp), tint = if (strong) Palette.audio else Palette.textFaint)
        Gap(10)
        Text(m.name, Modifier.weight(1f), style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, color = if (strong) Palette.text else Palette.textDim, maxLines = 1)
        Gap(6)
        Text(fmtTime(m.length), style = MaterialTheme.typography.labelSmall, color = Palette.textFaint)
        Gap(4)
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Close, tr("เอาออกจากโปรเจกต์", "Remove from the project"), Modifier.size(16.dp), tint = Palette.textFaint)
        }
    }
}

/**
 * One tool on the bar: its icon over its name, a thumb's width at least. [on] marks the tool whose choices are
 * showing; a tool that cannot act now stays in place, faded, so the bar does not jump.
 */
@Composable
private fun ToolTile(icon: ImageVector, label: String, enabled: Boolean = true, on: Boolean = false, onClick: () -> Unit) {
    val tint = if (!enabled) Palette.textFaint.copy(alpha = .45f) else if (on) Palette.accent else Palette.text
    Column(
        Modifier.widthIn(min = 58.dp).fillMaxHeight().clip(RoundedCornerShape(8.dp))
            .background(if (on) Palette.accent.copy(alpha = .14f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = tint)
        Spacer(Modifier.height(3.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (on || !enabled) tint else Palette.textDim, maxLines = 1)
    }
}

/** Space between groups of tools, with a hairline. */
@Composable
private fun Divider() = Box(Modifier.padding(horizontal = 8.dp).width(1.dp).height(28.dp).background(Palette.line))

/** The tools a main [clip] or an [over]lay has, in the order the bar shows them. */
private fun toolsFor(clip: VClip?, over: Overlay?): List<Int> =
    if (clip != null) {
        (if (clip.kind == CLIP_VIDEO) listOf(TOOL_SPEED) + (if (clip.hasAudio) listOf(TOOL_SOUND) else emptyList()) else emptyList()) +
            (if (clip.kind != CLIP_COLOR) listOf(TOOL_FILTER, TOOL_ADJUST, TOOL_CHROMA) else emptyList()) +
            listOf(TOOL_ANIM, TOOL_KEYS)
    } else if (over != null) {
        (if (over.kind == OV_TEXT) listOf(TOOL_TEXT) else emptyList()) +
            (if (over.kind == OV_PICTURE || over.kind == OV_VIDEO) listOf(TOOL_FILTER, TOOL_ADJUST, TOOL_CHROMA) else emptyList()) +
            listOf(TOOL_ANIM, TOOL_LOOP, TOOL_KEYS)
    } else emptyList()

private fun toolIcon(tool: Int): ImageVector =
    if (tool == TOOL_SPEED) Icons.Outlined.Speed
    else if (tool == TOOL_SOUND) Icons.AutoMirrored.Outlined.VolumeUp
    else if (tool == TOOL_FILTER) Icons.Outlined.PhotoFilter
    else if (tool == TOOL_ADJUST) Icons.Outlined.Tune
    else if (tool == TOOL_ANIM) Icons.Outlined.Animation
    else if (tool == TOOL_LOOP) Icons.Outlined.Loop
    else if (tool == TOOL_KEYS) Icons.Outlined.OpenWith
    else if (tool == TOOL_CHROMA) Icons.Outlined.Colorize
    else Icons.Outlined.TextFields
