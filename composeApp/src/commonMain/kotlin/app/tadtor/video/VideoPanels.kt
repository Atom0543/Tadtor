package app.tadtor.video

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.automirrored.outlined.FormatAlignLeft
import androidx.compose.material.icons.automirrored.outlined.FormatAlignRight
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.focus.onFocusChanged
import app.tadtor.ON_ANDROID
import app.tadtor.ALIGN_CENTER
import app.tadtor.ALIGN_LEFT
import app.tadtor.ALIGN_RIGHT
import app.tadtor.ColorRow
import app.tadtor.OverlayArt
import app.tadtor.TextSpec
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.tadtor.ChoiceRow
import app.tadtor.Gap
import app.tadtor.NumberField
import app.tadtor.KeyColor
import app.tadtor.Palette
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import app.tadtor.PanelDivider
import app.tadtor.PanelSection
import app.tadtor.ProjectMeta
import app.tadtor.Store
import app.tadtor.TYPE_IMAGE
import app.tadtor.ToolButton
import app.tadtor.fmtTime
import app.tadtor.toImageBitmap
import app.tadtor.tr

@Composable
internal fun Title(text: String, sub: String = "") {
    Text(text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp))
    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(start = 16.dp))
}

@Composable
private fun DeleteButton(label: String, onClick: () -> Unit) {
    Box(Modifier.padding(16.dp)) {
        OutlinedButton(onClick = onClick) {
            Icon(Icons.Outlined.Delete, null, Modifier.size(16.dp), tint = Palette.danger)
            Gap(6)
            Text(label, color = Palette.danger)
        }
    }
}

/**
 * The project's length, frame shape and how-to; with [background] (the background picked) also the colour
 * behind the video. [onFollow] gives the project the shape of its first video.
 */
@Composable
fun ProjectPanel(doc: VideoDoc, background: Boolean, onDoc: (VideoDoc) -> Unit) {
    val (fw, fh) = doc.frameSize(1080)
    Title(tr("โปรเจกต์วิดีโอ", "Video project"), tr("ยาว ${fmtTime(doc.length)} · ${doc.shapeName} · $fw×$fh", "Length ${fmtTime(doc.length)} · ${doc.shapeName} · $fw×$fh"))
    if (background) {
        PanelSection(tr("สีพื้นหลัง", "Background colour")) {
            ColorRow(doc.background, { onDoc(doc.copy(background = it)) })
        }
        PanelDivider()
    }
    Text(
        if (ON_ANDROID) tr(
            "แตะพื้นที่ว่างบนจอเพื่อเปลี่ยนสีพื้นหลัง เพิ่มสื่อจากแถบด้านล่าง ลากคลิปในแถววิดีโอเพื่อสลับลำดับ ลากขอบเพื่อตัดหัวท้าย แตะของบนจอเพื่อย้าย ย่อขยาย หมุน",
            "Tap an empty part of the frame to change the background colour. Add media from the bar at the bottom. Drag clips on the video row to reorder, drag edges to trim. Tap things on screen to move, resize, rotate.",
        ) else tr(
            "คลิกพื้นที่ว่างบนจอเพื่อเปลี่ยนสีพื้นหลัง ลากสื่อจากแผงซ้ายไปวางบนจอหรือไทม์ไลน์ได้ ลากคลิปในแถววิดีโอเพื่อสลับลำดับ ลากขอบเพื่อตัดหัวท้าย กด S เพื่อแบ่งที่เส้นเวลา คลิกของบนจอเพื่อย้าย ย่อขยาย หมุน กด Ctrl ค้างแล้วคลิกเพื่อเลือกหลายชิ้น",
            "Click an empty part of the frame to change the background colour. Drag media from the left onto the frame or the timeline. Drag clips on the video row to reorder, drag edges to trim, S splits at the playhead. Click things on screen to move, resize, rotate. Ctrl+click picks several.",
        ),
        style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(16.dp),
    )
}

/** The tool whose choices the panel shows for the selection; [TOOL_NONE] shows its basics. */
const val TOOL_NONE = 0
const val TOOL_SPEED = 1
const val TOOL_SOUND = 2
const val TOOL_FILTER = 3
const val TOOL_ADJUST = 4
const val TOOL_ANIM = 5
const val TOOL_LOOP = 6
const val TOOL_KEYS = 8
const val TOOL_TEXT = 9
const val TOOL_CHROMA = 10

/** A tool's name on its button and over its choices. */
@Composable
fun toolName(tool: Int): String =
    if (tool == TOOL_SPEED) tr("ความเร็ว", "Speed")
    else if (tool == TOOL_SOUND) tr("เสียง", "Sound")
    else if (tool == TOOL_FILTER) tr("ฟิลเตอร์", "Filters")
    else if (tool == TOOL_ADJUST) tr("ปรับสี", "Adjust")
    else if (tool == TOOL_ANIM) tr("ท่าเข้า-ออก", "In & out")
    else if (tool == TOOL_LOOP) tr("ท่าวนซ้ำ", "Loop")
    else if (tool == TOOL_KEYS) tr("คีย์เฟรม", "Keyframes")
    else if (tool == TOOL_TEXT) tr("แก้ข้อความ", "Text")
    else if (tool == TOOL_CHROMA) tr("โครมาคีย์", "Chroma key")
    else tr("ปรับแต่ง", "Adjust")

/**
 * A main-track clip's basics: its name and length, how long a still shows, a slide's colour.
 * The rest (speed, sound, look, motion) are tools of their own.
 */
@Composable
fun ClipPanel(clip: VClip, onPreview: ((VClip) -> VClip) -> Unit, onChange: ((VClip) -> VClip) -> Unit, onDelete: () -> Unit) {
    Title(clip.name, tr("ยาว ${fmtTime(clip.length)}", "Length ${fmtTime(clip.length)}"))
    if (clip.kind != CLIP_VIDEO) {
        PanelSection(tr("แสดงนาน", "Shows for")) {
            NumberField(tr("วินาที", "Sec"), clip.outS.toFloat(), { v -> onPreview { it.copy(outS = v.toDouble()) } }, { v -> onChange { it.copy(outS = v.toDouble()) } }, Modifier.fillMaxWidth(), suffix = "s", step = .05f, min = .1f, max = 3600f, decimals = 2)
        }
        if (clip.kind == CLIP_COLOR) PanelSection(tr("สีหน้า", "Slide colour")) { ColorRow(clip.color, { c -> onChange { it.copy(color = c) } }) }
    }
    if (clip.cutout.isNotEmpty()) {
        PanelSection(tr("ลบพื้นหลังแล้ว", "Background removed")) {
            Text(
                tr("ถ้ายืดคลิปให้ยาวกว่าตอนลบพื้นหลัง ส่วนที่เกินจะว่าง กดลบพื้นหลังใหม่อีกครั้ง", "If you lengthen the clip past the part that was processed, run background removal again."),
                style = MaterialTheme.typography.bodySmall, color = Palette.textFaint,
            )
            TextButton(onClick = { onChange { it.copy(cutout = "") } }) { Text(tr("ใช้ภาพเดิม", "Use the original picture")) }
        }
    }
    ToolHint()
    PanelDivider()
    DeleteButton(tr("ลบคลิปนี้", "Delete clip"), onDelete)
}

