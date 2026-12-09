package app.tadtor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.tadtor.cover.CoverTool
import app.tadtor.image.ImageEditor
import app.tadtor.audio.AudioEditor
import app.tadtor.audio.NewAudioDialog
import app.tadtor.audio.createSimpleAudio
import app.tadtor.audio.soundExts
import kotlinx.coroutines.Job
import app.tadtor.video.NewVideoDialog
import app.tadtor.video.VideoEditor
import app.tadtor.video.Agent
import app.tadtor.video.createVideoProject
import app.tadtor.video.videoExts
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

const val SCREEN_HOME = 0
const val SCREEN_PROJECT = 1
const val SCREEN_COVER = 2
const val SCREEN_SETTINGS = 3

@Composable
fun App() {
    var settings by remember { mutableStateOf(Store.loadSettings()) }
    var projects by remember { mutableStateOf(Store.listProjects()) }
    var screen by remember { mutableStateOf(SCREEN_HOME) }
    var current by remember { mutableStateOf<ProjectMeta?>(null) }
    var ffmpeg by remember { mutableStateOf<String?>(null) }
    var newVideo by remember { mutableStateOf(false) }
    var newAudio by remember { mutableStateOf(false) }
    var pickJob by remember { mutableStateOf<Job?>(null) }
    var startFiles by remember { mutableStateOf(emptyList<String>()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { Fonts.install() }; Stickers.load() } }
    // AI tools open projects the same way the home screen does
    Agent.openProject = { m -> current = m; startFiles = emptyList(); projects = Store.listProjects(); screen = SCREEN_PROJECT }
    LaunchedEffect(settings.ffmpeg) {
        ffmpeg = withContext(Dispatchers.IO) { findFfmpeg(settings.ffmpeg) }
        ffmpegExe = ffmpeg
    }

    TadtorTheme(settings.lang) { CompositionLocalProvider(LocalSettings provides settings) {
        val names = listOf("", tr("วิดีโอ", "Video"), tr("เสียง", "Audio"), tr("รูปภาพ", "Image"))
        val open = current
        val home = { projects = Store.listProjects(); startFiles = emptyList(); screen = SCREEN_HOME }
        if (screen == SCREEN_PROJECT && open != null && open.type == TYPE_IMAGE) {
            ImageEditor(open, onBack = home, onRename = { current = Store.rename(open, it) })
        } else if (screen == SCREEN_PROJECT && open != null && ffmpeg == null) {
            Column(Modifier.fillMaxSize().background(Palette.ground)) {
                BackBar(open.name, home, dot = typeColor(open.type))
                FfmpegMissing(onSettings = { screen = SCREEN_SETTINGS })
            }
        } else if (screen == SCREEN_PROJECT && open != null && open.type == TYPE_AUDIO) {
            AudioEditor(open, startFiles, onBack = home, onRename = { current = Store.rename(open, it) })
        } else if (screen == SCREEN_PROJECT && open != null) {
            VideoEditor(open, startFiles, onBack = home, onRename = { current = Store.rename(open, it) })
        } else if (screen == SCREEN_COVER) {
            CoverTool(onBack = home)
        } else if (screen == SCREEN_SETTINGS) {
            SettingsScreen(settings, ffmpeg, onBack = home, onChange = { settings = it; Store.saveSettings(it) })
        } else {
            HomeScreen(
                projects = projects,
                onSettings = { screen = SCREEN_SETTINGS },
                onCreate = { type ->
                    val n = projects.count { it.type == type } + 1
                    if (type == TYPE_VIDEO) newVideo = true
                    else if (type == TYPE_AUDIO) newAudio = true
                    else { current = Store.createProject(type, "${names[type]} $n"); screen = SCREEN_PROJECT }
                },
                onOpen = { current = it; screen = SCREEN_PROJECT },
                onRename = { p, name -> Store.rename(p, name); projects = Store.listProjects() },
                onDelete = { Store.deleteProject(it.id); projects = Store.listProjects() },
                onCoverTool = { screen = SCREEN_COVER },
                onCoverSet = { projects = Store.listProjects() },
            )
        }
        if (newVideo) {
            val title = tr("เลือกวิดีโอ", "Choose videos")
            val n = projects.count { it.type == TYPE_VIDEO } + 1
            NewVideoDialog(
                onClose = { newVideo = false },
                onBlank = { (aspect, rw, rh) ->
                    newVideo = false
                    current = createVideoProject("${names[TYPE_VIDEO]} $n", aspect, rw, rh)
                    startFiles = emptyList()
                    screen = SCREEN_PROJECT
                },
                onFiles = { (aspect, rw, rh) ->
                    newVideo = false
                    pickJob = scope.launch {
                        val files = pickFiles(title, videoExts, multiple = true)
                        if (files.isEmpty()) return@launch
                        current = createVideoProject("${names[TYPE_VIDEO]} $n", aspect, rw, rh)
                        startFiles = files
                        screen = SCREEN_PROJECT
                    }
                },
            )
        }
        if (newAudio) {
            val title = tr("เลือกเพลงที่จะตัด", "Choose a song to trim")
            val n = projects.count { it.type == TYPE_AUDIO } + 1
            NewAudioDialog(
                onClose = { newAudio = false },
                // the song first: a project is made only once one is picked, named after it
                onSimple = {
                    newAudio = false
                    pickJob = scope.launch {
                        val files = pickFiles(title, soundExts, multiple = false)
                        if (files.isEmpty()) return@launch
                        current = createSimpleAudio(files[0].substringAfterLast('\\').substringAfterLast('/').substringBeforeLast('.'))
                        startFiles = files
                        screen = SCREEN_PROJECT
                    }
                },
                onAdvanced = {
                    newAudio = false
                    current = Store.createProject(TYPE_AUDIO, "${names[TYPE_AUDIO]} $n")
                    startFiles = emptyList()
                    screen = SCREEN_PROJECT
                },
            )
        }
        // the phone copying what was picked for a new project, before it opens
        if (screen == SCREEN_HOME && pickProgress >= 0f) {
            BusyDialog(tr("กำลังคัดลอกไฟล์… ${(pickProgress * 100).toInt()}%", "Copying the file… ${(pickProgress * 100).toInt()}%"), pickProgress) { pickJob?.cancel() }
        }
    } }
}

