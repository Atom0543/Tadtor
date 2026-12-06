package app.tadtor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.ExperimentalResourceApi
import tadtor.composeapp.generated.resources.Res

const val ALIGN_LEFT = 0
const val ALIGN_CENTER = 1
const val ALIGN_RIGHT = 2

/** How a text overlay looks. Sizes are canvas pixels (1080-based); colours are ARGB; a transparent [bg] means no box. */
@Serializable
data class TextSpec(
    val text: String,
    val font: String = "Anuphan",
    val size: Float = 90f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val color: Long = 0xFFFFFFFF,
    val stroke: Float = 0f,
    val strokeColor: Long = 0xFF000000,
    val bg: Long = 0x00000000,
    val align: Int = ALIGN_CENTER,
    // above 0: lines wrap at this width (between words, Thai included) instead of running on
    val wrap: Float = 0f,
)

/** Draws [spec] as a picture; [chars] >= 0 shows only that many characters, in the full text's frame. */
expect fun renderText(spec: TextSpec, regular: String?, bold: String?, chars: Int): ImageBitmap

/** How [spec] breaks into lines at [width] pixels: the same breaks [renderText] makes, between words (Thai too). */
expect fun textLines(spec: TextSpec, regular: String?, bold: String?, width: Float): List<String>

const val FONT_LATIN = 0
const val FONT_THAI = 1
const val FONT_OWN = 2

/** A font family. [script] says whether it has Thai letters, or [FONT_OWN] for one the user added; [style] is Sans, Serif, Display, Hand or Mono. */
class FontFace(val name: String, val regular: String, val bold: String?, val script: Int = FONT_OWN, val style: String = "")

/** A bundled family, as listed in files/fonts/fonts.tsv: shown name, file name, Thai, style. */
private class Builtin(val name: String, val file: String, val thai: Boolean, val style: String)

private val fontExts = listOf("ttf", "otf")
val fontPickExts = fontExts

/** Fonts for text overlays: the bundled ones (Google Fonts, OFL) plus any the user adds, all kept in appData/fonts. */
object Fonts {
    private val dir = Path(appDataDir(), "fonts")
    var faces by mutableStateOf<List<FontFace>>(emptyList())
        private set
    private var builtin: List<Builtin> = emptyList()

    @OptIn(ExperimentalResourceApi::class)
    suspend fun install() {
        SystemFileSystem.createDirectories(dir)
        builtin = Res.readBytes("files/fonts/fonts.tsv").decodeToString().lines().filter { it.isNotBlank() }.map { l ->
            val p = l.split('\t')
            Builtin(p[0], p[1], p[2] == "1", p[3])
        }.sortedBy { if (it.name == "Anuphan") 0 else 1 }
        for (b in builtin) for (w in listOf("Regular", "Bold")) {
            val dest = Path(dir, "${b.name}-$w.ttf")
            if (SystemFileSystem.exists(dest)) continue
            val bytes = runCatching { Res.readBytes("files/fonts/${b.file}-$w.ttf") }.getOrNull() ?: continue
            Store.writeBytes(dest, bytes)
        }
        scan()
    }

    private fun scan() {
        val files = SystemFileSystem.list(dir).filter { it.name.substringAfterLast('.').lowercase() in fontExts }
        val byFamily = files.groupBy { f ->
            val base = f.name.substringBeforeLast('.')
            val w = base.substringAfterLast('-', "")
            if (w == "Regular" || w == "Bold") base.substringBeforeLast('-') else base
        }
        val order = builtin.map { it.name }
        faces = byFamily.map { (name, fs) ->
            val bold = fs.firstOrNull { it.name.substringBeforeLast('.').endsWith("-Bold") }
            val regular = fs.firstOrNull { it != bold } ?: bold!!
            val b = builtin.firstOrNull { it.name == name }
            FontFace(name, regular.toString(), if (bold != null && bold != regular) bold.toString() else null, if (b == null) FONT_OWN else if (b.thai) FONT_THAI else FONT_LATIN, b?.style ?: "")
        }.sortedWith(compareBy({ order.indexOf(it.name).let { i -> if (i < 0) 9999 else i } }, { it.name.lowercase() }))
    }

