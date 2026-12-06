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

class FontFace(val name: String, val regular: String, val bold: String?)

private val builtinFonts = listOf(
    "Anuphan" to "Anuphan", "Kanit" to "Kanit", "Sarabun" to "Sarabun", "Prompt" to "Prompt", "Mitr" to "Mitr",
    "Chakra Petch" to "ChakraPetch", "Bai Jamjuree" to "BaiJamjuree", "Kodchasan" to "Kodchasan", "Charmonman" to "Charmonman",
    "Itim" to "Itim", "Sriracha" to "Sriracha", "Pattaya" to "Pattaya",
)
private val fontExts = listOf("ttf", "otf")
val fontPickExts = fontExts

/** Fonts for text overlays: the bundled ones plus any the user adds, all kept in appData/fonts. */
object Fonts {
    private val dir = Path(appDataDir(), "fonts")
    var faces by mutableStateOf<List<FontFace>>(emptyList())
        private set

    @OptIn(ExperimentalResourceApi::class)
    suspend fun install() {
        SystemFileSystem.createDirectories(dir)
        for ((name, file) in builtinFonts) for (w in listOf("Regular", "Bold")) {
            val dest = Path(dir, "$name-$w.ttf")
            if (SystemFileSystem.exists(dest)) continue
            val bytes = runCatching { Res.readBytes("files/fonts/$file-$w.ttf") }.getOrNull() ?: continue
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
        val order = builtinFonts.map { it.first }
        faces = byFamily.map { (name, fs) ->
            val bold = fs.firstOrNull { it.name.substringBeforeLast('.').endsWith("-Bold") }
            val regular = fs.firstOrNull { it != bold } ?: bold!!
            FontFace(name, regular.toString(), if (bold != null && bold != regular) bold.toString() else null)
        }.sortedWith(compareBy({ order.indexOf(it.name).let { i -> if (i < 0) 99 else i } }, { it.name.lowercase() }))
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

class Sticker(val id: String, val name: String, val color: Long)

/** Built-in logos (Simple Icons, CC0) and symbols (Material Symbols, Apache-2.0), recoloured on use. */
object Stickers {
    val social = listOf(
        Sticker("si_youtube", "YouTube", 0xFFFF0000), Sticker("si_facebook", "Facebook", 0xFF0866FF), Sticker("si_tiktok", "TikTok", 0xFFFFFFFF),
        Sticker("si_instagram", "Instagram", 0xFFFF0069), Sticker("si_line", "LINE", 0xFF00C300), Sticker("si_x", "X", 0xFFFFFFFF),
        Sticker("si_threads", "Threads", 0xFFFFFFFF), Sticker("si_messenger", "Messenger", 0xFF00B2FF), Sticker("si_whatsapp", "WhatsApp", 0xFF25D366),
        Sticker("si_telegram", "Telegram", 0xFF26A5E4), Sticker("si_discord", "Discord", 0xFF5865F2), Sticker("si_twitch", "Twitch", 0xFF9146FF),
        Sticker("si_spotify", "Spotify", 0xFF1ED760), Sticker("si_shopee", "Shopee", 0xFFEE4D2D), Sticker("si_github", "GitHub", 0xFFFFFFFF),
        Sticker("si_linkedin", "LinkedIn", 0xFF0A66C2), Sticker("si_pinterest", "Pinterest", 0xFFBD081C), Sticker("si_snapchat", "Snapchat", 0xFFFFFC00),
        Sticker("si_reddit", "Reddit", 0xFFFF4500), Sticker("si_netflix", "Netflix", 0xFFE50914),
    )
    val icons = listOf(
        "arrow_forward", "arrow_back", "arrow_upward", "arrow_downward", "north_east", "favorite", "star", "thumb_up", "check_circle", "cancel",
        "notifications", "location_on", "play_circle", "chat_bubble", "share", "bolt", "local_fire_department", "mood", "celebration", "music_note",
        "shopping_cart", "call", "mail", "info", "warning", "lightbulb", "visibility", "touch_app", "add_circle", "schedule",
    ).map { Sticker("ms_$it", it, if (it == "favorite") 0xFFFF3B5C else if (it == "star") 0xFFFFC107 else 0xFFFFFFFF) }

    private var svg: Map<String, ByteArray> = emptyMap()

    @OptIn(ExperimentalResourceApi::class)
    suspend fun load() {
        if (svg.isNotEmpty()) return
        svg = (social + icons).mapNotNull { s -> runCatching { s.id to Res.readBytes("files/stickers/${s.id}.svg") }.getOrNull() }.toMap()
    }

    /** The sticker drawn [side] pixels on its long side in [tint]. */
    fun render(id: String, tint: Long, side: Int): ImageBitmap? {
        val src = svg[id]?.decodeToString() ?: return null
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
