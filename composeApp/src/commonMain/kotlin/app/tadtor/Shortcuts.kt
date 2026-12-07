package app.tadtor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import kotlinx.serialization.Serializable

/** The app's settings, for screens deep inside an editor (the timeline's wheel, the shortcuts). */
val LocalSettings = compositionLocalOf { Settings() }

const val SC_NONE = 0
const val SC_PLAY = 1
const val SC_SPLIT = 2
const val SC_DELETE = 3
const val SC_UNDO = 4
const val SC_REDO = 5
const val SC_REDO2 = 6
const val SC_START = 7
const val SC_END = 8
const val SC_BACK = 9
const val SC_NEXT = 10

const val MOD_CTRL = 1
const val MOD_SHIFT = 2
const val MOD_ALT = 4

/** Key [key] (a [Key.keyCode], 0 for none) with modifiers [mods] runs [action] while [on]. */
@Serializable
data class Shortcut(val action: Int, val key: Long = 0, val mods: Int = 0, val on: Boolean = true)

/** The recommended keys, in the order the settings list them. */
val defaultShortcuts = listOf(
    Shortcut(SC_PLAY, Key.Spacebar.keyCode),
    Shortcut(SC_SPLIT, Key.S.keyCode),
    Shortcut(SC_DELETE, Key.Delete.keyCode),
    Shortcut(SC_UNDO, Key.Z.keyCode, MOD_CTRL),
    Shortcut(SC_REDO, Key.Y.keyCode, MOD_CTRL),
    Shortcut(SC_REDO2, Key.Z.keyCode, MOD_CTRL or MOD_SHIFT),
    Shortcut(SC_START, Key.MoveHome.keyCode),
    Shortcut(SC_END, Key.MoveEnd.keyCode),
    Shortcut(SC_BACK, Key.DirectionLeft.keyCode),
    Shortcut(SC_NEXT, Key.DirectionRight.keyCode),
)

/** What [action] is bound to now: the user's own setting, else the recommended one. */
fun Settings.shortcut(action: Int): Shortcut = keys.firstOrNull { it.action == action } ?: defaultShortcuts.first { it.action == action }

fun KeyEvent.mods() = (if (isCtrlPressed) MOD_CTRL else 0) or (if (isShiftPressed) MOD_SHIFT else 0) or (if (isAltPressed) MOD_ALT else 0)

/** The action key-down [e] stands for, or [SC_NONE]. */
fun Settings.actionOf(e: KeyEvent): Int {
    if (e.type != KeyEventType.KeyDown) return SC_NONE
    val m = e.mods()
    return defaultShortcuts.firstOrNull { d -> shortcut(d.action).let { it.on && it.key != 0L && it.key == e.key.keyCode && it.mods == m } }?.action ?: SC_NONE
}

@Composable
fun shortcutTitle(action: Int): String =
    if (action == SC_PLAY) tr("เล่น / หยุด", "Play / pause")
    else if (action == SC_SPLIT) tr("แยกคลิปตรงหัวเล่น", "Split at the playhead")
    else if (action == SC_DELETE) tr("ลบที่เลือก", "Delete the selection")
    else if (action == SC_UNDO) tr("ย้อนกลับ", "Undo")
    else if (action == SC_REDO) tr("ทำซ้ำ", "Redo")
    else if (action == SC_REDO2) tr("ทำซ้ำ (ปุ่มที่สอง)", "Redo (second key)")
    else if (action == SC_START) tr("ไปต้นเรื่อง", "Go to the start")
    else if (action == SC_END) tr("ไปท้ายเรื่อง", "Go to the end")
    else if (action == SC_BACK) tr("ถอยหนึ่งเฟรม", "One frame back")
    else tr("เดินหน้าหนึ่งเฟรม", "One frame forward")

private val keyNames: List<Pair<Key, String>> =
    listOf(
        Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M,
        Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z,
    ).mapIndexed { i, k -> k to ('A' + i).toString() } +
        listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine).mapIndexed { i, k -> k to "$i" } +
        listOf(Key.F1, Key.F2, Key.F3, Key.F4, Key.F5, Key.F6, Key.F7, Key.F8, Key.F9, Key.F10, Key.F11, Key.F12).mapIndexed { i, k -> k to "F${i + 1}" } +
        listOf(
            Key.Spacebar to "Space", Key.Delete to "Delete", Key.Backspace to "Backspace", Key.Enter to "Enter", Key.Tab to "Tab",
            Key.Insert to "Insert", Key.MoveHome to "Home", Key.MoveEnd to "End", Key.PageUp to "Page Up", Key.PageDown to "Page Down",
            Key.DirectionLeft to "←", Key.DirectionRight to "→", Key.DirectionUp to "↑", Key.DirectionDown to "↓",
            Key.Comma to ",", Key.Period to ".", Key.Slash to "/", Key.Semicolon to ";", Key.Apostrophe to "'",
            Key.LeftBracket to "[", Key.RightBracket to "]", Key.Minus to "-", Key.Equals to "=", Key.Grave to "`", Key.Backslash to "\\",
        )

/** Keys a shortcut may use: the named ones (not modifiers alone, not Escape, which cancels). */
fun keyName(code: Long): String? = keyNames.firstOrNull { it.first.keyCode == code }?.second

/** "Ctrl+Shift+Z" for [s]; empty when it has no key. */
fun keyLabel(s: Shortcut): String {
    val name = keyName(s.key) ?: return ""
    return (if (s.mods and MOD_CTRL != 0) "Ctrl+" else "") + (if (s.mods and MOD_ALT != 0) "Alt+" else "") + (if (s.mods and MOD_SHIFT != 0) "Shift+" else "") + name
}
