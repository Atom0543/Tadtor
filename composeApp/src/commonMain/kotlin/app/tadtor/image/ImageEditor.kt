package app.tadtor.image

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.isCtrlPressed as ctrlHeld
import androidx.compose.ui.input.pointer.isShiftPressed as shiftHeld
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Rect
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.GroupWork
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.LibraryAddCheck
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import app.tadtor.ColorRow
import app.tadtor.Fonts
import app.tadtor.OverlayArt
import app.tadtor.TextSpec
import app.tadtor.fontPickExts
import app.tadtor.video.TextSection
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.HighlightAlt
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import app.tadtor.video.ZOOM_MAX
import app.tadtor.video.ZOOM_MIN
import app.tadtor.video.previewPlace
import app.tadtor.video.zoomAbout
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tadtor.BackBar
import app.tadtor.compact
import app.tadtor.Gap
import app.tadtor.History
import app.tadtor.NumberField
import app.tadtor.Palette
import app.tadtor.PanelDivider
import app.tadtor.PanelSection
import app.tadtor.ProjectMeta
import app.tadtor.RenameDialog
import app.tadtor.Store
import app.tadtor.ToolButton
import app.tadtor.ErrorStrip
import app.tadtor.encodePng
import app.tadtor.encodeJpeg
import app.tadtor.BusyDialog
import app.tadtor.CUTOUT_MODEL_URL
import app.tadtor.cutoutModelPath
import app.tadtor.cutoutModelReady
import app.tadtor.downloadFile
import app.tadtor.removeBackground
import app.tadtor.releaseCutout
import app.tadtor.ExportDialog
import app.tadtor.ChoiceRow
import app.tadtor.pickSaveFile
import app.tadtor.json
import app.tadtor.nowMillis
import app.tadtor.pickFiles
import app.tadtor.importPicture
import app.tadtor.pictureExts
import app.tadtor.readBytes
import app.tadtor.toImageBitmap
import app.tadtor.tr
import app.tadtor.typeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import app.tadtor.LocalSettings
import app.tadtor.actionOf
import app.tadtor.SC_UNDO
import app.tadtor.SC_REDO
import app.tadtor.SC_REDO2
import app.tadtor.SC_DELETE

private const val DOC_FILE = "image.json"


// What a pointer drag on the canvas is doing.
private const val DRAG_NONE = 0
private const val DRAG_MOVE = 1
private const val DRAG_RESIZE = 2
private const val DRAG_ROTATE = 3
private const val DRAG_BOX = 4
private const val DRAG_END = 5

@Composable
fun ImageEditor(meta: ProjectMeta, onBack: () -> Unit, onRename: (String) -> Unit) {
    val stored = remember(meta.id) { Store.readProjectFile(meta.id, DOC_FILE)?.let { runCatching { json.decodeFromString<ImageDoc>(it) }.getOrNull() } }
    var doc by remember(meta.id) { mutableStateOf(stored) }
    var renaming by remember { mutableStateOf(false) }
    val open = doc
    if (open == null) {
        Column(Modifier.fillMaxSize().background(Palette.ground)) {
            BackBar(meta.name, onBack, dot = typeColor(meta.type), onTitle = { renaming = true })
            NewImageSetup(meta) { created ->
                Store.writeProjectFile(meta, DOC_FILE, json.encodeToString(created))
                doc = created
            }
        }
    } else {
        Editor(meta, open, onBack, onTitle = { renaming = true })
    }
    if (renaming) RenameDialog(meta.name, onDismiss = { renaming = false }, onConfirm = { onRename(it); renaming = false })
}

private fun layerName(file: String) = file.substringAfter('_').substringBeforeLast('.')

/**
 * A new layer for [file] (already in the project), centred. With [fit] 1 it fills the canvas;
 * below 1 it is shrunk to that share of the canvas but never enlarged.
 */
private fun newLayer(file: String, img: ImageBitmap, doc: ImageDoc, fit: Float): Layer {
    val s = if (fit >= 1f) min(doc.width.toFloat() / img.width, doc.height.toFloat() / img.height)
    else min(min(doc.width * fit / img.width, doc.height * fit / img.height), 1f)
    return Layer(nowMillis().toString(36) + doc.layers.size, layerName(file), file, doc.width / 2f, doc.height / 2f, img.width * s, img.height * s)
}

@Composable
internal fun NewImageSetup(meta: ProjectMeta, onCreate: (ImageDoc) -> Unit) {
    val scope = rememberCoroutineScope()
    var w by remember { mutableStateOf(1080f) }
    var h by remember { mutableStateOf(1080f) }
    val pickTitle = tr("เลือกรูปเริ่มต้น", "Choose a starting picture")
    var error by remember { mutableStateOf(false) }
    val presets = listOf(
        Triple(tr("จัตุรัส", "Square"), 1080, 1080),
        Triple(tr("แนวนอน", "Landscape"), 1920, 1080),
        Triple(tr("แนวตั้ง", "Portrait"), 1080, 1920),
        Triple(tr("ปก YouTube", "YouTube thumbnail"), 1280, 720),
    )
    @Composable
    fun fromPicture(modifier: Modifier) = Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(Palette.panel).border(1.dp, Palette.line, RoundedCornerShape(12.dp))
            .clickable {
                scope.launch {
                    val path = pickFiles(pickTitle, pictureExts, multiple = false).firstOrNull() ?: return@launch
                    val got = withContext(Dispatchers.IO) { runCatching { importPicture(meta.id, path) }.getOrNull() }
                    if (got == null) { error = true; return@launch }
                    val (file, img) = got
                    val base = ImageDoc(img.width, img.height, 0)
                    onCreate(base.copy(layers = listOf(newLayer(file, img, base, 1f))))
                }
            }
            .padding(20.dp),
    ) {
        Icon(Icons.Outlined.Image, null, Modifier.size(28.dp), tint = Palette.image)
        Spacer(Modifier.height(12.dp))
        Text(tr("เริ่มจากรูป", "From a picture"), style = MaterialTheme.typography.titleMedium)
        Text(tr("ผืนผ้าใบจะมีขนาดเท่ารูปที่เลือก", "The canvas takes the picture's size"), style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
        if (error) Text(tr("เปิดรูปนี้ไม่ได้ ลองรูปอื่น", "Could not open that picture. Try another."), style = MaterialTheme.typography.bodySmall, color = Palette.danger)
    }
    @Composable
    fun blank(modifier: Modifier, small: Boolean) = Column(modifier.clip(RoundedCornerShape(12.dp)).background(Palette.panel).border(1.dp, Palette.line, RoundedCornerShape(12.dp)).padding(20.dp)) {
        Icon(Icons.Outlined.CropFree, null, Modifier.size(28.dp), tint = Palette.image)
        Spacer(Modifier.height(12.dp))
        Text(tr("ผืนผ้าใบว่าง", "Blank canvas"), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((label, pw, ph) in presets) {
                val on = w.roundToInt() == pw && h.roundToInt() == ph
                Column(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) Palette.accent.copy(alpha = .14f) else Palette.raised)
                        .border(1.dp, if (on) Palette.accent else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable { w = pw.toFloat(); h = ph.toFloat() }.padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium)
                    Text("$pw×$ph", style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberField(tr("กว้าง", "W"), w, {}, { w = it }, if (small) Modifier.weight(1f) else Modifier.width(120.dp), suffix = "px", min = 16f, max = 8000f)
            Gap(8)
            NumberField(tr("สูง", "H"), h, {}, { h = it }, if (small) Modifier.weight(1f) else Modifier.width(120.dp), suffix = "px", min = 16f, max = 8000f)
            if (!small) Spacer(Modifier.weight(1f))
            if (!small) Button(onClick = { onCreate(ImageDoc(w.roundToInt(), h.roundToInt())) }) { Text(tr("สร้าง", "Create")) }
        }
        if (small) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = { onCreate(ImageDoc(w.roundToInt(), h.roundToInt())) }, Modifier.fillMaxWidth()) { Text(tr("สร้าง", "Create")) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val title = @Composable { Text(tr("เริ่มโปรเจกต์รูปภาพ", "Start the image project"), style = MaterialTheme.typography.headlineSmall) }
        if (compact) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // a phone: the two ways to start, one above the other
            title()
            fromPicture(Modifier.fillMaxWidth())
            blank(Modifier.fillMaxWidth(), true)
        } else Column(Modifier.width(760.dp)) {
            title()
            Spacer(Modifier.height(20.dp))
            Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                fromPicture(Modifier.weight(1f).fillMaxHeight())
                blank(Modifier.weight(1.4f), false)
            }
        }
    }
}

