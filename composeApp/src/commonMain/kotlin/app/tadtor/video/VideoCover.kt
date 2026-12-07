package app.tadtor.video

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.tadtor.Palette
import app.tadtor.ProjectMeta
import app.tadtor.Store
import app.tadtor.fmtTime
import app.tadtor.importPicture
import app.tadtor.json
import app.tadtor.pickFiles
import app.tadtor.pictureExts
import app.tadtor.readBytes
import app.tadtor.toImageBitmap
import app.tadtor.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Picks the cover of video project [meta]: a frame from anywhere in it (slider, starting at [start] seconds),
 * or a picture from the computer. [onSet] gets the timeline second, or -1 with a picture's name; (-1, "") means automatic.
 */
@Composable
fun CoverDialog(meta: ProjectMeta, doc: VideoDoc, images: Map<String, ImageBitmap>, start: Double, onClose: () -> Unit, onSet: (Double, String) -> Unit) {
    val length = doc.length
    var t by remember { mutableStateOf((if (doc.coverAt >= 0) doc.coverAt else doc.autoCoverTime() ?: start).coerceIn(0.0, length.coerceAtLeast(0.0))) }
    var pic by remember { mutableStateOf(doc.coverPic) }
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    val scope = rememberCoroutineScope()
    val pickTitle = tr("เลือกรูปปก", "Choose a cover picture")
    LaunchedEffect(t, pic) {
        delay(120)
        shown = if (pic.isNotEmpty()) coverPicture(doc, meta.id, pic, 540) else if (length > 0) renderStill(doc, meta.id, t, 540, images) else null
    }
    val (cw, ch) = doc.canvas
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.raised).padding(24.dp)) {
            Text(tr("ตั้งปกคลิป", "Set cover"), style = MaterialTheme.typography.titleLarge)
            Text(
                tr("เลื่อนหาเฟรมที่จะใช้เป็นปก หรือเลือกรูปจากเครื่อง ปกจะอยู่ในหน้าแรกและในไฟล์วิดีโอที่ส่งออก", "Slide to the frame to use, or pick a picture. The cover shows on the home screen and in the exported video file."),
                style = MaterialTheme.typography.bodyMedium, color = Palette.textDim,
            )
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().heightIn(max = 320.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.aspectRatio(cw.toFloat() / ch).clip(RoundedCornerShape(8.dp)).background(Palette.ground), contentAlignment = Alignment.Center) {
                    val img = shown
                    if (length <= 0 && pic.isEmpty()) Text(tr("ยังไม่มีวิดีโอหรือรูปในโปรเจกต์", "No video or picture in the project yet"), color = Palette.textFaint)
                    else if (img == null) CircularProgressIndicator(Modifier.width(28.dp), color = Palette.accent, strokeWidth = 3.dp)
                    else Image(img, null, Modifier.fillMaxWidth(), contentScale = ContentScale.Fit)
                }
            }
            if (length > 0) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Slider(
                        t.toFloat(), { t = it.toDouble(); pic = "" }, Modifier.weight(1f), valueRange = 0f..length.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = Palette.accent, activeTrackColor = Palette.accent),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(if (pic.isEmpty()) fmtTime(t) else tr("รูปจากเครื่อง", "Own picture"), style = MaterialTheme.typography.labelLarge, color = Palette.textDim)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    scope.launch {
                        val file = pickFiles(pickTitle, pictureExts, multiple = false).firstOrNull() ?: return@launch
                        withContext(Dispatchers.IO) { importPicture(meta.id, file) }?.let { pic = it.first }
                    }
                }) { Text(tr("เลือกรูปจากเครื่อง", "Picture from computer")) }
                TextButton(onClick = { onSet(-1.0, "") }) { Text(tr("ให้เลือกเอง", "Automatic")) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClose) { Text(tr("ยกเลิก", "Cancel")) }
                Button(onClick = { onSet(if (pic.isEmpty()) t else -1.0, pic) }, enabled = length > 0 || pic.isNotEmpty()) { Text(tr("ใช้เป็นปก", "Use as cover")) }
            }
        }
    }
}

/** [CoverDialog] for a project picked on the home screen: loads it, then saves the choice and its new picture. */
@Composable
fun ProjectCoverDialog(meta: ProjectMeta, onDone: () -> Unit) {
    var doc by remember { mutableStateOf<VideoDoc?>(null) }
    val images = remember { mutableStateMapOf<String, ImageBitmap>() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(meta.id) {
        val d = withContext(Dispatchers.IO) { Store.readProjectFile(meta.id, VIDEO_DOC)?.let { runCatching { json.decodeFromString<VideoDoc>(it) }.getOrNull() } } ?: VideoDoc()
        withContext(Dispatchers.IO) {
            val srcs = d.overlays.filter { it.kind == OV_PICTURE }.map { it.src } + d.clips.filter { it.kind == CLIP_IMAGE }.map { it.src } +
                d.overlays.flatMap { o -> o.group?.layers?.map { it.src } ?: emptyList() }
            for (src in srcs.distinct()) runCatching { readBytes(Store.assetPath(meta.id, src)).toImageBitmap() }.getOrNull()?.let { images[src] = it }
        }
        doc = d
    }
    val d = doc ?: return
    CoverDialog(meta, d, images, 0.0, onClose = onDone) { at, pic ->
        val next = d.copy(coverAt = at, coverPic = pic)
        scope.launch {
            withContext(Dispatchers.IO) { Store.writeProjectFile(meta, VIDEO_DOC, json.encodeToString(VideoDoc.serializer(), next)) }
            saveCover(meta, next, images)
            onDone()
        }
    }
}
