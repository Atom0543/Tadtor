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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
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
import app.tadtor.ON_ANDROID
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

private const val DOC_FILE = "image.json"


// What a pointer drag on the canvas is doing.
private const val DRAG_NONE = 0
private const val DRAG_MOVE = 1
private const val DRAG_RESIZE = 2
private const val DRAG_ROTATE = 3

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
    val history = remember(meta.id) { History(initial) }
    val doc = history.current
    var selected by remember { mutableStateOf<String?>(null) }
    // on a phone: which panel shows under the canvas; picking a layer brings up its settings
    var panel by remember { mutableStateOf(PANEL_LAYERS) }
    LaunchedEffect(selected) { if (selected != null) panel = PANEL_PROPS }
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
    var cutJob by remember { mutableStateOf<Job?>(null) }
    var cutText by remember { mutableStateOf("") }
    var cutProgress by remember { mutableStateOf(-1f) }
    val cutTexts = Triple(
        tr("ครั้งแรก: กำลังโหลดโมเดลลบพื้นหลัง (ประมาณ 170 MB)…", "First time: downloading the background model (about 170 MB)…"),
        tr("ลบพื้นหลังไม่สำเร็จ ลองใหม่อีกครั้ง", "Background removal failed. Try again."),
        tr("กำลังลบพื้นหลัง…", "Removing the background…"),
    )

    // Load every picture the doc uses (once each).
    LaunchedEffect(doc.layers.map { it.src }.toSet()) {
        for (src in doc.layers.map { it.src }.distinct()) {
            if (src !in images) withContext(Dispatchers.IO) { runCatching { readBytes(Store.assetPath(meta.id, src)).toImageBitmap() }.getOrNull() }?.let { images[src] = it }
        }
    }

    /** Saves the doc and a small thumbnail for the home screen. Rapid edits cancel the previous save. */
    fun save(d: ImageDoc) {
        saveJob?.cancel()
        saveJob = scope.launch(Dispatchers.Default) {
            Store.writeProjectFile(meta, DOC_FILE, json.encodeToString(d))
            val s = 480f / max(d.width, d.height)
            Store.saveThumbnail(meta.id, encodePng(renderDoc(d, images.toMap(), min(s, 1f))))
        }
    }
    fun commit(d: ImageDoc) { history.commit(d); save(history.current) }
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
            for (p in paths) {
                val got = withContext(Dispatchers.IO) { runCatching { importPicture(meta.id, p) }.getOrNull() }
                if (got == null) { failed += p.substringAfterLast('\\').substringAfterLast('/'); continue }
                images[got.first] = got.second
                val added = newLayer(got.first, got.second, d, .6f)
                d = d.copy(layers = d.layers + added)
                selected = added.id
            }
            importError = failed.joinToString(", ")
            if (d !== history.current) commit(d)
        }
    }

    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(
        Modifier.fillMaxSize().background(Palette.ground)
            .focusRequester(focus).focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) false
                else if (e.isCtrlPressed && e.key == Key.Z && !e.isShiftPressed) { undo(); true }
                else if (e.isCtrlPressed && (e.key == Key.Y || (e.key == Key.Z && e.isShiftPressed))) { redo(); true }
                else if (e.key == Key.Delete && selected != null) { commit(doc.copy(layers = doc.layers.filter { it.id != selected })); selected = null; true }
                else false
            },
    ) {
        BackBar(meta.name, onBack, dot = typeColor(meta.type), onTitle = onTitle) {
            ToolButton(Icons.AutoMirrored.Outlined.Undo, tr("ย้อนกลับ (Ctrl+Z)", "Undo (Ctrl+Z)"), ::undo, enabled = history.canUndo)
            ToolButton(Icons.AutoMirrored.Outlined.Redo, tr("ทำซ้ำ (Ctrl+Y)", "Redo (Ctrl+Y)"), ::redo, enabled = history.canRedo)
            Gap(12)
            Button(onClick = { exportOpen = true }) { Text(tr("ส่งออก", "Export")) }
            Gap(8)
        }
        if (importError.isNotEmpty()) ErrorStrip(tr("เปิดไฟล์นี้เป็นรูปไม่ได้: ", "Could not open as a picture: ") + importError) { importError = "" }
        @Composable
        fun layers(modifier: Modifier) = LayersPanel(doc, images, selected, onSelect = { selected = it; focus.requestFocus() }, onAdd = ::addPictures, onToggle = { id -> change(id) { it.copy(visible = !it.visible) } }, modifier = modifier)
        @Composable
        fun canvas(modifier: Modifier) = CanvasArea(
            doc, images, selected,
            modifier = modifier,
                onSelect = { selected = it; focus.requestFocus() },
                onPreview = { history.preview(it) },
                onCommit = { history.commitPreview(); save(history.current) },
        )
        @Composable
        fun properties(modifier: Modifier) = PropertiesPanel(
            doc, doc.layers.firstOrNull { it.id == selected },
                onDoc = ::commit,
                onPreview = ::preview,
                onChange = ::change,
                onOrder = { id, to ->
                    val list = doc.layers.toMutableList()
                    val i = list.indexOfFirst { it.id == id }
                    val l = list.removeAt(i)
                    list.add(to.coerceIn(0, list.size), l)
                    commit(doc.copy(layers = list))
                },
                onDuplicate = { l ->
                    val copy = l.copy(id = nowMillis().toString(36) + "c", x = l.x + 24f, y = l.y + 24f)
                    val i = doc.layers.indexOfFirst { it.id == l.id }
                    commit(doc.copy(layers = doc.layers.toMutableList().apply { add(i + 1, copy) }))
                    selected = copy.id
                },
                onDelete = { id -> commit(doc.copy(layers = doc.layers.filter { it.id != id })); selected = null },
                onCrop = { cropping = it },
            onCutout = ::cutout,
            modifier = modifier,
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (compact) {
                // a phone: the canvas on top; under it either the layers or the settings, switched by two tabs
                Column(Modifier.fillMaxSize()) {
                    canvas(Modifier.weight(1f).fillMaxWidth())
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
                    Row(Modifier.fillMaxWidth().background(Palette.panel).padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PanelTab(tr("เลเยอร์", "Layers"), panel == PANEL_LAYERS, Modifier.weight(1f)) { panel = PANEL_LAYERS }
                        PanelTab(tr("ปรับแต่ง", "Adjust"), panel == PANEL_PROPS, Modifier.weight(1f)) { panel = PANEL_PROPS }
                    }
                    if (panel == PANEL_LAYERS) layers(Modifier.weight(.9f).fillMaxWidth()) else properties(Modifier.weight(.9f).fillMaxWidth())
                }
            } else Row(Modifier.fillMaxSize()) {
                layers(Modifier.width(240.dp))
                Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                canvas(Modifier.weight(1f))
                Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                properties(Modifier.width(280.dp))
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
                        val bmp = renderDoc(d, images.toMap(), 1f)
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

@Composable
internal fun LayersPanel(doc: ImageDoc, images: Map<String, ImageBitmap>, selected: String?, onSelect: (String?) -> Unit, onAdd: () -> Unit, onToggle: (String) -> Unit, modifier: Modifier = Modifier.width(240.dp)) {
    Column(modifier.fillMaxHeight().background(Palette.panel)) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("เลเยอร์", "Layers"), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onAdd) {
                Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.size(17.dp))
                Gap(6)
                Text(tr("เพิ่มรูป", "Add picture"))
            }
        }
        if (doc.layers.isEmpty()) {
            Text(
                tr("ยังไม่มีรูป กด \"เพิ่มรูป\" เพื่อวางรูปลงบนผืนผ้าใบ", "No pictures yet. Use \"Add picture\" to place one on the canvas."),
                style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(16.dp),
            )
        }
        // Top layer first, like every editor's layer list.
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
            items(doc.layers.reversed(), key = { it.id }) { l ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .background(if (l.id == selected) Palette.hover else Color.Transparent)
                        .clickable { onSelect(l.id) }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(5.dp)).background(Palette.ground), contentAlignment = Alignment.Center) {
                        images[l.src]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    }
                    Gap(10)
                    Text(
                        l.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (l.visible) Palette.text else Palette.textFaint, modifier = Modifier.weight(1f),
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

private fun rot(v: Offset, deg: Float): Offset {
    val r = deg * PI.toFloat() / 180f
    return Offset(v.x * cos(r) - v.y * sin(r), v.x * sin(r) + v.y * cos(r))
}

/** Corners of the layer's box in canvas pixels, clockwise from top-left, plus their local signs. */
private fun corners(l: Layer): List<Pair<Offset, Offset>> = listOf(Offset(-1f, -1f), Offset(1f, -1f), Offset(1f, 1f), Offset(-1f, 1f)).map { s ->
    Offset(l.x, l.y) + rot(Offset(s.x * l.w / 2f, s.y * l.h / 2f), l.rotation) to s
}

private fun hit(l: Layer, p: Offset): Boolean {
    val q = rot(p - Offset(l.x, l.y), -l.rotation)
    return abs(q.x) <= l.w / 2f && abs(q.y) <= l.h / 2f
}

@Composable
internal fun CanvasArea(
    doc: ImageDoc,
    images: Map<String, ImageBitmap>,
    selected: String?,
    modifier: Modifier,
    onSelect: (String?) -> Unit,
    onPreview: (ImageDoc) -> Unit,
    onCommit: () -> Unit,
) {
    val docNow by rememberUpdatedState(doc)
    val selNow by rememberUpdatedState(selected)
    var guideX by remember { mutableStateOf(false) }
    var guideY by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxHeight().background(Color(0xFF0C0D10)).clipToBounds()) {
        val pad = 48f
        val areaW = constraints.maxWidth.toFloat()
        val areaH = constraints.maxHeight.toFloat()
        val scale = min((areaW - pad * 2) / doc.width, (areaH - pad * 2) / doc.height)
        val origin = Offset((areaW - doc.width * scale) / 2f, (areaH - doc.height * scale) / 2f)
        val handle = 6.dp
        Canvas(
            Modifier.fillMaxSize().pointerInput(scale, origin) {
                val grab = 10.dp.toPx() / scale
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val p0 = (down.position - origin) / scale
                    val d0 = docNow
                    val sel = d0.layers.firstOrNull { it.id == selNow }
                    var mode = DRAG_NONE
                    var corner = Offset.Zero
                    var target: Layer? = null
                    if (sel != null && sel.visible) {
                        val top = Offset(sel.x, sel.y) + rot(Offset(0f, -sel.h / 2f - 28.dp.toPx() / scale), sel.rotation)
                        if ((p0 - top).getDistance() <= grab * 1.4f) { mode = DRAG_ROTATE; target = sel }
                        else corners(sel).firstOrNull { (c, _) -> (p0 - c).getDistance() <= grab }?.let { mode = DRAG_RESIZE; corner = it.second; target = sel }
                    }
                    if (mode == DRAG_NONE) {
                        target = d0.layers.lastOrNull { it.visible && hit(it, p0) }
                        mode = if (target != null) DRAG_MOVE else DRAG_NONE
                        onSelect(target?.id)
                    }
                    val t = target ?: return@awaitEachGesture
                    val anchor = Offset(t.x, t.y) + rot(Offset(-corner.x * t.w / 2f, -corner.y * t.h / 2f), t.rotation)
                    var moved = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        ch.consume()
                        val p = (ch.position - origin) / scale
                        if (!moved && (p - p0).getDistance() * scale < 2f) continue
                        moved = true
                        val next = if (mode == DRAG_MOVE) {
                            var nx = t.x + (p.x - p0.x)
                            var ny = t.y + (p.y - p0.y)
                            val snap = 6.dp.toPx() / scale
                            guideX = abs(nx - d0.width / 2f) < snap
                            guideY = abs(ny - d0.height / 2f) < snap
                            if (guideX) nx = d0.width / 2f
                            if (guideY) ny = d0.height / 2f
                            t.copy(x = nx, y = ny)
                        } else if (mode == DRAG_ROTATE) {
                            val v = p - Offset(t.x, t.y)
                            var deg = atan2(v.y, v.x) * 180f / PI.toFloat() + 90f
                            deg = ((deg % 360f) + 360f) % 360f
                            val nearest = (deg / 90f).roundToInt() * 90f
                            if (abs(deg - nearest) < 4f) deg = nearest % 360f
                            t.copy(rotation = deg)
                        } else {
                            val d = rot(p - anchor, -t.rotation)
                            var nw = max(4f, corner.x * d.x)
                            var nh = max(4f, corner.y * d.y)
                            if (t.lockRatio) {
                                val s = max(4f / min(t.w, t.h), (corner.x * d.x * t.w + corner.y * d.y * t.h) / (t.w * t.w + t.h * t.h))
                                nw = t.w * s
                                nh = t.h * s
                            }
                            val c = anchor + rot(Offset(corner.x * nw / 2f, corner.y * nh / 2f), t.rotation)
                            t.copy(x = c.x, y = c.y, w = nw, h = nh)
                        }
                        onPreview(d0.update(t.id, { next }))
                    }
                    guideX = false
                    guideY = false
                    if (moved) onCommit()
                }
            },
        ) {
            // drop shadow + checkerboard (transparent) or the background colour
            val docSize = Size(doc.width * scale, doc.height * scale)
            drawRect(Color.Black.copy(alpha = .35f), origin + Offset(0f, 6f), docSize)
            clipRect(origin.x, origin.y, origin.x + docSize.width, origin.y + docSize.height) {
                if (doc.background == 0L) {
                    val cell = 10.dp.toPx()
                    drawRect(Color(0xFFE9E9EC), origin, docSize)
                    var y = 0
                    while (y * cell < docSize.height) {
                        var x = y % 2
                        while (x * cell < docSize.width) {
                            drawRect(Color(0xFFC9CACF), Offset(origin.x + x * cell, origin.y + y * cell), Size(cell, cell))
                            x += 2
                        }
                        y++
                    }
                }
                withTransform({ translate(origin.x, origin.y); scale(scale, scale, Offset.Zero) }) { drawDoc(doc, images) }
            }
            val guide = Palette.image
            if (guideX) drawLine(guide, Offset(origin.x + docSize.width / 2f, origin.y), Offset(origin.x + docSize.width / 2f, origin.y + docSize.height), 1.dp.toPx())
            if (guideY) drawLine(guide, Offset(origin.x, origin.y + docSize.height / 2f), Offset(origin.x + docSize.width, origin.y + docSize.height / 2f), 1.dp.toPx())
            val sel = doc.layers.firstOrNull { it.id == selected }
            if (sel != null && sel.visible) {
                val pts = corners(sel).map { origin + it.first * scale }
                val outline = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                drawPath(outline, Palette.accent, style = Stroke(1.5.dp.toPx()))
                val topMid = origin + (Offset(sel.x, sel.y) + rot(Offset(0f, -sel.h / 2f), sel.rotation)) * scale
                val knob = origin + (Offset(sel.x, sel.y)) * scale + rot(Offset(0f, -sel.h / 2f * scale - 28.dp.toPx()), sel.rotation)
                drawLine(Palette.accent, topMid, knob, 1.5.dp.toPx())
                drawCircle(Color.White, handle.toPx(), knob)
                drawCircle(Palette.accent, handle.toPx(), knob, style = Stroke(2.dp.toPx()))
                for (p in pts) {
                    drawCircle(Color.White, handle.toPx(), p)
                    drawCircle(Palette.accent, handle.toPx(), p, style = Stroke(2.dp.toPx()))
                }
            }
        }
        Text(
            "${doc.width} × ${doc.height} px · ${(scale * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelSmall, color = Palette.textFaint,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
        )
    }
}