@Composable
private fun Editor(meta: ProjectMeta, initial: ImageDoc, onBack: () -> Unit, onTitle: () -> Unit) {
    val sheetWord = tr("เลเยอร์", "Layer")
    val history = remember(meta.id) { History(initial.tidy("$sheetWord 1")) }
    val doc = history.current
    val settings = LocalSettings.current
    var selected by remember { mutableStateOf(emptySet<String>()) }
    // the layer new things go into; picking something makes its layer the one
    var active by remember { mutableStateOf(history.current.sheets.last().id) }
    val activeSheet = doc.sheets.firstOrNull { it.id == active } ?: doc.sheets.last()
    val picked = doc.layers.filter { it.id in selected }
    // on a phone: which panel shows under the canvas; picking a layer brings up its settings
    var panel by remember { mutableStateOf(PANEL_LAYERS) }
    LaunchedEffect(selected) {
        if (selected.isNotEmpty()) panel = PANEL_PROPS
        history.current.layers.lastOrNull { it.id in selected }?.let { active = it.sheet }
    }
    // on a computer: what the left column shows, and which side columns are open
    var left by remember { mutableStateOf(LEFT_LAYERS) }
    var showLeft by remember { mutableStateOf(true) }
    var showRight by remember { mutableStateOf(true) }
    // taps add to the selection instead of replacing it (a phone has no Ctrl)
    var multi by remember { mutableStateOf(false) }
    // Space held: a drag moves the view
    var spaceHeld by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(doc.width, doc.height) { zoom = 1f; pan = Offset.Zero }
    // the tool on the left rail, with the pen's colour and width and the shape a drag draws
    var pen by remember { mutableStateOf(Pen(width = max(2f, min(initial.width, initial.height) / 135f))) }
    // the words of text layers, drawn for the canvas
    val art = remember { OverlayArt() }
    val textName = tr("ข้อความ", "Text")
    val inkName = tr("เส้นปากกา", "Pen line")
    val lineName = tr("เส้น", "Line")
    val shapeNames = shapeChoices.map { (s, c) -> shapeName(s, c) }
    var cropping by remember { mutableStateOf<String?>(null) }
    var importError by remember { mutableStateOf("") }
    var exportOpen by remember { mutableStateOf(false) }
    val export = remember { app.tadtor.ExportJob() }
    var format by remember { mutableStateOf(0) }
    val saveTitle = tr("บันทึกรูป", "Save picture")
    val images = remember { mutableStateMapOf<String, ImageBitmap>() }
    val scope = rememberCoroutineScope()
    var saveJob by remember { mutableStateOf<Job?>(null) }
    val focus = remember { FocusRequester() }
    val addTitle = tr("เพิ่มรูป", "Add pictures")
    val notPicture = tr("เปิดไฟล์นี้เป็นรูปไม่ได้: ", "Could not open as a picture: ")
    var cutJob by remember { mutableStateOf<Job?>(null) }
    var cutText by remember { mutableStateOf("") }
    var cutProgress by remember { mutableStateOf(-1f) }
    val cutTexts = Triple(
        tr("ครั้งแรก: กำลังโหลดโมเดลลบพื้นหลัง (ประมาณ 170 MB)…", "First time: downloading the background model (about 170 MB)…"),
        tr("ลบพื้นหลังไม่สำเร็จ ลองใหม่อีกครั้ง", "Background removal failed. Try again."),
        tr("กำลังลบพื้นหลัง…", "Removing the background…"),
    )

    // Load every picture the doc uses (once each).
    val sources = doc.layers.filter { it.kind == KIND_PICTURE }.map { it.src }.toSet()
    LaunchedEffect(sources) {
        for (src in sources) {
            if (src !in images) withContext(Dispatchers.IO) { runCatching { readBytes(Store.assetPath(meta.id, src)).toImageBitmap() }.getOrNull() }?.let { images[src] = it }
        }
    }

    /** Saves the doc and a small thumbnail for the home screen. Rapid edits cancel the previous save. */
    fun save(d: ImageDoc) {
        saveJob?.cancel()
        saveJob = scope.launch(Dispatchers.Default) {
            Store.writeProjectFile(meta, DOC_FILE, json.encodeToString(d))
            val s = 480f / max(d.width, d.height)
            val words = OverlayArt()
            Store.saveThumbnail(meta.id, encodePng(renderDoc(d, images.toMap(), min(s, 1f)) { words.text(it) }))
        }
    }
    fun commit(d: ImageDoc) { history.commit(d.tidy("$sheetWord 1")); save(history.current) }
    fun undo() { history.undo(); save(history.current) }
    fun redo() { history.redo(); save(history.current) }
    fun change(id: String, f: (Layer) -> Layer) = commit(history.current.update(id, f))
    fun preview(id: String, f: (Layer) -> Layer) = history.preview(history.current.update(id, f))

    /** Replaces the layer's picture with a cut-out copy; the model is fetched the first time. */
    fun cutout(id: String) {
        val layer = history.current.layers.firstOrNull { it.id == id } ?: return
        val img = images[layer.src] ?: return
        cutJob = scope.launch {
            try {
                if (!cutoutModelReady()) {
                    cutText = cutTexts.first
                    cutProgress = 0f
                    if (!downloadFile(CUTOUT_MODEL_URL, cutoutModelPath()) { cutProgress = it }) { importError = cutTexts.second; return@launch }
                }
                cutText = cutTexts.third
                cutProgress = -1f
                val out = withContext(Dispatchers.Default) { removeBackground(img, cutoutModelPath()).also { releaseCutout() } }
                if (out == null) { importError = cutTexts.second; return@launch }
                val name = "${nowMillis().toString(36)}_${layer.name.take(40)}_cut.png"
                withContext(Dispatchers.IO) { Store.writeBytes(kotlinx.io.files.Path(Store.assetPath(meta.id, name)), encodePng(out)) }
                images[name] = out
                change(id) { it.copy(src = name) }
            } finally {
                cutJob = null
            }
        }
    }

    fun addPictures() {
        scope.launch {
            val paths = pickFiles(addTitle, pictureExts, multiple = true)
            if (paths.isEmpty()) return@launch
            var d = history.current
            val failed = mutableListOf<String>()
            var last = ""
            for (p in paths) {
                val got = withContext(Dispatchers.IO) { runCatching { importPicture(meta.id, p) }.getOrNull() }
                if (got == null) { failed += p.substringAfterLast('\\').substringAfterLast('/'); continue }
                images[got.first] = got.second
                val added = newLayer(got.first, got.second, d, .6f)
                d = d.copy(layers = d.layers + added.copy(sheet = activeSheet.id))
                last = added.id
            }
            importError = if (failed.isEmpty()) "" else notPicture + failed.joinToString(", ")
            if (d !== history.current) { commit(d); selected = setOf(last) }
        }
    }

    /** A new [shape] layer in the middle of the canvas, about a third of its size. */
    fun addShape(shape: Int, corner: Float, name: String) {
        val d = history.current
        val (w, h) = shapeBox(shape, min(d.width, d.height) * .3f)
        val l = Layer(
            nowMillis().toString(36) + d.layers.size, name, "", d.width / 2f, d.height / 2f, w, h,
            kind = KIND_SHAPE, shape = shape, corner = corner, lockRatio = false,
        )
        commit(d.copy(layers = d.layers + l.copy(sheet = activeSheet.id)))
        selected = setOf(l.id)
    }

    /** What a drag with the rail's [tool] made, [pts] in canvas pixels: a pen line, a straight line, a shape or a text. */
    fun make(tool: Int, pts: List<Offset>) {
        val d = history.current
        val id = nowMillis().toString(36) + d.layers.size
        val a = pts.first()
        val b = pts.last()
        val l = if (tool == TOOL_PEN) {
            inkLayer(id, inkName, pts, pen.color, pen.width)
        } else if (tool == TOOL_LINE) {
            // a click alone gives a line a third of the canvas long
            val end = if ((b - a).getDistance() < 4f) a + Offset(min(d.width, d.height) * .3f, 0f) else b
            lineLayer(id, lineName, a, end, pen.color, pen.width)
        } else if (tool == TOOL_SHAPE) {
            val i = shapeChoices.indexOf(pen.shape to pen.corner).coerceAtLeast(0)
            // a click alone gives the shape its usual size there
            val (w, h) = if (abs(b.x - a.x) < 4f && abs(b.y - a.y) < 4f) shapeBox(pen.shape, min(d.width, d.height) * .3f) else abs(b.x - a.x) to abs(b.y - a.y)
            val c = if (abs(b.x - a.x) < 4f && abs(b.y - a.y) < 4f) a else (a + b) / 2f
            Layer(id, shapeNames[i], "", c.x, c.y, w, h, kind = KIND_SHAPE, shape = pen.shape, corner = pen.corner, lockRatio = false)
        } else {
            // dark words on a light or clear canvas, light ones on a dark one
            val bg = d.background
            val light = bg == 0L || ((bg shr 16 and 0xFF) * 299 + (bg shr 8 and 0xFF) * 587 + (bg and 0xFF) * 114) / 1000 > 140
            val spec = TextSpec(textName, size = max(16f, min(d.width, d.height) * .08f), color = if (light) 0xFF111111 else 0xFFFFFFFF)
            val img = art.text(spec)
            Layer(
                id, textName, "", a.x, a.y, img?.width?.toFloat() ?: spec.size * 4f, img?.height?.toFloat() ?: spec.size * 1.4f,
                kind = KIND_TEXT, text = spec,
            )
        }
        commit(d.copy(layers = d.layers + l.copy(sheet = activeSheet.id)))
        // the pen keeps drawing; anything else is picked, ready to set up
        if (tool != TOOL_PEN) {
            selected = setOf(l.id)
            pen = pen.copy(tool = TOOL_SELECT)
        }
    }

    /** Text layer [l] with words and look [s], its box grown or shrunk as much as the drawn words. */
    fun restyled(l: Layer, s: TextSpec): Layer {
        val old = l.text?.let { art.text(it) }
        val new = art.text(s)
        val name = s.text.lines().first().take(30).ifBlank { textName }
        if (old == null || new == null) return l.copy(text = s, name = name)
        return l.copy(text = s, name = name, w = l.w * new.width / old.width, h = l.h * new.height / old.height)
    }

    val fontTitle = tr("เลือกไฟล์ฟอนต์", "Choose a font file")
    val noFont = tr("เปิดไฟล์นี้เป็นฟอนต์ไม่ได้", "Could not open that font")
    fun addFont(apply: (String) -> Unit) {
        scope.launch {
            val path = pickFiles(fontTitle, fontPickExts, multiple = false).firstOrNull() ?: return@launch
            val name = withContext(Dispatchers.IO) { runCatching { Fonts.add(path) }.getOrNull() }
            if (name == null) importError = noFont else apply(name)
        }
    }

    /** A new empty layer above the one in use, made the one in use. */
    fun addSheet() {
        val d = history.current
        val id = "s" + nowMillis().toString(36)
        var n = d.sheets.size + 1
        while (d.sheets.any { it.name == "$sheetWord $n" }) n++
        val at = d.sheets.indexOfFirst { it.id == activeSheet.id } + 1
        commit(d.copy(sheets = d.sheets.take(at) + Sheet(id, "$sheetWord $n") + d.sheets.drop(at)))
        active = id
        selected = emptySet()
    }
    fun changeSheet(id: String, f: (Sheet) -> Sheet) = commit(history.current.copy(sheets = history.current.sheets.map { if (it.id == id) f(it) else it }))
    /** Layer [id] moved [by] places up (+) or down (-) the stack. */
    fun moveSheet(id: String, by: Int) {
        val list = history.current.sheets.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val to = (i + by).coerceIn(0, list.size - 1)
        if (i < 0 || to == i) return
        list.add(to, list.removeAt(i))
        commit(history.current.copy(sheets = list))
    }
    /** Layer [id] and everything in it gone; the last layer stays, emptied. */
    fun deleteSheet(id: String) {
        val d = history.current
        val left = d.layers.filter { it.sheet != id }
        selected = selected.filter { s -> left.any { it.id == s } }.toSet()
        if (d.sheets.size == 1) { commit(d.copy(layers = left)); return }
        commit(d.copy(sheets = d.sheets.filter { it.id != id }, layers = left))
    }
    /** The picked things put on top of layer [sheet]. */
    fun moveToSheet(sheet: String) {
        val d = history.current
        val moving = d.layers.filter { it.id in selected }.map { it.copy(sheet = sheet) }
        commit(d.copy(layers = d.layers.filter { it.id !in selected } + moving))
        active = sheet
    }

    fun deleteSelected() {
        if (selected.isEmpty()) return
        commit(history.current.copy(layers = history.current.layers.filter { it.id !in selected }))
        selected = emptySet()
    }

    /** Copies of the selection just above it, a little down and right; copied groups become new groups. */
    fun duplicateSelected() {
        val d = history.current
        val from = d.layers.filter { it.id in selected }
        if (from.isEmpty()) return
        val stamp = nowMillis().toString(36)
        // a group copied whole stays a group (a new one); a piece copied out of a group is on its own
        val gids = from.map { it.gid }.filter { g -> g.isNotEmpty() && d.layers.all { it.gid != g || it.id in selected } }.distinct().associateWith { "$stamp-$it" }
        val copies = from.mapIndexed { i, l -> l.copy(id = "$stamp-c$i", x = l.x + 24f, y = l.y + 24f, gid = gids[l.gid] ?: "") }
        val top = d.layers.indexOfLast { it.id in selected }
        commit(d.copy(layers = d.layers.take(top + 1) + copies + d.layers.drop(top + 1)))
        selected = copies.map { it.id }.toSet()
    }

    fun groupSelected() { if (selected.size > 1) commit(history.current.group(selected, nowMillis().toString(36))) }
    fun ungroupSelected() { if (history.current.layers.any { it.id in selected && it.gid.isNotEmpty() }) commit(history.current.ungroup(selected)) }
    fun zoomBy(f: Float) {
        val z = (zoom * f).coerceIn(ZOOM_MIN, ZOOM_MAX)
        pan = pan * (z / zoom)
        zoom = z
    }

    LaunchedEffect(Unit) { focus.requestFocus() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val small = compact
        Column(
            Modifier.fillMaxSize().background(Palette.ground)
                .focusRequester(focus).focusable()
                .onKeyEvent { e ->
                    val down = e.type == KeyEventType.KeyDown
                    val a = settings.actionOf(e)
                    if (e.key == Key.Spacebar) { spaceHeld = down; true }
                    else if (down && e.key == Key.Escape && pen.tool != TOOL_SELECT) { pen = pen.copy(tool = TOOL_SELECT); true }
                    else if (a == SC_UNDO) { undo(); true }
                    else if (a == SC_REDO || a == SC_REDO2) { redo(); true }
                    else if (a == SC_DELETE && selected.isNotEmpty()) { deleteSelected(); true }
                    else if (down && e.isCtrlPressed && e.key == Key.G) { if (e.isShiftPressed) ungroupSelected() else groupSelected(); true }
                    else if (down && e.isCtrlPressed && (e.key == Key.Equals || e.key == Key.Plus || e.key == Key.NumPadAdd)) { zoomBy(1.25f); true }
                    else if (down && e.isCtrlPressed && (e.key == Key.Minus || e.key == Key.NumPadSubtract)) { zoomBy(1 / 1.25f); true }
                    else if (down && e.isCtrlPressed && (e.key == Key.Zero || e.key == Key.NumPad0)) { zoom = 1f; pan = Offset.Zero; true }
                    else false
                },
        ) {
            /** Hides or shows the side bars (a phone: the panels under the canvas). */
            @Composable
            fun hideAll() {
                val open = showLeft || showRight
                ToolButton(
                    if (open) Icons.Outlined.Fullscreen else Icons.Outlined.FullscreenExit,
                    if (open) tr("ซ่อนแถบทั้งหมด", "Hide every bar") else tr("แสดงแถบทั้งหมด", "Show every bar"),
                    { showLeft = !open; showRight = !open },
                )
            }
            BackBar(meta.name, onBack, dot = typeColor(meta.type), onTitle = onTitle) {
                // a phone keeps the title room: its view buttons sit by the zoom on the canvas
                if (!small) {
                    ToolButton(
                        Icons.Outlined.Layers, if (showLeft) tr("ซ่อนแถบเลเยอร์", "Hide the layers bar") else tr("แสดงแถบเลเยอร์", "Show the layers bar"),
                        { showLeft = !showLeft }, selected = showLeft,
                    )
                    ToolButton(
                        Icons.Outlined.Tune, if (showRight) tr("ซ่อนแถบปรับแต่ง", "Hide the settings bar") else tr("แสดงแถบปรับแต่ง", "Show the settings bar"),
                        { showRight = !showRight }, selected = showRight,
                    )
                    hideAll()
                    Gap(12)
                }
                ToolButton(Icons.AutoMirrored.Outlined.Undo, tr("ย้อนกลับ (Ctrl+Z)", "Undo (Ctrl+Z)"), ::undo, enabled = history.canUndo)
                ToolButton(Icons.AutoMirrored.Outlined.Redo, tr("ทำซ้ำ (Ctrl+Y)", "Redo (Ctrl+Y)"), ::redo, enabled = history.canRedo)
                Gap(12)
                Button(onClick = { exportOpen = true }) { Text(tr("ส่งออก", "Export")) }
                Gap(8)
            }
            if (importError.isNotEmpty()) ErrorStrip(importError) { importError = "" }
            @Composable
            fun layers(modifier: Modifier) = LayersPanel(
                doc, images, selected, activeSheet.id,
                onSelect = { id -> selected = if (multi) (if (id in selected) selected - id else selected + id) else setOf(id); focus.requestFocus() },
                onAdd = ::addPictures,
                onToggle = { id -> change(id) { it.copy(visible = !it.visible) } },
                onActive = { active = it; selected = emptySet() },
                onNewSheet = ::addSheet,
                onSheet = ::changeSheet,
                onMoveSheet = ::moveSheet,
                onDeleteSheet = ::deleteSheet,
                modifier = modifier,
            )
            @Composable
            fun shapes(modifier: Modifier) = ShapesPanel(::addShape, modifier)
            @Composable
            fun canvas(modifier: Modifier) = Box(modifier) {
                CanvasArea(
                    doc, images, selected, zoom, pan, spaceHeld, multi,
                    modifier = Modifier.fillMaxSize().pointerHoverIcon(if (pen.tool == TOOL_SELECT) PointerIcon.Default else PointerIcon.Crosshair),
                    onSelect = { selected = it; focus.requestFocus() },
                    onView = { z, p -> zoom = z; pan = p },
                    onPreview = { history.preview(it) },
                    onCommit = { history.commitPreview(); save(history.current) },
                    pen = pen,
                    onMake = ::make,
                    text = { art.text(it) },
                    tools = {
                        if (small) {
                            ToolButton(Icons.Outlined.LibraryAddCheck, tr("เลือกหลายชิ้น", "Select several"), { multi = !multi }, selected = multi)
                            hideAll()
                        }
                    },
                )
                ToolRail(pen, { pen = it; focus.requestFocus() }, Modifier.align(Alignment.CenterStart).padding(8.dp))
                // the pen's look while drawing; a picked line's look, changed as it is set
                val inked = picked.singleOrNull()?.takeIf { it.kind == KIND_LINE || it.kind == KIND_INK }
                fun thick(l: Layer, v: Float) = l.copy(strokeWidth = v, h = if (l.kind == KIND_LINE) v else l.h)
                val stripAt = Modifier.align(Alignment.TopCenter).padding(8.dp)
                if (pen.tool == TOOL_PEN || pen.tool == TOOL_LINE) {
                    InkStrip(pen.color, pen.width, { pen = pen.copy(color = it) }, { pen = pen.copy(width = it) }, { pen = pen.copy(width = it) }, stripAt)
                } else if (inked != null) {
                    InkStrip(
                        inked.stroke, inked.strokeWidth,
                        { c -> change(inked.id) { it.copy(stroke = c) } },
                        { v -> preview(inked.id) { thick(it, v) } },
                        { v -> change(inked.id) { thick(it, v) } },
                        stripAt,
                    )
                }
            }
            @Composable
            fun properties(modifier: Modifier) = PropertiesPanel(
                doc, picked,
                onDoc = ::commit,
                onPreview = ::preview,
                onChange = ::change,
                onOrder = { id, to ->
                    // the order within its layer
                    val d = history.current
                    val l = d.layers.first { it.id == id }
                    val mates = d.layers.filter { it.sheet == l.sheet && it.id != id }.toMutableList()
                    mates.add(to.coerceIn(0, mates.size), l)
                    commit(d.copy(layers = d.layers.filter { it.sheet != l.sheet } + mates))
                },
                onMoveTo = ::moveToSheet,
                onDuplicate = ::duplicateSelected,
                onDelete = ::deleteSelected,
                onGroup = ::groupSelected,
                onUngroup = ::ungroupSelected,
                onCrop = { cropping = it },
                onCutout = ::cutout,
                art = art,
                restyle = ::restyled,
                onAddFont = ::addFont,
                modifier = modifier,
            )
            if (small) {
                // a phone: the canvas on top; under it the layers, the shapes or the settings, switched by three tabs
                Column(Modifier.fillMaxSize()) {
                    canvas(Modifier.weight(1f).fillMaxWidth())
                    if (showLeft || showRight) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
                        Row(Modifier.fillMaxWidth().background(Palette.panel).padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PanelTab(tr("เลเยอร์", "Layers"), panel == PANEL_LAYERS, Modifier.weight(1f)) { panel = PANEL_LAYERS }
                            PanelTab(tr("รูปทรง", "Shapes"), panel == PANEL_SHAPES, Modifier.weight(1f)) { panel = PANEL_SHAPES }
                            PanelTab(tr("ปรับแต่ง", "Adjust"), panel == PANEL_PROPS, Modifier.weight(1f)) { panel = PANEL_PROPS }
                        }
                        val rest = Modifier.weight(.9f).fillMaxWidth()
                        if (panel == PANEL_LAYERS) layers(rest) else if (panel == PANEL_SHAPES) shapes(rest) else properties(rest)
                    }
                }
            } else Row(Modifier.fillMaxSize()) {
                if (showLeft) {
                    Column(Modifier.width(240.dp).fillMaxHeight().background(Palette.panel)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PanelTab(tr("เลเยอร์", "Layers"), left == LEFT_LAYERS, Modifier.weight(1f)) { left = LEFT_LAYERS }
                            PanelTab(tr("รูปทรง", "Shapes"), left == LEFT_SHAPES, Modifier.weight(1f)) { left = LEFT_SHAPES }
                        }
                        if (left == LEFT_LAYERS) layers(Modifier.weight(1f).fillMaxWidth()) else shapes(Modifier.weight(1f).fillMaxWidth())
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                }
                canvas(Modifier.weight(1f))
                if (showRight) {
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                    properties(Modifier.width(280.dp))
                }
            }
        }
    }

    if (cutJob != null) BusyDialog(cutText, cutProgress) { cutJob?.cancel() }
    if (exportOpen) {
        ExportDialog(tr("ส่งออกรูป", "Export picture"), export, onStart = {
            export.error = ""
            export.job = scope.launch {
                val d = history.current
                val ext = if (format == 0) "png" else "jpg"
                val out = pickSaveFile(saveTitle, meta.name, ext) ?: return@launch
                export.progress = 0f
                try {
                    withContext(Dispatchers.Default) {
                        val words = OverlayArt()
                        val bmp = renderDoc(d, images.toMap(), 1f) { words.text(it) }
                        Store.writeBytes(kotlinx.io.files.Path(out), if (format == 0) encodePng(bmp) else encodeJpeg(bmp, 92))
                    }
                    export.done = out
                } catch (e: Exception) {
                    export.error = e.message ?: e.toString()
                } finally {
                    export.progress = -1f
                }
            }
        }, onClose = { exportOpen = false; export.done = ""; export.error = "" }) {
            ChoiceRow(tr("รูปแบบไฟล์", "Format"), listOf(tr("PNG (พื้นใสได้)", "PNG (keeps transparency)"), "JPG"), format) { format = it }
            Text("${doc.width} × ${doc.height} px", color = Palette.textFaint)
        }
    }

    val cropLayer = doc.layers.firstOrNull { it.id == cropping }
    val cropImage = cropLayer?.let { images[it.src] }
    if (cropLayer != null && cropImage != null) {
        CropDialog(cropLayer, cropImage, onDismiss = { cropping = null }) { l, t, r, b ->
            change(cropLayer.id) { old ->
                // keep the picture's on-canvas scale: the drawn size follows the kept part
                val pxW = old.w / (old.cropR - old.cropL)
                val pxH = old.h / (old.cropB - old.cropT)
                old.copy(cropL = l, cropT = t, cropR = r, cropB = b, w = pxW * (r - l), h = pxH * (b - t))
            }
            cropping = null
        }
    }
}

