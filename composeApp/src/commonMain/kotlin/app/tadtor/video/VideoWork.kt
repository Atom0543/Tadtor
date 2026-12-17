package app.tadtor.video

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.BlendMode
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
import app.tadtor.image.KIND_INK
import app.tadtor.image.KIND_LINE
import app.tadtor.image.KIND_PICTURE
import app.tadtor.image.KIND_SHAPE
import app.tadtor.image.KIND_TEXT
import app.tadtor.image.renderDoc
import app.tadtor.importPicture
import app.tadtor.json
import app.tadtor.mixGraph
import app.tadtor.PREROLL
import app.tadtor.usec
import app.tadtor.runFfmpeg
import app.tadtor.sec
import app.tadtor.X264_ARGS
import app.tadtor.h264Args
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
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

/**
 * Sound of the whole video for ffmpeg: the main clips' own sound (unless muted; across a transition one fades
 * out as the next fades in), floating videos' sound and the sound tracks.
 */
fun VideoDoc.mixParts(projectId: String, inputs: MutableList<String>): List<MixPart> {
    val starts = starts()
    val own = clips.mapIndexedNotNull { i, c ->
        if (c.kind != CLIP_VIDEO || !c.hasAudio || c.muted) return@mapIndexedNotNull null
        val path = Store.assetPath(projectId, c.src)
        var n = inputs.indexOf(path)
        if (n < 0) { inputs += path; n = inputs.size - 1 }
        c.soundPart(n, starts[i]).copy(fadeIn = overlap(i), fadeOut = overlap(i + 1))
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
        // a shape, a text or a pen line has no picture to bring
        if (l.kind != KIND_PICTURE) return@mapNotNull l
        val name = copied[l.src] ?: (importPicture(toId, Store.assetPath(from.id, l.src)) ?: return@mapNotNull null).let { (n, img) ->
            images[n] = img
            copied[l.src] = n
            n
        }
        l.copy(src = name)
    }
    val group = src.copy(layers = layers)
    val words = OverlayArt()
    val flat = renderDoc(group, images, min(1f, 2000f / max(src.width, src.height))) { words.text(it) }
    val name = "${newId()}_group.png"
    Store.writeBytes(Path(Store.assetPath(toId, name)), encodePng(flat))
    images[name] = flat
    val k = fitKey(src.width, src.height, cw, ch, .6f)
    return Overlay(newId(), name, from.name, 0.0, 5.0, listOf(k.copy(w = k.w.coerceAtLeast(1f), h = k.h.coerceAtLeast(1f))), group = group)
}

/** Splits a grouped overlay back into one overlay per visible layer, each following the group's keys. */
fun ungroup(o: Overlay, projectId: String, images: MutableMap<String, ImageBitmap>): List<Overlay> {
    val g = o.group ?: return listOf(o)
    val words = OverlayArt()
    return g.layers.filter { g.shown(it) && (it.kind != KIND_PICTURE || images[it.src] != null) }.mapIndexed { i, l ->
        // an outline or a pen line reaches half its width past the box, a shadow as far as it is moved: the picture is made that much bigger
        val pad = if (l.kind == KIND_INK || l.kind == KIND_LINE || (l.kind == KIND_SHAPE && (l.stroke ushr 24) != 0L)) l.strokeWidth
        else if (l.kind == KIND_TEXT && (l.shadow ushr 24) != 0L) 2f * max(abs(l.shadowX), abs(l.shadowY))
        else 0f
        val ew = l.w + pad
        val eh = l.h + pad
        val w = ceil(ew).toInt().coerceAtLeast(1)
        val h = ceil(eh).toInt().coerceAtLeast(1)
        val single = ImageDoc(w, h, 0, listOf(l.copy(x = w / 2f, y = h / 2f, rotation = 0f, flipH = false, flipV = false, opacity = 1f)))
        val bmp = renderDoc(single, images, 1f) { words.text(it) }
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
                x = k.x + r.x, y = k.y + r.y, w = ew * sx, h = eh * sy,
                rotation = (((k.rotation + lr) % 360f) + 360f) % 360f, opacity = k.opacity * l.opacity,
                flipH = k.flipH != l.flipH, flipV = k.flipV != l.flipV,
            )
        }
        Overlay(newId(), name, l.name, o.at, o.length, keys, lane = o.lane + i, lockRatio = o.lockRatio, keyed = o.keyed)
    }
}

