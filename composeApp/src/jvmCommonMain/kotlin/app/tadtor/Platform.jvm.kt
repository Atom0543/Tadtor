package app.tadtor

// Plain-Java parts both Windows and Android share: files and the network.

import kotlinx.coroutines.ensureActive
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption

actual fun nowMillis(): Long = System.currentTimeMillis()


actual fun readBytes(path: String): ByteArray = File(path).readBytes()

actual fun replaceFileSafely(path: String, bytes: ByteArray, original: ByteArray) {
    val target = File(path)
    val tmp = File(target.parentFile, ".${target.name}.tadtor-tmp")
    try {
        tmp.writeBytes(bytes)
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    } catch (e: Exception) {
        tmp.delete()
        if (!target.exists() || target.length() != original.size.toLong()) target.writeBytes(original)
        throw e
    }
}

actual fun httpGet(url: String): ByteArray? = try {
    val c = URI(url).toURL().openConnection() as HttpURLConnection
    c.connectTimeout = 8000
    c.readTimeout = 15000
    c.setRequestProperty("User-Agent", "Tadtor/0.1")
    try {
        if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null
    } finally {
        c.disconnect()
    }
} catch (e: Exception) {
    null
}

actual suspend fun downloadFile(url: String, dest: String, onProgress: (Float) -> Unit): Boolean =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val target = File(dest)
        val part = File(target.parentFile, target.name + ".part")
        try {
            target.parentFile.mkdirs()
            val c = URI(url).toURL().openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Tadtor/0.1")
            if (c.responseCode != 200) return@withContext false
            val total = c.contentLengthLong
            c.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    var done = 0L
                    while (true) {
                        ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            true
        } catch (e: Exception) {
            part.delete()
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
    }

actual suspend fun postTranscription(path: String, language: String, key: String): Pair<String?, String?> =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val boundary = "tadtor" + System.nanoTime()
            val c = URI("https://api.openai.com/v1/audio/transcriptions").toURL().openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 15000
            c.readTimeout = 600000
            c.setRequestProperty("Authorization", "Bearer $key")
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            c.outputStream.use { out ->
                fun field(name: String, value: String) = out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray())
                field("model", "whisper-1")
                field("response_format", "verbose_json")
                field("timestamp_granularities[]", "segment")
                if (language != "auto") field("language", language)
                out.write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"sound.mp3\"\r\nContent-Type: audio/mpeg\r\n\r\n".toByteArray())
                File(path).inputStream().use { it.copyTo(out) }
                out.write("\r\n--$boundary--\r\n".toByteArray())
            }
            val ok = c.responseCode == 200
            val body = (if (ok) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            c.disconnect()
            if (ok) body to null else null to "OpenAI ${c.responseCode}: ${body.take(300)}"
        } catch (e: Exception) {
            null to (e.message ?: e.toString())
        }
    }