/** The shapes the shapes panel offers, in its order, each with the corner rounding it starts with. */
// no line: the tool bar draws a real one
private val shapeChoices = listOf(
    SHAPE_RECT to 0f, SHAPE_RECT to .2f, SHAPE_CIRCLE to 0f, SHAPE_TRIANGLE to 0f, SHAPE_STAR to 0f, SHAPE_HEXAGON to 0f,
    SHAPE_ARROW to 0f, SHAPE_HEART to 0f, SHAPE_BUBBLE to 0f, SHAPE_BANNER to 0f, SHAPE_RING to 0f,
)

@Composable
private fun shapeName(shape: Int, corner: Float): String =
    if (shape == SHAPE_RECT && corner > 0f) tr("มุมมน", "Rounded")
    else if (shape == SHAPE_RECT) tr("สี่เหลี่ยม", "Rectangle")
    else if (shape == SHAPE_CIRCLE) tr("วงกลม", "Circle")
    else if (shape == SHAPE_TRIANGLE) tr("สามเหลี่ยม", "Triangle")
    else if (shape == SHAPE_STAR) tr("ดาว", "Star")
    else if (shape == SHAPE_HEXAGON) tr("หกเหลี่ยม", "Hexagon")
    else if (shape == SHAPE_ARROW) tr("ลูกศร", "Arrow")
    else if (shape == SHAPE_HEART) tr("หัวใจ", "Heart")
    else if (shape == SHAPE_BUBBLE) tr("คำพูด", "Speech")
    else if (shape == SHAPE_BANNER) tr("ป้าย", "Banner")
    else tr("วงแหวน", "Ring")