/**
 * Renders the video to [out] (H.264 + AAC MP4) at the frame size for [short] (720 to 2160) and [fps].
 * ffmpeg puts it together in one go ([layeredExport]) unless it has cut-out clips or floating videos; then main
 * clips are decoded frame by frame and overlays drawn on top exactly as in the preview. Encodes on the computer's video
 * chip when it has a working one. [progress] gets 0..1. Returns null on success, otherwise what went wrong.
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
    if (doc.length <= 0.0) return@withContext "empty"
    // the sound is mixed in the same run as the picture, straight into the encoder: no hour-long WAV on the side
    val sounds = mutableListOf<String>()
    val parts = doc.mixParts(projectId, sounds)
    suspend fun encode(enc: List<String>): String? {
        val tail = enc + listOf("-c:a", "aac", "-b:a", "192k", "-movflags", "+faststart", "-shortest", out)
        return if (doc.ffmpegCanDo()) layeredExport(doc, projectId, sounds, parts, short, fps, images, tail, progress)
        else drawFrames(doc, projectId, sounds, parts, short, fps, images, tail, progress)
    }
    val enc = h264Args()
    var err = encode(enc)
    // the video chip may refuse what its quick test let through (very big frames): do it again on the processor
    if (err != null && enc != X264_ARGS) err = encode(X264_ARGS)
    err?.let { return@withContext it }
    embedCover(doc, projectId, out, short, images)
    null
}

/**
 * True when ffmpeg can put the whole video together itself ([layeredExport]): everything but cut-out clips and
 * floating videos, which need every frame drawn here.
 */
/** Whether ffmpeg alone can put the main row together; otherwise every frame is drawn here (slower), as with a changed light or colour. */
fun VideoDoc.ffmpegCanDo() = clips.none { it.cutout.isNotEmpty() || !it.look.plain || it.moves } && overlays.none { it.kind == OV_VIDEO }

/**
 * The frames each main clip fills at [fps], first to last (exclusive): whole frames, so joins never drift against
 * the sound. Where a transition runs, a clip's first frames are the one before's last ones.
 */
private fun VideoDoc.frameSpans(fps: Int): List<IntRange> = starts().mapIndexed { i, s ->
    val first = (s * fps).roundToInt()
    first until ((s + clips[i].length) * fps).roundToInt()
}

/** Overlay [o] looks different from one frame to the next at [t]: it moves by keys, or plays its in/out animation. */
private fun Overlay.changingAt(t: Double): Boolean {
    if (animated || loop != LOOP_NONE) return true
    val dur = min(animDur.toDouble(), length / 2)
    return (animIn != ANIM_NONE && t - at < dur) || (animOut != ANIM_NONE && end - t < dur)
}

/**
 * The export done by ffmpeg in one go, the way video editors do it: the main clips are cut, fitted and joined
 * in a filter graph, and everything on top (text, pictures, stickers, subtitles) comes in as a second picture
 * stream laid over them. That top layer is drawn here only once for each stretch where it stays the same
 * (a subtitle line, a still logo), and frame by frame only where something moves.
 */
