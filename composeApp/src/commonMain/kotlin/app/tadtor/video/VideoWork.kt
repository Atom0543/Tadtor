package app.tadtor.video

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import app.tadtor.encodeJpeg
import app.tadtor.readBytes
import app.tadtor.toImageBitmap
import app.tadtor.FrameReader
import app.tadtor.FrameWriter
import app.tadtor.OverlayArt
import app.tadtor.TYPE_VIDEO
import app.tadtor.deleteRecursively
import app.tadtor.probeMedia
import app.tadtor.removeBackground
import app.tadtor.releaseCutout
import app.tadtor.releaseFrame
import app.tadtor.videoFrame
import kotlinx.serialization.encodeToString
import app.tadtor.MixPart
import app.tadtor.ProjectMeta
import app.tadtor.Store
import app.tadtor.audio.mixParts
import app.tadtor.audio.newId
import app.tadtor.encodePng
import app.tadtor.image.ImageDoc
import app.tadtor.image.renderDoc
import app.tadtor.importPicture
import app.tadtor.json
import app.tadtor.mixArgs
import app.tadtor.runFfmpeg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

fun rot(v: Offset, deg: Float): Offset {
    val r = deg * PI.toFloat() / 180f
    return Offset(v.x * cos(r) - v.y * sin(r), v.x * sin(r) + v.y * cos(r))
}

/** Sound of the whole video for ffmpeg: the main clips' own sound (unless muted), floating videos' sound and the sound tracks. */
fun VideoDoc.mixParts(projectId: String, inputs: MutableList<String>): List<MixPart> {
    val starts = starts()
    val own = clips.mapIndexedNotNull { i, c ->
        if (c.kind != CLIP_VIDEO || !c.hasAudio || c.muted) return@mapIndexedNotNull null
        val path = Store.assetPath(projectId, c.src)
        var n = inputs.indexOf(path)
        if (n < 0) { inputs += path; n = inputs.size - 1 }
        MixPart(n, c.inS, c.outS, starts[i], c.volume, 0.0, 0.0, c.speed)
    }
    val floating = overlays.filter { it.kind == OV_VIDEO && it.hasAudio }.map { o ->
        val path = Store.assetPath(projectId, o.src)
        var n = inputs.indexOf(path)
        if (n < 0) { inputs += path; n = inputs.size - 1 }
        MixPart(n, o.inS, o.inS + o.length, o.at)
    }
    return own + floating + audio.mixParts(projectId, inputs)
}

/** Size that fits a [w]x[h] picture inside [share] of the canvas, never enlarged past its pixels. */
fun fitKey(w: Int, h: Int, cw: Int, ch: Int, share: Float): Key {
    val s = min(min(cw * share / w, ch * share / h), 1f)
    return Key(0.0, cw / 2f, ch / 2f, w * s, h * s)
}

/**
 * Brings image project [from] into video project [toId] as one grouped overlay: its pictures are copied
 * over, the composition is flattened to a PNG for drawing, and the layers are kept for ungrouping.
 */
fun importImageProject(from: ProjectMeta, toId: String, cw: Int, ch: Int, images: MutableMap<String, ImageBitmap>): Overlay? {
    val src = Store.readProjectFile(from.id, "image.json")?.let { runCatching { json.decodeFromString<ImageDoc>(it) }.getOrNull() } ?: return null
    val copied = mutableMapOf<String, String>()
    val layers = src.layers.mapNotNull { l ->
        val name = copied[l.src] ?: (importPicture(toId, Store.assetPath(from.id, l.src)) ?: return@mapNotNull null).let { (n, img) ->
            images[n] = img
            copied[l.src] = n
            n
        }
        l.copy(src = name)
    }
    val group = src.copy(layers = layers)
    val flat = renderDoc(group, images, min(1f, 2000f / max(src.width, src.height)))
    val name = "${newId()}_group.png"
    Store.writeBytes(Path(Store.assetPath(toId, name)), encodePng(flat))
    images[name] = flat
    val k = fitKey(src.width, src.height, cw, ch, .6f)
    return Overlay(newId(), name, from.name, 0.0, 5.0, listOf(k.copy(w = k.w.coerceAtLeast(1f), h = k.h.coerceAtLeast(1f))), group = group)
}

