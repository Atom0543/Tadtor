package app.tadtor.video

import androidx.compose.ui.graphics.ImageBitmap
import app.tadtor.ProjectMeta
import app.tadtor.Settings
import app.tadtor.Store
import app.tadtor.TYPE_AUDIO
import app.tadtor.TYPE_IMAGE
import app.tadtor.TYPE_VIDEO
import app.tadtor.encodePng
import app.tadtor.audio.splitAt
import app.tadtor.audio.volT
import app.tadtor.writeTextSafely
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.max
import kotlin.math.roundToInt

/** Where imported files go: the main video row, floating on top, or a sound row. */
const val PLACE_MAIN = 0
const val PLACE_OVER = 1
const val PLACE_SOUND = 2

/**
 * What the open video editor lets an AI helper do. The editor sets [Agent.link] while it is open; every change
 * goes through [commit], so each tool call is one step the person can undo.
 */
class EditorLink(
    val meta: ProjectMeta,
    val doc: () -> VideoDoc,
    val commit: (VideoDoc) -> Unit,
    val undo: () -> Unit,
    val seek: (Double) -> Unit,
    val select: (Set<String>) -> Unit,
    val import: suspend (paths: List<String>, place: Int, at: Double) -> Unit,
    val addText: (text: String, at: Double, length: Double) -> String,
    val retext: (Overlay, String) -> Overlay,
    val autoSub: (Settings) -> Unit,
    val subJob: SubJob,
    val images: () -> Map<String, ImageBitmap>,
)

/** A tool's answer: text, optionally a PNG picture, and whether it failed. */
class ToolResult(val text: String, val png: ByteArray? = null, val failed: Boolean = false)

/** One tool as MCP lists it. */
class ToolDef(val name: String, val description: String, val schema: JsonObject)

/** The bridge between AI tools and the app: the open editor and how to open a project. */
object Agent {
    var link: EditorLink? = null
    var openProject: (ProjectMeta) -> Unit = {}
    // a running export started by a tool: 0..1 while working, its result after
    var exportProgress = -1f
    var exportResult = ""
    var exportJob: Job? = null
}

private fun obj(vararg props: Pair<String, JsonObject>, required: List<String> = emptyList()) = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") { for ((k, v) in props) put(k, v) }
    if (required.isNotEmpty()) putJsonArray("required") { required.forEach { add(JsonPrimitive(it)) } }
}
private fun p(type: String, description: String) = buildJsonObject { put("type", type); put("description", description) }
private fun arr(items: JsonObject, description: String) = buildJsonObject { put("type", "array"); put("description", description); put("items", items) }

private const val SHAPE_HELP = "\"16:9\" (default), \"9:16\", \"1:1\", any W:H such as \"4:5\" or \"21:9\", or \"source\" to take the shape of the first video added"

