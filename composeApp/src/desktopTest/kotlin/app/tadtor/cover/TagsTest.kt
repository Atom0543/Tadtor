package app.tadtor.cover

import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class TagsTest {
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4, 5, 0xFF.toByte(), 0xD9.toByte())
    private val audio = ByteArray(5000) { (it * 7).toByte() }

    private fun be32(v: Int) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
    private fun cat(vararg parts: ByteArray) = ByteArrayOutputStream().apply { parts.forEach { write(it) } }.toByteArray()
    private fun box(type: String, vararg body: ByteArray): ByteArray { val b = cat(*body); return cat(be32(b.size + 8), type.toByteArray(Charsets.ISO_8859_1), b) }

    @Test
    fun mp3KeepsOtherFramesAndAudio() {
        val title = cat(byteArrayOf(1, 0xFF.toByte(), 0xFE.toByte()), "เพลงทดสอบ".toByteArray(Charsets.UTF_16LE))
        val artist = cat(byteArrayOf(3), "ศิลปิน".toByteArray())
        fun frame(id: String, body: ByteArray) = cat(id.toByteArray(), be32(body.size), byteArrayOf(0, 0), body)
        val oldApic = cat(byteArrayOf(0), "image/png".toByteArray(), byteArrayOf(0, 3, 0), byteArrayOf(9, 9, 9))
        val frames = cat(frame("TIT2", title), frame("TPE1", artist), frame("APIC", oldApic), ByteArray(100))
        val size = frames.size
        val header = cat("ID3".toByteArray(), byteArrayOf(3, 0, 0), byteArrayOf(((size shr 21) and 0x7F).toByte(), ((size shr 14) and 0x7F).toByte(), ((size shr 7) and 0x7F).toByte(), (size and 0x7F).toByte()))
        val file = cat(header, frames, audio)

        val out = assertNotNull(withCover(file, "mp3", jpeg))
        val tags = assertNotNull(readTags(out, "mp3"))
        assertEquals("เพลงทดสอบ", tags.title)
        assertEquals("ศิลปิน", tags.artist)
        assertContentEquals(jpeg, tags.cover)
        assertContentEquals(audio, out.copyOfRange(out.size - audio.size, out.size))
        // a second pass replaces the cover instead of stacking another one
        val again = assertNotNull(withCover(out, "mp3", byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 7)))
        assertContentEquals(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 7), readTags(again, "mp3")!!.cover)
    }

    @Test
    fun m4aCoverAndChunkOffsetsFollowTheMove() {
        val ftyp = box("ftyp", "M4A ".toByteArray(), ByteArray(4))
        fun build(offset: Int) = box("moov", box("trak", box("mdia", box("minf", box("stbl", box("stco", ByteArray(4), be32(1), be32(offset)))))))
        val moovLen = build(0).size
        val dataStart = ftyp.size + moovLen + 8
        val file = cat(ftyp, build(dataStart), box("mdat", audio))

        val out = assertNotNull(withCover(file, "m4a", jpeg))
        assertContentEquals(jpeg, readTags(out, "m4a")!!.cover)
        // stco must still point at the first audio byte after moov grew
        val at = indexOf(out, "stco".toByteArray()) + 12
        val moved = java.nio.ByteBuffer.wrap(out, at, 4).int
        assertContentEquals(audio.copyOfRange(0, 64), out.copyOfRange(moved, moved + 64))

        val again = assertNotNull(withCover(out, "m4a", byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 8)))
        assertContentEquals(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 8), readTags(again, "m4a")!!.cover)
        val at2 = indexOf(again, "stco".toByteArray()) + 12
        val moved2 = java.nio.ByteBuffer.wrap(again, at2, 4).int
        assertContentEquals(audio.copyOfRange(0, 64), again.copyOfRange(moved2, moved2 + 64))
    }

    private fun indexOf(hay: ByteArray, needle: ByteArray): Int =
        (0..hay.size - needle.size).first { i -> needle.indices.all { hay[i + it] == needle[it] } }

    @Test
    fun matchingFollowsLocalPod() {
        val n = Names.parse("ธรรมดาแสนพิเศษ (Extraordinary) [Official MV]", "OfficialWhiteMusic")
        assertEquals(true, Names.matchTitle(n, "Extraordinary"))
    }
}