/** Where to find the rest: the tools on the bar above the timeline. */
@Composable
private fun ToolHint() {
    Text(
        tr("ฟิลเตอร์ ปรับสี ท่าเข้า-ออก คีย์เฟรม และเครื่องมืออื่น อยู่ในแถบเครื่องมือเหนือไทม์ไลน์", "Filters, colour, in & out, keys and the other tools are on the bar above the timeline."),
        style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

/** A video clip's speed: steady, or a curve drawn over its length. */
@Composable
fun SpeedSection(clip: VClip, onPreview: ((VClip) -> VClip) -> Unit, onChange: ((VClip) -> VClip) -> Unit) {
    PanelSection(tr("ความเร็ว", "Speed")) {
        ChoiceRow("", listOf(tr("คงที่", "Steady"), tr("เส้นโค้ง", "Curve")), if (clip.curved) 1 else 0) { m ->
            // a new curve starts flat at the clip's speed
            if (m == 1 && !clip.curved) onChange { c -> c.copy(curve = listOf(0f, .33f, .67f, 1f).map { SpeedPt(it, c.speed) }) }
            else if (m == 0 && clip.curved) onChange { it.copy(curve = emptyList()) }
        }
        Spacer(Modifier.height(8.dp))
        if (clip.curved) SpeedCurveEditor(clip, onPreview, onChange)
        else NumberField(tr("เท่า", "×"), clip.speed, { v -> onPreview { it.copy(speed = v) } }, { v -> onChange { it.copy(speed = v) } }, Modifier.fillMaxWidth(), suffix = "×", step = .01f, min = .25f, max = 4f, decimals = 2)
    }
}

/** How loud a video clip's own sound plays, or none. */
@Composable
fun ClipSoundSection(clip: VClip, onPreview: ((VClip) -> VClip) -> Unit, onChange: ((VClip) -> VClip) -> Unit) {
    PanelSection(tr("เสียงต้นฉบับ", "Original sound")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberField(tr("ดัง", "Vol"), clip.volume * 100f, { v -> onPreview { it.copy(volume = v / 100f) } }, { v -> onChange { it.copy(volume = v / 100f) } }, Modifier.weight(1f), suffix = "%", min = 0f, max = 400f)
            Gap(8)
            ToolButton(
                if (clip.muted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                if (clip.muted) tr("เปิดเสียงต้นฉบับ", "Unmute original") else tr("ปิดเสียงต้นฉบับ", "Mute original"),
                { onChange { it.copy(muted = !it.muted) } }, selected = clip.muted,
            )
        }
    }
}

/**
 * The ready-made camera moves over a main clip [length] seconds long, each tile playing its move. A zoom or a pan
 * takes [moveDur] seconds from the clip's start (set here) and then holds; a punch is quick; a shake goes on through
 * the whole clip. [onChange] gets the move and its length.
 */
@Composable
fun CameraSection(move: Int, moveDur: Float, length: Double, onChange: (Int, Float) -> Unit) {
    PanelSection(tr("กล้องเคลื่อน", "Camera move")) {
        DemoGrid((0 until MOVE_COUNT).toList(), moveNames(), move, { m -> onChange(m, moveDur) }) { k, s ->
            // a zoom or a pan over three seconds, again and again; the shake just goes on
            demoMove(k, if (k == MOVE_SHAKE) s else s % 3.0)
        }
        val note =
            if (move == MOVE_SHAKE) tr("สั่นตลอดทั้งคลิป", "Shakes all through the clip")
            else if (move == MOVE_PUNCH) tr("ซูมกระแทกตอนต้นคลิป แล้วค้างไว้", "Punches in at the clip's start, then holds")
            else ""
        if (note.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(note, style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
        }
    }
    if (move >= MOVE_ZOOM_IN && move <= MOVE_PAN_DOWN) {
        PanelSection(tr("เวลาเคลื่อนกล้อง", "Move length")) {
            NumberField(
                tr("วินาที", "Sec"), moveDur, { v -> onChange(move, v) }, { v -> onChange(move, v) }, Modifier.fillMaxWidth(),
                suffix = "s", step = .1f, min = .2f, max = max(.2f, length.toFloat()), decimals = 1,
            )
            Spacer(Modifier.height(6.dp))
            Text(tr("เคลื่อนจากต้นคลิป แล้วค้างไว้จนจบคลิป", "Moves from the clip's start, then holds to its end"), style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
        }
    }
}

/**
 * Where a main clip sits in the frame, keyed like a picture on top. It starts at timeline second [start] in a
 * [cw]x[ch] frame; [t] is the playhead, seconds from that start.
 */
@Composable
fun ClipKeySections(
    clip: VClip, start: Double, t: Double, cw: Int, ch: Int,
    onPreview: ((VClip) -> VClip) -> Unit, onChange: ((VClip) -> VClip) -> Unit, onSeek: (Double) -> Unit,
) {
    val track = clip.track(start, cw, ch)
    KeySections(track, t, { o -> onPreview { it.fromTrack(o, cw, ch) } }, { o -> onChange { it.fromTrack(o, cw, ch) } }, onSeek, lockable = false)
    if (clip.keys.isNotEmpty()) {
        TextButton(onClick = { onChange { it.copy(keys = emptyList(), keyed = false, draft = null) } }, modifier = Modifier.padding(start = 8.dp)) {
            Text(tr("กลับเต็มเฟรม", "Fill the frame again"))
        }
    }
}

/** Look of a text overlay. [onPreview] while typing or dragging, [onChange] for a finished change. */
@Composable
fun TextSection(spec: TextSpec, art: OverlayArt, onPreview: (TextSpec) -> Unit, onChange: (TextSpec) -> Unit, onAddFont: () -> Unit) {
    PanelSection(tr("ข้อความ", "Text")) {
        var draft by remember(spec.text) { mutableStateOf(spec.text) }
        var focused by remember { mutableStateOf(false) }
        OutlinedTextField(
            draft, { draft = it; onPreview(spec.copy(text = it)) },
            modifier = Modifier.fillMaxWidth().onFocusChanged { if (focused && !it.isFocused) onChange(spec.copy(text = draft)); focused = it.isFocused },
            minLines = 2, maxLines = 6, textStyle = MaterialTheme.typography.bodyLarge,
        )
    }
    PanelSection(tr("ฟอนต์", "Font")) {
        var open by remember { mutableStateOf(false) }
        Box {
            Row(
                Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(8.dp)).background(Palette.ground).clickable { open = true }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(spec.font, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp), tint = Palette.textDim)
            }
            if (open) FontPicker(spec.font, art, { name -> open = false; onChange(spec.copy(font = name)) }, { open = false; onAddFont() }, { open = false })
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberField(tr("ขนาด", "Size"), spec.size, { v -> onPreview(spec.copy(size = v)) }, { v -> onChange(spec.copy(size = v)) }, Modifier.weight(1f), min = 8f, max = 600f)
            Gap(6)
            ToolButton(Icons.Outlined.FormatBold, tr("ตัวหนา", "Bold"), { onChange(spec.copy(bold = !spec.bold)) }, selected = spec.bold)
            ToolButton(Icons.Outlined.FormatItalic, tr("ตัวเอียง", "Italic"), { onChange(spec.copy(italic = !spec.italic)) }, selected = spec.italic)
        }
        Spacer(Modifier.height(6.dp))
        Row {
            ToolButton(Icons.AutoMirrored.Outlined.FormatAlignLeft, tr("ชิดซ้าย", "Align left"), { onChange(spec.copy(align = ALIGN_LEFT)) }, selected = spec.align == ALIGN_LEFT)
            ToolButton(Icons.Outlined.FormatAlignCenter, tr("กึ่งกลาง", "Centre"), { onChange(spec.copy(align = ALIGN_CENTER)) }, selected = spec.align == ALIGN_CENTER)
            ToolButton(Icons.AutoMirrored.Outlined.FormatAlignRight, tr("ชิดขวา", "Align right"), { onChange(spec.copy(align = ALIGN_RIGHT)) }, selected = spec.align == ALIGN_RIGHT)
        }
    }
    PanelSection(tr("สีตัวอักษร", "Text colour")) { ColorRow(spec.color, { onChange(spec.copy(color = it)) }) }
    PanelSection(tr("ขอบตัวอักษร", "Outline")) {
        NumberField(tr("หนา", "Width"), spec.stroke, { v -> onPreview(spec.copy(stroke = v)) }, { v -> onChange(spec.copy(stroke = v)) }, Modifier.fillMaxWidth(), min = 0f, max = 60f)
        Spacer(Modifier.height(8.dp))
        ColorRow(spec.strokeColor, { onChange(spec.copy(strokeColor = it, stroke = if (spec.stroke == 0f) spec.size * .06f else spec.stroke)) })
    }
    PanelSection(tr("พื้นหลังข้อความ", "Text background")) { ColorRow(spec.bg, { onChange(spec.copy(bg = it)) }, clearLabel = tr("ไม่มี", "None")) }
}

/** Names of the entrance and exit effects, in [ANIM_NONE]..[ANIM_ELASTIC] order. */
@Composable
fun effectNames() = listOf(
    tr("ไม่มี", "None"), tr("จาง", "Fade"), tr("เลื่อนขึ้น", "Slide up"), tr("เด้ง", "Pop"), tr("กวาด", "Wipe"), tr("พิมพ์ทีละตัว", "Typewriter"),
    tr("ซูมเข้า", "Zoom in"), tr("ซูมออก", "Zoom out"), tr("หมุนเข้า", "Spin"), tr("ตกกระเด้ง", "Drop"), tr("จากซ้าย", "From left"),
    tr("จากขวา", "From right"), tr("พลิก", "Flip"), tr("แกว่งลง", "Swing"), tr("ยืดหยุ่น", "Elastic"),
)

/**
 * Entrance and exit effects ([animIn], [animOut], each [animDur] seconds), every one shown moving on its tile.
 * The typewriter is offered only for a text ([typing]).
 */
@Composable
fun EffectSection(animIn: Int, animOut: Int, animDur: Float, typing: Boolean, onChange: (Int, Int, Float) -> Unit) {
    val names = effectNames()
    var side by remember { mutableStateOf(0) }
    val ids = (0 until ANIM_COUNT).filter { typing || it != ANIM_TYPE }
    PanelSection(tr("ท่าเข้า-ออก", "In and out")) {
        ChoiceRow("", listOf(tr("ตอนขึ้น", "In"), tr("ตอนหาย", "Out")), side) { side = it }
        Spacer(Modifier.height(8.dp))
        DemoGrid(ids, names, if (side == 0) animIn else animOut, { k -> if (side == 0) onChange(k, animOut, animDur) else onChange(animIn, k, animDur) }) { k, s ->
            // in over .8 s, then held; an exit plays it backwards
            val q = (s % 1.8 / .8).toFloat().coerceIn(0f, 1f)
            val d = size.height * .56f
            demoItem(animFx(k, if (side == 0) q else 1f - q, d, d), d)
        }
    }
    if (animIn != ANIM_NONE || animOut != ANIM_NONE) {
        PanelSection(tr("ความยาวท่า", "Effect length")) {
            NumberField(tr("วินาที", "Sec"), animDur, { v -> onChange(animIn, animOut, v) }, { v -> onChange(animIn, animOut, v) }, Modifier.fillMaxWidth(), suffix = "s", step = .02f, min = .1f, max = 5f, decimals = 2)
        }
    }
}

/** Names of the loop motions, in [LOOP_NONE]..[LOOP_RAINBOW] order. */
@Composable
fun motionNames() = listOf(
    tr("ไม่ขยับ", "Still"), tr("เด้ง", "Bounce"), tr("หมุน", "Spin"), tr("เต้นตุบ", "Pulse"), tr("ส่าย", "Wiggle"), tr("ลอย", "Float"),
    tr("สั่น", "Shake"), tr("แกว่ง", "Swing"), tr("กะพริบ", "Blink"), tr("เยลลี่", "Jelly"), tr("โยกซ้ายขวา", "Sway"),
    tr("หัวใจเต้น", "Heartbeat"), tr("วนเป็นวง", "Orbit"), tr("ทาดา", "Tada"), tr("พลิกวน", "Flip"), tr("แฟลช", "Flash"), tr("สีรุ้ง", "Rainbow"),
)

/** Names of the camera moves, in [MOVE_NONE]..[MOVE_SHAKE] order. */
@Composable
fun moveNames() = listOf(
    tr("ไม่มี", "None"), tr("ค่อยๆ ซูมเข้า", "Push in"), tr("ค่อยๆ ซูมออก", "Pull out"), tr("แพนซ้าย", "Pan left"), tr("แพนขวา", "Pan right"),
    tr("แพนขึ้น", "Pan up"), tr("แพนลง", "Pan down"), tr("ซูมกระแทก", "Punch in"), tr("กล้องสั่น", "Camera shake"),
)

/** Tiles in rows of three, each playing [demo] (given its id and the seconds gone by), [selected] outlined. */
@Composable
private fun DemoGrid(ids: List<Int>, names: List<String>, selected: Int, onPick: (Int) -> Unit, demo: DrawScope.(Int, Double) -> Unit) {
    val time = clockSeconds()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in ids.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (k in row) {
                val on = k == selected
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (on) Palette.accent.copy(alpha = .14f) else Palette.raised)
                        .border(1.5.dp, if (on) Palette.accent else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable { onPick(k) }.padding(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(5.dp))) { demo(k, time.value) }
                    Spacer(Modifier.height(4.dp))
                    Text(names[k], style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (on) Palette.accent else Palette.text)
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** A [d]-sized square in the middle of a tile, moved as [m] says. */
private fun DrawScope.demoItem(m: Motion, d: Float) {
    val pivot = Offset(size.width / 2, size.height / 2)
    val tint = if (m.hue != 0f) Color.hsv(m.hue * 180f % 360f, .65f, 1f) else Palette.accent
    withTransform({
        translate(m.dx, m.dy)
        if (m.turn != 0f) rotate(m.turn, if (m.fromTop) Offset(pivot.x, pivot.y - d / 2) else pivot)
        scale(m.sx, m.sy, pivot)
    }) {
        clipRect(pivot.x - d / 2, 0f, pivot.x - d / 2 + d * m.reveal, size.height) {
            drawRoundRect(tint, Offset(pivot.x - d / 2, pivot.y - d / 2), Size(d, d), CornerRadius(d * .2f), alpha = m.alpha.coerceIn(0f, 1f))
        }
    }
}

/** A camera move [move] over the transition cards, [t] seconds in, a zoom or a pan taking three seconds. */
private fun DrawScope.demoMove(move: Int, t: Double) {
    val m = moveMotion(move, t, 3.0, size.width, size.height)
    val mid = Offset(size.width / 2, size.height / 2)
    withTransform({
        translate(m.dx, m.dy)
        if (m.turn != 0f) rotate(m.turn, mid)
        scale(m.sx, m.sy, mid)
    }) { cardA() }
}

/** Seconds since this was first shown, counted on every frame; for moving previews. */
@Composable
fun clockSeconds(): State<Double> = produceState(0.0) {
    val start = withFrameNanos { it }
    while (true) withFrameNanos { value = (it - start) / 1e9 }
}

/** Plays loop motion [loop] on this element, [time] seconds in (read only while drawing, so only the layer redraws). */
fun Modifier.looping(loop: Int, time: State<Double>): Modifier = if (loop == LOOP_NONE) this else graphicsLayer {
    val m = loopMotion(loop, time.value, size.width, size.height)
    translationX = m.dx
    translationY = m.dy
    rotationZ = m.turn
    scaleX = m.sx
    scaleY = m.sy
    alpha = m.alpha
    transformOrigin = if (m.fromTop) TransformOrigin(.5f, 0f) else TransformOrigin.Center
}

/** The motion an item repeats the whole time it shows, each tile playing it, and how fast it goes. */
@Composable
fun MotionSection(o: Overlay, onChange: (Overlay) -> Unit) {
    PanelSection(tr("ท่าวนซ้ำ", "Repeating motion")) {
        DemoGrid((0 until LOOP_COUNT).toList(), motionNames(), o.loop, { onChange(o.copy(loop = it)) }) { k, s ->
            val d = size.height * .5f
            demoItem(loopMotion(k, s, d, d), d)
        }
    }
    if (o.loop != LOOP_NONE) {
        PanelSection(tr("ความเร็ว", "Speed")) {
            NumberField(tr("รอบ/วินาที", "Rounds/s"), o.loopSpeed, { v -> onChange(o.copy(loopSpeed = v)) }, { v -> onChange(o.copy(loopSpeed = v)) }, Modifier.fillMaxWidth(), step = .1f, min = .1f, max = 5f, decimals = 1)
        }
    }
}

/** An overlay's basics: [head] (a sticker's colour), when it shows, ungrouping and deleting. Its look and motion are tools of their own. */
@Composable
fun OverlayPanel(
    o: Overlay,
    onPreview: (Overlay) -> Unit,
    onChange: (Overlay) -> Unit,
    onUngroup: () -> Unit,
    onDelete: () -> Unit,
    head: @Composable () -> Unit,
) {
    Title(o.name, if (o.group != null) tr("กลุ่มจากโปรเจกต์รูปภาพ", "Group from an image project") else "")
    head()
    PanelSection(tr("ช่วงเวลา", "Timing")) {
        Row {
            NumberField(tr("เริ่ม", "Start"), o.at.toFloat(), { v -> onPreview(o.copy(at = v.toDouble())) }, { v -> onChange(o.copy(at = v.toDouble())) }, Modifier.weight(1f), suffix = "s", step = .05f, min = 0f, decimals = 2)
            Gap(8)
            NumberField(tr("นาน", "Dur"), o.length.toFloat(), { v -> onPreview(o.copy(length = v.toDouble())) }, { v -> onChange(o.copy(length = v.toDouble())) }, Modifier.weight(1f), suffix = "s", step = .05f, min = .1f, decimals = 2)
        }
    }
    ToolHint()
    PanelDivider()
    if (o.group != null) {
        TextButton(onClick = onUngroup, modifier = Modifier.padding(start = 8.dp, top = 8.dp)) {
            Icon(Icons.AutoMirrored.Outlined.CallSplit, null, Modifier.size(17.dp))
            Gap(6)
            Text(tr("แยกกลุ่มเป็นรูปย่อย", "Ungroup into pictures"))
        }
    }
    DeleteButton(tr("ลบชิ้นนี้", "Delete"), onDelete)
}

/** A key held to be pasted onto another key, of any overlay or main clip. */
private var keyClipboard by mutableStateOf<Key?>(null)

/** Ready-made custom eases: name and the curve's two handles. */
@Composable
private fun easePresets() = listOf(
    tr("นุ่มนวล", "Smooth") to listOf(.25f, .1f, .25f, 1f),
    tr("พุ่งแล้วช้า", "Fast out") to listOf(.16f, 1f, .3f, 1f),
    tr("เลยแล้วกลับ", "Overshoot") to listOf(.34f, 1.56f, .64f, 1f),
    tr("ถอยก่อนไป", "Anticipate") to listOf(.36f, -.4f, .66f, 1f),
)

/**
 * Keyframes of [o] (also a main clip seen as an overlay) at [t] seconds from its start: the keys, copy and paste,
 * moving every key at once, then position, size, rotation, opacity, flips and the easing between keys.
 * [lockable]: whether the size can be unlocked from its shape.
 */
@Composable
fun KeySections(o: Overlay, t: Double, onPreview: (Overlay) -> Unit, onChange: (Overlay) -> Unit, onSeek: (Double) -> Unit, lockable: Boolean) {
    val inside = t >= 0 && t <= o.length
    val rt = t.coerceIn(0.0, o.length)
    val k = o.stateAt(rt)
    fun prev(f: (Key) -> Key) = onPreview(o.edit(rt, f))
    fun set(f: (Key) -> Key) = onChange(o.edit(rt, f))
    PanelSection(tr("คีย์เฟรม", "Keyframes")) {
        val at = o.keyAt(rt)
        // a change made between keys waits here until it is kept as a key
        val waiting = o.animated && at < 0 && o.draft != null && abs(o.draft.t - rt) < 1 / 120.0
        Row(verticalAlignment = Alignment.CenterVertically) {
            ToolButton(Icons.Outlined.ChevronLeft, tr("คีย์ก่อนหน้า", "Previous key"), { o.keys.lastOrNull { it.t < rt - 1e-3 }?.let { onSeek(o.at + it.t) } })
            ToolButton(Icons.Outlined.AddCircleOutline, tr("เพิ่มคีย์ที่เส้นเวลา", "Add key at playhead"), { onChange(o.addKey(rt)) }, enabled = inside && (!o.animated || at < 0), selected = waiting)
            ToolButton(Icons.Outlined.RemoveCircleOutline, tr("ลบคีย์นี้", "Remove this key"), { onChange(o.removeKey(rt)) }, enabled = at >= 0 && o.animated)
            ToolButton(Icons.Outlined.ChevronRight, tr("คีย์ถัดไป", "Next key"), { o.keys.firstOrNull { it.t > rt + 1e-3 }?.let { onSeek(o.at + it.t) } })
            ToolButton(Icons.Outlined.ContentCopy, tr("คัดลอกตำแหน่งนี้", "Copy this key"), { keyClipboard = k })
            val held = keyClipboard
            ToolButton(Icons.Outlined.ContentPaste, tr("วางตำแหน่งที่คัดลอกไว้", "Paste the copied key"), {
                if (held != null) {
                    val pasted = o.edit(rt) { it.copy(x = held.x, y = held.y, w = held.w, h = held.h, rotation = held.rotation, opacity = held.opacity, flipH = held.flipH, flipV = held.flipV) }
                    // between keys the pasted place becomes a key of its own
                    onChange(if (o.animated) pasted.addKey(rt) else pasted)
                }
            }, enabled = inside && held != null)
        }
        Gap(4)
        Text(
            if (!o.animated) tr("ภาพนิ่ง · กด + เพื่อเริ่มทำคีย์เฟรม", "Still · press + to start keyframes")
            else if (waiting) tr("ยังไม่บันทึก · กด + เพื่อเก็บตำแหน่งนี้เป็นคีย์", "Not kept yet · press + to keep this as a key")
            else if (at >= 0) tr("อยู่ที่คีย์ ${at + 1} จาก ${o.keys.size} · ลากรูปเพื่อแก้คีย์นี้", "On key ${at + 1} of ${o.keys.size} · drag to change it")
            else tr("ระหว่างคีย์ · ลากรูปแล้วกด + เพื่อเพิ่มคีย์", "Between keys · drag, then press + to add a key"),
            style = MaterialTheme.typography.bodySmall, color = if (waiting) Palette.accent else Palette.textFaint,
        )
        // every key: when it is and what it holds; click one to go there
        if (o.animated) {
            Gap(6)
            // every key earlier or later together, staying inside the item
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("เลื่อนทุกคีย์", "Move all keys"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim, modifier = Modifier.weight(1f))
                for (d in listOf(-.1, .1)) {
                    val fits = o.keys.first().t + d >= -1e-9 && o.keys.last().t + d <= o.length + 1e-9
                    TextButton(onClick = { onChange(o.copy(keys = o.keys.map { it.copy(t = it.t + d) }, draft = null)) }, enabled = fits) {
                        Text(if (d < 0) tr("−0.1 วิ", "−0.1 s") else tr("+0.1 วิ", "+0.1 s"))
                    }
                }
            }
            o.keys.forEachIndexed { i, key ->
                val on = i == at
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (on) Palette.accent.copy(alpha = .16f) else Palette.ground.copy(alpha = 0f))
                        .clickable { onSeek(o.at + key.t) }.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("◆", color = if (on) Palette.accent else KeyColor, style = MaterialTheme.typography.bodySmall)
                    Gap(6)
                    Text(tr("คีย์ ${i + 1}", "Key ${i + 1}"), style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(44.dp))
                    Text(fmtTime(o.at + key.t), style = MaterialTheme.typography.bodySmall, color = Palette.textDim, modifier = Modifier.width(52.dp))
                    Text(
                        "X ${key.x.roundToInt()}  Y ${key.y.roundToInt()}  ${tr("กว้าง", "W")} ${key.w.roundToInt()}" + (if (key.rotation != 0f) "  ${key.rotation.roundToInt()}°" else ""),
                        style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    PanelSection(tr("ตำแหน่ง", "Position")) {
        Row {
            NumberField("X", k.x, { v -> prev { it.copy(x = v) } }, { v -> set { it.copy(x = v) } }, Modifier.weight(1f))
            Gap(8)
            NumberField("Y", k.y, { v -> prev { it.copy(y = v) } }, { v -> set { it.copy(y = v) } }, Modifier.weight(1f))
        }
    }
    PanelSection(tr("ขนาด", "Size")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val ratio = k.h / k.w
            fun withW(c: Key, v: Float) = if (o.lockRatio) c.copy(w = v, h = v * ratio) else c.copy(w = v)
            fun withH(c: Key, v: Float) = if (o.lockRatio) c.copy(h = v, w = v / ratio) else c.copy(h = v)
            NumberField(tr("กว้าง", "W"), k.w, { v -> prev { withW(it, v) } }, { v -> set { withW(it, v) } }, Modifier.weight(1f), min = 1f)
            if (lockable) ToolButton(
                if (o.lockRatio) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                if (o.lockRatio) tr("ปลดล็อกสัดส่วน", "Unlock proportions") else tr("ล็อกสัดส่วน", "Lock proportions"),
                { onChange(o.copy(lockRatio = !o.lockRatio)) }, selected = o.lockRatio,
            ) else Gap(8)
            NumberField(tr("สูง", "H"), k.h, { v -> prev { withH(it, v) } }, { v -> set { withH(it, v) } }, Modifier.weight(1f), min = 1f)
        }
    }
    PanelSection(tr("หมุนและความโปร่งใส", "Rotation and opacity")) {
        Row {
            NumberField(tr("หมุน", "Rot"), k.rotation, { v -> prev { it.copy(rotation = v) } }, { v -> set { it.copy(rotation = v) } }, Modifier.weight(1f), suffix = "°", decimals = 1, step = .5f)
            Gap(8)
            NumberField(tr("ทึบ", "Op"), k.opacity * 100f, { v -> prev { it.copy(opacity = v / 100f) } }, { v -> set { it.copy(opacity = v / 100f) } }, Modifier.weight(1f), suffix = "%", min = 0f, max = 100f, step = .5f)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ToolButton(Icons.Outlined.Flip, tr("พลิกแนวนอน", "Flip horizontally"), { set { it.copy(flipH = !it.flipH) } }, selected = k.flipH)
            Text(tr("พลิกซ้าย-ขวา", "Flip H"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
            Gap(12)
            Box(Modifier.rotate(90f)) { ToolButton(Icons.Outlined.Flip, tr("พลิกแนวตั้ง", "Flip vertically"), { set { it.copy(flipV = !it.flipV) } }, selected = k.flipV) }
            Text(tr("พลิกบน-ล่าง", "Flip V"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
        }
    }
    // easing belongs to the key a segment starts from
    val from = o.keys.indexOfLast { it.t <= rt + 1 / 120.0 }
    if (o.keys.size > 1 && from >= 0 && from < o.keys.size - 1) {
        val key = o.keys[from]
        fun setKey(f: (Key) -> Key, commit: Boolean) {
            val next = o.copy(keys = o.keys.mapIndexed { i, c -> if (i == from) f(c) else c })
            if (commit) onChange(next) else onPreview(next)
        }
        PanelDivider()
        PanelSection(tr("การเคลื่อนไหว (คีย์ ${from + 1} → ${from + 2})", "Easing (key ${from + 1} → ${from + 2})")) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ChoiceRow("", listOf(tr("คงที่", "Linear"), tr("เร่ง", "In"), tr("ผ่อน", "Out")), if (key.ease <= EASE_OUT) key.ease else -1) { e -> setKey({ it.copy(ease = e) }, true) }
                ChoiceRow("", listOf(tr("เร่งแล้วผ่อน", "In-out"), tr("กำหนดเอง", "Custom")), if (key.ease == EASE_IN_OUT) 0 else if (key.ease == EASE_CUSTOM) 1 else -1) { e ->
                    setKey({ it.copy(ease = if (e == 0) EASE_IN_OUT else EASE_CUSTOM) }, true)
                }
                val presets = easePresets()
                val chosen = if (key.ease != EASE_CUSTOM) -1 else presets.indexOfFirst { (_, c) -> abs(c[0] - key.c1x) + abs(c[1] - key.c1y) + abs(c[2] - key.c2x) + abs(c[3] - key.c2y) < 1e-3f }
                Chips(presets.map { it.first }, chosen) { i ->
                    val c = presets[i].second
                    setKey({ it.copy(ease = EASE_CUSTOM, c1x = c[0], c1y = c[1], c2x = c[2], c2y = c[3]) }, true)
                }
                if (key.ease == EASE_CUSTOM) {
                    BezierEditor(key, onPreview = { f -> setKey(f, false) }, onCommit = { f -> setKey(f, true) })
                    Row {
                        NumberField("x1", key.c1x, { v -> setKey({ it.copy(c1x = v) }, false) }, { v -> setKey({ it.copy(c1x = v) }, true) }, Modifier.weight(1f), step = .01f, min = 0f, max = 1f, decimals = 2)
                        Gap(6)
                        NumberField("y1", key.c1y, { v -> setKey({ it.copy(c1y = v) }, false) }, { v -> setKey({ it.copy(c1y = v) }, true) }, Modifier.weight(1f), step = .01f, min = -1f, max = 2f, decimals = 2)
                    }
                    Row {
                        NumberField("x2", key.c2x, { v -> setKey({ it.copy(c2x = v) }, false) }, { v -> setKey({ it.copy(c2x = v) }, true) }, Modifier.weight(1f), step = .01f, min = 0f, max = 1f, decimals = 2)
                        Gap(6)
                        NumberField("y2", key.c2y, { v -> setKey({ it.copy(c2y = v) }, false) }, { v -> setKey({ it.copy(c2y = v) }, true) }, Modifier.weight(1f), step = .01f, min = -1f, max = 2f, decimals = 2)
                    }
                }
            }
        }
    }
}

/** Drag the two handles to shape a custom ease curve. */
@Composable
private fun BezierEditor(key: Key, onPreview: ((Key) -> Key) -> Unit, onCommit: ((Key) -> Key) -> Unit) {
    val keyNow by rememberUpdatedState(key)
    Canvas(
        Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(8.dp)).background(Palette.ground)
            .pointerInput(Unit) {
                val pad = 18.dp.toPx()
                fun toUnit(p: Offset) = Offset(((p.x - pad) / (size.width - pad * 2)).coerceIn(0f, 1f), (1f - (p.y - pad) / (size.height - pad * 2)).coerceIn(-1f, 2f))
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val k = keyNow
                    val u = toUnit(down.position)
                    val first = (Offset(k.c1x, k.c1y) - u).getDistance() <= (Offset(k.c2x, k.c2y) - u).getDistance()
                    var last: (Key) -> Key = { it }
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        val q = toUnit(c.position)
                        last = if (first) { it -> it.copy(c1x = q.x, c1y = q.y) } else { it -> it.copy(c2x = q.x, c2y = q.y) }
                        onPreview(last)
                    }
                    onCommit(last)
                }
            },
    ) {
        val pad = 18.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        fun pt(x: Float, y: Float) = Offset(pad + x * w, pad + (1 - y) * h)
        drawRect(Palette.line, pt(0f, 1f), androidx.compose.ui.geometry.Size(w, h), style = Stroke(1f))
        val curve = Path().apply {
            moveTo(pt(0f, 0f).x, pt(0f, 0f).y)
            for (i in 1..40) { val u = i / 40f; val p = pt(u, eased(key, u)); lineTo(p.x, p.y) }
        }
        drawLine(Palette.textFaint, pt(0f, 0f), pt(key.c1x, key.c1y), 1.5f)
        drawLine(Palette.textFaint, pt(1f, 1f), pt(key.c2x, key.c2y), 1.5f)
        drawPath(curve, Palette.accent, style = Stroke(2.5f))
        for (p in listOf(pt(key.c1x, key.c1y), pt(key.c2x, key.c2y))) {
            drawCircle(Color.White, 6.dp.toPx(), p)
            drawCircle(Palette.accent, 6.dp.toPx(), p, style = Stroke(2f))
        }
    }
}

/** Height on the speed graph (0..1) of speed [v]: 0.1x at the bottom, 1x in the middle, 10x at the top. */
private fun speedY(v: Float) = (log10(v) + 1f) / 2f
private fun speedOf(y: Float) = 10f.pow(y * 2f - 1f).coerceIn(SPEED_MIN, SPEED_MAX)

/** How fast the clip plays along its length: drag the points, click empty space to add one. */
@Composable
private fun SpeedCurveEditor(clip: VClip, onPreview: ((VClip) -> VClip) -> Unit, onChange: ((VClip) -> VClip) -> Unit) {
    val now by rememberUpdatedState(clip.curve)
    // a drag always edits the clip shown now, even after another clip was picked
    val preview by rememberUpdatedState(onPreview)
    val change by rememberUpdatedState(onChange)
    var picked by remember(clip.id) { mutableStateOf(-1) }
    Canvas(
        Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(8.dp)).background(Palette.ground)
            .pointerInput(clip.id) {
                val pad = 14.dp.toPx()
                fun unit(o: Offset) = Offset(((o.x - pad) / (size.width - pad * 2)).coerceIn(0f, 1f), (1f - (o.y - pad) / (size.height - pad * 2)).coerceIn(0f, 1f))
                fun spot(p: SpeedPt) = Offset(pad + p.p * (size.width - pad * 2), pad + (1f - speedY(p.v)) * (size.height - pad * 2))
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var pts = now
                    var i = pts.indices.minByOrNull { (spot(pts[it]) - down.position).getDistance() } ?: return@awaitEachGesture
                    if ((spot(pts[i]) - down.position).getDistance() > 16.dp.toPx()) {
                        val u = unit(down.position)
                        val at = pts.indexOfFirst { it.p > u.x }
                        if (at <= 0) return@awaitEachGesture
                        pts = pts.toMutableList().apply { add(at, SpeedPt(u.x, speedOf(u.y))) }
                        i = at
                        val added = pts
                        preview { it.copy(curve = added) }
                    }
                    picked = i
                    var moved = pts
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        val u = unit(c.position)
                        // the ends stay at the ends; others stay between their neighbours
                        val p = if (i == 0) 0f else if (i == pts.size - 1) 1f else u.x.coerceIn(pts[i - 1].p + .01f, pts[i + 1].p - .01f)
                        moved = pts.toMutableList().also { it[i] = SpeedPt(p, speedOf(u.y)) }
                        val m = moved
                        preview { it.copy(curve = m) }
                    }
                    val m = moved
                    change { it.copy(curve = m) }
                }
            },
    ) {
        val pad = 14.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        fun pt(p: Float, v: Float) = Offset(pad + p * w, pad + (1f - speedY(v)) * h)
        for (v in listOf(.25f, .5f, 1f, 2f, 4f)) drawLine(if (v == 1f) Palette.textFaint else Palette.line, pt(0f, v), pt(1f, v), 1f)
        val line = Path().apply {
            moveTo(pt(0f, clip.speedAtP(0f)).x, pt(0f, clip.speedAtP(0f)).y)
            for (j in 1..80) { val p = j / 80f; val o = pt(p, clip.speedAtP(p)); lineTo(o.x, o.y) }
        }
        drawPath(line, Palette.accent, style = Stroke(2.5f))
        clip.curve.forEachIndexed { j, s ->
            drawCircle(if (j == picked) Palette.accent else Color.White, 6.dp.toPx(), pt(s.p, s.v))
            drawCircle(Palette.accent, 6.dp.toPx(), pt(s.p, s.v), style = Stroke(2f))
        }
    }
    Text(tr("เส้นกลาง = ความเร็วปกติ · สูงขึ้นเร็วขึ้น (สุด 10 เท่า) ต่ำลงช้าลง · คลิกที่ว่างเพื่อเพิ่มจุด", "Middle line = normal speed · higher is faster (up to 10x), lower is slower · click empty space to add a point"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(top = 6.dp))
    val sel = clip.curve.getOrNull(picked)
    if (sel != null) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val set = { v: Float -> { c: VClip -> c.copy(curve = c.curve.mapIndexed { j, s -> if (j == picked) s.copy(v = v.coerceIn(SPEED_MIN, SPEED_MAX)) else s }) } }
            NumberField(tr("จุดนี้", "Point"), sel.v, { v -> onPreview(set(v)) }, { v -> onChange(set(v)) }, Modifier.weight(1f), suffix = "×", step = .05f, min = SPEED_MIN, max = SPEED_MAX, decimals = 2)
            if (picked > 0 && picked < clip.curve.size - 1) {
                Gap(8)
                val gone = picked
                ToolButton(Icons.Outlined.Delete, tr("ลบจุดนี้", "Delete this point"), { picked = -1; onChange { c -> c.copy(curve = c.curve.filterIndexed { j, _ -> j != gone }) } })
            }
        }
    }
}

