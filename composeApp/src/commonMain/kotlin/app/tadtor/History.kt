package app.tadtor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Undo/redo over immutable snapshots. Live edits (mid-drag) use [preview]; [commit] makes one undo step. */
class History<T>(initial: T) {
    var current by mutableStateOf(initial)
        private set
    /** The last committed value (what a drag started from). */
    var committed = initial
        private set
    private val undoStack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    fun preview(value: T) { current = value }

    fun commit(value: T) {
        if (value == committed) { current = value; return }
        undoStack.addLast(committed)
        if (undoStack.size > 200) undoStack.removeFirst()
        redoStack.clear()
        committed = value
        current = value
        sync()
    }

    /** Commits whatever [preview] left in [current] (end of a drag). */
    fun commitPreview() = commit(current)

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(committed)
        committed = prev
        current = prev
        sync()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(committed)
        committed = next
        current = next
        sync()
    }

    private fun sync() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }
}
