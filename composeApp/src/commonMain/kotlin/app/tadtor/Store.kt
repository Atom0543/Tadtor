package app.tadtor

import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

const val TYPE_VIDEO = 1
const val TYPE_AUDIO = 2
const val TYPE_IMAGE = 3

const val LANG_TH = 0
const val LANG_EN = 1

@Serializable
// stt*: how automatic subtitles listen (engine code, model index, language, the OpenAI key for the cloud engine)
// wheelPans: a plain mouse wheel scrolls the timeline sideways (Shift+wheel up and down); keys: shortcuts the user changed
data class Settings(
    val lang: Int = LANG_TH,
    val ffmpeg: String = "",
    val sttEngine: Int = 0,
    val sttModel: Int = 0,
    val sttLang: String = "th",
    val openAiKey: String = "",
    val wheelPans: Boolean = true,
    val keys: List<Shortcut> = emptyList(),
)

@Serializable
data class ProjectMeta(
    val id: String,
    val name: String,
    val type: Int,
    val created: Long,
    val modified: Long,
)

val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

fun readTextOrNull(path: Path): String? {
    if (!SystemFileSystem.exists(path)) return null
    return SystemFileSystem.source(path).buffered().use { it.readString() }
}

/** Writes to a temp file first, then swaps it in, so a crash never leaves a half-written file. */
fun writeTextSafely(path: Path, text: String) {
    path.parent?.let { SystemFileSystem.createDirectories(it) }
    val tmp = Path("$path.tmp")
    SystemFileSystem.sink(tmp).buffered().use { it.writeString(text) }
    SystemFileSystem.atomicMove(tmp, path)
}

fun deleteRecursively(path: Path) {
    if (!SystemFileSystem.exists(path)) return
    if (SystemFileSystem.metadataOrNull(path)?.isDirectory == true) {
        SystemFileSystem.list(path).forEach { deleteRecursively(it) }
    }
    SystemFileSystem.delete(path)
}

object Store {
    private val root = Path(appDataDir())
    private val settingsFile = Path(root, "settings.json")
    private val projectsDir = Path(root, "projects")

    fun loadSettings(): Settings =
        readTextOrNull(settingsFile)?.let { runCatching { json.decodeFromString<Settings>(it) }.getOrNull() } ?: Settings()

    fun saveSettings(s: Settings) = writeTextSafely(settingsFile, json.encodeToString(s))

    fun projectDir(id: String) = Path(projectsDir, id)

    fun thumbnail(id: String): Path? = Path(projectDir(id), "thumb.png").takeIf { SystemFileSystem.exists(it) }

    /** Newest first. A project folder with an unreadable meta.json is skipped, not deleted. */
    fun listProjects(): List<ProjectMeta> {
        if (!SystemFileSystem.exists(projectsDir)) return emptyList()
        return SystemFileSystem.list(projectsDir)
            .mapNotNull { dir -> readTextOrNull(Path(dir, "meta.json"))?.let { runCatching { json.decodeFromString<ProjectMeta>(it) }.getOrNull() } }
            .sortedByDescending { it.modified }
    }

    fun createProject(type: Int, name: String): ProjectMeta {
        val now = nowMillis()
        var id = now.toString(36)
        while (SystemFileSystem.exists(projectDir(id))) id += "x"
        val meta = ProjectMeta(id, name, type, now, now)
        saveMeta(meta)
        return meta
    }

    fun saveMeta(meta: ProjectMeta) = writeTextSafely(Path(projectDir(meta.id), "meta.json"), json.encodeToString(meta))

    fun rename(meta: ProjectMeta, name: String): ProjectMeta {
        val renamed = meta.copy(name = name, modified = nowMillis())
        saveMeta(renamed)
        return renamed
    }

    fun deleteProject(id: String) = deleteRecursively(projectDir(id))

    fun readProjectFile(id: String, name: String): String? = readTextOrNull(Path(projectDir(id), name))

    /** Saves a project's content file and bumps its "last edited" time. */
    fun writeProjectFile(meta: ProjectMeta, name: String, text: String) {
        writeTextSafely(Path(projectDir(meta.id), name), text)
        saveMeta(meta.copy(modified = nowMillis()))
    }

    fun assetPath(id: String, name: String) = Path(projectDir(id), "assets", name).toString()

    /**
     * Brings a file the user picked into the project, so the project keeps working if the original moves.
     * It is streamed, never held in memory whole; the picker's own copy (Android) is moved in rather than copied again.
     */
    fun importAsset(id: String, source: String): String {
        val base = source.substringAfterLast('\\').substringAfterLast('/')
        val name = "${nowMillis().toString(36)}_$base"
        val dest = Path(assetPath(id, name))
        dest.parent?.let { SystemFileSystem.createDirectories(it) }
        val picked = pickedDir()
        val moved = picked != null && source.startsWith(picked) && runCatching { SystemFileSystem.atomicMove(Path(source), dest) }.isSuccess
        if (!moved) SystemFileSystem.source(Path(source)).buffered().use { s -> SystemFileSystem.sink(dest).buffered().use { it.transferFrom(s) } }
        return name
    }

    fun writeBytes(path: Path, bytes: ByteArray) {
        path.parent?.let { SystemFileSystem.createDirectories(it) }
        SystemFileSystem.sink(path).buffered().use { it.write(bytes) }
    }

    fun saveThumbnail(id: String, png: ByteArray) = writeBytes(Path(projectDir(id), "thumb.png"), png)

    fun deleteThumbnail(id: String) = SystemFileSystem.delete(Path(projectDir(id), "thumb.png"), mustExist = false)

    fun readThumbnail(id: String): ByteArray? =
        thumbnail(id)?.let { p -> runCatching { SystemFileSystem.source(p).buffered().use { it.readByteArray() } }.getOrNull() }
}
