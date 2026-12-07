package app.tadtor.cover

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.tadtor.BackBar
import app.tadtor.compact
import app.tadtor.Palette
import app.tadtor.httpGet
import app.tadtor.imageSize
import app.tadtor.pickFiles
import app.tadtor.readBytes
import app.tadtor.replaceFileSafely
import app.tadtor.squareJpeg
import app.tadtor.toImageBitmap
import app.tadtor.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal const val PENDING = 0
internal const val SAVED = 1
internal const val KEPT = 2
internal const val FAILED = 3

internal class Song(val path: String, val name: String, val ext: String, val title: String, val artist: String, cover: ByteArray?) {
    var cover by mutableStateOf(cover)
    var status by mutableIntStateOf(PENDING)
}


@Composable
fun CoverTool(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val songs = remember { mutableStateListOf<Song>() }
    var index by remember { mutableIntStateOf(0) }
    var unreadable by remember { mutableIntStateOf(0) }
    val pickTitle = tr("เลือกไฟล์เพลง", "Choose songs")

    fun addFiles() {
        scope.launch {
            val paths = pickFiles(pickTitle, listOf("mp3", "m4a"), multiple = true)
            if (paths.isEmpty()) return@launch
            val loaded = withContext(Dispatchers.IO) {
                paths.filter { p -> songs.none { it.path == p } }.map { p ->
                    val name = p.substringAfterLast('\\').substringAfterLast('/')
                    val ext = name.substringAfterLast('.', "").lowercase()
                    val tags = runCatching { readTags(readBytes(p), ext) }.getOrNull()
                    if (tags == null) null
                    else Song(p, name, ext, tags.title.ifBlank { name.substringBeforeLast('.') }, tags.artist, tags.cover)
                }
            }
            unreadable = loaded.count { it == null }
            val fresh = loaded.filterNotNull()
            if (fresh.isNotEmpty()) {
                val firstNew = songs.size
                songs.addAll(fresh)
                if (songs.none { it.status == PENDING && songs.indexOf(it) < firstNew }) index = firstNew
            }
        }
    }

    fun next() {
        val after = (index + 1 until songs.size).firstOrNull { songs[it].status == PENDING }
            ?: (0 until index).firstOrNull { songs[it].status == PENDING }
        index = after ?: songs.size
    }

    Column(Modifier.fillMaxSize().background(Palette.ground)) {
        BackBar(tr("ใส่ปกเพลง", "Song covers"), onBack) {
            if (songs.isNotEmpty()) {
                TextButton(onClick = ::addFiles) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("เพิ่มเพลง", "Add songs"))
                }
                Spacer(Modifier.width(8.dp))
            }
        }
        if (songs.isEmpty()) {
            EmptyPick(unreadable, ::addFiles)
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
            val small = compact
            Row(Modifier.fillMaxSize()) {
                // a phone has no room for the list: the songs come one at a time, and the header counts them
                if (!small) {
                    SongList(songs, index) { index = it }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                }
                val song = songs.getOrNull(index)
                if (song == null) {
                    AllDone(songs, onMore = ::addFiles)
                } else {
                    SongEditor(
                        song = song,
                        position = index + 1,
                        total = songs.size,
                        onKeep = { song.status = KEPT; next() },
                        onSaved = { jpeg -> song.cover = jpeg; song.status = SAVED; next() },
                        onFailed = { song.status = FAILED },
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun EmptyPick(unreadable: Int, onPick: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 420.dp).padding(horizontal = 24.dp)) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(Palette.accent.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.LibraryMusic, null, Modifier.size(30.dp), tint = Palette.accent)
            }
            Spacer(Modifier.height(20.dp))
            Text(tr("เลือกเพลงที่จะใส่ปก", "Choose the songs to give covers"), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                tr("ไฟล์ MP3 หรือ M4A เลือกเพลงเดียวหรือหลายเพลงพร้อมกันก็ได้ ถ้าเลือกหลายเพลง แอปจะพาไปเลือกปกทีละเพลงจนครบ",
                    "MP3 or M4A files. Pick one song or several; with several, you go through them one at a time."),
                style = MaterialTheme.typography.bodyMedium, color = Palette.textDim,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onPick, contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)) {
                Text(tr("เลือกไฟล์เพลง", "Choose songs"))
            }
            if (unreadable > 0) {
                Spacer(Modifier.height(14.dp))
                Text(tr("อ่านไฟล์ไม่ได้ $unreadable ไฟล์ จึงข้ามไป", "$unreadable file(s) could not be read and were skipped"), color = Palette.danger, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun SongList(songs: List<Song>, index: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.width(280.dp).fillMaxHeight().background(Palette.panel)) {
        val done = songs.count { it.status == SAVED || it.status == KEPT }
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("เพลง", "Songs"), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.weight(1f))
            Text(tr("เสร็จ $done / ${songs.size}", "$done / ${songs.size} done"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 12.dp)) {
            itemsIndexed(songs, key = { _, s -> s.path }) { i, s ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .background(if (i == index) Palette.hover else Color.Transparent)
                        .clickable { onSelect(i) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverThumb(s.cover, Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artist.ifBlank { s.name }, style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (s.status == SAVED) Icon(Icons.Outlined.CheckCircle, tr("ใส่ปกแล้ว", "Cover saved"), Modifier.size(18.dp), tint = Palette.accent)
                    else if (s.status == KEPT) Icon(Icons.Outlined.RemoveCircleOutline, tr("ใช้ปกเดิม", "Kept the old cover"), Modifier.size(18.dp), tint = Palette.textFaint)
                    else if (s.status == FAILED) Icon(Icons.Outlined.ErrorOutline, tr("บันทึกไม่สำเร็จ", "Could not save"), Modifier.size(18.dp), tint = Palette.danger)
                }
            }
        }
    }
}

@Composable
private fun CoverThumb(bytes: ByteArray?, modifier: Modifier, iconSize: androidx.compose.ui.unit.Dp = 18.dp) {
    val bmp = remember(bytes) { bytes?.toImageBitmap() }
    Box(modifier.background(Palette.raised), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Outlined.MusicNote, null, Modifier.size(iconSize), tint = Palette.textFaint)
    }
}

@Composable
private fun AllDone(songs: List<Song>, onMore: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.CheckCircle, null, Modifier.size(44.dp), tint = Palette.accent)
            Spacer(Modifier.height(14.dp))
            val saved = songs.count { it.status == SAVED }
            Text(tr("ครบทุกเพลงแล้ว", "All songs done"), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                tr("ฝังปกใหม่ $saved เพลง ใช้ปกเดิม ${songs.count { it.status == KEPT }} เพลง", "New cover in $saved, kept ${songs.count { it.status == KEPT }}"),
                color = Palette.textDim,
            )
            Spacer(Modifier.height(20.dp))
            OutlinedButton(onClick = onMore) { Text(tr("เลือกเพลงเพิ่ม", "Choose more songs")) }
        }
    }
}

