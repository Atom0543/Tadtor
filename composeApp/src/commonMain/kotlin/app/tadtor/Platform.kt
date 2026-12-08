package app.tadtor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Only what truly differs between Windows and Android lives behind expect/actual.

/** Running on a phone or tablet rather than Windows. */
expect val ON_ANDROID: Boolean

/** Folder where Tadtor keeps settings and projects. */
expect fun appDataDir(): String

expect fun nowMillis(): Long

/**
 * Lets the user pick files. [extensions] are lowercase without the dot ("mp4");
 * empty means any file. Returns absolute paths, empty when cancelled.
 */
expect suspend fun pickFiles(title: String, extensions: List<String>, multiple: Boolean): List<String>

expect fun readBytes(path: String): ByteArray

/**
 * Replaces the file's contents without ever leaving it broken: the new bytes go to a temp file
 * first and are swapped in; if the swap fails the original bytes are written back.
 */
expect fun replaceFileSafely(path: String, bytes: ByteArray, original: ByteArray)

/** HTTP GET; null on any network error or non-200 answer. */
expect fun httpGet(url: String): ByteArray?

/** Sends sound file [path] to OpenAI's whisper-1 in [language] ("auto" lets it guess). Returns its verbose_json answer, or an error. */
expect suspend fun postTranscription(path: String, language: String, key: String): Pair<String?, String?>

/**
 * Cuts the square [left],[top],[side] (source pixels) out of an encoded image,
 * scales it so no side exceeds 1000 px, and returns it as JPEG.
 */
expect fun squareJpeg(image: ByteArray, left: Int, top: Int, side: Int): ByteArray

expect fun encodePng(image: androidx.compose.ui.graphics.ImageBitmap): ByteArray

/** Pixel size of an encoded image, null when it cannot be decoded. */
expect fun imageSize(image: ByteArray): Pair<Int, Int>?

/** Draws an SVG (logos, icons) as a PNG whose longer side is [side] px; null when it cannot be read. */
expect fun svgToPng(svg: ByteArray, side: Int): ByteArray?

/** Asks where to save a new file, suggesting [name]. Returns the absolute path (with [ext]), null when cancelled. */
expect suspend fun pickSaveFile(title: String, name: String, ext: String): String?

/** JPEG bytes of [image]; see-through parts come out white. */
expect fun encodeJpeg(image: androidx.compose.ui.graphics.ImageBitmap, quality: Int): ByteArray

/** Downloads [url] into [dest] (whole file or nothing); [onProgress] gets 0..1. */
expect suspend fun downloadFile(url: String, dest: String, onProgress: (Float) -> Unit): Boolean

/** Cuts the subject out of [image] with the ONNX model at [model]: same size, background see-through. */
expect fun removeBackground(image: androidx.compose.ui.graphics.ImageBitmap, model: String): androidx.compose.ui.graphics.ImageBitmap?

/** Unloads the cut-out model (a few hundred MB) once a cut-out job is done; the next job loads it again. */
expect fun releaseCutout()

/** Frees the pixels of a video frame nothing shows any more, at once instead of whenever the garbage collector runs. */
expect fun releaseFrame(frame: androidx.compose.ui.graphics.ImageBitmap)

/** Puts the window in full screen over the whole monitor, taskbar included, or back (F11 does the same). */
expect fun setFullScreen(on: Boolean)

/** Whether the window is in full screen. */
expect fun isFullScreen(): Boolean

/** Where AI helpers (MCP clients) reach the running app. */
expect fun mcpEndpoint(): String

/** The command that links a stdio-only MCP client (Claude Desktop) to the app; null when not run from an install. */
expect fun mcpBridge(): List<String>?

/** Runs [onBack] for the phone's Back button or gesture while [enabled]; nothing on Windows. */
@androidx.compose.runtime.Composable
expect fun SystemBack(enabled: Boolean, onBack: () -> Unit)

/**
 * Folder where the file picker leaves its own copies of the chosen files (Android); a file there belongs to the
 * app and may be moved rather than copied. Null where the picker gives the user's real files (Windows).
 */
expect fun pickedDir(): String?

/** How far the picker is in copying the chosen files in: -1 when it is not copying, else 0..1. */
var pickProgress by mutableStateOf(-1f)
