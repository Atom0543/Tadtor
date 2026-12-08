package app.tadtor

import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Brings [args] 0 into project [args] 1; run in its own small-memory JVM by [BigImportTest]. */
object BigImportMain {
    @JvmStatic
    fun main(args: Array<String>) {
        println(Store.importAsset(args[1], args[0]))
    }
}

class BigImportTest {
    /** A 200 MB video must come in even when the app has far less memory than that, as on a phone. */
    @Test
    fun bigFileComesInWithLittleMemory() {
        val meta = Store.createProject(TYPE_VIDEO, "ใหญ่")
        val src = File.createTempFile("big", ".mp4")
        RandomAccessFile(src, "rw").use { f ->
            f.setLength(200L shl 20)
            f.seek(f.length() - 4)
            f.write(byteArrayOf(1, 2, 3, 4))
        }
        val java = File(System.getProperty("java.home"), "bin/java").path
        val p = ProcessBuilder(java, "-Xmx64m", "-cp", System.getProperty("java.class.path"), BigImportMain::class.java.name, src.path, meta.id)
            .redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        assertTrue(p.waitFor(2, TimeUnit.MINUTES))
        assertEquals(0, p.exitValue(), out)
        val copy = File(Store.assetPath(meta.id, out.lines().last()))
        assertEquals(src.length(), copy.length())
        RandomAccessFile(copy, "r").use { f ->
            f.seek(f.length() - 4)
            val tail = ByteArray(4).also { f.readFully(it) }
            assertEquals(listOf<Byte>(1, 2, 3, 4), tail.toList())
        }
        assertTrue(src.exists(), "the user's own file stays where it was")
        src.delete()
        Store.deleteProject(meta.id)
    }
}