    /** Copies a font file in; returns its family name, or null if it is not a font. */
    fun add(path: String): String? {
        val file = path.substringAfterLast('\\').substringAfterLast('/')
        if (file.substringAfterLast('.').lowercase() !in fontExts) return null
        Store.writeBytes(Path(dir, file), readBytes(path))
        scan()
        val base = file.substringBeforeLast('.')
        return faces.firstOrNull { it.name == base || it.name == base.substringBeforeLast('-') }?.name
    }

    fun find(name: String): FontFace? = faces.firstOrNull { it.name == name } ?: faces.firstOrNull()
}

/** A logo or symbol: [group] is "brand" for logos, else a Material Symbols category; [words] are what a search matches. */
class Sticker(val id: String, val name: String, val color: Long, val group: String, val words: String)

/** Built-in logos (Simple Icons, CC0) and symbols (Material Symbols, Apache-2.0), recoloured on use. */
object Stickers {
    var brands by mutableStateOf<List<Sticker>>(emptyList())
        private set
    var icons by mutableStateOf<List<Sticker>>(emptyList())
        private set
    private var svg: Map<String, String> = emptyMap()

    /** A brand's own colour, or white when it is too dark to see on video. */
    private fun brandColor(hex: String): Long {
        val c = hex.toLong(16)
        val lum = .299 * (c shr 16 and 0xFF) + .587 * (c shr 8 and 0xFF) + .114 * (c and 0xFF)
        return if (lum < 40) 0xFFFFFFFF else 0xFF000000 or c
    }

    @OptIn(ExperimentalResourceApi::class)
    suspend fun load() {
        if (svg.isNotEmpty()) return
        val all = HashMap<String, String>()
        fun rows(bytes: ByteArray) = bytes.decodeToString().lines().filter { it.isNotBlank() }.map { it.split('\t', limit = 4) }
        val b = rows(Res.readBytes("files/stickers/brands.tsv")).map { (id, title, hex, s) -> all[id] = s; Sticker(id, title, brandColor(hex), "brand", title.lowercase()) }
        val i = rows(Res.readBytes("files/stickers/icons.tsv")).map { (id, group, tags, s) ->
            all[id] = s
            val name = id.removePrefix("ms_")
            Sticker(id, name.replace('_', ' '), if (name == "favorite") 0xFFFF3B5C else if (name == "star") 0xFFFFC107 else 0xFFFFFFFF, group, "${name.replace('_', ' ')} $tags")
        }
        svg = all
        brands = b
        icons = i
    }

    /** The sticker drawn [side] pixels on its long side in [tint]. */
    fun render(id: String, tint: Long, side: Int): ImageBitmap? {
        val src = svg[id] ?: return null
        val hex = (tint and 0xFFFFFF).toString(16).padStart(6, '0')
        val alpha = ((tint ushr 24) and 0xFF) / 255f
        val colored = src.replaceFirst("<svg ", "<svg fill=\"#$hex\" fill-opacity=\"$alpha\" ")
        return svgToPng(colored.encodeToByteArray(), side)?.toImageBitmap()
    }
}

/**
 * Pictures for text and sticker overlays, made on demand and kept a while.
 * One per drawing thread: the editor has one, an export makes its own.
 */
class OverlayArt {
    private val cache = LinkedHashMap<String, ImageBitmap>()

    private fun keep(key: String, make: () -> ImageBitmap?): ImageBitmap? {
        cache[key]?.let { return it }
        val img = make() ?: return null
        if (cache.size > 160) cache.remove(cache.keys.first())
        cache[key] = img
        return img
    }

    fun text(spec: TextSpec, chars: Int = -1): ImageBitmap? = keep("t$chars|$spec") {
        val f = Fonts.find(spec.font)
        renderText(spec, f?.regular, f?.bold, chars)
    }

    fun sticker(id: String, tint: Long): ImageBitmap? = keep("s$id|$tint") { Stickers.render(id, tint, 512) }
}