/** The size a new [shape] starts at, [b] being its usual side. */
private fun shapeBox(shape: Int, b: Float): Pair<Float, Float> =
    if (shape == SHAPE_ARROW) b * 1.3f to b * .6f
    else if (shape == SHAPE_BANNER) b * 1.5f to b * .5f
    else if (shape == SHAPE_BUBBLE) b * 1.2f to b
    else b to b

/** [shape] drawn as large as fits in the box, keeping its [ratio] (width over height). */
@Composable
private fun ShapeThumb(shape: Int, corner: Float, fill: Long, stroke: Long, strokeWidth: Float, ratio: Float, modifier: Modifier) {
    Canvas(modifier) {
        val w = min(size.width, size.height * ratio)
        val h = w / ratio
        withTransform({ translate((size.width - w) / 2f, (size.height - h) / 2f) }) {
            drawShape(shape, Size(w, h), corner, fill, stroke, strokeWidth)
        }
    }
}

/** The shapes to put on the canvas; a tap adds one as a new layer. */
@Composable
internal fun ShapesPanel(onAdd: (shape: Int, corner: Float, name: String) -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxHeight().background(Palette.panel).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(tr("แตะรูปทรงเพื่อวางลงบนผืนผ้าใบ", "Tap a shape to put it on the canvas"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
        Spacer(Modifier.height(10.dp))
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((shape, corner) in shapeChoices) {
                val name = shapeName(shape, corner)
                val (w, h) = shapeBox(shape, 1f)
                Column(
                    Modifier.width(68.dp).clip(RoundedCornerShape(8.dp)).background(Palette.raised)
                        .clickable { onAdd(shape, corner, name) }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ShapeThumb(shape, corner, 0xFFD8DAE0, 0L, 0f, w / h, Modifier.size(34.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(name, style = MaterialTheme.typography.labelSmall, color = Palette.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * The layers, top one first, like Photoshop's: each holds any number of things, listed under it when it is open.
 * The eye hides a whole layer, the lock stops its things being clicked or moved on the canvas. New things go into
 * [active]. A bar left of a thing marks the members of a group.
 */
@Composable
internal fun LayersPanel(
    doc: ImageDoc,
    images: Map<String, ImageBitmap>,
    selected: Set<String>,
    active: String,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onToggle: (String) -> Unit,
    onActive: (String) -> Unit = {},
    onNewSheet: () -> Unit = {},
    onSheet: (String, (Sheet) -> Sheet) -> Unit = { _, _ -> },
    onMoveSheet: (String, Int) -> Unit = { _, _ -> },
    onDeleteSheet: (String) -> Unit = {},
    modifier: Modifier = Modifier.width(240.dp),
) {
    // closed layers, by id: every layer starts open
    var closed by remember { mutableStateOf(emptySet<String>()) }
    var renaming by remember { mutableStateOf<Sheet?>(null) }
    Column(modifier.fillMaxHeight().background(Palette.panel)) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("${doc.sheets.size} เลเยอร์", "${doc.sheets.size} layers"), style = MaterialTheme.typography.labelMedium, color = Palette.textFaint)
            Spacer(Modifier.weight(1f))
            ToolButton(Icons.Outlined.AddPhotoAlternate, tr("เพิ่มรูปลงเลเยอร์ที่เลือก", "Add a picture to the layer in use"), onAdd)
            ToolButton(Icons.Outlined.Add, tr("เลเยอร์ใหม่", "New layer"), onNewSheet)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
            for ((n, s) in doc.sheets.withIndex().reversed()) {
                val open = s.id !in closed
                val things = doc.layers.filter { it.sheet == s.id }.reversed()
                item(key = "sheet-" + s.id) {
                    var menu by remember { mutableStateOf(false) }
                    val on = s.id == active
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (on) Palette.accent.copy(alpha = .14f) else Palette.raised)
                            .border(1.dp, if (on) Palette.accent.copy(alpha = .6f) else Color.Transparent, RoundedCornerShape(8.dp))
                            .clickable { onActive(s.id) }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ToolButton(
                            if (open) Icons.Outlined.ExpandMore else Icons.Outlined.ChevronRight,
                            if (open) tr("ย่อ", "Collapse") else tr("ขยาย", "Expand"),
                            { closed = if (open) closed + s.id else closed - s.id },
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                s.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (s.visible) Palette.text else Palette.textFaint,
                            )
                            Text(tr("${things.size} ชิ้น", "${things.size} items"), style = MaterialTheme.typography.labelSmall, color = Palette.textFaint)
                        }
                        ToolButton(
                            if (s.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            if (s.visible) tr("ซ่อนเลเยอร์", "Hide layer") else tr("แสดงเลเยอร์", "Show layer"),
                            { onSheet(s.id) { it.copy(visible = !it.visible) } },
                        )
                        ToolButton(
                            if (s.locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                            if (s.locked) tr("ปลดล็อก", "Unlock") else tr("ล็อก (คลิกบนผืนผ้าใบไม่โดน)", "Lock (the canvas ignores it)"),
                            { onSheet(s.id) { it.copy(locked = !it.locked) } },
                            selected = s.locked,
                        )
                        Box {
                            ToolButton(Icons.Outlined.MoreVert, tr("เพิ่มเติม", "More"), { menu = true })
                            DropdownMenu(menu, { menu = false }, containerColor = Palette.panel) {
                                DropdownMenuItem({ Text(tr("เปลี่ยนชื่อ", "Rename")) }, { menu = false; renaming = s })
                                DropdownMenuItem({ Text(tr("ย้ายขึ้น", "Move up")) }, { menu = false; onMoveSheet(s.id, 1) }, enabled = n < doc.sheets.size - 1)
                                DropdownMenuItem({ Text(tr("ย้ายลง", "Move down")) }, { menu = false; onMoveSheet(s.id, -1) }, enabled = n > 0)
                                DropdownMenuItem(
                                    { Text(if (doc.sheets.size > 1) tr("ลบเลเยอร์และของข้างใน", "Delete layer and its items") else tr("ล้างของในเลเยอร์", "Empty the layer"), color = Palette.danger) },
                                    { menu = false; onDeleteSheet(s.id) },
                                    enabled = doc.sheets.size > 1 || things.isNotEmpty(),
                                )
                            }
                        }
                    }
                }
                if (open && things.isEmpty()) item(key = "empty-" + s.id) {
                    Text(
                        tr("ว่าง · ของที่วาดหรือเพิ่มจะลงเลเยอร์ที่เลือกอยู่", "Empty · new things go into the layer in use"),
                        style = MaterialTheme.typography.labelSmall, color = Palette.textFaint, modifier = Modifier.padding(start = 40.dp, top = 6.dp, bottom = 6.dp),
                    )
                }
                if (open) items(things, key = { it.id }) { l ->
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (l.id in selected) Palette.hover else Color.Transparent)
                            .clickable { onSelect(l.id) }.padding(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(3.dp).height(28.dp).clip(RoundedCornerShape(2.dp)).background(if (l.gid.isNotEmpty()) Palette.image else Color.Transparent))
                        Gap(5)
                        Box(Modifier.size(32.dp).clip(RoundedCornerShape(5.dp)).background(Palette.ground), contentAlignment = Alignment.Center) {
                            LayerThumb(l, images)
                        }
                        Gap(8)
                        Text(
                            l.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (l.visible && s.visible) Palette.text else Palette.textFaint, modifier = Modifier.weight(1f),
                        )
                        ToolButton(
                            if (l.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            if (l.visible) tr("ซ่อน", "Hide") else tr("แสดง", "Show"),
                            { onToggle(l.id) },
                        )
                    }
                }
            }
        }
    }
    renaming?.let { s ->
        var name by remember(s.id) { mutableStateOf(s.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            containerColor = Palette.panel,
            title = { Text(tr("เปลี่ยนชื่อเลเยอร์", "Rename layer")) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { renaming = null; if (name.isNotBlank()) onSheet(s.id) { it.copy(name = name.trim()) } }) { Text(tr("ตกลง", "OK")) } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text(tr("ยกเลิก", "Cancel")) } },
        )
    }
}

/** A button naming the layer [current] (none: the picked things are in several) and a menu to move them to another. */
@Composable
private fun SheetPicker(doc: ImageDoc, current: String, onMoveTo: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Layers, null, Modifier.size(16.dp))
            Gap(8)
            Text(doc.sheets.firstOrNull { it.id == current }?.name ?: tr("หลายเลเยอร์", "Several layers"), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp))
        }
        DropdownMenu(open, { open = false }, containerColor = Palette.panel) {
            Text(tr("ย้ายไปเลเยอร์", "Move to layer"), style = MaterialTheme.typography.labelSmall, color = Palette.textFaint, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            for (s in doc.sheets.reversed()) DropdownMenuItem(
                { Text(s.name, color = if (s.id == current) Palette.accent else Palette.text) },
                { open = false; if (s.id != current) onMoveTo(s.id) },
            )
        }
    }
}

private fun rot(v: Offset, deg: Float): Offset {
    val r = deg * PI.toFloat() / 180f
    return Offset(v.x * cos(r) - v.y * sin(r), v.x * sin(r) + v.y * cos(r))
}

/** A box on the canvas: centre [c], size [w]x[h], turned [rot] degrees. */
private data class Frame(val c: Offset, val w: Float, val h: Float, val rot: Float)