@Composable
internal fun SongEditor(song: Song, position: Int, total: Int, onKeep: () -> Unit, onSaved: (ByteArray) -> Unit, onFailed: () -> Unit) {
    val scope = rememberCoroutineScope()
    // The image the user picked (full size, any shape); null = nothing picked yet.
    var candidate by remember(song) { mutableStateOf<ByteArray?>(null) }
    var loading by remember(song) { mutableStateOf(false) }
    var saving by remember(song) { mutableStateOf(false) }
    var error by remember(song) { mutableStateOf<String?>(null) }
    val pickImageTitle = tr("เลือกรูปปก", "Choose a cover image")
    val errSave = tr("บันทึกไม่สำเร็จ ไฟล์เพลงยังเป็นของเดิม", "Could not save. The song file is unchanged.")
    val errFormat = tr("ไฟล์นี้มีโครงสร้างที่แอปไม่กล้าแก้ เพื่อไม่ให้ไฟล์เสียจึงไม่ได้ฝังปก", "This file's layout is not safe to edit, so no cover was written.")
    val errImage = tr("เปิดรูปนี้ไม่ได้", "Could not open that image")

    BoxWithConstraints(Modifier.fillMaxSize()) {
    val small = compact
    Column(Modifier.fillMaxSize().padding(horizontal = if (small) 16.dp else 28.dp, vertical = if (small) 14.dp else 22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (total > 1) Text(tr("เพลงที่ $position จาก $total", "Song $position of $total"), style = MaterialTheme.typography.labelMedium, color = Palette.accent)
                Text(song.title, style = if (small) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist.ifBlank { tr("ไม่ทราบศิลปิน", "Unknown artist") } + " · " + song.name, style = MaterialTheme.typography.bodyMedium, color = Palette.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(if (small) 14.dp else 20.dp))
        // the current cover or the one being cropped
        val coverSide = @Composable { m: Modifier ->
            Column(m) {
                val pick = candidate
                if (pick == null && small) Row(verticalAlignment = Alignment.CenterVertically) {
                    // a phone: the current cover small, its buttons beside it, so the search results get the room
                    CoverThumb(song.cover, Modifier.size(112.dp).clip(RoundedCornerShape(10.dp)), iconSize = 36.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(if (song.cover != null) tr("ปกตอนนี้", "Current cover") else tr("เพลงนี้ยังไม่มีปก", "This song has no cover yet"), style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        if (song.cover != null) {
                            OutlinedButton(onClick = onKeep) { Text(tr("ใช้ปกเดิม", "Keep this cover")) }
                            TextButton(onClick = { candidate = song.cover }) { Text(tr("ครอปปกเดิม", "Crop it")) }
                        } else TextButton(onClick = onKeep) { Text(tr("ข้ามเพลงนี้", "Skip this song")) }
                    }
                } else if (pick == null) {
                    Text(tr("ปกตอนนี้", "Current cover"), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(10.dp))
                    CoverThumb(song.cover, Modifier.size(320.dp).clip(RoundedCornerShape(10.dp)), iconSize = 56.dp)
                    Spacer(Modifier.height(14.dp))
                    if (song.cover != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onKeep) { Text(tr("ใช้ปกเดิม", "Keep this cover")) }
                            TextButton(onClick = { candidate = song.cover }) { Text(tr("ครอปปกเดิม", "Crop it")) }
                        }
                    } else {
                        Text(tr("เพลงนี้ยังไม่มีปก", "This song has no cover yet"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
                        Spacer(Modifier.height(6.dp))
                        TextButton(onClick = onKeep, contentPadding = PaddingValues(0.dp)) { Text(tr("ข้ามเพลงนี้", "Skip this song")) }
                    }
                } else {
                    Cropper(
                        image = pick,
                        saving = saving,
                        onCancel = { candidate = null; error = null },
                        onConfirm = { left, top, side ->
                            saving = true
                            error = null
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val jpeg = squareJpeg(pick, left, top, side)
                                        val original = readBytes(song.path)
                                        val updated = withCover(original, song.ext, jpeg)
                                        // Re-read what we are about to write: never put a file on disk we cannot parse back.
                                        if (updated == null || readTags(updated, song.ext)?.cover?.contentEquals(jpeg) != true) null
                                        else { replaceFileSafely(song.path, updated, original); jpeg }
                                    }
                                }
                                saving = false
                                val jpeg = result.getOrNull()
                                if (jpeg != null) onSaved(jpeg)
                                else { error = if (result.isFailure) errSave else errFormat; onFailed() }
                            }
                        },
                    )
                }
                error?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, color = Palette.danger, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        val results = @Composable {
            Results(
                song = song,
                loading = loading,
                onPickUrl = { full, thumb ->
                    loading = true
                    error = null
                    scope.launch {
                        val bytes = withContext(Dispatchers.IO) { httpGet(full)?.takeIf { imageSize(it) != null } ?: httpGet(thumb) }
                        loading = false
                        if (bytes != null) candidate = bytes else error = errImage
                    }
                },
                onPickLocal = {
                    scope.launch {
                        val path = pickFiles(pickImageTitle, listOf("jpg", "jpeg", "png", "webp"), multiple = false).firstOrNull() ?: return@launch
                        val bytes = withContext(Dispatchers.IO) { runCatching { readBytes(path) }.getOrNull()?.takeIf { imageSize(it) != null } }
                        if (bytes != null) { candidate = bytes; error = null } else error = errImage
                    }
                },
            )
        }
        if (small) Column(Modifier.fillMaxSize()) {
            coverSide(Modifier.fillMaxWidth())
            // while cropping, the cropper has the screen to itself
            if (candidate == null) {
                Spacer(Modifier.height(16.dp))
                results()
            }
        } else Row(Modifier.fillMaxSize()) {
            coverSide(Modifier.width(320.dp))
            Spacer(Modifier.width(28.dp))
            results()
        }
    }
    }
}

@Composable
private fun Results(song: Song, loading: Boolean, onPickUrl: (String, String) -> Unit, onPickLocal: () -> Unit) {
    var query by remember(song) { mutableStateOf("") }
    // 0 = not searched yet, 1 = searching, 2 = done
    var state by remember(song) { mutableIntStateOf(0) }
    var hits by remember(song) { mutableStateOf<List<CoverHit>>(emptyList()) }
    val scope = rememberCoroutineScope()

    fun search(typed: String?) {
        state = 1
        scope.launch {
            hits = withContext(Dispatchers.IO) { runCatching { CoverSearch.search(song.title, song.artist, typed) }.getOrDefault(emptyList()) }
            state = 2
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { search(null) }, enabled = state != 1) {
                Icon(Icons.Outlined.Search, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("หาปก", "Find covers"))
            }
            Spacer(Modifier.width(10.dp))
            OutlinedButton(onClick = onPickLocal) {
                Icon(Icons.Outlined.Image, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("รูปจากเครื่อง", "From this computer"))
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            query, { query = it },
            Modifier.fillMaxWidth(),
            placeholder = { Text(tr("ไม่เจอ? พิมพ์ชื่อเพลง + ศิลปินแล้วกด Enter", "Not found? Type song + artist and press Enter")) },
            trailingIcon = { IconButton(onClick = { if (query.isNotBlank()) search(query) }) { Icon(Icons.Outlined.Search, tr("ค้นหา", "Search")) } },
            singleLine = true,
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { if (query.isNotBlank()) search(query) }),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Palette.line),
        )
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxSize()) {
            if (state == 1 || loading) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(if (loading) tr("กำลังโหลดรูป...", "Loading image...") else tr("กำลังค้นจาก iTunes และ Deezer...", "Searching iTunes and Deezer..."), color = Palette.textDim)
                }
            } else if (state == 0) {
                Text(
                    tr("กด \"หาปก\" เพื่อค้นด้วยชื่อเพลงและศิลปินในไฟล์ ปกที่ชื่อเพลงและศิลปินตรงกันจะขึ้นก่อนและมีกรอบสีเน้น",
                        "Press \"Find covers\" to search with the song's title and artist. Covers whose title and artist match come first, outlined."),
                    color = Palette.textFaint, style = MaterialTheme.typography.bodyMedium,
                )
            } else if (hits.isEmpty()) {
                Text(tr("ไม่พบปก ลองพิมพ์ชื่อเพลงและศิลปินเองด้านบน หรือใช้รูปจากเครื่อง", "No covers found. Type the song and artist above, or use an image from this computer."), color = Palette.textDim)
            } else {
                LazyVerticalGrid(GridCells.Adaptive(150.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(hits, key = { it.full }) { h -> HitCell(h) { onPickUrl(h.full, h.thumb) } }
                }
            }
        }
    }
}

