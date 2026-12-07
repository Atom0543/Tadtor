package app.tadtor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp

/** How the mouse wheel moves the timeline. */
@Composable
fun WheelSettings(settings: Settings, onChange: (Settings) -> Unit) {
    Spacer(Modifier.height(32.dp))
    Text(tr("ไทม์ไลน์", "Timeline"), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(10.dp))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, Palette.line, RoundedCornerShape(12.dp))
            .clickable { onChange(settings.copy(wheelPans = !settings.wheelPans)) }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr("ลูกกลิ้งเมาส์เลื่อนไทม์ไลน์ซ้าย-ขวา", "Mouse wheel scrolls the timeline sideways"), style = MaterialTheme.typography.bodyLarge)
            Text(
                if (settings.wheelPans) tr("Shift + ลูกกลิ้ง เลื่อนขึ้น-ลง · Ctrl + ลูกกลิ้ง ซูม", "Shift + wheel scrolls up and down · Ctrl + wheel zooms")
                else tr("ลูกกลิ้งเลื่อนขึ้น-ลง · Shift + ลูกกลิ้ง เลื่อนซ้าย-ขวา · Ctrl + ลูกกลิ้ง ซูม", "Wheel scrolls up and down · Shift + wheel sideways · Ctrl + wheel zooms"),
                style = MaterialTheme.typography.bodySmall, color = Palette.textDim,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(settings.wheelPans, { onChange(settings.copy(wheelPans = it)) })
    }
}

/** Every shortcut: its key (click and press another to change it), a button to clear it, a switch to turn it off. */
@Composable
fun ShortcutSettings(settings: Settings, onChange: (Settings) -> Unit) {
    Spacer(Modifier.height(32.dp))
    Text(tr("คีย์ลัด", "Shortcuts"), style = MaterialTheme.typography.titleMedium)
    Text(
        tr("คลิกที่ปุ่มแล้วกดปุ่มใหม่เพื่อเปลี่ยน กด Esc เพื่อยกเลิก", "Click a key, then press the new one to change it. Esc cancels."),
        style = MaterialTheme.typography.bodyMedium, color = Palette.textDim,
    )
    Spacer(Modifier.height(10.dp))
    var capturing by remember { mutableStateOf(SC_NONE) }
    fun put(s: Shortcut) = onChange(settings.copy(keys = settings.keys.filter { it.action != s.action } + s))
    val all = defaultShortcuts.map { settings.shortcut(it.action) }
    Column(Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, Palette.line, RoundedCornerShape(12.dp))) {
        all.forEachIndexed { i, s ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
            val clash = s.on && s.key != 0L && all.any { o -> o.action != s.action && o.on && o.key == s.key && o.mods == s.mods }
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(shortcutTitle(s.action), style = MaterialTheme.typography.bodyLarge, color = if (s.on) Palette.text else Palette.textFaint)
                    if (clash) Text(tr("ปุ่มซ้ำกับคีย์ลัดอื่น", "Same key as another shortcut"), style = MaterialTheme.typography.bodySmall, color = Palette.danger)
                }
                KeyChip(
                    s, capturing == s.action,
                    onStart = { capturing = s.action },
                    onKey = { code, mods -> put(s.copy(key = code, mods = mods, on = true)); capturing = SC_NONE },
                    onCancel = { if (capturing == s.action) capturing = SC_NONE },
                )
                IconButton(onClick = { put(s.copy(key = 0L, mods = 0)) }, enabled = s.key != 0L) {
                    Icon(Icons.Outlined.Close, tr("เอาปุ่มออก", "Remove the key"))
                }
                Switch(s.on, { put(s.copy(on = it)) })
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    TextButton(onClick = { capturing = SC_NONE; onChange(settings.copy(keys = emptyList())) }, enabled = settings.keys.isNotEmpty()) {
        Text(tr("กลับไปใช้คีย์ที่แนะนำทั้งหมด", "Use the recommended keys again"))
    }
}

@Composable
private fun KeyChip(s: Shortcut, capturing: Boolean, onStart: () -> Unit, onKey: (Long, Int) -> Unit, onCancel: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(capturing) { if (capturing) focus.requestFocus() }
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.widthIn(min = 120.dp).clip(shape)
            .background(if (capturing) Palette.accent.copy(alpha = .18f) else Palette.raised)
            .border(1.dp, if (capturing) Palette.accent else Palette.line, shape)
            .focusRequester(focus)
            .onFocusChanged { if (!it.isFocused) onCancel() }
            .onPreviewKeyEvent { e ->
                if (!capturing) false
                else if (e.type != KeyEventType.KeyDown) true
                else if (e.key == Key.Escape) { onCancel(); true }
                else { if (keyName(e.key.keyCode) != null) onKey(e.key.keyCode, e.mods()); true }
            }
            .focusable()
            .clickable(onClick = onStart)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (capturing) tr("กดปุ่ม…", "Press a key…") else keyLabel(s).ifEmpty { tr("ไม่มี", "None") },
            style = MaterialTheme.typography.bodyMedium,
            color = if (capturing) Palette.accent else if (s.key == 0L) Palette.textFaint else Palette.text,
        )
    }
}