private fun frameOf(l: Layer) = Frame(Offset(l.x, l.y), l.w, l.h, l.rotation)

/** Corners of [f] in canvas pixels, clockwise from top-left, plus their local signs. */
private fun corners(f: Frame): List<Pair<Offset, Offset>> = listOf(Offset(-1f, -1f), Offset(1f, -1f), Offset(1f, 1f), Offset(-1f, 1f)).map { s ->
    f.c + rot(Offset(s.x * f.w / 2f, s.y * f.h / 2f), f.rot) to s
}

/** Middles of the sides of [f] in canvas pixels, plus their local signs (one of them 0). */
private fun edges(f: Frame): List<Pair<Offset, Offset>> = listOf(Offset(0f, -1f), Offset(1f, 0f), Offset(0f, 1f), Offset(-1f, 0f)).map { s ->
    f.c + rot(Offset(s.x * f.w / 2f, s.y * f.h / 2f), f.rot) to s
}

/** The upright box round [ls]. */
private fun bounds(ls: List<Layer>): Rect {
    val pts = ls.flatMap { l -> corners(frameOf(l)).map { it.first } }
    return Rect(pts.minOf { it.x }, pts.minOf { it.y }, pts.maxOf { it.x }, pts.maxOf { it.y })
}

/** The frame drawn round [ls]: one layer's own turned box, or the upright box round several. */
private fun frameOf(ls: List<Layer>): Frame {
    if (ls.size == 1) return frameOf(ls[0])
    val r = bounds(ls)
    return Frame(r.center, r.width, r.height, 0f)
}

private fun hit(l: Layer, p: Offset, slack: Float = 0f): Boolean {
    val q = rot(p - Offset(l.x, l.y), -l.rotation)
    // a thin line is easy to miss: it counts [slack] either side
    if (l.kind == KIND_LINE) return abs(q.x) <= l.w / 2f + slack && abs(q.y) <= max(l.strokeWidth / 2f, slack)
    return abs(q.x) <= l.w / 2f && abs(q.y) <= l.h / 2f
}

/**
 * The canvas, zoomed [zoom] times (1 fits it) and moved [pan] off the middle; [onView] asks for another view.
 * The wheel scrolls (Shift: sideways), Ctrl+wheel zooms about the pointer, two fingers zoom, and a drag moves the
 * view while [panning] (Space held), with the middle button, or with a finger on empty canvas.
 * A click picks a layer and the rest of its group; Ctrl, Shift or [multi] add to the selection instead, and a mouse
 * drag on empty canvas draws a box that picks what it touches. The selection moves, sizes and turns as one.
 * Clicking a member of the picked group again picks that member alone. [tools] are more buttons beside the zoom.
 * With a [pen] tool other than [TOOL_SELECT] a drag draws instead (a pen line, a straight line, a shape, or a click
 * places a text) and [onMake] gets its points in canvas pixels. [text] draws the words of text layers.
 */