/** The tools an AI helper gets. Times are timeline seconds; positions and sizes are canvas pixels (the frame at 1080 on its short side). */
val agentTools = listOf(
    ToolDef("list_projects", "List the user's Tadtor projects (video, audio, image) with their ids.", obj()),
    ToolDef(
        "create_video_project", "Create a new empty video project and open it in the editor.",
        obj("name" to p("string", "Project name"), "aspect" to p("string", SHAPE_HELP), required = listOf("name")),
    ),
    ToolDef("open_project", "Open a video project in the editor so it can be edited. Editing tools work on the open project.", obj("id" to p("string", "Project id from list_projects"), required = listOf("id"))),
    ToolDef(
        "get_timeline",
        "Everything in the open video project: main clips (in order), overlays (text, pictures, stickers, floating videos) with lane and position, sound clips with volume keys, subtitles and their style. Ids from here are used by the other tools.",
        obj(),
    ),
    ToolDef(
        "import_media", "Bring files from this computer into the open project.",
        obj(
            "paths" to arr(p("string", "absolute path"), "Video, picture or sound files"),
            "place" to p("string", "\"main\" (end of the main video row, default), \"overlay\" (floating on top) or \"sound\" (a sound row)"),
            "at" to p("number", "Timeline second for overlay/sound (default: the playhead)"),
            required = listOf("paths"),
        ),
    ),
    ToolDef(
        "add_text", "Add a text overlay (centred unless x/y given).",
        obj("text" to p("string", "The text"), "at" to p("number", "Start second"), "length" to p("number", "Seconds shown (default 3)"), "x" to p("number", "Centre x"), "y" to p("number", "Centre y"), required = listOf("text", "at")),
    ),
    ToolDef(
        "update_items",
        "Change items by id in one undoable step. Fields that apply: main clip: in, out (source seconds), speed, volume, muted. Overlay: at, length, lane, x, y, width, height, rotation, opacity, text (text overlays). Sound: at, lane, volume, muted, fade_in, fade_out. Subtitle: at, length, text. Volume is 1 = as recorded.",
        obj("changes" to arr(buildJsonObject { put("type", "object"); put("description", "{\"id\": ..., field: value, ...}") }, "One object per item"), required = listOf("changes")),
    ),
    ToolDef("delete_items", "Delete items (any kind) by id in one undoable step.", obj("ids" to arr(p("string", "id"), "Ids to delete"), required = listOf("ids"))),
    ToolDef(
        "split", "Cut the item under timeline second `at` in two (a main clip unless `id` names an overlay or sound).",
        obj("at" to p("number", "Timeline second"), "id" to p("string", "Item to cut (optional)"), required = listOf("at")),
    ),
    ToolDef(
        "set_volume_keys", "Make a sound clip's volume slide between points (seconds from the clip's start; volume 1 = as recorded). An empty list removes the points.",
        obj("id" to p("string", "Sound clip id"), "keys" to arr(buildJsonObject { put("type", "object"); put("description", "{\"t\": seconds into the clip, \"volume\": number}") }, "Volume points"), required = listOf("id", "keys")),
    ),
    ToolDef(
        "auto_subtitle", "Start transcribing the project's speech into timed subtitles (replaces existing subtitles). Runs in the background: poll subtitle_status. Uses the engine chosen in the app unless `engine` is given.",
        obj("language" to p("string", "\"th\" (default), \"en\" or \"auto\""), "engine" to p("string", "\"local\" (this computer) or \"openai\"")),
    ),
    ToolDef("subtitle_status", "Whether automatic subtitles are still running, and the result or error.", obj()),
    ToolDef(
        "edit_subtitles",
        "Fix subtitles in one undoable step, as a person proofreading would: change text/timing by id, delete lines, add new ones. Use \\n for a line break; keep each subtitle to at most 2 short lines.",
        obj(
            "change" to arr(buildJsonObject { put("type", "object"); put("description", "{\"id\", \"text\"?, \"at\"?, \"length\"?}") }, "Lines to change"),
            "delete" to arr(p("string", "id"), "Lines to delete"),
            "add" to arr(buildJsonObject { put("type", "object"); put("description", "{\"at\", \"length\", \"text\"}") }, "Lines to add"),
        ),
    ),
    ToolDef(
        "set_subtitle_style", "Change how all subtitles look.",
        obj(
            "font" to p("string", "Font name"), "size" to p("number", "Text size in canvas pixels (default 64)"), "bold" to p("boolean", "Bold"),
            "color" to p("string", "Text colour #RRGGBB"), "outline" to p("number", "Outline width"), "outline_color" to p("string", "#RRGGBB"),
            "background" to p("string", "Box behind the text #AARRGGBB, or \"none\""), "y" to p("number", "Vertical position 0.05..0.95 of the height (default 0.86)"),
        ),
    ),
    ToolDef("save_srt", "Save the subtitles as an .srt file.", obj("path" to p("string", "Absolute path ending in .srt"), required = listOf("path"))),
    ToolDef("render_frame", "See the finished picture at a timeline second, as a PNG (also moves the editor's playhead there).", obj("at" to p("number", "Timeline second"), required = listOf("at"))),
    ToolDef("set_shape", "Change the open project's frame shape. Things on top keep their place relative to the frame.", obj("aspect" to p("string", SHAPE_HELP), required = listOf("aspect"))),
    ToolDef("undo", "Undo the last change (the person can also press undo in the app).", obj()),
    ToolDef(
        "export_video", "Start exporting the open project to an MP4 file (subtitles burned in). Runs in the background: poll export_status.",
        obj("path" to p("string", "Absolute path ending in .mp4"), "height" to p("number", "Pixels on the short side: 720, 1080 (default), 1440 (2K) or 2160 (4K)"), required = listOf("path")),
    ),
    ToolDef("export_status", "Progress or result of export_video.", obj()),
)