/** Lists image projects to bring in as a group. */
@Composable
fun ImageProjectPicker(currentId: String, onClose: () -> Unit, onPick: (ProjectMeta) -> Unit) {
    val projects = remember { Store.listProjects().filter { it.type == TYPE_IMAGE && it.id != currentId } }
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.raised).padding(20.dp)) {
            Text(tr("ใส่งานจากโปรเจกต์รูปภาพ", "Insert an image project"), style = MaterialTheme.typography.titleLarge)
            Text(tr("จะเข้ามาเป็นกลุ่ม แยกกลุ่มได้ทีหลัง", "It comes in as a group you can split later"), style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
            Spacer(Modifier.height(14.dp))
            if (projects.isEmpty()) Text(tr("ยังไม่มีโปรเจกต์รูปภาพ", "No image projects yet"), color = Palette.textFaint)
            LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(projects, key = { it.id }) { p ->
                    val thumb = remember(p.id) { Store.readThumbnail(p.id)?.toImageBitmap() }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).border(1.dp, Palette.line, RoundedCornerShape(8.dp))
                            .clickable { onPick(p) }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)).background(Palette.ground), contentAlignment = Alignment.Center) {
                            thumb?.let { Image(it, null, Modifier.size(56.dp), contentScale = ContentScale.Fit) }
                        }
                        Gap(12)
                        Text(p.name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = onClose) { Text(tr("ปิด", "Close")) } }
        }
    }
}

