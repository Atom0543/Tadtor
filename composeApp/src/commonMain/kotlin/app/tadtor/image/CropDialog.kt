package app.tadtor.image

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.tadtor.Palette
import app.tadtor.tr
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

// Which part of the crop box a drag holds: 0 none, 1 inside (move), 2..5 corners TL TR BR BL.
private const val HOLD_NONE = 0
private const val HOLD_MOVE = 1

/** Crop a layer's picture. Returns the kept part as fractions of the source (left, top, right, bottom). */
@Composable
fun CropDialog(layer: Layer, image: ImageBitmap, onDismiss: () -> Unit, onDone: (Float, Float, Float, Float) -> Unit) {
    // Box in source pixels.
    var box by remember { mutableStateOf(Rect(layer.cropL * image.width, layer.cropT * image.height, layer.cropR * image.width, layer.cropB * image.height)) }
    // 0 = free, otherwise width / height
    var ratio by remember { mutableFloatStateOf(0f) }
    val ratios = listOf(tr("อิสระ", "Free") to 0f, "1:1" to 1f, "4:3" to 4f / 3f, "16:9" to 16f / 9f, "9:16" to 9f / 16f)

    fun applyRatio(r: Float) {
        ratio = r
        if (r == 0f) return
        val c = box.center
        var w = box.width
        var h = w / r
        if (h > image.height) { h = image.height.toFloat(); w = h * r }
        if (w > image.width) { w = image.width.toFloat(); h = w / r }
        val l = (c.x - w / 2f).coerceIn(0f, image.width - w)
        val t = (c.y - h / 2f).coerceIn(0f, image.height - h)
        box = Rect(l, t, l + w, t + h)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = RoundedCornerShape(14.dp), color = Palette.panel) {
            Column(Modifier.padding(20.dp)) {
                Text(tr("ครอปรูป", "Crop picture"), style = MaterialTheme.typography.titleMedium)
                Text(tr("ลากมุมเพื่อปรับกรอบ ลากในกรอบเพื่อเลื่อน", "Drag a corner to resize the frame, drag inside to move it"), style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((label, r) in ratios) {
                        val on = ratio == r
                        Text(
                            label,
                            Modifier.clip(RoundedCornerShape(7.dp)).background(if (on) Palette.accent.copy(alpha = .16f) else Palette.raised)
                                .border(1.dp, if (on) Palette.accent else Color.Transparent, RoundedCornerShape(7.dp))
                                .clickable { applyRatio(r) }.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium, color = if (on) Palette.accent else Palette.text,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                val viewW = 640f
                val viewH = 440f
                val fit = min(viewW / image.width, viewH / image.height)
                Canvas(
                    Modifier.size((image.width * fit).dp.coerceAtLeast(120.dp), (image.height * fit).dp.coerceAtLeast(120.dp))
                        .pointerInput(image) {
                            val s = size.width / image.width.toFloat()
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val p0 = down.position / s
                                val b0 = box
                                val grab = 14.dp.toPx() / s
                                val cs = listOf(b0.topLeft, b0.topRight, b0.bottomRight, b0.bottomLeft)
                                val ci = cs.indexOfFirst { (it - p0).getDistance() <= grab }
                                val hold = if (ci >= 0) ci + 2 else if (b0.contains(p0)) HOLD_MOVE else HOLD_NONE
                                if (hold == HOLD_NONE) return@awaitEachGesture
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    ch.consume()
                                    val p = Offset((ch.position.x / s).coerceIn(0f, image.width.toFloat()), (ch.position.y / s).coerceIn(0f, image.height.toFloat()))
                                    box = if (hold == HOLD_MOVE) {
                                        val d = p - p0
                                        val l = (b0.left + d.x).coerceIn(0f, image.width - b0.width)
                                        val t = (b0.top + d.y).coerceIn(0f, image.height - b0.height)
                                        Rect(l, t, l + b0.width, t + b0.height)
                                    } else {
                                        // the opposite corner stays put
                                        val opp = cs[(hold - 2 + 2) % 4]
                                        var w = abs(p.x - opp.x).coerceAtLeast(8f)
                                        var h = abs(p.y - opp.y).coerceAtLeast(8f)
                                        if (ratio != 0f) { if (w / h > ratio) w = h * ratio else h = w / ratio }
                                        val l = if (p.x < opp.x) opp.x - w else opp.x
                                        val t = if (p.y < opp.y) opp.y - h else opp.y
                                        Rect(l, t, l + w, t + h)
                                    }
                                }
                            }
                        },
                ) {
                    val s = size.width / image.width
                    drawImage(image, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                    val r = Rect(box.left * s, box.top * s, box.right * s, box.bottom * s)
                    val dim = Color.Black.copy(alpha = .55f)
                    drawRect(dim, Offset.Zero, Size(size.width, r.top))
                    drawRect(dim, Offset(0f, r.bottom), Size(size.width, size.height - r.bottom))
                    drawRect(dim, Offset(0f, r.top), Size(r.left, r.height))
                    drawRect(dim, Offset(r.right, r.top), Size(size.width - r.right, r.height))
                    for (i in 1..2) {
                        drawLine(Color.White.copy(alpha = .35f), Offset(r.left + r.width * i / 3f, r.top), Offset(r.left + r.width * i / 3f, r.bottom))
                        drawLine(Color.White.copy(alpha = .35f), Offset(r.left, r.top + r.height * i / 3f), Offset(r.right, r.top + r.height * i / 3f))
                    }
                    drawRect(Color.White, r.topLeft, r.size, style = Stroke(1.5.dp.toPx()))
                    for (c in listOf(r.topLeft, r.topRight, r.bottomRight, r.bottomLeft)) drawCircle(Color.White, 6.dp.toPx(), c)
                }
                Spacer(Modifier.height(8.dp))
                Text("${box.width.roundToInt()} × ${box.height.roundToInt()} px", style = MaterialTheme.typography.labelSmall, color = Palette.textFaint)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { box = Rect(0f, 0f, image.width.toFloat(), image.height.toFloat()); ratio = 0f }) { Text(tr("คืนค่าเดิม", "Reset")) }
                    TextButton(onClick = onDismiss) { Text(tr("ยกเลิก", "Cancel")) }
                    Button(onClick = { onDone(box.left / image.width, box.top / image.height, box.right / image.width, box.bottom / image.height) }) { Text(tr("ใช้ครอปนี้", "Apply crop")) }
                }
            }
        }
    }
}