/** Splits a grouped overlay back into one overlay per visible layer, each following the group's keys. */
fun ungroup(o: Overlay, projectId: String, images: MutableMap<String, ImageBitmap>): List<Overlay> {
    val g = o.group ?: return listOf(o)
    return g.layers.filter { it.visible && images[it.src] != null }.mapIndexed { i, l ->
        val w = ceil(l.w).toInt().coerceAtLeast(1)
        val h = ceil(l.h).toInt().coerceAtLeast(1)
        val single = ImageDoc(w, h, 0, listOf(l.copy(x = w / 2f, y = h / 2f, rotation = 0f, flipH = false, flipV = false, opacity = 1f)))
        val bmp = renderDoc(single, images, 1f)
        val name = "${newId()}_${l.name.take(40)}.png"
        Store.writeBytes(Path(Store.assetPath(projectId, name)), encodePng(bmp))
        images[name] = bmp
        val keys = o.keys.map { k ->
            val sx = k.w / g.width
            val sy = k.h / g.height
            var lx = (l.x - g.width / 2f) * sx
            var ly = (l.y - g.height / 2f) * sy
            if (k.flipH) lx = -lx
            if (k.flipV) ly = -ly
            val r = rot(Offset(lx, ly), k.rotation)
            val lr = if (k.flipH != k.flipV) -l.rotation else l.rotation
            k.copy(
                x = k.x + r.x, y = k.y + r.y, w = l.w * sx, h = l.h * sy,
                rotation = (((k.rotation + lr) % 360f) + 360f) % 360f, opacity = k.opacity * l.opacity,
                flipH = k.flipH != l.flipH, flipV = k.flipV != l.flipV,
            )
        }
        Overlay(newId(), name, l.name, o.at, o.length, keys, lane = o.lane + i, lockRatio = o.lockRatio, keyed = o.keyed)
    }
}

/**
 * Renders the video to [out] (H.264 + AAC MP4) at the frame size for [short] (720/1080) and [fps].
 * Main clips are decoded frame by frame, overlays drawn on top exactly as in the preview.
 * [progress] gets 0..1. Returns null on success, otherwise what went wrong.
 */
