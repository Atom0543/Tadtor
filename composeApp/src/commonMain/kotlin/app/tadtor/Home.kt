package app.tadtor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons

import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tadtor.video.ProjectCoverDialog

@Composable
fun HomeScreen(
    projects: List<ProjectMeta>,
    onSettings: () -> Unit,
    onCreate: (Int) -> Unit,
    onOpen: (ProjectMeta) -> Unit,
    onRename: (ProjectMeta, String) -> Unit,
    onDelete: (ProjectMeta) -> Unit,
    onCoverTool: () -> Unit,
    onCoverSet: () -> Unit,
) {
    var renaming by remember { mutableStateOf<ProjectMeta?>(null) }
    var covering by remember { mutableStateOf<ProjectMeta?>(null) }
    var deleting by remember { mutableStateOf<ProjectMeta?>(null) }

    @Composable
    fun grid(modifier: Modifier, side: Int) = LazyVerticalGrid(
        columns = GridCells.Adaptive(if (side < 32) 150.dp else 230.dp),
        modifier = modifier,
        contentPadding = PaddingValues(start = side.dp, end = side.dp, top = 28.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(tr("โปรเจกต์ของคุณ", "Your projects"), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.width(10.dp))
                Text("${projects.size}", style = MaterialTheme.typography.bodyMedium, color = Palette.textFaint, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
        items(projects, key = { it.id }) { p ->
            ProjectCard(p, onOpen = { onOpen(p) }, onRename = { renaming = p }, onDelete = { deleting = p }, onCover = if (p.type == TYPE_VIDEO) ({ covering = p }) else null)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.ground)) {
        if (compact) Column(Modifier.fillMaxSize()) {
            // a phone: no sidebar; the logo and tools on top, the new-project tiles under them
            Row(Modifier.fillMaxWidth().background(Palette.panel).padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                TadtorMark(Modifier.size(30.dp))
                Spacer(Modifier.width(10.dp))
                Text("Tadtor", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onCoverTool) { Icon(Icons.Outlined.Album, tr("ใส่ปกเพลง", "Song covers"), tint = Palette.textDim) }
                IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, tr("ตั้งค่า", "Settings"), tint = Palette.textDim) }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SmallCreate(TYPE_VIDEO, tr("วิดีโอ", "Video"), Modifier.weight(1f)) { onCreate(TYPE_VIDEO) }
                SmallCreate(TYPE_AUDIO, tr("เสียง", "Audio"), Modifier.weight(1f)) { onCreate(TYPE_AUDIO) }
                SmallCreate(TYPE_IMAGE, tr("รูปภาพ", "Image"), Modifier.weight(1f)) { onCreate(TYPE_IMAGE) }
            }
            if (projects.isEmpty()) Text(
                tr("งานจะถูกบันทึกไว้ที่นี่ให้กลับมาแก้ต่อได้", "Your work is saved here so you can come back to it."),
                style = MaterialTheme.typography.bodyMedium, color = Palette.textDim, modifier = Modifier.padding(24.dp),
            )
            else grid(Modifier.weight(1f).fillMaxWidth(), 16)
        } else Row(Modifier.fillMaxSize()) {
            Sidebar(onCreate, onCoverTool, onSettings)
            Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
            // nothing yet: big buttons in the middle to start
            if (projects.isEmpty()) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { EmptyProjects(onCreate) }
            else grid(Modifier.weight(1f).fillMaxHeight(), 32)
        }
    }

    covering?.let { p -> ProjectCoverDialog(p) { covering = null; onCoverSet() } }
    renaming?.let { p ->
        RenameDialog(p.name, onDismiss = { renaming = null }, onConfirm = { onRename(p, it); renaming = null })
    }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(tr("ลบโปรเจกต์นี้?", "Delete this project?")) },
            text = { Text(tr("\"${p.name}\" จะถูกลบถาวร ไฟล์ต้นฉบับในเครื่องไม่ถูกแตะ", "\"${p.name}\" will be deleted for good. Your original media files are not touched.")) },
            confirmButton = { TextButton(onClick = { onDelete(p); deleting = null }) { Text(tr("ลบ", "Delete"), color = Palette.danger) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(tr("ยกเลิก", "Cancel")) } },
            containerColor = Palette.raised,
        )
    }
}