/** A new video: pick its frame shape, then start from videos on this computer ([onFiles]) or empty ([onBlank]). */
@Composable
fun NewVideoDialog(onClose: () -> Unit, onFiles: (Triple<Int, Int, Int>) -> Unit, onBlank: (Triple<Int, Int, Int>) -> Unit) {
    var aspect by remember { mutableStateOf(-1) }
    // the shape typed for [ASPECT_CUSTOM]
    var rw by remember { mutableStateOf(4) }
    var rh by remember { mutableStateOf(5) }
    val shape = Triple(aspect, rw, rh)
    Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.padding(horizontal = 12.dp)) {
        // a phone: the shapes as a list, one under the other
        val small = maxWidth < 600.dp
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.raised).verticalScroll(rememberScrollState()).padding(if (small) 18.dp else 24.dp)) {
            Text(tr("วิดีโอใหม่", "New video"), style = MaterialTheme.typography.titleLarge)
            Text(tr("เลือกสัดส่วนภาพ แล้วเลือกว่าจะเริ่มอย่างไร", "Pick the frame shape, then how to start"), style = MaterialTheme.typography.bodyMedium, color = Palette.textDim)
            Spacer(Modifier.height(18.dp))
            val shapes = listOf(
                    Triple(ASPECT_16_9, tr("แนวนอน 16:9", "Landscape 16:9"), "YouTube"),
                    Triple(ASPECT_9_16, tr("แนวตั้ง 9:16", "Portrait 9:16"), "TikTok · Reels · Shorts"),
                    Triple(ASPECT_1_1, tr("จัตุรัส 1:1", "Square 1:1"), tr("โพสต์", "Posts")),
                    Triple(ASPECT_SOURCE, tr("ตามวิดีโอ", "Like the video"), tr("ใช้สัดส่วนวิดีโอแรก", "Its first video's shape")),
                    Triple(ASPECT_CUSTOM, tr("กำหนดเอง", "Custom"), tr("เช่น 4:5 21:9", "Such as 4:5, 21:9")),
                )
            if (small) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((a, name, use) in shapes) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(if (aspect == a) Palette.accent.copy(alpha = .12f) else Color.Transparent)
                            .border(if (aspect == a) 2.dp else 1.dp, if (aspect == a) Palette.accent else Palette.line, RoundedCornerShape(10.dp))
                            .clickable { aspect = a }.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                            if (a == ASPECT_SOURCE) Icon(Icons.Outlined.VideoLibrary, null, Modifier.size(28.dp), tint = Palette.video)
                            else {
                                val (w, h) = if (a == ASPECT_CUSTOM) ratioSize(rw, rh, 26) else frameSize(a, 26)
                                Box(Modifier.size(w.dp, h.dp).clip(RoundedCornerShape(4.dp)).background(Palette.video.copy(alpha = .25f)).border(2.dp, Palette.video, RoundedCornerShape(4.dp)))
                            }
                        }
                        Gap(14)
                        Column {
                            Text(name, style = MaterialTheme.typography.titleSmall)
                            Text(use, style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, maxLines = 1)
                        }
                    }
                }
            } else Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((a, name, use) in shapes) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                            .background(if (aspect == a) Palette.accent.copy(alpha = .12f) else Color.Transparent)
                            .border(if (aspect == a) 2.dp else 1.dp, if (aspect == a) Palette.accent else Palette.line, RoundedCornerShape(10.dp))
                            .clickable { aspect = a }.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.height(96.dp), contentAlignment = Alignment.Center) {
                            if (a == ASPECT_SOURCE) Icon(Icons.Outlined.VideoLibrary, null, Modifier.size(40.dp), tint = Palette.video)
                            else {
                                val (w, h) = if (a == ASPECT_CUSTOM) ratioSize(rw, rh, 54) else frameSize(a, 54)
                                Box(Modifier.size(w.dp, h.dp).clip(RoundedCornerShape(5.dp)).background(Palette.video.copy(alpha = .25f)).border(2.dp, Palette.video, RoundedCornerShape(5.dp)))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(name, style = MaterialTheme.typography.titleSmall)
                        Text(use, style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, maxLines = 1)
                    }
                }
            }
            if (aspect == ASPECT_CUSTOM) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.width(260.dp), verticalAlignment = Alignment.CenterVertically) {
                    NumberField(tr("กว้าง", "W"), rw.toFloat(), {}, { rw = it.toInt().coerceAtLeast(1) }, Modifier.weight(1f), min = 1f, max = 10000f)
                    Gap(8)
                    Text(":", color = Palette.textDim)
                    Gap(8)
                    NumberField(tr("สูง", "H"), rh.toFloat(), {}, { rh = it.toInt().coerceAtLeast(1) }, Modifier.weight(1f), min = 1f, max = 10000f)
                }
            }
            Spacer(Modifier.height(18.dp))
            if (small) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StartChoice(Icons.Outlined.VideoLibrary, tr("เปิดวิดีโอจากเครื่อง", "Open videos"), tr("เลือกไฟล์แล้วเริ่มตัดต่อเลย", "Pick files and start editing"), aspect >= 0, Modifier.fillMaxWidth()) { onFiles(shape) }
                StartChoice(Icons.Outlined.Add, tr("เริ่มแบบเปล่า", "Start empty"), tr("ใส่รูป วิดีโอ ข้อความทีหลัง เรียงเป็นสไลด์ได้", "Add pictures, videos, text later, like slides"), aspect >= 0, Modifier.fillMaxWidth()) { onBlank(shape) }
            } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StartChoice(Icons.Outlined.VideoLibrary, tr("เปิดวิดีโอจากเครื่อง", "Open videos"), tr("เลือกไฟล์แล้วเริ่มตัดต่อเลย", "Pick files and start editing"), aspect >= 0, Modifier.weight(1f)) { onFiles(shape) }
                StartChoice(Icons.Outlined.Add, tr("เริ่มแบบเปล่า", "Start empty"), tr("ใส่รูป วิดีโอ ข้อความทีหลัง เรียงเป็นสไลด์ได้", "Add pictures, videos, text later, like slides"), aspect >= 0, Modifier.weight(1f)) { onBlank(shape) }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = onClose) { Text(tr("ยกเลิก", "Cancel")) } }
        }
        }
    }
}