/** Top bar of every screen except home: back, title, then the screen's own actions. */
@Composable
fun BackBar(title: String, onBack: () -> Unit, dot: Color? = null, onTitle: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    SystemBack(true, onBack)
    Row(
        Modifier.fillMaxWidth().height(52.dp).background(Palette.panel).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr("กลับหน้าแรก", "Back to home")) }
        Spacer(Modifier.width(4.dp))
        if (dot != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(8.dp))
        }
        // the title takes the room the actions leave, and shortens with … only when it has to
        Box(Modifier.weight(1f)) {
            Text(
                title, style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = if (onTitle != null) Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onTitle).padding(horizontal = 6.dp, vertical = 4.dp) else Modifier,
            )
        }
        actions()
    }
}

@Composable
internal fun SettingsScreen(settings: Settings, ffmpeg: String?, onBack: () -> Unit, onChange: (Settings) -> Unit) {
    Column(Modifier.fillMaxSize().background(Palette.ground)) {
        BackBar(tr("ตั้งค่า", "Settings"), onBack)
        Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 32.dp, bottom = 32.dp), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 32.dp)) {
                Text(tr("ภาษา", "Language"), style = MaterialTheme.typography.titleMedium)
                Text(tr("ภาษาของเมนูและข้อความทั้งแอป", "Language for menus and text across the app"), style = MaterialTheme.typography.bodyMedium, color = Palette.textDim)
                Spacer(Modifier.height(14.dp))
                Column(Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, Palette.line, RoundedCornerShape(12.dp))) {
                    LangRow("ไทย", "Thai", settings.lang == LANG_TH) { onChange(settings.copy(lang = LANG_TH)) }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
                    LangRow("English", "อังกฤษ", settings.lang == LANG_EN) { onChange(settings.copy(lang = LANG_EN)) }
                }
                // FFmpeg and MCP are for the computer; the phone has neither
                if (!ON_ANDROID) DesktopSettings(settings, ffmpeg, onChange)
            }
        }
    }
}