@Composable
internal fun CanvasArea(
    doc: ImageDoc,
    images: Map<String, ImageBitmap>,
    selected: Set<String>,
    zoom: Float,
    pan: Offset,
    panning: Boolean,
    multi: Boolean,
    modifier: Modifier,
    onSelect: (Set<String>) -> Unit,
    onView: (zoom: Float, pan: Offset) -> Unit,
    onPreview: (ImageDoc) -> Unit,
    onCommit: () -> Unit,
    pen: Pen = Pen(),
    onMake: (tool: Int, pts: List<Offset>) -> Unit = { _, _ -> },
    text: (TextSpec) -> ImageBitmap? = { null },
    tools: @Composable () -> Unit = {},
) {
    val docNow by rememberUpdatedState(doc)
    val selNow by rememberUpdatedState(selected)
    val zoomNow by rememberUpdatedState(zoom)
    val panNow by rememberUpdatedState(pan)
    val panningNow by rememberUpdatedState(panning)
    val multiNow by rememberUpdatedState(multi)
    val penNow by rememberUpdatedState(pen)
    // what is being drawn with a tool, in canvas pixels
    var draft by remember { mutableStateOf(emptyList<Offset>()) }
    var guideX by remember { mutableStateOf(false) }
    var guideY by remember { mutableStateOf(false) }
    // the box being dragged out, in canvas pixels
    var marquee by remember { mutableStateOf<Rect?>(null) }
    BoxWithConstraints(modifier.fillMaxHeight().background(Color(0xFF0C0D10)).clipToBounds()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val cw = doc.width
        val ch = doc.height
        val (scale, origin) = previewPlace(w, h, cw, ch, zoom, pan)
        /** [p] kept to where the canvas can go at zoom [z]. */
        fun kept(z: Float, p: Offset): Offset {
            val (s, o) = previewPlace(w, h, cw, ch, z, p)
            return o - Offset((w - cw * s) / 2f, (h - ch * s) / 2f)
        }
        fun zoomBy(f: Float) {
            val z = (zoom * f).coerceIn(ZOOM_MIN, ZOOM_MAX)
            onView(z, kept(z, pan * (z / zoom)))
        }
        val handle = 6.dp
        Canvas(
            Modifier.fillMaxSize().pointerInput(w, h, cw, ch) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.type != PointerEventType.Scroll) continue
                        val c = ev.changes.first()
                        val d = c.scrollDelta
                        if (d == Offset.Zero) continue
                        if (ev.keyboardModifiers.ctrlHeld) {
                            val (nz, np) = zoomAbout(w, h, cw, ch, zoomNow, panNow, 1.15f.pow(-d.y), c.position)
                            onView(nz, np)
                        } else {
                            val move = if (ev.keyboardModifiers.shiftHeld) Offset(if (d.x != 0f) d.x else d.y, 0f) else d
                            onView(zoomNow, kept(zoomNow, panNow - move * 48.dp.toPx()))
                        }
                        ev.changes.forEach { it.consume() }
                    }
                }
            }.pointerInput(w, h, cw, ch) {
                /** Two fingers zoom and move the view, or one moves it, until all are lifted. */
                suspend fun AwaitPointerEventScope.moveView() {
                    var z = zoomNow
                    var p = panNow
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        val (nz, np) = zoomAbout(w, h, cw, ch, z, p, ev.calculateZoom(), ev.calculateCentroid())
                        z = nz
                        p = kept(nz, np + ev.calculatePan())
                        onView(z, p)
                        ev.changes.forEach { it.consume() }
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val first = currentEvent
                    if (panningNow || first.buttons.isTertiaryPressed) { moveView(); return@awaitEachGesture }
                    if (penNow.tool != TOOL_SELECT) {
                        // drawing: a pen follows the pointer; a line, a shape or a text needs where it starts and ends
                        val (s0, o0) = previewPlace(w, h, cw, ch, zoomNow, panNow)
                        val tool = penNow.tool
                        val start = (down.position - o0) / s0
                        val pts = mutableListOf(start)
                        var moved = false
                        while (true) {
                            val ev = awaitPointerEvent()
                            // a second finger before anything is drawn: the two zoom the view instead
                            if (!moved && ev.changes.count { it.pressed } >= 2) { draft = emptyList(); moveView(); return@awaitEachGesture }
                            val chg = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!chg.pressed) break
                            chg.consume()
                            var p = (chg.position - o0) / s0
                            if (!moved && (p - start).getDistance() * s0 < 2f) continue
                            moved = true
                            if (tool == TOOL_PEN) {
                                if ((p - pts.last()).getDistance() * s0 >= 1.5f) pts += p
                            } else {
                                // Shift: a line keeps to steps of 45°, a shape stays as wide as tall
                                if (ev.keyboardModifiers.shiftHeld) {
                                    val v = p - start
                                    if (tool == TOOL_LINE) {
                                        val a = (atan2(v.y, v.x) / (PI.toFloat() / 4f)).roundToInt() * (PI.toFloat() / 4f)
                                        p = start + Offset(cos(a), sin(a)) * v.getDistance()
                                    } else {
                                        val side = max(abs(v.x), abs(v.y))
                                        p = start + Offset(if (v.x < 0) -side else side, if (v.y < 0) -side else side)
                                    }
                                }
                                if (pts.size == 1) pts += p else pts[1] = p
                            }
                            draft = pts.toList()
                        }
                        draft = emptyList()
                        onMake(tool, if (tool == TOOL_PEN && pts.size == 1) listOf(start, start + Offset(.5f, .5f)) else if (tool == TOOL_PEN || tool == TOOL_TEXT) pts else listOf(start, pts.last()))
                        return@awaitEachGesture
                    }
                    val (scale, origin) = previewPlace(w, h, cw, ch, zoomNow, panNow)
                    val touch = down.type == PointerType.Touch
                    val grab = (if (touch) 16 else 10).dp.toPx() / scale
                    val additive = multiNow || first.keyboardModifiers.ctrlHeld || first.keyboardModifiers.shiftHeld
                    val p0 = (down.position - origin) / scale
                    val d0 = docNow
                    val sel0 = selNow
                    val chosen = d0.layers.filter { it.id in sel0 && d0.editable(it) }
                    var mode = DRAG_NONE
                    var corner = Offset.Zero
                    var box = Frame(Offset.Zero, 0f, 0f, 0f)
                    var moving = chosen
                    val line = chosen.singleOrNull()?.takeIf { it.kind == KIND_LINE }
                    // the end of a line that stays put while the other is dragged
                    var fixedEnd = Offset.Zero
                    if (line != null && !additive) {
                        val (ea, eb) = lineEnds(line)
                        if ((p0 - ea).getDistance() <= grab) { mode = DRAG_END; fixedEnd = eb }
                        else if ((p0 - eb).getDistance() <= grab) { mode = DRAG_END; fixedEnd = ea }
                    } else if (chosen.isNotEmpty() && !additive) {
                        box = frameOf(chosen)
                        val top = box.c + rot(Offset(0f, -box.h / 2f - 28.dp.toPx() / scale), box.rot)
                        if ((p0 - top).getDistance() <= grab * 1.4f) mode = DRAG_ROTATE
                        else {
                            // a single shape also has a handle in the middle of each side
                            val sides = if (chosen.size == 1 && chosen[0].kind == KIND_SHAPE) edges(box) else emptyList()
                            (corners(box) + sides).firstOrNull { (c, _) -> (p0 - c).getDistance() <= grab }?.let { mode = DRAG_RESIZE; corner = it.second }
                        }
                    }
                    var hitLayer: Layer? = null
                    if (mode == DRAG_NONE) {
                        val hl = d0.layers.lastOrNull { d0.editable(it) && hit(it, p0, grab) }
                        hitLayer = hl
                        if (hl != null) {
                            val unit = d0.unitOf(hl)
                            if (additive) {
                                onSelect(if (sel0.containsAll(unit)) sel0 - unit else sel0 + unit)
                                return@awaitEachGesture
                            }
                            val now = if (hl.id in sel0) sel0 else unit
                            onSelect(now)
                            moving = d0.layers.filter { it.id in now && d0.editable(it) }
                            box = frameOf(moving)
                            mode = DRAG_MOVE
                        } else if (chosen.size > 1 && !additive && abs(p0.x - box.c.x) <= box.w / 2f && abs(p0.y - box.c.y) <= box.h / 2f) {
                            // between the pieces of a picked set: still drags the set
                            mode = DRAG_MOVE
                        } else if (touch) {
                            if (!additive) onSelect(emptySet())
                            moveView()
                            return@awaitEachGesture
                        } else {
                            if (!additive) onSelect(emptySet())
                            mode = DRAG_BOX
                        }
                    }
                    val ids = moving.map { it.id }.toSet()
                    val t = moving.firstOrNull()
                    val anchor = box.c + rot(Offset(-corner.x * box.w / 2f, -corner.y * box.h / 2f), box.rot)
                    val a0 = (p0 - box.c).let { atan2(it.y, it.x) }
                    var moved = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        // a second finger before anything moved: the two zoom the view instead
                        if (!moved && ev.changes.count { it.pressed } >= 2) { moveView(); break }
                        val chg = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!chg.pressed) break
                        chg.consume()
                        val p = (chg.position - origin) / scale
                        if (!moved && (p - p0).getDistance() * scale < 2f) continue
                        moved = true
                        if (mode == DRAG_BOX) {
                            val r = Rect(min(p0.x, p.x), min(p0.y, p.y), max(p0.x, p.x), max(p0.y, p.y))
                            marquee = r
                            val touched = d0.layers.filter { d0.editable(it) && bounds(listOf(it)).overlaps(r) }.flatMap { d0.unitOf(it) }.toSet()
                            onSelect(if (additive) sel0 + touched else touched)
                            continue
                        }
                        if (t == null) break
                        val next = if (mode == DRAG_MOVE) {
                            var dx = p.x - p0.x
                            var dy = p.y - p0.y
                            val snap = 6.dp.toPx() / scale
                            guideX = abs(box.c.x + dx - cw / 2f) < snap
                            guideY = abs(box.c.y + dy - ch / 2f) < snap
                            if (guideX) dx = cw / 2f - box.c.x
                            if (guideY) dy = ch / 2f - box.c.y
                            d0.updateAll(ids) { it.copy(x = it.x + dx, y = it.y + dy) }
                        } else if (mode == DRAG_END) {
                            // one end of a line follows the pointer, the other stays; Shift keeps to steps of 45°
                            var q = p
                            if (ev.keyboardModifiers.shiftHeld) {
                                val v = p - fixedEnd
                                val a = (atan2(v.y, v.x) / (PI.toFloat() / 4f)).roundToInt() * (PI.toFloat() / 4f)
                                q = fixedEnd + Offset(cos(a), sin(a)) * v.getDistance()
                            }
                            d0.update(t.id) { lineBetween(it, fixedEnd, q) }
                        } else if (mode == DRAG_ROTATE && moving.size == 1) {
                            val v = p - Offset(t.x, t.y)
                            var deg = atan2(v.y, v.x) * 180f / PI.toFloat() + 90f
                            deg = ((deg % 360f) + 360f) % 360f
                            val nearest = (deg / 90f).roundToInt() * 90f
                            if (abs(deg - nearest) < 4f) deg = nearest % 360f
                            d0.update(t.id) { it.copy(rotation = deg) }
                        } else if (mode == DRAG_ROTATE) {
                            val v = p - box.c
                            var deg = (atan2(v.y, v.x) - a0) * 180f / PI.toFloat()
                            val nearest = (deg / 90f).roundToInt() * 90f
                            if (abs(deg - nearest) < 4f) deg = nearest
                            d0.updateAll(ids) { l ->
                                val c = box.c + rot(Offset(l.x, l.y) - box.c, deg)
                                l.copy(x = c.x, y = c.y, rotation = (((l.rotation + deg) % 360f) + 360f) % 360f)
                            }
                        } else if (moving.size == 1) {
                            val d = rot(p - anchor, -t.rotation)
                            // a side handle moves one side only; a corner moves two
                            var nw = if (corner.x == 0f) t.w else max(4f, corner.x * d.x)
                            var nh = if (corner.y == 0f) t.h else max(4f, corner.y * d.y)
                            // Shift keeps the proportions of an unlocked thing
                            if (t.lockRatio || ev.keyboardModifiers.shiftHeld) {
                                val s = max(4f / min(t.w, t.h), (corner.x * d.x * t.w + corner.y * d.y * t.h) / (corner.x * corner.x * t.w * t.w + corner.y * corner.y * t.h * t.h))
                                nw = t.w * s
                                nh = t.h * s
                            }
                            val c = anchor + rot(Offset(corner.x * nw / 2f, corner.y * nh / 2f), t.rotation)
                            d0.update(t.id) { it.copy(x = c.x, y = c.y, w = nw, h = nh) }
                        } else {
                            // several: all grow from the far corner by one factor
                            val d = p - anchor
                            val s = max(.05f, (corner.x * d.x * box.w + corner.y * d.y * box.h) / (box.w * box.w + box.h * box.h))
                            d0.updateAll(ids) { l ->
                                val c = anchor + (Offset(l.x, l.y) - anchor) * s
                                l.copy(x = c.x, y = c.y, w = l.w * s, h = l.h * s, strokeWidth = l.strokeWidth * s)
                            }
                        }
                        onPreview(next)
                    }
                    guideX = false
                    guideY = false
                    marquee = null
                    val hl = hitLayer
                    if (moved && mode != DRAG_BOX) onCommit()
                    else if (!moved && hl != null && sel0.size > 1 && sel0 == d0.unitOf(hl)) onSelect(setOf(hl.id))
                }
            },
        ) {
            // drop shadow + checkerboard (transparent) or the background colour
            val docSize = Size(cw * scale, ch * scale)
            drawRect(Color.Black.copy(alpha = .35f), origin + Offset(0f, 6f), docSize)
            clipRect(origin.x, origin.y, origin.x + docSize.width, origin.y + docSize.height) {
                if (doc.background == 0L) {
                    val cell = 10.dp.toPx()
                    drawRect(Color(0xFFE9E9EC), origin, docSize)
                    // only the cells that show
                    val x0 = max(0, floor(-origin.x / cell).toInt())
                    val y0 = max(0, floor(-origin.y / cell).toInt())
                    val x1 = min(ceil(docSize.width / cell), ceil((size.width - origin.x) / cell)).toInt()
                    val y1 = min(ceil(docSize.height / cell), ceil((size.height - origin.y) / cell)).toInt()
                    for (y in y0 until y1) {
                        var x = x0 + (x0 + y) % 2
                        while (x < x1) {
                            drawRect(Color(0xFFC9CACF), Offset(origin.x + x * cell, origin.y + y * cell), Size(cell, cell))
                            x += 2
                        }
                    }
                }
                withTransform({ translate(origin.x, origin.y); scale(scale, scale, Offset.Zero) }) {
                    drawDoc(doc, images, text)
                    sketch(draft, pen)
                }
            }
            val guide = Palette.image
            if (guideX) drawLine(guide, Offset(origin.x + docSize.width / 2f, origin.y), Offset(origin.x + docSize.width / 2f, origin.y + docSize.height), 1.dp.toPx())
            if (guideY) drawLine(guide, Offset(origin.x, origin.y + docSize.height / 2f), Offset(origin.x + docSize.width, origin.y + docSize.height / 2f), 1.dp.toPx())
            fun outline(f: Frame, color: Color, width: Float) {
                val pts = corners(f).map { origin + it.first * scale }
                drawPath(Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }, color, style = Stroke(width))
            }
            val chosen = doc.layers.filter { it.id in selected && doc.shown(it) }
            val one = chosen.singleOrNull()
            if (one != null && one.kind == KIND_LINE) {
                // a line: a handle on each end, nothing else
                val (ea, eb) = lineEnds(one)
                for (e in listOf(ea, eb)) {
                    val p = origin + e * scale
                    drawCircle(Color.White, handle.toPx(), p)
                    drawCircle(Palette.accent, handle.toPx(), p, style = Stroke(2.dp.toPx()))
                }
            } else if (chosen.isNotEmpty()) {
                if (chosen.size > 1) for (l in chosen) outline(frameOf(l), Palette.accent.copy(alpha = .55f), 1.dp.toPx())
                val f = frameOf(chosen)
                outline(f, Palette.accent, 1.5.dp.toPx())
                val topMid = origin + (f.c + rot(Offset(0f, -f.h / 2f), f.rot)) * scale
                val knob = origin + f.c * scale + rot(Offset(0f, -f.h / 2f * scale - 28.dp.toPx()), f.rot)
                drawLine(Palette.accent, topMid, knob, 1.5.dp.toPx())
                drawCircle(Color.White, handle.toPx(), knob)
                drawCircle(Palette.accent, handle.toPx(), knob, style = Stroke(2.dp.toPx()))
                val sides = if (one != null && one.kind == KIND_SHAPE) edges(f) else emptyList()
                for ((c, _) in corners(f) + sides) {
                    val p = origin + c * scale
                    drawCircle(Color.White, handle.toPx(), p)
                    drawCircle(Palette.accent, handle.toPx(), p, style = Stroke(2.dp.toPx()))
                }
            }
            marquee?.let { r ->
                val tl = origin + r.topLeft * scale
                drawRect(Palette.accent.copy(alpha = .12f), tl, r.size * scale)
                drawRect(Palette.accent, tl, r.size * scale, style = Stroke(1.dp.toPx()))
            }
        }
        // the canvas size and the zoom: out, the share of real size (a click fits the canvas), in
        Row(
            Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(8.dp))
                .background(Palette.panel.copy(alpha = .92f)).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${doc.width} × ${doc.height}", style = MaterialTheme.typography.labelSmall, color = Palette.textFaint, modifier = Modifier.padding(horizontal = 6.dp))
            ToolButton(Icons.Outlined.ZoomOut, tr("ย่อ (Ctrl+-)", "Zoom out (Ctrl+-)"), { zoomBy(1 / 1.25f) }, zoom > ZOOM_MIN)
            Text(
                "${(scale * 100).roundToInt()}%",
                Modifier.clip(RoundedCornerShape(6.dp)).clickable { onView(1f, Offset.Zero) }.padding(horizontal = 6.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium, color = Palette.textDim,
            )
            ToolButton(Icons.Outlined.ZoomIn, tr("ขยาย (Ctrl+=)", "Zoom in (Ctrl+=)"), { zoomBy(1.25f) }, zoom < ZOOM_MAX)
            tools()
        }
    }
}


private val swatches = listOf(0L, 0xFFFFFFFF, 0xFF111111, 0xFFF4EBDD, 0xFFFFD45E, 0xFFFF7A8A, 0xFF7DB7FF, 0xFF6FD3A0)

/**
 * Settings for what is picked: the canvas when nothing is, one layer's own settings, or what can be done
 * to several at once (group them, take a group apart, copy, delete).
 */