private suspend fun layeredExport(
    doc: VideoDoc, projectId: String, sounds: List<String>, parts: List<MixPart>, short: Int, fps: Int, images: Map<String, ImageBitmap>, tail: List<String>,
    progress: (Float) -> Unit,
): String? {
    val (w, h) = doc.frameSize(short)
    val (cw, ch) = doc.canvas
    val total = doc.length
    val frames = (total * fps).roundToInt()
    val bg = "0x" + (doc.background and 0xFFFFFF).toString(16).padStart(6, '0')
    val args = mutableListOf<String>()
    val g = StringBuilder()
    var inputs = 0
    // the main row: one piece per clip, then the background for whatever runs past the clips
    val spans = doc.frameSpans(fps)
    // frames clip [i] shares with the one before it
    fun shared(i: Int) = if (i == 0) 0 else spans[i - 1].last + 1 - spans[i].first
    // runs of pieces that follow each other with a plain cut; a transition starts a new run
    val runs = mutableListOf(mutableListOf<String>())
    val runFirst = mutableListOf(0)
    doc.clips.forEachIndexed { i, c ->
        val n = spans[i].last + 1 - spans[i].first
        val fit = "scale=$w:$h:force_original_aspect_ratio=decrease"
        if (c.kind == CLIP_VIDEO) {
            args += listOf("-ss", sec(c.inS), "-t", sec(c.outS - c.inS), "-i", Store.assetPath(projectId, c.src))
            // exactly its share of frames: a short source is held on its last frame
            g.append("[$inputs:v]setpts=${c.ptsExpr(c.inS)},fps=$fps,$fit,pad=$w:$h:(ow-iw)/2:(oh-ih)/2:color=$bg,setsar=1,tpad=stop_mode=clone:stop_duration=1,trim=end_frame=$n[m$i];")
            inputs++
        } else if (c.kind == CLIP_IMAGE) {
            args += listOf("-loop", "1", "-framerate", "$fps", "-i", Store.assetPath(projectId, c.src))
            // over the background colour, so see-through parts of the picture show it as in the preview
            g.append("[$inputs:v]$fit,format=rgba[p$i];color=c=$bg:s=${w}x$h:r=$fps[b$i];[b$i][p$i]overlay=(W-w)/2:(H-h)/2,setsar=1,trim=end_frame=$n[m$i];")
            inputs++
        } else {
            val col = "0x" + (c.color and 0xFFFFFF).toString(16).padStart(6, '0')
            g.append("color=c=$col:s=${w}x$h:r=$fps,setsar=1,trim=end_frame=$n[m$i];")
        }
        if (shared(i) > 0) { runs += mutableListOf<String>(); runFirst += i }
        runs.last() += "[m$i]"
    }
    val rest = frames - (spans.lastOrNull()?.let { it.last + 1 } ?: 0)
    if (rest > 0) { g.append("color=c=$bg:s=${w}x$h:r=$fps,setsar=1,trim=end_frame=$rest[mrest];"); runs.last() += "[mrest]" }
    // each run joined, and each crossed into the next by its transition where the two overlap
    var row = ""
    runs.forEachIndexed { k, r ->
        g.append(r.joinToString("") + "concat=n=${r.size}:v=1:a=0[r$k];")
        if (k == 0) row = "[r0]"
        else {
            val i = runFirst[k]
            g.append("$row[r$k]xfade=transition=${xfadeNames[doc.clips[i].trans]}:duration=${usec(shared(i).toDouble() / fps)}:offset=${usec(spans[i].first.toDouble() / fps)}[x$k];")
            row = "[x$k]"
        }
    }
    if (doc.overlays.isEmpty() && doc.subs.isEmpty()) {
        // nothing on top: the joined clips are the video
        g.append("${row}null[v];")
        val (mixIn, mixG) = mixGraph(sounds, parts, 0.0, total, inputs)
        args += mixIn + listOf("-filter_complex", g.toString() + mixG, "-map", "[v]", "-map", "[mix]")
        return runFfmpeg(args + tail) { progress((it / total).toFloat().coerceIn(0f, 1f)) }
    }
    g.append("${row}format=yuv420p[base];")
    // the top layer: one picture per still stretch, one per frame where something moves
    val dir = Store.assetPath(projectId, "export-top")
    runCatching { deleteRecursively(Path(dir)) }
    SystemFileSystem.createDirectories(Path(dir))
    val bmp = ImageBitmap(w, h)
    val canvas = Canvas(bmp)
    val draw = CanvasDrawScope()
    val art = OverlayArt()
    val list = StringBuilder("ffconcat version 1.0\n")
    var files = 0
    var last = ""
    fun stillKey(t: Double): String? {
        val showing = doc.overlays.filter { t >= it.at && t < it.end }
        if (showing.any { it.changingAt(t) }) return null
        return showing.joinToString(",") { it.id } + "|" + (doc.subAt(t)?.id ?: "")
    }
    var n = 0
    while (n < frames) {
        coroutineContext.ensureActive()
        val t = n / fps.toDouble()
        val key = stillKey(t)
        var run = 1
        if (key != null) while (n + run < frames && stillKey((n + run) / fps.toDouble()) == key) run++
        draw.draw(Density(1f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
            drawRect(Color.Transparent, Offset.Zero, size, blendMode = BlendMode.Clear)
            withTransform({ scale(w.toFloat() / cw, h.toFloat() / ch, Offset.Zero) }) { drawOverlays(doc, t, images, art) }
        }
        last = "$files.png"
        Store.writeBytes(Path("$dir/$last"), encodePng(bmp))
        files++
        list.append("file '$last'\nduration ${run.toDouble() / fps}\n")
        n += run
        progress(.1f * n / frames)
    }
    // the last picture is listed twice, or its time would be dropped
    list.append("file '$last'\n")
    Store.writeBytes(Path("$dir/top.ffconcat"), list.toString().encodeToByteArray())
    args += listOf("-f", "concat", "-safe", "0", "-i", "$dir/top.ffconcat")
    g.append("[$inputs:v]fps=$fps,format=rgba[top];[base][top]overlay=0:0:eof_action=pass,trim=end_frame=$frames[v];")
    val (mixIn, mixG) = mixGraph(sounds, parts, 0.0, total, inputs + 1)
    args += mixIn + listOf("-filter_complex", g.toString() + mixG, "-map", "[v]", "-map", "[mix]")
    try {
        return runFfmpeg(args + tail) { progress(.1f + .9f * (it / total).toFloat().coerceIn(0f, 1f)) }
    } finally {
        runCatching { deleteRecursively(Path(dir)) }
    }
}

/** The drawing export: every frame put together here (main clips, overlays, subtitles) and fed to the encoder. */
private suspend fun drawFrames(
    doc: VideoDoc, projectId: String, sounds: List<String>, parts: List<MixPart>, short: Int, fps: Int, images: Map<String, ImageBitmap>, tail: List<String>,
    progress: (Float) -> Unit,
): String? {
    val (w, h) = doc.frameSize(short)
    // the drawn frames come in as input 0, the sound's files after them
    val (mixIn, mixG) = mixGraph(sounds, parts, 0.0, doc.length, 1)
    val writer = FrameWriter(mixIn + listOf("-filter_complex", mixG, "-map", "0:v", "-map", "[mix]") + tail, w, h, fps)
    val spans = doc.frameSpans(fps)
    // where each clip starts on the timeline: its keys, entrance, exit and camera move count from there
    val starts = doc.starts()
    val frames = (doc.length * fps).roundToInt()
    val bmp = ImageBitmap(w, h)
    val canvas = Canvas(bmp)
    val draw = CanvasDrawScope()
    val art = OverlayArt()
    // the main video clips showing (two while a transition runs), by index: a reader each and its latest frame
    val readers = mutableMapOf<Int, FrameReader>()
    val shown = mutableMapOf<Int, ImageBitmap>()
    val floatReaders = mutableMapOf<String, FrameReader>()
    val floatFrames = mutableMapOf<String, ImageBitmap>()
    try {
        for (n in 0 until frames) {
            coroutineContext.ensureActive()
            val on = spans.indices.filter { n in spans[it] }
            for (i in readers.keys - on.toSet()) { readers.remove(i)?.close(); shown.remove(i)?.let(::releaseFrame) }
            for (i in on) {
                val c = doc.clips[i]
                if (c.kind != CLIP_VIDEO) continue
                val r = readers.getOrPut(i) { clipReader(projectId, c, c.inS, w, h, fps) }
                r.next()?.let { f -> shown.put(i, f)?.let(::releaseFrame) } // a source that runs out holds its last frame
            }
            val a = on.firstOrNull()
            val b = on.getOrNull(1)
            val m = if (a == null) null
                else if (b == null) MainAt(doc.clips[a], starts[a])
                else MainAt(doc.clips[a], starts[a], doc.clips[b], starts[b], (n - spans[b].first).toFloat() / (spans[a].last + 1 - spans[b].first))
            fun pic(i: Int?) = if (i == null) null else if (doc.clips[i].kind == CLIP_IMAGE) images[doc.clips[i].src] else shown[i]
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
                drawFrame(doc, m, pic(a), pic(b), t, pics, art)
            }
            writer.write(bmp)
            progress(n.toFloat() / frames)
        }
    } catch (e: Throwable) {
        writer.cancel()
        throw e
    } finally {
        readers.values.forEach { it.close() }
        floatReaders.values.forEach { it.close() }
    }
    return writer.finish()
}

