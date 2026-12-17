package app.tadtor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.foundation.clickable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.pow
import kotlin.math.roundToInt

private fun format(v: Float, decimals: Int): String {
    if (decimals == 0) return v.roundToInt().toString()
    val p = 10f.pow(decimals)
    val r = (v * p).roundToInt() / p
    return if (r == r.roundToInt().toFloat()) r.roundToInt().toString() else r.toString()
}

/**
 * A number you can type, or change by dragging sideways on its label.
 * [onPreview] fires while dragging; [onCommit] once the value is final (Enter, focus loss, drag end).
 */
@Composable
fun NumberField(
    label: String,
    value: Float,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
    suffix: String = "",
    step: Float = 1f,
    min: Float = -100_000f,
    max: Float = 100_000f,
    decimals: Int = 0,
) {
    var text by remember(value) { mutableStateOf(format(value, decimals)) }
    var focused by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(value)
    fun commitText() {
        val v = text.replace(',', '.').toFloatOrNull()
        if (v != null) onCommit(v.coerceIn(min, max)) else text = format(value, decimals)
    }
    Row(
        modifier.height(30.dp).clip(RoundedCornerShape(6.dp)).background(Palette.ground)
            .border(1.dp, if (focused) Palette.accent else Palette.line, RoundedCornerShape(6.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var dragValue by remember { mutableStateOf(0f) }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium, color = Palette.textFaint,
            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                .pointerInput(step, min, max) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragValue = current },
                        onDragEnd = { onCommit(dragValue) },
                        onDragCancel = { onCommit(dragValue) },
                    ) { change, dx ->
                        change.consume()
                        dragValue = (dragValue + dx * step).coerceIn(min, max)
                        onPreview(dragValue)
                    }
                }
                .padding(start = 8.dp, end = 6.dp),
        )
        BasicTextField(
            text, { text = it },
            modifier = Modifier.weight(1f).onFocusChanged { if (focused && !it.isFocused) commitText(); focused = it.isFocused },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Palette.text),
            cursorBrush = SolidColor(Palette.accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commitText() }),
        )
        if (suffix.isNotEmpty()) Text(suffix, style = MaterialTheme.typography.labelMedium, color = Palette.textFaint, modifier = Modifier.padding(end = 8.dp))
    }
}

/** Titled group in a side panel. */
@Composable
fun PanelSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
fun PanelDivider() = Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))

/** Small square icon button for tool bars; [selected] shows it as switched on. [size] in dp: bigger where a finger has to hit it. */
@Composable
fun ToolButton(icon: ImageVector, description: String, onClick: () -> Unit, enabled: Boolean = true, selected: Boolean = false, size: Int = 34) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(7.dp))
            .background(if (selected) Palette.accent.copy(alpha = .16f) else Palette.ground.copy(alpha = 0f))
            .clickable(enabled = enabled, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, description, Modifier.size(19.dp),
            tint = if (!enabled) Palette.textFaint.copy(alpha = .4f) else if (selected) Palette.accent else LocalContentColor.current,
        )
    }
}

@Composable
fun Gap(w: Int) = Spacer(Modifier.width(w.dp))

/**
 * Runs [content] in a recomposition scope of its own: state it reads that changes many times a second (the playhead,
 * the playing frame) then redoes only this part, not the whole screen around it.
 */
@Composable
fun Isolated(content: @Composable () -> Unit) = content()

/** A red line under the top bar saying what went wrong; [onClose] hides it. */
@Composable
fun ErrorStrip(text: String, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Palette.danger.copy(alpha = .14f)).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = Palette.danger, modifier = Modifier.weight(1f))
        ToolButton(Icons.Outlined.Close, tr("ปิด", "Close"), onClose)
    }
}

private val swatches = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFF8A8D97, 0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759,
    0xFF00C7BE, 0xFF0A84FF, 0xFF5E5CE6, 0xFFAF52DE, 0xFFFF2D78,
)

/** Colour swatches plus a hex field; with [clearLabel] the first chip turns the colour off (transparent). */
@Composable
fun ColorRow(color: Long, onPick: (Long) -> Unit, clearLabel: String = "") {
    Column {
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
            if (clearLabel.isNotEmpty()) {
                val off = (color ushr 24) == 0L
                Box(
                    Modifier.height(24.dp).clip(RoundedCornerShape(6.dp)).background(Palette.raised)
                        .border(1.5.dp, if (off) Palette.accent else Palette.line, RoundedCornerShape(6.dp))
                        .clickable { onPick(0x00000000) }.padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(clearLabel, style = MaterialTheme.typography.labelSmall, color = if (off) Palette.accent else Palette.textDim) }
            }
            for (s in swatches) {
                val on = (color and 0xFFFFFF) == (s and 0xFFFFFF) && (color ushr 24) != 0L
                Box(
                    Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(androidx.compose.ui.graphics.Color(s.toInt()))
                        .border(if (on) 2.dp else 1.dp, if (on) Palette.accent else Palette.line, RoundedCornerShape(6.dp))
                        .clickable { onPick((color and 0xFF000000).let { a -> if (a == 0L) 0xFF000000 else a } or (s and 0xFFFFFF)) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        var hex by remember(color) { mutableStateOf((color and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()) }
        var focused by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(6.dp)).background(Palette.ground).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("#", style = MaterialTheme.typography.labelMedium, color = Palette.textFaint)
            Gap(4)
            fun apply() { hex.trim().removePrefix("#").toLongOrNull(16)?.takeIf { hex.trim().removePrefix("#").length == 6 }?.let { onPick(0xFF000000 or it) } }
            BasicTextField(
                hex, { hex = it.take(7) },
                modifier = Modifier.weight(1f).onFocusChanged { if (focused && !it.isFocused) apply(); focused = it.isFocused },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Palette.text),
                cursorBrush = SolidColor(Palette.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { apply() }),
            )
        }
    }
}