@Composable
internal fun PropertiesPanel(
    doc: ImageDoc,
    picked: List<Layer>,
    onDoc: (ImageDoc) -> Unit,
    onPreview: (String, (Layer) -> Layer) -> Unit,
    onChange: (String, (Layer) -> Layer) -> Unit,
    onOrder: (String, Int) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onGroup: () -> Unit,
    onUngroup: () -> Unit,
    onCrop: (String) -> Unit,
    onCutout: (String) -> Unit,
    onMoveTo: (String) -> Unit = {},
    art: OverlayArt = OverlayArt(),
    restyle: (Layer, TextSpec) -> Layer = { l, s -> l.copy(text = s) },
    onAddFont: ((String) -> Unit) -> Unit = {},
    modifier: Modifier = Modifier.width(280.dp),
) {
    Column(modifier.fillMaxHeight().background(Palette.panel).verticalScroll(rememberScrollState())) {
        if (picked.isEmpty()) {
            Text(tr("ผืนผ้าใบ", "Canvas"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, top = 14.dp))
            PanelSection(tr("ขนาด", "Size")) {
                Row {
                    NumberField(tr("กว้าง", "W"), doc.width.toFloat(), {}, { onDoc(doc.copy(width = it.roundToInt())) }, Modifier.weight(1f), suffix = "px", min = 16f, max = 8000f)
                    Gap(8)
                    NumberField(tr("สูง", "H"), doc.height.toFloat(), {}, { onDoc(doc.copy(height = it.roundToInt())) }, Modifier.weight(1f), suffix = "px", min = 16f, max = 8000f)
                }
            }
            PanelDivider()
            PanelSection(tr("พื้นหลัง", "Background")) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in swatches) {
                        val on = doc.background == c
                        Box(
                            Modifier.size(26.dp).clip(CircleShape)
                                .background(if (c == 0L) Color(0xFFE9E9EC) else Color(c.toInt()))
                                .border(if (on) 2.dp else 1.dp, if (on) Palette.accent else Palette.line, CircleShape)
                                .clickable { onDoc(doc.copy(background = c)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (c == 0L) Box(Modifier.size(26.dp).rotate(45f).padding(vertical = 12.dp).background(Palette.danger))
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(tr("วงกลมขีดแดง = โปร่งใส (ส่งออก PNG ได้พื้นใส)", "Red slash = transparent (PNG export keeps it clear)"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
            }
            PanelDivider()
            Text(
                tr(
                    "คลิกเพื่อเลือก ลากเพื่อย้าย ลากมุมเพื่อย่อขยาย ลากจุดด้านบนเพื่อหมุน\nCtrl/Shift+คลิก หรือลากกรอบบนที่ว่าง เพื่อเลือกหลายชิ้น\nล้อเมาส์เลื่อนดู · Ctrl+ล้อเมาส์ซูม · Space ค้างแล้วลากเพื่อเลื่อน",
                    "Click to pick, drag to move, drag a corner to resize, drag the top knob to rotate.\nCtrl/Shift+click, or drag a box on empty canvas, to pick several.\nWheel scrolls · Ctrl+wheel zooms · hold Space and drag to move the view.",
                ),
                style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(16.dp),
            )
            return@Column
        }
        if (picked.size > 1) {
            val g = picked.first().gid
            val oneGroup = g.isNotEmpty() && picked.all { it.gid == g }
            Text(
                if (oneGroup) tr("กรุ๊ป · ${picked.size} ชิ้น", "Group · ${picked.size} items") else tr("เลือก ${picked.size} ชิ้น", "${picked.size} picked"),
                style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp),
            )
            PanelSection(tr("อยู่ในเลเยอร์", "In layer")) { SheetPicker(doc, picked.map { it.sheet }.distinct().singleOrNull() ?: "", onMoveTo) }
            PanelSection(tr("ทั้งชุด", "All of them")) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!oneGroup) ActionRow(Icons.Outlined.GroupWork, tr("จัดกลุ่ม (Ctrl+G)", "Group (Ctrl+G)")) { onGroup() }
                    if (picked.any { it.gid.isNotEmpty() }) ActionRow(Icons.Outlined.LayersClear, tr("เลิกกลุ่ม (Ctrl+Shift+G)", "Ungroup (Ctrl+Shift+G)")) { onUngroup() }
                    ActionRow(Icons.Outlined.ContentCopy, tr("ทำสำเนา", "Duplicate")) { onDuplicate() }
                    ActionRow(Icons.Outlined.Delete, tr("ลบทั้งหมด", "Delete them"), Palette.danger) { onDelete() }
                }
            }
            Text(
                tr(
                    "ลากเพื่อย้ายทั้งชุด ลากมุมกรอบเพื่อย่อขยาย ลากจุดด้านบนเพื่อหมุน\nคลิกชิ้นในกรุ๊ปอีกครั้งเพื่อแก้ทีละชิ้น",
                    "Drag to move them together, a corner to resize, the top knob to rotate.\nClick a piece of the group again to edit it alone.",
                ),
                style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(16.dp),
            )
            return@Column
        }
        val layer = picked[0]
        val id = layer.id
        val shape = layer.kind == KIND_SHAPE
        Text(layer.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp))
        val spec = layer.text
        if (layer.kind == KIND_TEXT && spec != null) {
            TextSection(
                spec, art,
                onPreview = { s -> onPreview(id) { restyle(it, s) } },
                onChange = { s -> onChange(id) { restyle(it, s) } },
                onAddFont = { onAddFont { name -> onChange(id) { l -> restyle(l, (l.text ?: spec).copy(font = name)) } } },
            )
            PanelSection(tr("เงา", "Shadow")) {
                // a first colour gives the shadow a distance that shows
                ColorRow(layer.shadow, { c ->
                    onChange(id) {
                        val far = it.shadowX == 0f && it.shadowY == 0f && (c ushr 24) != 0L
                        val d = max(2f, spec.size * .06f)
                        it.copy(shadow = c, shadowX = if (far) d else it.shadowX, shadowY = if (far) d else it.shadowY)
                    }
                }, tr("ไม่มี", "None"))
                if ((layer.shadow ushr 24) != 0L) {
                    Spacer(Modifier.height(8.dp))
                    Row {
                        NumberField(tr("ขวา", "X"), layer.shadowX, { v -> onPreview(id) { it.copy(shadowX = v) } }, { v -> onChange(id) { it.copy(shadowX = v) } }, Modifier.weight(1f), suffix = "px", min = -500f, max = 500f)
                        Gap(8)
                        NumberField(tr("ลง", "Y"), layer.shadowY, { v -> onPreview(id) { it.copy(shadowY = v) } }, { v -> onChange(id) { it.copy(shadowY = v) } }, Modifier.weight(1f), suffix = "px", min = -500f, max = 500f)
                    }
                }
            }
            PanelDivider()
        }
        if (layer.kind == KIND_INK || layer.kind == KIND_LINE) {
            // a line's box is as tall as it is thick
            fun thick(l: Layer, v: Float) = l.copy(strokeWidth = v, h = if (l.kind == KIND_LINE) v else l.h)
            PanelSection(tr("สีเส้น", "Colour")) { ColorRow(layer.stroke, { c -> onChange(id) { it.copy(stroke = c) } }) }
            PanelSection(tr("ความหนา", "Width")) {
                NumberField(tr("หนา", "Width"), layer.strokeWidth, { v -> onPreview(id) { thick(it, v) } }, { v -> onChange(id) { thick(it, v) } }, Modifier.fillMaxWidth(), suffix = "px", min = 1f, max = 200f)
            }
            PanelDivider()
        }
        PanelSection(tr("ตำแหน่ง", "Position")) {
            Row {
                NumberField("X", layer.x, { v -> onPreview(id) { it.copy(x = v) } }, { v -> onChange(id) { it.copy(x = v) } }, Modifier.weight(1f))
                Gap(8)
                NumberField("Y", layer.y, { v -> onPreview(id) { it.copy(y = v) } }, { v -> onChange(id) { it.copy(y = v) } }, Modifier.weight(1f))
            }
        }
        if (layer.kind == KIND_LINE) PanelSection(tr("ความยาว", "Length")) {
            NumberField(tr("ยาว", "Length"), layer.w, { v -> onPreview(id) { it.copy(w = v) } }, { v -> onChange(id) { it.copy(w = v) } }, Modifier.fillMaxWidth(), suffix = "px", min = 1f)
        } else PanelSection(tr("ขนาด", "Size")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val ratio = layer.h / layer.w
                fun withW(l: Layer, v: Float) = if (l.lockRatio) l.copy(w = v, h = v * ratio) else l.copy(w = v)
                fun withH(l: Layer, v: Float) = if (l.lockRatio) l.copy(h = v, w = v / ratio) else l.copy(h = v)
                NumberField(tr("กว้าง", "W"), layer.w, { v -> onPreview(id) { withW(it, v) } }, { v -> onChange(id) { withW(it, v) } }, Modifier.weight(1f), min = 1f)
                ToolButton(
                    if (layer.lockRatio) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                    if (layer.lockRatio) tr("ปลดล็อกสัดส่วน", "Unlock proportions") else tr("ล็อกสัดส่วน", "Lock proportions"),
                    { onChange(id) { it.copy(lockRatio = !it.lockRatio) } },
                    selected = layer.lockRatio,
                )
                NumberField(tr("สูง", "H"), layer.h, { v -> onPreview(id) { withH(it, v) } }, { v -> onChange(id) { withH(it, v) } }, Modifier.weight(1f), min = 1f)
            }
        }
        PanelSection(tr("หมุนและความโปร่งใส", "Rotation and opacity")) {
            Row {
                NumberField(tr("หมุน", "Rot"), layer.rotation, { v -> onPreview(id) { it.copy(rotation = v) } }, { v -> onChange(id) { it.copy(rotation = ((v % 360f) + 360f) % 360f) } }, Modifier.weight(1f), suffix = "°", decimals = 1, step = .5f)
                Gap(8)
                NumberField(tr("ทึบ", "Op"), layer.opacity * 100f, { v -> onPreview(id) { it.copy(opacity = v / 100f) } }, { v -> onChange(id) { it.copy(opacity = v / 100f) } }, Modifier.weight(1f), suffix = "%", min = 0f, max = 100f, step = .5f)
            }
            if (layer.kind != KIND_LINE) Spacer(Modifier.height(8.dp))
            if (layer.kind != KIND_LINE) Row(verticalAlignment = Alignment.CenterVertically) {
                ToolButton(Icons.Outlined.Flip, tr("พลิกแนวนอน", "Flip horizontally"), { onChange(id) { it.copy(flipH = !it.flipH) } }, selected = layer.flipH)
                Text(tr("พลิกซ้าย-ขวา", "Flip H"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
                Gap(12)
                Box(Modifier.rotate(90f)) { ToolButton(Icons.Outlined.Flip, tr("พลิกแนวตั้ง", "Flip vertically"), { onChange(id) { it.copy(flipV = !it.flipV) } }, selected = layer.flipV) }
                Text(tr("พลิกบน-ล่าง", "Flip V"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
            }
        }
        if (shape) {
            PanelDivider()
            PanelSection(tr("สีพื้น", "Fill")) {
                ColorRow(layer.fill, { c -> onChange(id) { it.copy(fill = c) } }, tr("ไม่มี", "None"))
            }
            PanelSection(tr("เส้นขอบ", "Outline")) {
                // picking a colour for a line that has no width yet gives it one that shows
                ColorRow(layer.stroke, { c ->
                    onChange(id) { it.copy(stroke = c, strokeWidth = if (it.strokeWidth <= 0f && (c ushr 24) != 0L) max(2f, min(it.w, it.h) * .03f) else it.strokeWidth) }
                }, tr("ไม่มี", "None"))
                Spacer(Modifier.height(8.dp))
                NumberField(
                    tr("หนา", "Width"), layer.strokeWidth, { v -> onPreview(id) { it.copy(strokeWidth = v) } }, { v -> onChange(id) { it.copy(strokeWidth = v) } },
                    Modifier.fillMaxWidth(), suffix = "px", min = 0f, max = 500f, decimals = 1, step = .5f,
                )
            }
            if (layer.shape == SHAPE_RECT) PanelSection(tr("มุมมน", "Rounded corners")) {
                NumberField(
                    tr("มน", "Round"), layer.corner * 200f, { v -> onPreview(id) { it.copy(corner = v / 200f) } }, { v -> onChange(id) { it.copy(corner = v / 200f) } },
                    Modifier.fillMaxWidth(), suffix = "%", min = 0f, max = 100f,
                )
            }
        }
        PanelDivider()
        PanelSection(tr("อยู่ในเลเยอร์", "In layer")) { SheetPicker(doc, layer.sheet, onMoveTo) }
        PanelDivider()
        PanelSection(tr("ลำดับชั้น", "Order")) {
            val mates = doc.layers.filter { it.sheet == layer.sheet }
            val i = mates.indexOfFirst { it.id == id }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { onOrder(id, i + 1) }, enabled = i < mates.size - 1, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Outlined.FlipToFront, null, Modifier.size(16.dp)); Gap(6); Text(tr("ขึ้นหน้า", "Forward"))
                }
                OutlinedButton(onClick = { onOrder(id, i - 1) }, enabled = i > 0, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Outlined.FlipToBack, null, Modifier.size(16.dp)); Gap(6); Text(tr("ไปหลัง", "Backward"))
                }
            }
            Row {
                TextButton(onClick = { onOrder(id, mates.size) }, enabled = i < mates.size - 1) { Text(tr("หน้าสุด", "To front")) }
                TextButton(onClick = { onOrder(id, 0) }, enabled = i > 0) { Text(tr("หลังสุด", "To back")) }
            }
        }
        PanelDivider()
        val picture = layer.kind == KIND_PICTURE
        val kindName = if (picture) tr("รูป", "Picture") else if (shape) tr("รูปทรง", "Shape") else if (layer.kind == KIND_TEXT) tr("ข้อความ", "Text") else if (layer.kind == KIND_LINE) tr("เส้น", "Line") else tr("เส้นปากกา", "Pen line")
        PanelSection(kindName) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (picture) {
                    ActionRow(Icons.Outlined.Crop, tr("ครอปรูป", "Crop")) { onCrop(id) }
                    ActionRow(Icons.Outlined.AutoFixHigh, tr("ลบพื้นหลัง", "Remove background")) { onCutout(id) }
                }
                if (layer.gid.isNotEmpty()) ActionRow(Icons.Outlined.LayersClear, tr("เลิกกลุ่ม (Ctrl+Shift+G)", "Ungroup (Ctrl+Shift+G)")) { onUngroup() }
                ActionRow(Icons.Outlined.ContentCopy, tr("ทำสำเนา", "Duplicate")) { onDuplicate() }
                ActionRow(Icons.Outlined.Delete, tr("ลบ", "Delete") + " " + kindName, Palette.danger) { onDelete() }
            }
        }
    }
}

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color = Palette.text, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = tint)
        Gap(10)
        Text(label, style = MaterialTheme.typography.labelLarge, color = tint)
    }
}