@Composable
private fun DesktopSettings(settings: Settings, ffmpeg: String?, onChange: (Settings) -> Unit) {
    WheelSettings(settings, onChange)
    ShortcutSettings(settings, onChange)
    Spacer(Modifier.height(32.dp))
    Text("FFmpeg", style = MaterialTheme.typography.titleMedium)
    Text(
        tr("ใช้ตัด ต่อ และส่งออกเสียงกับวิดีโอ ปล่อยว่างไว้เพื่อให้แอปหาเอง", "Cuts, joins and exports sound and video. Leave empty to let the app find it."),
        style = MaterialTheme.typography.bodyMedium, color = Palette.textDim,
    )
    Spacer(Modifier.height(10.dp))
    var path by remember { mutableStateOf(settings.ffmpeg) }
    OutlinedTextField(
        path, { path = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("C:\\ffmpeg\\bin\\ffmpeg.exe") },
        trailingIcon = { TextButton(onClick = { onChange(settings.copy(ffmpeg = path.trim())) }) { Text(tr("ใช้ที่อยู่นี้", "Use this")) } },
    )
    Spacer(Modifier.height(6.dp))
    if (ffmpeg != null) Text(tr("พบแล้ว: ", "Found: ") + ffmpeg, style = MaterialTheme.typography.bodySmall, color = Palette.accent)
    else Text(tr("ไม่พบ FFmpeg ติดตั้งด้วย winget install Gyan.FFmpeg", "FFmpeg not found. Install it with winget install Gyan.FFmpeg"), style = MaterialTheme.typography.bodySmall, color = Palette.danger)
    Spacer(Modifier.height(32.dp))
    Text(tr("ให้ AI ช่วยตัดต่อ (MCP)", "Let AI edit (MCP)"), style = MaterialTheme.typography.titleMedium)
    Text(
        tr(
            "ตอนแอปเปิดอยู่ AI บนเครื่องนี้ (เช่น Claude) สั่งแก้วิดีโอที่เปิดอยู่ได้ เห็นทุกขั้นบนจอ และกดย้อนกลับได้ทุกครั้ง",
            "While the app is open, AI on this computer (such as Claude) can edit the open video. You see every step and can undo it.",
        ),
        style = MaterialTheme.typography.bodyMedium, color = Palette.textDim,
    )
    Spacer(Modifier.height(10.dp))
    CopyBlock("Claude Code", "claude mcp add --transport http tadtor " + mcpEndpoint())
    val bridge = mcpBridge()
    if (bridge != null) {
        val config = buildJsonObject {
            putJsonObject("mcpServers") {
                putJsonObject("tadtor") { put("command", bridge[0]); putJsonArray("args") { bridge.drop(1).forEach { add(it) } } }
            }
        }
        CopyBlock(tr("Claude Desktop (ใส่ใน claude_desktop_config.json)", "Claude Desktop (in claude_desktop_config.json)"), Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), config))
    }
}

/** Text to paste somewhere else, with a button that copies it. */
@Composable
private fun CopyBlock(label: String, text: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(text) { mutableStateOf(false) }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Palette.textDim, modifier = Modifier.weight(1f))
        TextButton(onClick = { clipboard.setText(AnnotatedString(text)); copied = true }) { Text(if (copied) tr("คัดลอกแล้ว", "Copied") else tr("คัดลอก", "Copy")) }
    }
    SelectionContainer {
        Text(
            text, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Palette.panel).padding(10.dp),
        )
    }
}

@Composable
private fun LangRow(name: String, other: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(if (selected) Palette.panel else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick)
        Spacer(Modifier.width(6.dp))
        Text(name, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.width(8.dp))
        Text(other, style = MaterialTheme.typography.bodyMedium, color = Palette.textFaint)
    }
}

/** A phone-sized window (under 600 dp wide or 480 dp tall): screens stack their panels instead of setting them side by side. */
val androidx.compose.foundation.layout.BoxWithConstraintsScope.compact: Boolean get() = maxWidth < 600.dp || maxHeight < 480.dp