private val swatches = listOf(0L, 0xFFFFFFFF, 0xFF111111, 0xFFF4EBDD, 0xFFFFD45E, 0xFFFF7A8A, 0xFF7DB7FF, 0xFF6FD3A0)

@Composable
internal fun PropertiesPanel(
    doc: ImageDoc,
    layer: Layer?,
    onDoc: (ImageDoc) -> Unit,
    onPreview: (String, (Layer) -> Layer) -> Unit,
    onChange: (String, (Layer) -> Layer) -> Unit,
    onOrder: (String, Int) -> Unit,
    onDuplicate: (Layer) -> Unit,
    onDelete: (String) -> Unit,
    onCrop: (String) -> Unit,
    onCutout: (String) -> Unit,
    modifier: Modifier = Modifier.width(280.dp),
) {
    Column(modifier.fillMaxHeight().background(Palette.panel).verticalScroll(rememberScrollState())) {
        if (layer == null) {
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
                tr("คลิกรูปบนผืนผ้าใบเพื่อเลือก ลากเพื่อย้าย ลากมุมเพื่อย่อขยาย ลากจุดด้านบนเพื่อหมุน", "Click a picture to select it. Drag to move, drag a corner to resize, drag the top knob to rotate."),
                style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(16.dp),
            )
            return@Column
        }
        val id = layer.id
        Text(layer.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp))
        PanelSection(tr("ตำแหน่ง", "Position")) {
            Row {
                NumberField("X", layer.x, { v -> onPreview(id) { it.copy(x = v) } }, { v -> onChange(id) { it.copy(x = v) } }, Modifier.weight(1f))
                Gap(8)
                NumberField("Y", layer.y, { v -> onPreview(id) { it.copy(y = v) } }, { v -> onChange(id) { it.copy(y = v) } }, Modifier.weight(1f))
            }
        }
        PanelSection(tr("ขนาด", "Size")) {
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
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ToolButton(Icons.Outlined.Flip, tr("พลิกแนวนอน", "Flip horizontally"), { onChange(id) { it.copy(flipH = !it.flipH) } }, selected = layer.flipH)
                Text(tr("พลิกซ้าย-ขวา", "Flip H"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
                Gap(12)
                Box(Modifier.rotate(90f)) { ToolButton(Icons.Outlined.Flip, tr("พลิกแนวตั้ง", "Flip vertically"), { onChange(id) { it.copy(flipV = !it.flipV) } }, selected = layer.flipV) }
                Text(tr("พลิกบน-ล่าง", "Flip V"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
            }
        }
        PanelDivider()
        PanelSection(tr("ลำดับชั้น", "Order")) {
            val i = doc.layers.indexOfFirst { it.id == id }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { onOrder(id, i + 1) }, enabled = i < doc.layers.size - 1, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Outlined.FlipToFront, null, Modifier.size(16.dp)); Gap(6); Text(tr("ขึ้นหน้า", "Forward"))
                }
                OutlinedButton(onClick = { onOrder(id, i - 1) }, enabled = i > 0, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Outlined.FlipToBack, null, Modifier.size(16.dp)); Gap(6); Text(tr("ไปหลัง", "Backward"))
                }
            }
            Row {
                TextButton(onClick = { onOrder(id, doc.layers.size) }, enabled = i < doc.layers.size - 1) { Text(tr("หน้าสุด", "To front")) }
                TextButton(onClick = { onOrder(id, 0) }, enabled = i > 0) { Text(tr("หลังสุด", "To back")) }
            }
        }
        PanelDivider()
        PanelSection(tr("รูป", "Picture")) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ActionRow(Icons.Outlined.Crop, tr("ครอปรูป", "Crop")) { onCrop(id) }
                // the cut-out model runs on Windows only for now
                if (!ON_ANDROID) ActionRow(Icons.Outlined.AutoFixHigh, tr("ลบพื้นหลัง", "Remove background")) { onCutout(id) }
                ActionRow(Icons.Outlined.ContentCopy, tr("ทำสำเนา", "Duplicate")) { onDuplicate(layer) }
                ActionRow(Icons.Outlined.Delete, tr("ลบรูปนี้", "Delete"), Palette.danger) { onDelete(id) }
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

/** One half of the phone's switch between the layers and the settings. */
@Composable
private fun PanelTab(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Palette.accent.copy(alpha = .16f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Palette.accent else Palette.textDim) }
}