private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.content
private fun JsonObject.num(k: String) = this[k]?.jsonPrimitive?.doubleOrNull
private fun JsonObject.bool(k: String) = this[k]?.jsonPrimitive?.booleanOrNull
private fun JsonObject.list(k: String) = (this[k] as? JsonArray) ?: JsonArray(emptyList())
private fun r1(d: Double) = (d * 1000).roundToInt() / 1000.0

/** #RRGGBB or #AARRGGBB as an ARGB number, or null. */
private fun colour(s: String?): Long? {
    val h = s?.removePrefix("#") ?: return null
    val v = h.toLongOrNull(16) ?: return null
    return if (h.length == 6) 0xFF000000 or v else if (h.length == 8) v else null
}

private fun typeName(t: Int) = if (t == TYPE_VIDEO) "video" else if (t == TYPE_AUDIO) "audio" else if (t == TYPE_IMAGE) "image" else "other"

private fun timeline(d: VideoDoc, meta: ProjectMeta): JsonObject {
    val starts = d.starts()
    return buildJsonObject {
        put("project", meta.name); put("id", meta.id)
        put("aspect", d.shapeName)
        put("canvas", "${d.canvas.first}x${d.canvas.second}"); put("length", r1(d.length))
        putJsonArray("main_clips") {
            d.clips.forEachIndexed { i, c ->
                add(buildJsonObject {
                    put("id", c.id); put("kind", if (c.kind == CLIP_VIDEO) "video" else if (c.kind == CLIP_IMAGE) "picture" else "colour")
                    put("name", c.name); put("start", r1(starts[i])); put("length", r1(c.length))
                    if (c.kind == CLIP_VIDEO) { put("in", r1(c.inS)); put("out", r1(c.outS)); put("source_length", r1(c.srcLen)); put("speed", c.speed); put("volume", c.volume); put("muted", c.muted)
                        if (c.curved) put("speed_curve", buildJsonArray { for (s in c.curve) add(buildJsonObject { put("along", s.p); put("speed", s.v) }) })
                        if (c.rev != null) put("reversed", true)
                    }
                })
            }
        }
        putJsonArray("overlays") {
            for (o in d.overlays) add(buildJsonObject {
                put("id", o.id); put("kind", if (o.kind == OV_TEXT) "text" else if (o.kind == OV_STICKER) "sticker" else if (o.kind == OV_VIDEO) "video" else "picture")
                put("name", o.name); o.text?.let { put("text", it.text) }; put("at", r1(o.at)); put("length", r1(o.length)); put("lane", o.lane)
                val k = o.keys.first()
                put("x", k.x.roundToInt()); put("y", k.y.roundToInt()); put("width", k.w.roundToInt()); put("height", k.h.roundToInt())
                if (o.animated) put("keyframes", o.keys.size)
            })
        }
        putJsonArray("sounds") {
            for (a in d.audio) add(buildJsonObject {
                put("id", a.id); put("name", a.name); put("at", r1(a.at)); put("length", r1(a.length)); put("lane", a.lane); put("volume", a.volume); put("muted", a.muted)
                if (a.vol.isNotEmpty()) putJsonArray("volume_keys") { a.vol.forEach { k -> add(buildJsonObject { put("t", r1(a.volT(k))); put("volume", k.v) }) } }
            })
        }
        putJsonArray("subtitles") { d.subs.sortedBy { it.at }.forEach { s -> add(buildJsonObject { put("id", s.id); put("at", r1(s.at)); put("length", r1(s.length)); put("text", s.text) }) } }
        putJsonObject("subtitle_style") { put("font", d.subStyle.font); put("size", d.subStyle.size); put("bold", d.subStyle.bold); put("y", d.subY) }
    }
}