@Composable
private fun Sidebar(onCreate: (Int) -> Unit, onCoverTool: () -> Unit, onSettings: () -> Unit) {
    Column(Modifier.width(260.dp).fillMaxHeight().background(Palette.panel).padding(horizontal = 14.dp, vertical = 18.dp)) {
        Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TadtorMark(Modifier.size(30.dp))
            Spacer(Modifier.width(10.dp))
            Text("Tadtor", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(26.dp))
        Text(tr("สร้างโปรเจกต์ใหม่", "New project"), style = MaterialTheme.typography.labelMedium, color = Palette.textFaint, modifier = Modifier.padding(start = 6.dp))
        Spacer(Modifier.height(8.dp))
        CreateRow(TYPE_VIDEO, tr("วิดีโอ", "Video"), tr("ตัด ต่อคลิป ใส่ข้อความ เพลง", "Cut, join, text, music")) { onCreate(TYPE_VIDEO) }
        CreateRow(TYPE_AUDIO, tr("เสียง", "Audio"), tr("ตัดเพลง ปรับเสียง แก้ชื่อเพลง", "Trim, volume, tags")) { onCreate(TYPE_AUDIO) }
        CreateRow(TYPE_IMAGE, tr("รูปภาพ", "Image"), tr("วางรูปซ้อน ลบพื้นหลัง ครอป", "Layers, cut-out, crop")) { onCreate(TYPE_IMAGE) }
        Spacer(Modifier.height(18.dp))
        Text(tr("เครื่องมือ", "Tools"), style = MaterialTheme.typography.labelMedium, color = Palette.textFaint, modifier = Modifier.padding(start = 6.dp))
        Spacer(Modifier.height(8.dp))
        SideRow(Icons.Outlined.Album, tr("ใส่ปกเพลง", "Song covers"), onCoverTool)
        Spacer(Modifier.weight(1f))
        SideRow(Icons.Outlined.Settings, tr("ตั้งค่า", "Settings"), onSettings)
    }
}

@Composable
private fun CreateRow(type: Int, title: String, desc: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val c = typeColor(type)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp))
            .background(if (hovered) Palette.raised else Color.Transparent)
            .hoverable(source).clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(9.dp)).background(c.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            TypeArt(type, Modifier.size(26.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = Palette.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp), tint = if (hovered) c else Palette.textFaint)
    }
}

@Composable
private fun SideRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (hovered) Palette.raised else Color.Transparent)
            .hoverable(source).clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = Palette.textDim)
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}