/** One finished frame at [t]: the main row [m] showing [pa] (and [pb] coming in), then the overlays. Fills the whole draw area. */
fun DrawScope.drawFrame(doc: VideoDoc, m: MainAt?, pa: ImageBitmap?, pb: ImageBitmap?, t: Double, pics: Map<String, ImageBitmap>, art: OverlayArt) {
    val (cw, ch) = doc.canvas
    drawMain(doc, m, pa, pb, size.width, size.height, t)
    withTransform({ scale(size.width / cw, size.height / ch, Offset.Zero) }) { drawOverlays(doc, t, pics, art) }
}

/** The finished picture at timeline second [t], [short] pixels on its short side. */
suspend fun renderStill(doc: VideoDoc, projectId: String, t: Double, short: Int, images: Map<String, ImageBitmap>): ImageBitmap = withContext(Dispatchers.Default) {
    val (w, h) = doc.frameSize(short)
    val m = doc.mainAt(t)
    val decoded = mutableListOf<ImageBitmap>()
    fun pic(c: VClip?, start: Double): ImageBitmap? =
        if (c == null) null
        else if (c.kind == CLIP_IMAGE) images[c.src]
        else if (c.kind == CLIP_VIDEO) clipFrame(projectId, c, c.srcAt(t - start), w, h)?.also { decoded += it }
        else null
    val pa = pic(m?.a, m?.aStart ?: 0.0)
    val pb = pic(m?.b, m?.bStart ?: 0.0)
    val floats = doc.overlays.filter { it.kind == OV_VIDEO && t >= it.at && t < it.end }.mapNotNull { o ->
        val (ow, oh) = o.decodeSize(max(w, h))
        videoFrame(Store.assetPath(projectId, o.src), o.inS + t - o.at, ow, oh)?.let { o.videoKey to it }
    }.toMap()
    val bmp = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(w.toFloat(), h.toFloat())) {
        drawFrame(doc, m, pa, pb, t, images + floats, OverlayArt())
    }
    decoded.forEach(::releaseFrame)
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
    val (w, h) = doc.frameSize(short)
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