@Composable
private fun StartChoice(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, hint: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(if (enabled) Palette.ground else Palette.ground.copy(alpha = .4f))
            .clickable(enabled = enabled, onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = if (enabled) Palette.accent else Palette.textFaint)
        Gap(12)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) Palette.text else Palette.textFaint)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
        }
    }
}

/** The two cards the transition tiles play between. */
private fun DrawScope.cardA() {
    drawRect(Color(0xFF3D6BE0))
    drawCircle(Color.White.copy(alpha = .85f), size.height * .22f, Offset(size.width * .32f, size.height / 2))
}

private fun DrawScope.cardB() {
    drawRect(Color(0xFFE88A3A))
    val s = size.height * .4f
    drawRect(Color.White.copy(alpha = .85f), Offset(size.width * .68f - s / 2, size.height / 2 - s / 2), Size(s, s))
}

/**
 * The transition from the clip before into [clip]: a ready-made one (each tile plays itself) and its length.
 * [real] is the length it actually gets, at most half of either clip.
 */
@Composable
fun TransitionPanel(clip: VClip, real: Double, onPreview: ((VClip) -> VClip) -> Unit, onChange: ((VClip) -> VClip) -> Unit) {
    Title(tr("ทรานซิชั่น", "Transition"), tr("เข้าสู่ ${clip.name}", "Into ${clip.name}"))
    PanelSection(tr("แบบสำเร็จรูป", "Ready-made")) {
        DemoGrid((0 until TR_COUNT).toList(), transitionNames(), clip.trans, { k -> onChange { it.copy(trans = k) } }) { k, s ->
            // a second of change, then a pause on each side
            val q = (s % 1.6 - .3).toFloat().coerceIn(0f, 1f)
            drawTransition(k, q, size.width, size.height, { cardA() }, { cardB() })
        }
    }
    if (clip.trans != TR_NONE) {
        PanelSection(tr("ความยาว", "Length")) {
            NumberField(
                tr("วินาที", "Sec"), clip.transDur.toFloat(), { v -> onPreview { it.copy(transDur = v.toDouble()) } }, { v -> onChange { it.copy(transDur = v.toDouble()) } },
                Modifier.fillMaxWidth(), suffix = "s", step = .05f, min = .1f, max = 5f, decimals = 2,
            )
            if (real < clip.transDur - 1e-6) {
                val most = (real * 100).roundToInt() / 100.0
                Spacer(Modifier.height(6.dp))
                Text(tr("ใช้ได้ยาวสุด $most วินาที คือครึ่งหนึ่งของคลิปที่สั้นกว่า", "Runs $most s at most: half of the shorter clip"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
            }
        }
        Text(
            tr(
                "สองคลิปซ้อนกันตรงรอยต่อ วิดีโอจึงสั้นลงเท่าความยาวนี้ และคลิปถัดไปเลื่อนมาเร็วขึ้น ส่วนข้อความ ไอคอน เสียง และซับอยู่ที่เดิม",
                "The two clips overlap at the join, so the video gets shorter by this much and the clips after it come earlier; text, icons, sounds and subtitles stay where they are.",
            ),
            style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}

/**
 * Ready-made filters of a picture or video, shown on [sample] (its picture, when there is one), with how strong.
 * [onPreview] while a slider moves, [onChange] once let go.
 */
@Composable
fun FilterSection(look: Look, sample: ImageBitmap?, onPreview: (Look) -> Unit, onChange: (Look) -> Unit) {
    val names = filterNames()
    PanelSection(tr("ฟิลเตอร์", "Filter")) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in (0 until FILTER_COUNT).chunked(4)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in row) {
                    val on = k == look.filter
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (on) Palette.accent.copy(alpha = .14f) else Palette.raised)
                            .border(1.5.dp, if (on) Palette.accent else Color.Transparent, RoundedCornerShape(8.dp))
                            .clickable { onChange(look.copy(filter = k, strength = if (k == look.filter) look.strength else 1f)) }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Canvas(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(5.dp)).background(Color.Black)) {
                            val tile = Look(filter = k)
                            if (sample != null) drawFitted(sample, size.width, size.height, tile)
                            else {
                                // no picture yet: a colourful card shows what the filter does
                                drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), androidx.compose.ui.graphics.Paint().apply { colorFilter = tile.colorFilter() })
                                cardA()
                                drawContext.canvas.restore()
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(names[k], style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (on) Palette.accent else Palette.text)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (look.filter != FILTER_NONE) {
            Spacer(Modifier.height(8.dp))
            LookSlider(tr("ความแรง", "Strength"), look.strength, 0f, 1f, { v -> onPreview(look.copy(strength = v)) }, { v -> onChange(look.copy(strength = v)) })
        }
    }
}

/**
 * Chroma key: the colour of a green (or blue, or any) backdrop taken out. [sample] (the picture, when there is
 * one) shows the result over a checkerboard, and a tap on it takes the colour there.
 */
@Composable
fun ChromaSection(look: Look, sample: ImageBitmap?, onPreview: (Look) -> Unit, onChange: (Look) -> Unit) {
    val mode = if (look.keyColor == 0L) 0 else if (look.keyColor == KEY_GREEN) 1 else if (look.keyColor == KEY_BLUE) 2 else 3
    PanelSection(tr("สีฉากหลังที่จะลบ", "Backdrop colour to take out")) {
        Chips(listOf(tr("ปิด", "Off"), tr("ฉากเขียว", "Green"), tr("ฉากน้ำเงิน", "Blue"), tr("เลือกจากภาพ", "From picture")), mode) { m ->
            // turning it off puts the range and edge back too, so the clip is plain again
            if (m == 0) onChange(look.copy(keyColor = 0L, keyRange = KEY_RANGE, keySoft = KEY_SOFT))
            else if (m == 1) onChange(look.copy(keyColor = KEY_GREEN))
            else if (m == 2) onChange(look.copy(keyColor = KEY_BLUE))
            else if (mode == 0) onChange(look.copy(keyColor = KEY_GREEN))
        }
        if (sample != null) {
            Spacer(Modifier.height(10.dp))
            Canvas(
                Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(8.dp))
                    .pointerInput(sample, look) {
                        detectTapGestures { p ->
                            val s = min(size.width.toFloat() / sample.width, size.height.toFloat() / sample.height)
                            val x = ((p.x - (size.width - sample.width * s) / 2) / s).roundToInt()
                            val y = ((p.y - (size.height - sample.height * s) / 2) / s).roundToInt()
                            if (x >= 0 && y >= 0 && x < sample.width && y < sample.height) onChange(look.copy(keyColor = averageAt(sample, x, y)))
                        }
                    },
            ) {
                // a checkerboard shows where it went clear
                val cell = 8.dp.toPx()
                for (i in 0..(size.width / cell).toInt()) for (j in 0..(size.height / cell).toInt()) {
                    drawRect(if ((i + j) % 2 == 0) Color(0xFF3A3D44) else Color(0xFF2A2C31), Offset(i * cell, j * cell), Size(cell, cell))
                }
                drawFitted(sample, size.width, size.height, look)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (look.keyColor != 0L) {
                    Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(Color(look.keyColor)).border(1.dp, Palette.line, RoundedCornerShape(4.dp)))
                    Gap(8)
                }
                Text(tr("แตะภาพตรงฉากหลังเพื่อเลือกสีที่จะลบ", "Tap the backdrop in the picture to take its colour"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
            }
        }
    }
    if (look.keyColor != 0L) {
        PanelSection(tr("ความละเอียด", "Fine-tuning")) {
            LookSlider(tr("ช่วงสี", "Range"), look.keyRange, 0f, KEY_RANGE, { v -> onPreview(look.copy(keyRange = v)) }, { v -> onChange(look.copy(keyRange = v)) })
            LookSlider(tr("ขอบนุ่ม", "Soft edge"), look.keySoft, 0f, KEY_SOFT, { v -> onPreview(look.copy(keySoft = v)) }, { v -> onChange(look.copy(keySoft = v)) })
            Text(
                tr("ฉากหลังยังเหลือ: เพิ่มช่วงสี · ตัวคนหายไปด้วย: ลดช่วงสี", "Backdrop still showing: more range · the subject going too: less range"),
                style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** The average colour of the few pixels round [x],[y] of [img], so one odd pixel doesn't decide it. */
private fun averageAt(img: ImageBitmap, x: Int, y: Int): Long {
    val x0 = (x - 2).coerceAtLeast(0)
    val y0 = (y - 2).coerceAtLeast(0)
    val w = minOf(5, img.width - x0)
    val h = minOf(5, img.height - y0)
    val px = IntArray(w * h)
    img.readPixels(px, x0, y0, w, h)
    var r = 0
    var g = 0
    var b = 0
    for (c in px) { r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF }
    val n = px.size.coerceAtLeast(1)
    return 0xFF000000L or ((r / n).toLong() shl 16) or ((g / n).toLong() shl 8) or (b / n).toLong()
}

/** Light and colour of a picture or video, a slider each. [onPreview] while a slider moves, [onChange] once let go. */
@Composable
fun AdjustSection(look: Look, onPreview: (Look) -> Unit, onChange: (Look) -> Unit) {
    PanelSection(tr("ปรับแสงและสี", "Light and colour")) {
        val rows = listOf<Triple<String, Float, (Look, Float) -> Look>>(
            Triple(tr("ความสว่าง", "Brightness"), look.brightness) { l, v -> l.copy(brightness = v) },
            Triple(tr("แสง", "Exposure"), look.exposure) { l, v -> l.copy(exposure = v) },
            Triple(tr("คอนทราสต์", "Contrast"), look.contrast) { l, v -> l.copy(contrast = v) },
            Triple(tr("ความอิ่มสี", "Saturation"), look.saturation) { l, v -> l.copy(saturation = v) },
            Triple(tr("อุณหภูมิสี", "Temperature"), look.temperature) { l, v -> l.copy(temperature = v) },
            Triple(tr("โทนเขียว-ม่วง", "Tint"), look.tint) { l, v -> l.copy(tint = v) },
            Triple(tr("เฉดสี", "Hue"), look.hue) { l, v -> l.copy(hue = v) },
        )
        for ((label, value, set) in rows) LookSlider(label, value, -1f, 0f, { v -> onPreview(set(look, v)) }, { v -> onChange(set(look, v)) })
        LookSlider(tr("ซีดจาง", "Fade"), look.fade, 0f, 0f, { v -> onPreview(look.copy(fade = v)) }, { v -> onChange(look.copy(fade = v)) })
        LookSlider(tr("ขอบมืด", "Vignette"), look.vignette, 0f, 0f, { v -> onPreview(look.copy(vignette = v)) }, { v -> onChange(look.copy(vignette = v)) })
        if (!look.plain) TextButton(onClick = { onChange(PLAIN_LOOK) }) { Text(tr("กลับเป็นภาพเดิม", "Back to the original")) }
    }
}

/**
 * One adjustment from [min] (-1 or 0) to 1, shown as -100..100 or 0..100. The fill runs from the resting point
 * (the middle for -1..1) to the value, so a glance shows which way and how far it was moved. Drag or tap the
 * track to set it; a double tap on the name or the track puts it back to [reset].
 */
@Composable
private fun LookSlider(label: String, value: Float, min: Float, reset: Float, onPreview: (Float) -> Unit, onChange: (Float) -> Unit) {
    var moving by remember { mutableStateOf<Float?>(null) }
    val shown = moving ?: value
    val changed = kotlin.math.abs(shown - reset) > .005f
    val latest = rememberUpdatedState(onPreview)
    val done = rememberUpdatedState(onChange)
    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, style = MaterialTheme.typography.labelMedium, color = if (changed) Palette.text else Palette.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(86.dp).pointerInput(reset) { detectTapGestures(onDoubleTap = { done.value(reset) }) },
        )
        Canvas(
            Modifier.weight(1f).fillMaxHeight()
                .pointerInput(min, reset) { detectTapGestures(onDoubleTap = { done.value(reset) }, onTap = { p -> done.value(min + (p.x / size.width).coerceIn(0f, 1f) * (1f - min)) }) }
                .pointerInput(min) {
                    fun at(x: Float) = min + (x / size.width).coerceIn(0f, 1f) * (1f - min)
                    detectHorizontalDragGestures(
                        onDragStart = { p -> moving = at(p.x); latest.value(at(p.x)) },
                        onDragEnd = { moving?.let { done.value(it) }; moving = null },
                        onDragCancel = { moving = null },
                    ) { change, _ -> change.consume(); val v = at(change.position.x); moving = v; latest.value(v) }
                },
        ) {
            val r = 7.dp.toPx()
            val y = size.height / 2
            val track = 3.dp.toPx()
            val left = r
            val right = size.width - r
            fun xOf(v: Float) = left + (v - min) / (1f - min) * (right - left)
            drawLine(Palette.line, Offset(left, y), Offset(right, y), track, StrokeCap.Round)
            val zero = xOf(if (min < 0f) 0f else min)
            // the resting point of a two-way adjustment
            if (min < 0f) drawLine(Palette.textFaint, Offset(zero, y - 5.dp.toPx()), Offset(zero, y + 5.dp.toPx()), 1.5.dp.toPx())
            val x = xOf(shown)
            if (kotlin.math.abs(x - zero) > 1f) drawLine(Palette.accent, Offset(zero, y), Offset(x, y), track, StrokeCap.Round)
            drawCircle(if (moving != null) Palette.accent else Color.White, if (moving != null) r * 1.15f else r, Offset(x, y))
        }
        Text(
            "${(shown * 100).roundToInt()}", style = MaterialTheme.typography.labelMedium, color = if (changed) Palette.accent else Palette.textFaint,
            modifier = Modifier.width(36.dp), textAlign = TextAlign.End,
        )
    }
}
