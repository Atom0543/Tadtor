package app.tadtor

import kotlinx.coroutines.suspendCancellableCoroutine
import org.lwjgl.PointerBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.util.nfd.NFDFilterItem
import org.lwjgl.util.nfd.NFDOpenDialogArgs
import org.lwjgl.util.nfd.NFDSaveDialogArgs
import org.lwjgl.util.nfd.NFDWindowHandle
import org.lwjgl.util.nfd.NativeFileDialog.NFD_FreePath
import org.lwjgl.util.nfd.NativeFileDialog.NFD_Init
import org.lwjgl.util.nfd.NativeFileDialog.NFD_OKAY
import org.lwjgl.util.nfd.NativeFileDialog.NFD_OpenDialogMultiple_With
import org.lwjgl.util.nfd.NativeFileDialog.NFD_OpenDialog_With
import org.lwjgl.util.nfd.NativeFileDialog.NFD_PathSet_Free
import org.lwjgl.util.nfd.NativeFileDialog.NFD_PathSet_FreePath
import org.lwjgl.util.nfd.NativeFileDialog.NFD_PathSet_GetCount
import org.lwjgl.util.nfd.NativeFileDialog.NFD_PathSet_GetPath
import org.lwjgl.util.nfd.NativeFileDialog.NFD_Quit
import org.lwjgl.util.nfd.NativeFileDialog.NFD_SaveDialog_With
import org.lwjgl.util.nfd.NativeFileDialog.NFD_WINDOW_HANDLE_TYPE_WINDOWS
import kotlin.coroutines.resume

// The standard Windows Explorer dialogs (IFileDialog through nativefiledialog-extended).

/** The main window, so dialogs open over it and block it. */
var appWindow: androidx.compose.ui.awt.ComposeWindow? = null

/** Runs a dialog on its own thread (it needs COM there) and waits without blocking the UI. */
private suspend fun <T> onDialogThread(block: (MemoryStack) -> T): T = suspendCancellableCoroutine { c ->
    Thread {
        NFD_Init()
        try {
            val r = MemoryStack.stackPush().use { block(it) }
            c.resume(r)
        } finally {
            NFD_Quit()
        }
    }.apply { isDaemon = true }.start()
}

private fun parent(stack: MemoryStack): NFDWindowHandle =
    NFDWindowHandle.malloc(stack).set(NFD_WINDOW_HANDLE_TYPE_WINDOWS.toLong(), appWindow?.windowHandle ?: 0L)

private fun filters(stack: MemoryStack, label: String, extensions: List<String>): NFDFilterItem.Buffer? {
    if (extensions.isEmpty()) return null
    val f = NFDFilterItem.malloc(1, stack)
    f.get(0).name(stack.UTF8(label)).spec(stack.UTF8(extensions.joinToString(",")))
    return f
}

actual suspend fun pickFiles(title: String, extensions: List<String>, multiple: Boolean): List<String> = onDialogThread { stack ->
    val out = stack.mallocPointer(1)
    val args = NFDOpenDialogArgs.calloc(stack).filterList(filters(stack, title, extensions)).parentWindow(parent(stack))
    if (!multiple) {
        if (NFD_OpenDialog_With(out, args) != NFD_OKAY) return@onDialogThread emptyList()
        val path = out.getStringUTF8(0)
        NFD_FreePath(out.get(0))
        return@onDialogThread listOf(path)
    }
    if (NFD_OpenDialogMultiple_With(out, args) != NFD_OKAY) return@onDialogThread emptyList()
    val set = out.get(0)
    val count = stack.mallocInt(1)
    NFD_PathSet_GetCount(set, count)
    val paths = (0 until count.get(0)).map { i ->
        val p: PointerBuffer = stack.mallocPointer(1)
        NFD_PathSet_GetPath(set, i, p)
        p.getStringUTF8(0).also { NFD_PathSet_FreePath(p.get(0)) }
    }
    NFD_PathSet_Free(set)
    paths
}

actual suspend fun pickSaveFile(title: String, name: String, ext: String): String? = onDialogThread { stack ->
    val out = stack.mallocPointer(1)
    val args = NFDSaveDialogArgs.calloc(stack).filterList(filters(stack, ext.uppercase(), listOf(ext)))
        .defaultName(stack.UTF8("$name.$ext")).parentWindow(parent(stack))
    if (NFD_SaveDialog_With(out, args) != NFD_OKAY) return@onDialogThread null
    val path = out.getStringUTF8(0)
    NFD_FreePath(out.get(0))
    if (path.lowercase().endsWith(".$ext")) path else "$path.$ext"
}