private const val PANEL_LAYERS = 0
private const val PANEL_PROPS = 1
private const val PANEL_SHAPES = 2

private const val LEFT_LAYERS = 0
private const val LEFT_SHAPES = 1

/** One tab of a panel switch (the phone's panels under the canvas, the computer's left column). */
@Composable
private fun PanelTab(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(36.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Palette.accent.copy(alpha = .16f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Palette.accent else Palette.textDim) }
}

// The tools on the canvas's left rail.
internal const val TOOL_SELECT = 0
internal const val TOOL_PEN = 1
internal const val TOOL_SHAPE = 2
internal const val TOOL_LINE = 3
internal const val TOOL_TEXT = 4

/** The rail's [tool], the [shape] (with its [corner]) a shape drag draws, and the [color] and [width] of pen and line. */
internal data class Pen(val tool: Int = TOOL_SELECT, val shape: Int = SHAPE_RECT, val corner: Float = 0f, val color: Long = 0xFF111111, val width: Float = 8f)

/** What a tool drag will make, drawn while dragging: [pts] in canvas pixels. */
private fun DrawScope.sketch(pts: List<Offset>, pen: Pen) {
    if (pts.isEmpty()) return
    val color = Color(pen.color.toInt())
    if (pen.tool == TOOL_PEN) {
        val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
        drawPath(path, color, style = Stroke(pen.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    } else if (pts.size == 2 && pen.tool == TOOL_LINE) {
        drawLine(color, pts[0], pts[1], pen.width, StrokeCap.Round)
    } else if (pts.size == 2 && pen.tool == TOOL_SHAPE) {
        val l = min(pts[0].x, pts[1].x)
        val t = min(pts[0].y, pts[1].y)
        withTransform({ translate(l, t) }) {
            drawShape(pen.shape, Size(abs(pts[1].x - pts[0].x), abs(pts[1].y - pts[0].y)), pen.corner, 0xFF7DB7FF, 0L, 0f, .8f)
        }
    }
}

/** The tools down the canvas's left side: pick, pen, shapes (a menu of them), straight line, text. It folds to one button. */
@Composable
private fun ToolRail(pen: Pen, onPen: (Pen) -> Unit, modifier: Modifier) {
    var shapesOpen by remember { mutableStateOf(false) }
    var folded by remember { mutableStateOf(false) }
    if (folded) {
        Box(modifier.clip(RoundedCornerShape(12.dp)).background(Palette.panel.copy(alpha = .95f)).border(1.dp, Palette.line, RoundedCornerShape(12.dp)).padding(4.dp)) {
            ToolButton(Icons.Outlined.ChevronRight, tr("กางแถบเครื่องมือ", "Unfold the tools"), { folded = false })
        }
        return
    }
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(Palette.panel.copy(alpha = .95f)).border(1.dp, Palette.line, RoundedCornerShape(12.dp)).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ToolButton(Icons.Outlined.HighlightAlt, tr("เลือกและย้าย (Esc)", "Pick and move (Esc)"), { onPen(pen.copy(tool = TOOL_SELECT)) }, selected = pen.tool == TOOL_SELECT)
        ToolButton(Icons.Outlined.Draw, tr("ปากกา", "Pen"), { onPen(pen.copy(tool = TOOL_PEN)) }, selected = pen.tool == TOOL_PEN)
        Box {
            ToolButton(Icons.Outlined.Category, tr("รูปทรง", "Shapes"), { shapesOpen = true }, selected = pen.tool == TOOL_SHAPE)
            DropdownMenu(shapesOpen, { shapesOpen = false }, containerColor = Palette.panel) {
                Text(tr("เลือกแล้วลากบนผืนผ้าใบ", "Pick one, then drag on the canvas"), style = MaterialTheme.typography.labelSmall, color = Palette.textFaint, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                for (row in shapeChoices.chunked(4)) Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((shape, corner) in row) {
                        val on = pen.tool == TOOL_SHAPE && pen.shape == shape && pen.corner == corner
                        val (w, h) = shapeBox(shape, 1f)
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(if (on) Palette.accent.copy(alpha = .16f) else Color.Transparent)
                                .clickable { shapesOpen = false; onPen(pen.copy(tool = TOOL_SHAPE, shape = shape, corner = corner)) },
                            contentAlignment = Alignment.Center,
                        ) { ShapeThumb(shape, corner, if (on) 0xFF2DD4BF else 0xFFD8DAE0, 0L, 0f, w / h, Modifier.size(26.dp)) }
                    }
                }
            }
        }
        ToolButton(Icons.Outlined.HorizontalRule, tr("เส้นตรง (Shift: ทีละ 45°)", "Straight line (Shift: 45° steps)"), { onPen(pen.copy(tool = TOOL_LINE)) }, selected = pen.tool == TOOL_LINE)
        ToolButton(Icons.Outlined.Title, tr("ข้อความ", "Text"), { onPen(pen.copy(tool = TOOL_TEXT)) }, selected = pen.tool == TOOL_TEXT)
        Box(Modifier.padding(vertical = 2.dp).width(24.dp).height(1.dp).background(Palette.line))
        ToolButton(Icons.Outlined.ChevronLeft, tr("พับแถบเครื่องมือ", "Fold the tools"), { folded = true })
    }
}

private val inkColors = listOf(0xFF111111, 0xFFFFFFFF, 0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF0A84FF, 0xFFAF52DE)

/** A colour and a width, over the canvas: the pen's or the line tool's, or those of the picked line. */
@Composable
private fun InkStrip(color: Long, width: Float, onColor: (Long) -> Unit, onWidthPreview: (Float) -> Unit, onWidth: (Float) -> Unit, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(Palette.panel.copy(alpha = .95f)).border(1.dp, Palette.line, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        for (c in inkColors) {
            val on = (color and 0xFFFFFF) == (c and 0xFFFFFF)
            Box(
                Modifier.size(22.dp).clip(CircleShape).background(Color(c.toInt()))
                    .border(if (on) 2.dp else 1.dp, if (on) Palette.accent else Palette.line, CircleShape)
                    .clickable { onColor(c) },
            )
        }
        NumberField(tr("หนา", "W"), width, onWidthPreview, onWidth, Modifier.width(84.dp), suffix = "px", min = 1f, max = 200f)
    }
}

/** A small picture of what [l] is, for the layer list. */
@Composable
private fun LayerThumb(l: Layer, images: Map<String, ImageBitmap>) {
    if (l.kind == KIND_SHAPE) {
        val clear = (l.fill ushr 24) == 0L
        ShapeThumb(l.shape, l.corner, l.fill, if (clear) 0xFFB0B3BA else l.stroke, if (clear) 3f else 0f, l.w / l.h, Modifier.size(26.dp))
    } else if (l.kind == KIND_INK) {
        Canvas(Modifier.size(26.dp)) {
            val s = min(size.width / l.w, size.height / l.h)
            withTransform({ translate((size.width - l.w * s) / 2f, (size.height - l.h * s) / 2f); scale(s, s, Offset.Zero) }) {
                drawInkLayer(l.copy(x = l.w / 2f, y = l.h / 2f, rotation = 0f, opacity = 1f, strokeWidth = 2.5f / s))
            }
        }
    } else if (l.kind == KIND_LINE) {
        Canvas(Modifier.size(26.dp)) { drawLine(Color(l.stroke.toInt()), Offset(3f, size.height - 3f), Offset(size.width - 3f, 3f), 2.5.dp.toPx(), StrokeCap.Round) }
    } else if (l.kind == KIND_TEXT) {
        Icon(Icons.Outlined.Title, null, Modifier.size(22.dp), tint = Palette.textDim)
    } else images[l.src]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
}