suspend fun exportVideo(
    doc: VideoDoc,
    projectId: String,
    out: String,
    short: Int,
    fps: Int,
    images: Map<String, ImageBitmap>,
    progress: (Float) -> Unit,
): String? = withContext(Dispatchers.Default) {
    val (w, h) = frameSize(doc.aspect, short)
    val (cw, ch) = doc.canvas
    val total = doc.length
    if (total <= 0.0) return@withContext "empty"
    val wav = Store.assetPath(projectId, "export-sound.wav")
    val inputs = mutableListOf<String>()
    val parts = doc.mixParts(projectId, inputs)
    try {
        runFfmpeg(mixArgs(inputs, parts, 0.0, total) + listOf("-c:a", "pcm_s16le", wav)) { progress((it / total * .1).toFloat()) }?.let { return@withContext it }
        val writer = FrameWriter(
            listOf(
                "-i", wav, "-map", "0:v", "-map", "1:a", "-c:v", "libx264", "-preset", "medium", "-crf", "20", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-b:a", "192k", "-movflags", "+faststart", "-shortest", out,
            ),
            w, h, fps,
        )
        // whole frames per clip, so joins never drift against the sound
        val starts = doc.starts()
        val first = starts.map { (it * fps).roundToInt() }
        val ends = first.drop(1) + (doc.mainLength * fps).roundToInt()
        val frames = (total * fps).roundToInt()
        val bmp = ImageBitmap(w, h)
        val canvas = Canvas(bmp)
        val draw = CanvasDrawScope()
        val art = OverlayArt()
        var current = -1
        var reader: FrameReader? = null
        var last: ImageBitmap? = null
        val floatReaders = mutableMapOf<String, FrameReader>()
        val floatFrames = mutableMapOf<String, ImageBitmap>()
        try {
            for (n in 0 until frames) {
                coroutineContext.ensureActive()
                val idx = first.indices.firstOrNull { n >= first[it] && n < ends[it] } ?: -1
                if (idx != current) {
                    reader?.close()
                    reader = null
                    last = null
                    current = idx
                    if (idx >= 0) {
                        val c = doc.clips[idx]
                        if (c.kind == CLIP_VIDEO) reader = clipReader(projectId, c, c.inS, w, h, fps)
                        else last = images[c.src]
                    }
                }
                reader?.next()?.let { f -> last?.let(::releaseFrame); last = f } // while a reader runs, [last] is its frame
                val t = n / fps.toDouble()
                // floating videos: one reader each while they show, one frame per output frame
                val showing = doc.overlays.filter { it.kind == OV_VIDEO && t >= it.at && t < it.end }.map { it.id }.toSet()
                for (id in floatReaders.keys - showing) { floatReaders.remove(id)?.close(); floatFrames.remove("@$id")?.let(::releaseFrame) }
                for (o in doc.overlays.filter { it.id in showing }) {
                    val r = floatReaders.getOrPut(o.id) { overlayReader(projectId, o, t - o.at, max(w, h), fps) }
                    r.next()?.let { f -> floatFrames.put(o.videoKey, f)?.let(::releaseFrame) }
                }
                val pics = if (floatFrames.isEmpty()) images else images + floatFrames
                draw.draw(Density(1f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
                    drawFrame(doc, doc.clips.getOrNull(current), last, t, pics, art)
                }
                writer.write(bmp)
                progress(.1f + .9f * n / frames)
            }
        } catch (e: Throwable) {
            writer.cancel()
            throw e
        } finally {
            reader?.close()
            floatReaders.values.forEach { it.close() }
        }
        writer.finish()?.let { return@withContext it }
        embedCover(doc, projectId, out, short, images)
        null
    } finally {
        runCatching { SystemFileSystem.delete(Path(wav), mustExist = false) }
    }
}

/** One finished frame at [t]: background, main clip [clip] showing [picture], then the overlays. Fills the whole draw area. */
fun DrawScope.drawFrame(doc: VideoDoc, clip: VClip?, picture: ImageBitmap?, t: Double, pics: Map<String, ImageBitmap>, art: OverlayArt) {
    val (cw, ch) = doc.canvas
    drawRect(Color(doc.background.toInt()), Offset.Zero, size)
    clip?.takeIf { it.kind == CLIP_COLOR }?.let { drawRect(Color(it.color.toInt()), Offset.Zero, size) }
    picture?.let { drawFitted(it, size.width, size.height) }
    withTransform({ scale(size.width / cw, size.height / ch, Offset.Zero) }) { drawOverlays(doc, t, pics, art) }
}

/** The finished picture at timeline second [t], [short] pixels on its short side. */
suspend fun renderStill(doc: VideoDoc, projectId: String, t: Double, short: Int, images: Map<String, ImageBitmap>): ImageBitmap = withContext(Dispatchers.Default) {
    val (w, h) = frameSize(doc.aspect, short)
    val at = doc.clipAt(t)
    val clip = at?.first
    val video = if (clip != null && clip.kind == CLIP_VIDEO) clipFrame(projectId, clip, clip.inS + (t - at.second) * clip.speed, w, h) else null
    val picture = if (clip != null && clip.kind == CLIP_IMAGE) images[clip.src] else video
    val floats = doc.overlays.filter { it.kind == OV_VIDEO && t >= it.at && t < it.end }.mapNotNull { o ->
        val (ow, oh) = o.decodeSize(max(w, h))
        videoFrame(Store.assetPath(projectId, o.src), o.inS + t - o.at, ow, oh)?.let { o.videoKey to it }
    }.toMap()
    val bmp = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(w.toFloat(), h.toFloat())) {
        drawFrame(doc, clip, picture, t, images + floats, OverlayArt())
    }
    video?.let(::releaseFrame)
    floats.values.forEach(::releaseFrame)
    bmp
}