/** Runs tool [name] with [args]. Call on the UI thread: it reads and changes the open editor. */
suspend fun callTool(name: String, args: JsonObject, scope: CoroutineScope): ToolResult {
    if (name == "list_projects") {
        val list = Store.listProjects()
        return ToolResult(buildJsonArray { list.forEach { m -> add(buildJsonObject { put("id", m.id); put("name", m.name); put("type", typeName(m.type)) }) } }.toString())
    }
    if (name == "create_video_project" || name == "open_project") {
        val meta = if (name == "create_video_project") {
            val (a, rw, rh) = parseShape(args.str("aspect"))
            createVideoProject(args.str("name") ?: "Video", a, rw, rh)
        } else Store.listProjects().firstOrNull { it.id == args.str("id") } ?: return ToolResult("No project with that id", failed = true)
        if (meta.type != TYPE_VIDEO) return ToolResult("Only video projects can be edited here", failed = true)
        Agent.openProject(meta)
        // the editor registers itself once it is on screen
        repeat(50) { if (Agent.link?.meta?.id == meta.id) return ToolResult("Opened \"${meta.name}\" (id ${meta.id})") ; delay(100) }
        return ToolResult("The project did not open in time", failed = true)
    }
    if (name == "export_status") {
        return if (Agent.exportProgress >= 0) ToolResult("Exporting: ${(Agent.exportProgress * 100).roundToInt()}%")
        else ToolResult(Agent.exportResult.ifEmpty { "No export has been started" })
    }
    val link = Agent.link ?: return ToolResult("No video project is open. Use open_project or create_video_project first.", failed = true)
    val d = link.doc()
    if (name == "get_timeline") return ToolResult(timeline(d, link.meta).toString())
    if (name == "set_shape") {
        val (a, rw, rh) = parseShape(args.str("aspect"))
        link.commit(d.reshaped(a, rw, rh))
        return ToolResult("Shape is now ${link.doc().shapeName}")
    }
    if (name == "undo") { link.undo(); return ToolResult("Undone") }
    if (name == "import_media") {
        val paths = args.list("paths").map { it.jsonPrimitive.content }
        val missing = paths.filter { !kotlinx.io.files.SystemFileSystem.exists(Path(it)) }
        if (missing.isNotEmpty()) return ToolResult("Not found: ${missing.joinToString()}", failed = true)
        val where = args.str("place")
        val before = d.clips.size + d.overlays.size + d.audio.size
        link.import(paths, if (where == "overlay") PLACE_OVER else if (where == "sound") PLACE_SOUND else PLACE_MAIN, args.num("at") ?: -1.0)
        val after = link.doc().let { it.clips.size + it.overlays.size + it.audio.size }
        return ToolResult("Added ${after - before} item(s). Use get_timeline to see them.", failed = after == before)
    }
    if (name == "add_text") {
        val id = link.addText(args.str("text") ?: "", args.num("at") ?: 0.0, args.num("length") ?: 3.0)
        val x = args.num("x")
        val y = args.num("y")
        if (x != null || y != null) {
            val now = link.doc()
            link.commit(now.copy(overlays = now.overlays.map { o -> if (o.id == id) o.copy(keys = o.keys.map { k -> k.copy(x = x?.toFloat() ?: k.x, y = y?.toFloat() ?: k.y) }) else o }))
        }
        return ToolResult("Added text $id")
    }
    if (name == "update_items") {
        var n = d
        val unknown = mutableListOf<String>()
        for (e in args.list("changes")) {
            val c = e.jsonObject
            val id = c.str("id") ?: continue
            if (n.clips.any { it.id == id }) {
                n = n.copy(clips = n.clips.map { v ->
                    if (v.id != id) v else v.copy(
                        inS = c.num("in") ?: v.inS, outS = c.num("out") ?: v.outS, speed = c.num("speed")?.toFloat() ?: v.speed,
                        volume = c.num("volume")?.toFloat() ?: v.volume, muted = c.bool("muted") ?: v.muted,
                    )
                })
            } else if (n.overlays.any { it.id == id }) {
                n = n.copy(overlays = n.overlays.map { o ->
                    if (o.id != id) o else {
                        val moved = o.copy(
                            at = c.num("at") ?: o.at, length = c.num("length") ?: o.length, lane = c.num("lane")?.toInt() ?: o.lane,
                            keys = o.keys.map { k ->
                                k.copy(
                                    x = c.num("x")?.toFloat() ?: k.x, y = c.num("y")?.toFloat() ?: k.y, w = c.num("width")?.toFloat() ?: k.w, h = c.num("height")?.toFloat() ?: k.h,
                                    rotation = c.num("rotation")?.toFloat() ?: k.rotation, opacity = c.num("opacity")?.toFloat() ?: k.opacity,
                                )
                            },
                        )
                        val t = c.str("text")
                        if (t != null && moved.kind == OV_TEXT) link.retext(moved, t) else moved
                    }
                })
            } else if (n.audio.any { it.id == id }) {
                n = n.copy(audio = n.audio.map { a ->
                    if (a.id != id) a else a.copy(
                        at = c.num("at") ?: a.at, lane = c.num("lane")?.toInt() ?: a.lane, volume = c.num("volume")?.toFloat() ?: a.volume,
                        muted = c.bool("muted") ?: a.muted, fadeIn = c.num("fade_in") ?: a.fadeIn, fadeOut = c.num("fade_out") ?: a.fadeOut,
                    )
                })
            } else if (n.subs.any { it.id == id }) {
                n = n.copy(subs = n.subs.map { s -> if (s.id != id) s else s.copy(at = c.num("at") ?: s.at, length = c.num("length") ?: s.length, text = c.str("text") ?: s.text) })
            } else unknown += id
        }
        link.commit(n)
        return ToolResult(if (unknown.isEmpty()) "Updated" else "Updated; unknown ids: ${unknown.joinToString()}")
    }
    if (name == "delete_items") {
        val ids = args.list("ids").map { it.jsonPrimitive.content }.toSet()
        link.commit(d.copy(clips = d.clips.filter { it.id !in ids }, overlays = d.overlays.filter { it.id !in ids }, audio = d.audio.filter { it.id !in ids }, subs = d.subs.filter { it.id !in ids }))
        link.select(emptySet())
        return ToolResult("Deleted")
    }
    if (name == "split") {
        val t = args.num("at") ?: return ToolResult("at is needed", failed = true)
        val id = args.str("id")
        val o = d.overlays.firstOrNull { it.id == id && t > it.at + .05 && t < it.end - .05 }
        if (o != null) {
            val rt = t - o.at
            val left = o.copy(length = rt, keys = o.keys.filter { it.t <= rt }.ifEmpty { listOf(o.stateAt(rt)) })
            val right = o.copy(id = app.tadtor.audio.newId(), at = t, length = o.length - rt, inS = if (o.kind == OV_VIDEO) o.inS + rt else o.inS, keys = (listOf(o.stateAt(rt)) + o.keys.filter { it.t > rt }).map { it.copy(t = it.t - rt) })
            link.commit(d.copy(overlays = d.overlays.flatMap { if (it.id == o.id) listOf(left, right) else listOf(it) }))
            return ToolResult("Split; the right part is ${right.id}")
        }
        if (d.audio.any { it.id == id }) {
            val (list, right) = d.audio.splitAt(t, id) ?: return ToolResult("Nothing to cut there", failed = true)
            link.commit(d.copy(audio = list))
            return ToolResult("Split; the right part is $right")
        }
        val main = d.clipAt(t) ?: return ToolResult("No main clip at that second", failed = true)
        val (c, s) = main
        if (t - s <= .05 || s + c.length - t <= .05) return ToolResult("Too close to the clip's edge", failed = true)
        val (left, right) = if (c.kind == CLIP_VIDEO) c.cutAt(t - s, app.tadtor.audio.newId()) else c.copy(outS = t - s) to c.copy(id = app.tadtor.audio.newId(), outS = c.outS - (t - s))
        link.commit(d.copy(clips = d.clips.flatMap { if (it.id == c.id) listOf(left, right.copy(trans = TR_NONE)) else listOf(it) }))
        return ToolResult("Split; the right part is ${right.id}")
    }
    if (name == "set_volume_keys") {
        val id = args.str("id")
        val a = d.audio.firstOrNull { it.id == id } ?: return ToolResult("No sound clip with that id", failed = true)
        val keys = args.list("keys").mapNotNull { e ->
            val k = e.jsonObject
            val t = k.num("t") ?: return@mapNotNull null
            app.tadtor.audio.VolKey(a.inS + t * a.speed, (k.num("volume") ?: 1.0).toFloat())
        }.sortedBy { it.s }
        link.commit(d.copy(audio = d.audio.map { if (it.id == id) it.copy(vol = keys) else it }))
        return ToolResult("Set ${keys.size} volume point(s)")
    }
    if (name == "auto_subtitle") {
        if (link.subJob.busy) return ToolResult("Already running: ${link.subJob.stage}")
        val base = Store.loadSettings()
        val e = args.str("engine")
        val s = base.copy(sttLang = args.str("language") ?: base.sttLang, sttEngine = if (e == "openai") STT_CLOUD else if (e == "local") STT_LOCAL else base.sttEngine)
        if (s.sttEngine == STT_LOCAL && !sttModelReady(s.sttModel)) return ToolResult("The speech model is not downloaded yet. Ask the person to open Text > Auto subtitles in Tadtor and press Download (one time).", failed = true)
        if (s.sttEngine == STT_CLOUD && s.openAiKey.isBlank()) return ToolResult("No OpenAI key is set in Tadtor's Auto subtitles window.", failed = true)
        link.autoSub(s)
        return ToolResult("Started. Poll subtitle_status until it is done, then read the subtitles with get_timeline and fix them with edit_subtitles.")
    }
    if (name == "subtitle_status") {
        val j = link.subJob
        return if (j.busy) ToolResult("Running: ${j.stage}")
        else if (j.error.isNotEmpty()) ToolResult("Failed: ${j.error}", failed = true)
        else ToolResult("Done: ${d.subs.size} subtitle line(s). Read them with get_timeline.")
    }
    if (name == "edit_subtitles") {
        val drop = args.list("delete").map { it.jsonPrimitive.content }.toSet()
        val changes = args.list("change").associate { e -> e.jsonObject.let { (it.str("id") ?: "") to it } }
        val added = args.list("add").mapNotNull { e ->
            val o = e.jsonObject
            Sub(app.tadtor.audio.newId(), o.num("at") ?: return@mapNotNull null, max(.1, o.num("length") ?: 2.0), o.str("text") ?: "")
        }
        val subs = d.subs.filter { it.id !in drop }.map { s ->
            val c = changes[s.id] ?: return@map s
            s.copy(text = c.str("text") ?: s.text, at = c.num("at") ?: s.at, length = c.num("length")?.let { max(.1, it) } ?: s.length)
        } + added
        link.commit(d.copy(subs = subs.sortedBy { it.at }))
        return ToolResult("Subtitles now ${subs.size} line(s); changed ${changes.size}, deleted ${drop.size}, added ${added.size}")
    }
    if (name == "set_subtitle_style") {
        val st = d.subStyle
        val bg = args.str("background")
        val next = st.copy(
            font = args.str("font") ?: st.font, size = args.num("size")?.toFloat() ?: st.size, bold = args.bool("bold") ?: st.bold,
            color = colour(args.str("color")) ?: st.color, stroke = args.num("outline")?.toFloat() ?: st.stroke,
            strokeColor = colour(args.str("outline_color")) ?: st.strokeColor, bg = if (bg == "none") 0L else colour(bg) ?: st.bg,
        )
        link.commit(d.copy(subStyle = next, subY = args.num("y")?.toFloat()?.coerceIn(.05f, .95f) ?: d.subY))
        return ToolResult("Subtitle style set")
    }
    if (name == "save_srt") {
        val path = args.str("path") ?: return ToolResult("path is needed", failed = true)
        withContext(Dispatchers.Default) { writeTextSafely(Path(path), d.subs.toSrt()) }
        return ToolResult("Saved ${d.subs.size} line(s) to $path")
    }
    if (name == "render_frame") {
        val t = (args.num("at") ?: 0.0).coerceIn(0.0, max(0.0, d.length))
        link.seek(t)
        val img = renderStill(d, link.meta.id, t, 540, link.images())
        return ToolResult("Frame at ${r1(t)} s", png = encodePng(img))
    }
    if (name == "export_video") {
        val path = args.str("path") ?: return ToolResult("path is needed", failed = true)
        if (Agent.exportProgress >= 0) return ToolResult("An export is already running")
        val want = args.num("height") ?: 1080.0
        val h = EXPORT_SHORT.minBy { kotlin.math.abs(it - want) }
        Agent.exportProgress = 0f
        Agent.exportResult = ""
        val images = link.images()
        Agent.exportJob = scope.launch {
            try {
                val err = exportVideo(d, link.meta.id, path, h, d.fps, images) { Agent.exportProgress = it }
                Agent.exportResult = if (err == null) "Done: $path" else "Failed: $err"
            } catch (e: kotlinx.coroutines.CancellationException) {
                Agent.exportResult = "Stopped"
            } finally {
                Agent.exportProgress = -1f
            }
        }
        return ToolResult("Export started. Poll export_status.")
    }
    return ToolResult("Unknown tool $name", failed = true)
}

/** A [ToolResult] as MCP content. */
@OptIn(ExperimentalEncodingApi::class)
fun ToolResult.toMcp(): JsonElement = buildJsonObject {
    putJsonArray("content") {
        add(buildJsonObject { put("type", "text"); put("text", text) })
        png?.let { add(buildJsonObject { put("type", "image"); put("mimeType", "image/png"); put("data", Base64.encode(it)) }) }
    }
    put("isError", failed)
}