@Composable
private fun HitCell(h: CoverHit, onClick: () -> Unit) {
    val img by produceState<ImageBitmap?>(null, h.thumb) {
        value = withContext(Dispatchers.IO) { httpGet(h.thumb)?.toImageBitmap() }
    }
    Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(4.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(Palette.raised)
                .then(if (h.confident) Modifier.border(2.5.dp, Palette.accent, RoundedCornerShape(8.dp)) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            val b = img
            if (b != null) Image(b, null, Modifier.fillMaxSize().padding(if (h.confident) 2.5.dp else 0.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
            else CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            if (h.confident) {
                Text(
                    tr("ตรงกัน", "Match"),
                    Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(5.dp)).background(Palette.accent).padding(horizontal = 6.dp, vertical = 2.dp),
                    color = Palette.onAccent, style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Text(h.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text("${h.artist} · ${h.source}", style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Square crop: drag to move, slider to zoom. The frame is the cover; the result is at most 1000 px a side. */
@Composable
private fun Cropper(image: ByteArray, saving: Boolean, onCancel: () -> Unit, onConfirm: (Int, Int, Int) -> Unit) {
    val bmp = remember(image) { image.toImageBitmap() }
    if (bmp == null) {
        Text(tr("เปิดรูปนี้ไม่ได้", "Could not open that image"), color = Palette.danger)
        return
    }
    var zoom by remember(image) { mutableFloatStateOf(1f) }
    var offset by remember(image) { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableFloatStateOf(1f) }

    fun base() = viewport / minOf(bmp.width, bmp.height)
    fun clamp(o: Offset, z: Float): Offset {
        val maxX = ((bmp.width * base() * z - viewport) / 2f).coerceAtLeast(0f)
        val maxY = ((bmp.height * base() * z - viewport) / 2f).coerceAtLeast(0f)
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Text(tr("ปกใหม่ ตรวจดูก่อนยืนยัน", "New cover: check it, then confirm"), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(10.dp))
    Canvas(
        Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Palette.raised)
            .pointerInput(image) { detectDragGestures { change, drag -> change.consume(); offset = clamp(offset + drag, zoom) } },
    ) {
        viewport = size.width
        val scale = base() * zoom
        val w = bmp.width * scale
        val h = bmp.height * scale
        drawImage(
            bmp,
            dstOffset = IntOffset((size.width / 2f + offset.x - w / 2f).roundToInt(), (size.height / 2f + offset.y - h / 2f).roundToInt()),
            dstSize = IntSize(w.roundToInt(), h.roundToInt()),
        )
        // rule-of-thirds guide while choosing the crop
        for (i in 1..2) {
            drawLine(Color.White.copy(alpha = .25f), Offset(size.width * i / 3f, 0f), Offset(size.width * i / 3f, size.height))
            drawLine(Color.White.copy(alpha = .25f), Offset(0f, size.height * i / 3f), Offset(size.width, size.height * i / 3f))
        }
        drawRect(Color.White.copy(alpha = .4f), style = Stroke(1.5f))
    }
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("ซูม", "Zoom"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
        Slider(
            zoom, { zoom = it; offset = clamp(offset, it) }, valueRange = 1f..5f,
            modifier = Modifier.weight(1f).padding(start = 10.dp),
            colors = SliderDefaults.colors(inactiveTrackColor = Palette.hover),
        )
    }
    Text(tr("ลากรูปเพื่อเลื่อน กรอบคือส่วนที่จะเป็นปก", "Drag the picture to move it; the frame is the cover"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = {
                val scale = base() * zoom
                val side = (viewport / scale).roundToInt().coerceIn(1, minOf(bmp.width, bmp.height))
                val cx = bmp.width / 2f - offset.x / scale
                val cy = bmp.height / 2f - offset.y / scale
                val left = (cx - side / 2f).roundToInt().coerceIn(0, bmp.width - side)
                val top = (cy - side / 2f).roundToInt().coerceIn(0, bmp.height - side)
                onConfirm(left, top, side)
            },
            enabled = !saving,
        ) {
            if (saving) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Palette.onAccent)
            else Text(tr("ยืนยัน ฝังปกลงไฟล์", "Confirm and save cover"))
        }
        TextButton(onClick = onCancel, enabled = !saving) { Text(tr("เลือกใหม่", "Pick another")) }
    }
}