/**
 * Where the automatic cover is taken: a second into the first video or picture clip, else the first picture or
 * video on top. Null while the project has neither, so a blank project has no cover.
 */
fun VideoDoc.autoCoverTime(): Double? {
    val starts = starts()
    val i = clips.indexOfFirst { it.kind == CLIP_VIDEO || it.kind == CLIP_IMAGE }
    if (i >= 0) return starts[i] + min(1.0, clips[i].length / 2)
    val o = overlays.filter { it.kind == OV_PICTURE || it.kind == OV_VIDEO }.minByOrNull { it.at } ?: return null
    return o.at + min(.5, o.length / 2)
}

/** The cover's picture, [short] pixels on its short side: the chosen picture, the chosen frame, or the automatic one; null when there is none. */
suspend fun renderCover(doc: VideoDoc, projectId: String, short: Int, images: Map<String, ImageBitmap>): ImageBitmap? {
    if (doc.coverPic.isNotEmpty()) return coverPicture(doc, projectId, doc.coverPic, short)
    val t = if (doc.coverAt >= 0) min(doc.coverAt, doc.length) else doc.autoCoverTime()
    return if (t == null) null else renderStill(doc, projectId, t, short, images)
}

/** Picture [name] filling the frame (cut to its shape), [short] pixels on the short side. */
suspend fun coverPicture(doc: VideoDoc, projectId: String, name: String, short: Int): ImageBitmap? = withContext(Dispatchers.Default) {
    val img = runCatching { readBytes(Store.assetPath(projectId, name)).toImageBitmap() }.getOrNull() ?: return@withContext null
    val (w, h) = frameSize(doc.aspect, short)
    val s = max(w.toFloat() / img.width, h.toFloat() / img.height)
    val sw = (w / s).toInt()
    val sh = (h / s).toInt()
    val bmp = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(w.toFloat(), h.toFloat())) {
        drawImage(img, IntOffset((img.width - sw) / 2, (img.height - sh) / 2), IntSize(sw, sh), IntOffset.Zero, IntSize(w, h))
    }
    bmp
}

/** Saves the home screen's picture of a video project from its cover, or removes it while the project has none. */
suspend fun saveCover(meta: ProjectMeta, doc: VideoDoc, images: Map<String, ImageBitmap>): ImageBitmap? {
    val cover = renderCover(doc, meta.id, 360, images)
    withContext(Dispatchers.IO) {
        if (cover == null) Store.deleteThumbnail(meta.id) else Store.saveThumbnail(meta.id, encodePng(cover))
    }
    return cover
}

/** Puts the cover into exported video [out] as its picture, the one Explorer and phones show. Skipped quietly when that fails. */
private suspend fun embedCover(doc: VideoDoc, projectId: String, out: String, short: Int, images: Map<String, ImageBitmap>) {
    val cover = renderCover(doc, projectId, short, images) ?: return
    val jpg = Store.assetPath(projectId, "export-cover.jpg")
    val tmp = "$out.cover.mp4"
    try {
        Store.writeBytes(Path(jpg), encodeJpeg(cover, 90))
        val err = runFfmpeg(listOf("-i", out, "-i", jpg, "-map", "0", "-map", "1", "-c", "copy", "-disposition:v:1", "attached_pic", "-movflags", "+faststart", tmp))
        if (err == null) {
            SystemFileSystem.delete(Path(out))
            SystemFileSystem.atomicMove(Path(tmp), Path(out))
        }
    } finally {
        runCatching { SystemFileSystem.delete(Path(jpg), mustExist = false) }
        runCatching { SystemFileSystem.delete(Path(tmp), mustExist = false) }
    }
}