@Composable
private fun ProjectCard(p: ProjectMeta, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit, onCover: (() -> Unit)?) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    var menu by remember { mutableStateOf(false) }
    val c = typeColor(p.type)
    Column(
        Modifier.clip(RoundedCornerShape(10.dp))
            .background(if (hovered) Palette.raised else Palette.panel)
            .hoverable(source)
            .clickable(interactionSource = source, indication = if (ON_ANDROID) androidx.compose.material3.ripple() else null, onClick = onOpen),
    ) {
        val thumb = remember(p.id, p.modified) { Store.readThumbnail(p.id)?.toImageBitmap() }
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(c.copy(alpha = .08f))) {
            if (thumb != null) androidx.compose.foundation.Image(thumb, null, Modifier.fillMaxSize().padding(10.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
            else TypeArt(p.type, Modifier.fillMaxSize().padding(22.dp))
        }
        Row(Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(c))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${typeName(p.type)} · ${ago(p.modified)}",
                        style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, maxLines = 1,
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }, Modifier.size(if (ON_ANDROID) 44.dp else 32.dp)) {
                    Icon(Icons.Outlined.MoreHoriz, tr("ตัวเลือก", "Options"), tint = if (hovered || menu || ON_ANDROID) Palette.text else Palette.textFaint)
                }
                DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = Palette.raised) {
                    if (onCover != null) {
                        DropdownMenuItem(
                            text = { Text(tr("ตั้งปกคลิป", "Set cover")) },
                            leadingIcon = { Icon(Icons.Outlined.Image, null, Modifier.size(18.dp)) },
                            onClick = { menu = false; onCover() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(tr("เปลี่ยนชื่อ", "Rename")) },
                        leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null, Modifier.size(18.dp)) },
                        onClick = { menu = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("ลบ", "Delete"), color = Palette.danger) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp), tint = Palette.danger) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyProjects(onCreate: (Int) -> Unit) {
    Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(tr("เริ่มโปรเจกต์แรก", "Start your first project"), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            tr("เลือกว่าจะทำอะไร งานจะถูกบันทึกไว้ที่นี่ให้กลับมาแก้ต่อได้", "Pick what to make. Your work is saved here so you can come back to it."),
            style = MaterialTheme.typography.bodyLarge, color = Palette.textDim,
        )
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            BigCreate(TYPE_VIDEO, tr("วิดีโอ", "Video"), tr("ตัด ต่อคลิป ใส่ข้อความ เพลง", "Cut, join, text, music")) { onCreate(TYPE_VIDEO) }
            BigCreate(TYPE_AUDIO, tr("เสียง", "Audio"), tr("ตัดเพลง ปรับเสียง แก้ชื่อเพลง", "Trim, volume, tags")) { onCreate(TYPE_AUDIO) }
            BigCreate(TYPE_IMAGE, tr("รูปภาพ", "Image"), tr("วางรูปซ้อน ลบพื้นหลัง ครอป", "Layers, cut-out, crop")) { onCreate(TYPE_IMAGE) }
        }
    }
}

/** A large "new project" tile for the empty home screen. */
@Composable
private fun BigCreate(type: Int, title: String, desc: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val c = typeColor(type)
    Column(
        Modifier.width(220.dp).clip(RoundedCornerShape(16.dp))
            .background(if (hovered) Palette.raised else Palette.panel)
            .border(1.dp, if (hovered) c else Palette.line, RoundedCornerShape(16.dp))
            .hoverable(source).clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(20.dp)).background(c.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            TypeArt(type, Modifier.size(56.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(desc, style = MaterialTheme.typography.bodySmall, color = Palette.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.clip(RoundedCornerShape(20.dp)).background(if (hovered) c else c.copy(alpha = .18f)).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Add, null, Modifier.size(16.dp), tint = if (hovered) Palette.ground else c)
            Spacer(Modifier.width(6.dp))
            Text(tr("สร้างโปรเจกต์", "New project"), style = MaterialTheme.typography.labelLarge, color = if (hovered) Palette.ground else c)
        }
    }
}

@Composable
fun RenameDialog(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("เปลี่ยนชื่อโปรเจกต์", "Rename project")) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }, enabled = text.isNotBlank()) { Text(tr("บันทึก", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("ยกเลิก", "Cancel")) } },
        containerColor = Palette.raised,
    )
}

@Composable
fun typeName(type: Int): String =
    if (type == TYPE_VIDEO) tr("วิดีโอ", "Video") else if (type == TYPE_AUDIO) tr("เสียง", "Audio") else tr("รูปภาพ", "Image")

@Composable
private fun ago(millis: Long): String {
    val min = (nowMillis() - millis) / 60_000
    return if (min < 1) tr("เมื่อสักครู่", "just now")
    else if (min < 60) tr("$min นาทีที่แล้ว", "$min min ago")
    else if (min < 60 * 24) tr("${min / 60} ชม.ที่แล้ว", "${min / 60} h ago")
    else tr("${min / (60 * 24)} วันที่แล้ว", "${min / (60 * 24)} d ago")
}


/** A compact "new project" tile for a phone's home screen. */
@Composable
private fun SmallCreate(type: Int, title: String, modifier: Modifier, onClick: () -> Unit) {
    val c = typeColor(type)
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(Palette.panel).border(1.dp, Palette.line, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            TypeArt(type, Modifier.size(32.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Add, null, Modifier.size(16.dp), tint = c)
            Spacer(Modifier.width(4.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
        }
    }
}