// export sizes by their short side: 720p, 1080p, 2K, 4K
val EXPORT_SHORT = listOf(720, 1080, 1440, 2160)

const val VIDEO_DOC = "video.json"
val videoExts = listOf("mp4", "mov", "mkv", "webm", "avi", "m4v", "wmv", "3gp")

/** A new video project in frame shape [aspect] ([rw]:[rh] for [ASPECT_CUSTOM]). */
fun createVideoProject(name: String, aspect: Int, rw: Int = 16, rh: Int = 9): ProjectMeta {
    val meta = Store.createProject(TYPE_VIDEO, name)
    Store.writeProjectFile(meta, VIDEO_DOC, json.encodeToString(VideoDoc(aspect = aspect, ratioW = rw, ratioH = rh)))
    return meta
}

/** Frames of main clip [c] from source second [from] to its end, from its cut-out frames when it has them. */
fun clipReader(projectId: String, c: VClip, from: Double, w: Int, h: Int, fps: Int): FrameReader =
    if (c.cutout.isNotEmpty()) FrameReader(Store.assetPath(projectId, "${c.cutout}/%05d.png"), from - c.cutFrom, c.outS - from, c.ptsExpr(from), w, h, fps, c.cutFps)
    else FrameReader(Store.assetPath(projectId, c.src), from, c.outS - from, c.ptsExpr(from), w, h, fps)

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
    val reader = FrameReader(Store.assetPath(projectId, c.src), c.inS, c.outS - c.inS, "PTS-STARTPTS", w, h, fps)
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

/**
 * Video clip [c] playing backwards: its trimmed part, picture and sound, written reversed into a new file of
 * the project. ffmpeg reverses a piece at a time (one second each), so memory stays small whatever the length.
 * A reversed clip turns back into the original part of the original file. [progress] gets 0..1.
 */