const val VIDEO_DOC = "video.json"
val videoExts = listOf("mp4", "mov", "mkv", "webm", "avi", "m4v", "wmv", "3gp")

/** A new video project in frame shape [aspect]. */
fun createVideoProject(name: String, aspect: Int): ProjectMeta {
    val meta = Store.createProject(TYPE_VIDEO, name)
    Store.writeProjectFile(meta, VIDEO_DOC, json.encodeToString(VideoDoc(aspect = aspect)))
    return meta
}

/** Frames of main clip [c] from source second [from] to its end, from its cut-out frames when it has them. */
fun clipReader(projectId: String, c: VClip, from: Double, w: Int, h: Int, fps: Int): FrameReader =
    if (c.cutout.isNotEmpty()) FrameReader(Store.assetPath(projectId, "${c.cutout}/%05d.png"), from - c.cutFrom, c.outS - from, c.speed, w, h, fps, c.cutFps)
    else FrameReader(Store.assetPath(projectId, c.src), from, c.outS - from, c.speed, w, h, fps)

/** One frame of main clip [c] at source second [t]. */
fun clipFrame(projectId: String, c: VClip, t: Double, w: Int, h: Int): ImageBitmap? {
    if (c.cutout.isEmpty()) return videoFrame(Store.assetPath(projectId, c.src), t, w, h)
    val r = clipReader(projectId, c, t, w, h, 30)
    try {
        return r.next()
    } finally {
        r.close()
    }
}

/**
 * Removes the background from every frame of video clip [c] (its trimmed part) with the cut-out model,
 * writing a PNG sequence into the project. [progress] gets 0..1. Returns the clip using it.
 */
suspend fun cutoutClip(projectId: String, c: VClip, fps: Int, model: String, progress: (Float) -> Unit): VClip? = withContext(Dispatchers.Default) {
    val info = probeMedia(Store.assetPath(projectId, c.src)) ?: return@withContext null
    val s = min(1f, 1280f / max(info.width, info.height))
    val w = (info.width * s).roundToInt() / 2 * 2
    val h = (info.height * s).roundToInt() / 2 * 2
    val folder = "cut_${newId()}"
    SystemFileSystem.createDirectories(Path(Store.assetPath(projectId, folder)))
    val total = max(1, ((c.outS - c.inS) * fps).roundToInt())
    val reader = FrameReader(Store.assetPath(projectId, c.src), c.inS, c.outS - c.inS, 1f, w, h, fps)
    try {
        var n = 0
        while (true) {
            coroutineContext.ensureActive()
            val frame = reader.next() ?: break
            val cut = removeBackground(frame, model)
            releaseFrame(frame)
            if (cut == null) return@withContext null
            Store.writeBytes(Path(Store.assetPath(projectId, "$folder/${n.toString().padStart(5, '0')}.png")), encodePng(cut))
            releaseFrame(cut)
            n++
            progress(min(1f, n.toFloat() / total))
        }
        if (n == 0) return@withContext null
    } catch (e: Throwable) {
        runCatching { deleteRecursively(Path(Store.assetPath(projectId, folder))) }
        throw e
    } finally {
        reader.close()
        releaseCutout()
    }
    c.copy(cutout = folder, cutFrom = c.inS, cutFps = fps)
}

/** Pixel size to decode floating video [o] at: its shape, the longer side [side], even numbers. */
fun Overlay.decodeSize(side: Int): Pair<Int, Int> {
    val k = keys.first()
    val s = side / max(k.w, k.h)
    return ((k.w * s).roundToInt() / 2 * 2).coerceAtLeast(2) to ((k.h * s).roundToInt() / 2 * 2).coerceAtLeast(2)
}

/** Frames of floating video [o] from [from] seconds into it until its end. */
fun overlayReader(projectId: String, o: Overlay, from: Double, side: Int, fps: Int): FrameReader {
    val (w, h) = o.decodeSize(side)
    return FrameReader(Store.assetPath(projectId, o.src), o.inS + from, o.length - from, 1f, w, h, fps)
}
