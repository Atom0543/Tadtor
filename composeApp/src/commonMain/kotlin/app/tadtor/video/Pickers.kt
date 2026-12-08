package app.tadtor.video

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.tadtor.FONT_OWN
import app.tadtor.FONT_THAI
import app.tadtor.FontFace
import app.tadtor.Fonts
import app.tadtor.OverlayArt
import app.tadtor.Palette
import app.tadtor.Sticker
import app.tadtor.Stickers
import app.tadtor.TextSpec
import app.tadtor.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A row of chips, one picked. */
@Composable
internal fun Chips(names: List<String>, picked: Int, onPick: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(names.size) { i ->
            val on = i == picked
            Box(
                Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) Palette.accent.copy(alpha = .14f) else Palette.raised)
                    .border(1.dp, if (on) Palette.accent else Color.Transparent, RoundedCornerShape(8.dp))
                    .clickable { onPick(i) }.padding(horizontal = 10.dp, vertical = 6.dp),
            ) { Text(names[i], style = MaterialTheme.typography.labelMedium, color = if (on) Palette.accent else Palette.text) }
        }
    }
}

@Composable
private fun SearchBox(query: String, hint: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        query, onQuery, modifier, singleLine = true,
        placeholder = { Text(hint, style = MaterialTheme.typography.bodyMedium, color = Palette.textFaint) },
        leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp), tint = Palette.textDim) },
        textStyle = MaterialTheme.typography.bodyMedium,
    )
}

/** Material Symbols categories, in the order shown, with their Thai names. */
private val iconGroups = listOf(
    "Social" to "โซเชียล", "UI actions" to "ทั่วไป", "Communicate" to "สื่อสาร", "Audio&Video" to "เสียงและวิดีโอ", "Images" to "ภาพ",
    "Text" to "ตัวอักษร", "Business" to "ธุรกิจ", "Activities" to "กิจกรรม", "Travel" to "ท่องเที่ยว", "Transit" to "การเดินทาง",
    "Maps" to "แผนที่", "Home" to "บ้าน", "Household" to "ของใช้", "Hardware" to "อุปกรณ์", "Android" to "มือถือ", "Privacy" to "ความปลอดภัย", "Actions" to "การกระทำ",
)

/**
 * Every logo and symbol, searchable and by category; a click puts one on the video. A motion picked above the
 * icons plays on all of them, and the icon put in moves that way by itself.
 */
@Composable
fun StickerShelf(onPick: (Sticker, Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    // 0 everything, 1 brand logos, then [iconGroups]
    var group by remember { mutableStateOf(0) }
    var motion by remember { mutableStateOf(LOOP_NONE) }
    val time = clockSeconds()
    val brands = Stickers.brands
    val icons = Stickers.icons
    val shown = remember(query, group, brands, icons) {
        val pool = if (group == 0) brands.take(20) + icons + brands.drop(20) else if (group == 1) brands else icons.filter { it.group == iconGroups[group - 2].first }
        val q = query.trim().lowercase()
        if (q.isEmpty()) pool else pool.filter { q in it.words }
    }
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchBox(query, tr("ค้นหา เช่น heart, youtube", "Search: heart, youtube…"), { query = it }, Modifier.fillMaxWidth())
        Chips(listOf(tr("ทั้งหมด", "All"), tr("โลโก้แบรนด์", "Brand logos")) + iconGroups.map { tr(it.second, it.first) }, group) { group = it }
        Text(tr("ท่าขยับ", "Motion"), style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
        Chips(motionNames(), motion) { motion = it }
        Text(tr("${shown.size} แบบ · คลิกเพื่อใส่ เปลี่ยนสีและท่าขยับได้ที่แผงขวา", "${shown.size} · click to insert; change its colour and motion on the right"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
        LazyVerticalGrid(GridCells.Fixed(4), Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.id }) { s ->
                val img by produceState<ImageBitmap?>(null, s.id) { value = withContext(Dispatchers.Default) { Stickers.render(s.id, s.color, 96) } }
                Box(
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2C33)).clickable { onPick(s, motion) }.padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) { img?.let { Image(it, s.name, Modifier.fillMaxSize().looping(motion, time), contentScale = ContentScale.Fit) } }
            }
        }
    }
}

/** Every font with a sample in itself, searchable and by kind. */
@Composable
fun FontPicker(current: String, art: OverlayArt, onPick: (String) -> Unit, onAddFont: () -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    // 0 all, 1 Thai, then [kinds], then the user's own
    var kind by remember { mutableStateOf(0) }
    val kinds = listOf("Sans" to "ไม่มีหัว", "Serif" to "มีเชิง", "Display" to "ตัวโชว์", "Hand" to "ลายมือ", "Mono" to "ความกว้างเท่ากัน")
    val faces = Fonts.faces
    val shown = remember(query, kind, faces) {
        val q = query.trim().lowercase()
        faces.filter { f ->
            val fits = if (kind == 0) true else if (kind == 1) f.script == FONT_THAI else if (kind == kinds.size + 2) f.script == FONT_OWN else f.style == kinds[kind - 2].first
            fits && (q.isEmpty() || q in f.name.lowercase())
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = 640.dp).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(Palette.raised).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("เลือกฟอนต์", "Choose a font"), style = MaterialTheme.typography.titleLarge)
            SearchBox(query, tr("ค้นหาชื่อฟอนต์", "Search font names"), { query = it }, Modifier.fillMaxWidth())
            Chips(listOf(tr("ทั้งหมด", "All"), tr("ภาษาไทย", "Thai")) + kinds.map { tr(it.second, it.first) } + tr("ของฉัน", "Mine"), kind) { kind = it }
            Text(tr("${shown.size} ฟอนต์ · ฟอนต์ที่ไม่มีภาษาไทยจะแสดงตัวไทยด้วยฟอนต์ของเครื่อง", "${shown.size} fonts · ones without Thai show Thai letters in a system font"), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(shown, key = { it.name }) { f -> FontRow(f, f.name == current, art) { onPick(f.name) } }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onAddFont) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp), tint = Palette.accent)
                    Spacer(Modifier.width(6.dp))
                    Text(tr("เพิ่มฟอนต์ของคุณ (.ttf / .otf)", "Add your own font (.ttf / .otf)"), color = Palette.accent)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClose) { Text(tr("ปิด", "Close")) }
            }
        }
    }
}

@Composable
private fun FontRow(f: FontFace, on: Boolean, art: OverlayArt, onClick: () -> Unit) {
    val sample = if (f.script == FONT_THAI || f.script == FONT_OWN) "${f.name}  สวัสดี Abc" else f.name
    // on this thread: [art] is not shared between threads; only the rows in view are made
    val img = remember(f.name) { art.text(TextSpec(sample, f.name, 44f)) }
    Box(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(8.dp)).background(if (on) Palette.accent.copy(alpha = .14f) else Palette.ground)
            .border(1.dp, if (on) Palette.accent else Color.Transparent, RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (img != null) Image(img, f.name, Modifier.height(30.dp), contentScale = ContentScale.Fit, alignment = Alignment.CenterStart) else Text(f.name, color = Palette.textDim)
    }
}