suspend fun reverseClip(projectId: String, c: VClip, progress: (Float) -> Unit): VClip? = withContext(Dispatchers.Default) {
    val r = c.rev
    if (r != null) return@withContext c.copy(src = r.src, inS = r.to - c.outS, outS = r.to - c.inS, srcLen = r.srcLen, rev = null, cutout = "")
    val src = Store.assetPath(projectId, c.src)
    val len = c.outS - c.inS
    val name = "rev_${newId()}"
    val tmp = Store.assetPath(projectId, name)
    SystemFileSystem.createDirectories(Path(tmp))
    try {
        // whole seconds; the last piece also takes what is left over, so none is shorter than a frame
        val count = max(1, kotlin.math.floor(len + 1e-6).toInt())
        var done = 0
        val chip = h264Args()
        suspend fun piece(j: Int): String? {
            val at = c.inS + j
            val d = if (j == count - 1) c.outS - at else 1.0
            fun args(enc: List<String>) = listOf("-ss", sec(at), "-t", sec(d), "-i", src, "-an", "-vf", "reverse") + enc + listOf("-g", "30", "p$j.mp4")
            val err = runFfmpeg(args(chip), tmp)
            return if (err != null && chip != X264_ARGS) runFfmpeg(args(X264_ARGS), tmp) else err
        }
        // two pieces at a time: the processor is busy and memory stays at two seconds of frames
        for (pair in (0 until count).chunked(2)) {
            coroutineContext.ensureActive()
            val errs = coroutineScope { pair.map { j -> async { piece(j) } }.awaitAll() }
            if (errs.any { it != null }) return@withContext null
            done += pair.size
            progress(.95f * done / count)
        }
        // the last second first
        Store.writeBytes(Path(tmp, "list.txt"), (count - 1 downTo 0).joinToString("\n") { "file 'p$it.mp4'" }.encodeToByteArray())
        val out = Store.assetPath(projectId, "$name.mp4")
        // the sound decoded from a little before the clip, so its last moment reversed has no crackle (see PREROLL)
        val pre = minOf(c.inS, PREROLL)
        val sound = if (c.hasAudio) listOf("-ss", usec(c.inS - pre), "-t", usec(len + pre), "-i", src) else emptyList()
        val map = if (c.hasAudio) listOf("-map", "0:v", "-map", "1:a", "-af", "atrim=start=${usec(pre)},asetpts=PTS-STARTPTS,areverse", "-c:a", "aac", "-b:a", "192k") else listOf("-map", "0:v")
        val err = runFfmpeg(listOf("-f", "concat", "-safe", "0", "-i", "list.txt") + sound + map + listOf("-c:v", "copy", "-movflags", "+faststart", out), tmp)
        if (err != null) return@withContext null
        progress(1f)
        c.copy(src = "$name.mp4", inS = 0.0, outS = len, srcLen = len, rev = Rev(c.src, c.inS, c.outS, c.srcLen), cutout = "")
    } finally {
        runCatching { deleteRecursively(Path(tmp)) }
    }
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
    return FrameReader(Store.assetPath(projectId, o.src), o.inS + from, o.length - from, "PTS-STARTPTS", w, h, fps)
}

/**
 * Frames of a main clip for playback from [reader], decoded a few ahead on their own (in [scope]); the first is
 * due at timeline second [t0], the rest one every 1/[fps] s.
 */
class Feed(private val reader: FrameReader, private val t0: Double, private val fps: Int, scope: CoroutineScope) {
    private val frames = Channel<ImageBitmap>(6)
    private var taken = 0
    private val pump = scope.launch(Dispatchers.IO) {
        while (true) frames.send(reader.next() ?: break)
        frames.close()
    }

    /** The newest frame due by timeline second [t], the ones passed over freed; null when none is new. */
    suspend fun frameAt(t: Double): ImageBitmap? {
        var got: ImageBitmap? = null
        while (t0 + taken / fps.toDouble() <= t + .5 / fps) {
            val f = frames.receiveCatching().getOrNull() ?: break
            got?.let(::releaseFrame)
            got = f
            taken++
        }
        return got
    }

    fun close() {
        pump.cancel()
        reader.close()
        while (true) releaseFrame(frames.tryReceive().getOrNull() ?: break)
    }
}

/** What is seen, apart from the sound: main clips (their volume and mute aside) and the things on top. */
fun VideoDoc.picture() = clips.map { it.copy(volume = 1f, muted = false) } to overlays
