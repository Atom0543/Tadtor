package app.tadtor.cover

import kotlinx.io.Buffer
import kotlinx.io.readByteArray

/** What the cover tool needs from a song file. */
class SongTags(val title: String, val artist: String, val cover: ByteArray?)

private fun latin1(b: ByteArray, from: Int, to: Int) = buildString { for (i in from until to) append((b[i].toInt() and 0xFF).toChar()) }
private fun latin1Bytes(s: String) = ByteArray(s.length) { s[it].code.toByte() }

private fun int32(b: ByteArray, at: Int) =
    ((b[at].toInt() and 0xFF) shl 24) or ((b[at + 1].toInt() and 0xFF) shl 16) or ((b[at + 2].toInt() and 0xFF) shl 8) or (b[at + 3].toInt() and 0xFF)

private fun int64(b: ByteArray, at: Int) = (int32(b, at).toLong() and 0xFFFFFFFFL shl 32) or (int32(b, at + 4).toLong() and 0xFFFFFFFFL)

private fun int32Bytes(v: Int) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())

private fun bytes(build: Buffer.() -> Unit): ByteArray = Buffer().apply(build).readByteArray()

fun readTags(file: ByteArray, ext: String): SongTags? =
    if (ext == "mp3") Id3.read(file) else if (ext == "m4a") Mp4.read(file) else null

/** New file bytes with [jpeg] as the front cover, or null when this file layout is not safe to touch. */
fun withCover(file: ByteArray, ext: String, jpeg: ByteArray): ByteArray? =
    if (ext == "mp3") Id3.withCover(file, jpeg) else if (ext == "m4a") Mp4.withCover(file, jpeg) else null

// ---------- MP3: ID3v2 ----------
object Id3 {
    private fun syncsafe(b: ByteArray, at: Int) =
        ((b[at].toInt() and 0x7F) shl 21) or ((b[at + 1].toInt() and 0x7F) shl 14) or ((b[at + 2].toInt() and 0x7F) shl 7) or (b[at + 3].toInt() and 0x7F)

    private fun syncsafeBytes(v: Int) = byteArrayOf(((v shr 21) and 0x7F).toByte(), ((v shr 14) and 0x7F).toByte(), ((v shr 7) and 0x7F).toByte(), (v and 0x7F).toByte())

    private fun hasTag(src: ByteArray) = src.size >= 10 && src[0] == 'I'.code.toByte() && src[1] == 'D'.code.toByte() && src[2] == '3'.code.toByte()

    /** Text in one of ID3's four encodings: 0 Latin-1, 1 UTF-16 with BOM, 2 UTF-16BE, 3 UTF-8. */
    private fun text(enc: Int, b: ByteArray, from: Int, to: Int): String {
        val s = if (enc == 3) b.decodeToString(from, to)
        else if (enc == 1 || enc == 2) {
            var i = from
            var bigEndian = enc == 2
            if (enc == 1 && to - from >= 2) {
                bigEndian = !(b[from] == 0xFF.toByte() && b[from + 1] == 0xFE.toByte())
                if ((b[from] == 0xFF.toByte() && b[from + 1] == 0xFE.toByte()) || (b[from] == 0xFE.toByte() && b[from + 1] == 0xFF.toByte())) i += 2
            }
            buildString {
                while (i + 1 < to) {
                    val hi = b[if (bigEndian) i else i + 1].toInt() and 0xFF
                    val lo = b[if (bigEndian) i + 1 else i].toInt() and 0xFF
                    append(((hi shl 8) or lo).toChar())
                    i += 2
                }
            }
        } else latin1(b, from, to)
        return s.trimEnd('\u0000').trim()
    }

    fun read(src: ByteArray): SongTags {
        var title = ""
        var artist = ""
        var cover: ByteArray? = null
        if (hasTag(src) && (src[3].toInt() == 3 || src[3].toInt() == 4) && src[5].toInt() and 0x80 == 0) {
            val major = src[3].toInt()
            val flags = src[5].toInt()
            val end = minOf(10 + syncsafe(src, 6), src.size)
            var pos = 10
            if (flags and 0x40 != 0) pos += if (major == 4) syncsafe(src, pos) else int32(src, pos) + 4
            while (pos + 10 <= end && src[pos].toInt() != 0) {
                val id = latin1(src, pos, pos + 4)
                val size = if (major == 4) syncsafe(src, pos + 4) else int32(src, pos + 4)
                val body = pos + 10
                if (size <= 0 || body + size > end) break
                val enc = src[body].toInt()
                if (id == "TIT2") title = text(enc, src, body + 1, body + size)
                else if (id == "TPE1") artist = text(enc, src, body + 1, body + size)
                else if (id == "APIC" && cover == null) {
                    var p = body + 1
                    while (p < body + size && src[p].toInt() != 0) p++ // mime type
                    p += 2 // its terminator + picture type
                    val wide = enc == 1 || enc == 2
                    if (wide) {
                        while (p + 1 < body + size && !(src[p].toInt() == 0 && src[p + 1].toInt() == 0)) p += 2
                        p += 2
                    } else {
                        while (p < body + size && src[p].toInt() != 0) p++
                        p += 1
                    }
                    if (p < body + size) cover = src.copyOfRange(p, body + size)
                }
                pos = body + size
            }
        }
        return SongTags(title, artist, cover)
    }

    /** Ported from LocalPod `Id3.withCover`: every other frame and the audio stay byte-for-byte. */
    fun withCover(src: ByteArray, jpeg: ByteArray): ByteArray? {
        var major = 3
        val frames = Buffer()
        var audioStart = 0
        if (hasTag(src)) {
            major = src[3].toInt()
            val flags = src[5].toInt()
            val size = syncsafe(src, 6)
            if (major != 3 && major != 4) return null // very old ID3v2.2: leave it alone
            if (flags and 0x80 != 0) return null // whole-tag unsynchronisation (rare): leave it alone
            audioStart = 10 + size + (if (major == 4 && flags and 0x10 != 0) 10 else 0)
            if (audioStart > src.size) return null
            var pos = 10
            if (flags and 0x40 != 0) pos += if (major == 4) syncsafe(src, pos) else int32(src, pos) + 4 // skip extended header
            val end = 10 + size
            while (pos + 10 <= end) {
                if (src[pos].toInt() == 0) break // padding
                val id = latin1(src, pos, pos + 4)
                val fsize = if (major == 4) syncsafe(src, pos + 4) else int32(src, pos + 4)
                if (fsize < 0 || pos + 10 + fsize > end) return null // broken tag: leave it alone
                if (id != "APIC") frames.write(src, pos, pos + 10 + fsize) // keep every frame except the old cover
                pos += 10 + fsize
            }
        }
        // APIC: encoding(0) + "image/jpeg\0" + picture type (3 = front cover) + empty description "\0" + image data
        val apic = bytes {
            writeByte(0)
            write(latin1Bytes("image/jpeg")); writeByte(0)
            writeByte(3)
            writeByte(0)
            write(jpeg)
        }
        val body = bytes {
            write(latin1Bytes("APIC"))
            write(if (major == 4) syncsafeBytes(apic.size) else int32Bytes(apic.size))
            writeByte(0); writeByte(0)
            write(apic)
            write(frames.readByteArray())
            write(ByteArray(2048)) // padding so the next tag edit is cheap
        }
        return bytes {
            write(latin1Bytes("ID3")); writeByte(major.toByte()); writeByte(0); writeByte(0)
            write(syncsafeBytes(body.size))
            write(body)
            write(src, audioStart, src.size)
        }
    }
}

// ---------- M4A: MP4 atoms, cover in moov/udta/meta/ilst/covr ----------
object Mp4 {
    private val containers = setOf("moov", "trak", "mdia", "minf", "stbl", "udta", "edts", "dinf", "ilst", "meta")

    /** One atom. Containers keep [children]; leaves keep their raw [data]. [prefix] is meta's version/flags. */
    private class Atom(val type: String, var data: ByteArray, val children: MutableList<Atom>?, val prefix: ByteArray)

    private class Top(val type: String, val start: Int, val end: Int)

    private fun topLevel(b: ByteArray): List<Top>? {
        val out = ArrayList<Top>()
        var pos = 0
        while (pos + 8 <= b.size) {
            var size = int32(b, pos).toLong() and 0xFFFFFFFFL
            if (size == 1L) size = if (pos + 16 <= b.size) int64(b, pos + 8) else return null
            else if (size == 0L) size = (b.size - pos).toLong()
            if (size < 8 || pos + size > b.size) return null
            out.add(Top(latin1(b, pos + 4, pos + 8), pos, (pos + size).toInt()))
            pos += size.toInt()
        }
        return out
    }

    private fun parse(b: ByteArray, from: Int, to: Int): MutableList<Atom>? {
        val out = ArrayList<Atom>()
        var pos = from
        while (pos + 8 <= to) {
            val size = int32(b, pos)
            if (size < 8 || pos + size > to) return null // 64-bit or broken sizes inside moov: refuse
            val type = latin1(b, pos + 4, pos + 8)
            if (type in containers) {
                var body = pos + 8
                var prefix = ByteArray(0)
                // ISO meta is a full box (4 bytes version/flags); QuickTime meta is not: tell them apart by what follows.
                // full box: [size][meta][version+flags][child size][hdlr]
                if (type == "meta" && size >= 20 && latin1(b, pos + 16, pos + 20) == "hdlr") {
                    prefix = b.copyOfRange(body, body + 4)
                    body += 4
                }
                val kids = if (type == "ilst") leaves(b, body, pos + size) else parse(b, body, pos + size)
                out.add(Atom(type, ByteArray(0), kids ?: return null, prefix))
            } else {
                out.add(Atom(type, b.copyOfRange(pos + 8, pos + size), null, ByteArray(0)))
            }
            pos += size
        }
        return if (pos == to) out else null
    }

    /** ilst items (©nam, covr, ...) stay raw leaves. */
    private fun leaves(b: ByteArray, from: Int, to: Int): MutableList<Atom>? {
        val out = ArrayList<Atom>()
        var pos = from
        while (pos + 8 <= to) {
            val size = int32(b, pos)
            if (size < 8 || pos + size > to) return null
            out.add(Atom(latin1(b, pos + 4, pos + 8), b.copyOfRange(pos + 8, pos + size), null, ByteArray(0)))
            pos += size
        }
        return out
    }

    private fun write(a: Atom): ByteArray {
        val body = if (a.children != null) bytes { write(a.prefix); a.children.forEach { write(write(it)) } } else a.data
        return bytes { write(int32Bytes(body.size + 8)); write(latin1Bytes(a.type)); write(body) }
    }

    private fun child(list: List<Atom>?, type: String) = list?.firstOrNull { it.type == type }

    private fun moov(b: ByteArray): Pair<Top, MutableList<Atom>>? {
        val tops = topLevel(b) ?: return null
        val m = tops.firstOrNull { it.type == "moov" } ?: return null
        if (tops.any { it.type == "moof" }) return null // fragmented MP4: not supported
        return m to (parse(b, m.start + 8, m.end) ?: return null)
    }

    /** Payload of an item's first `data` atom (after its 8 bytes of type + locale). */
    private fun itemData(item: Atom?): ByteArray? {
        val d = item?.data ?: return null
        if (d.size < 16 || latin1(d, 4, 8) != "data") return null
        val size = int32(d, 0)
        if (size < 16 || size > d.size) return null
        return d.copyOfRange(16, size)
    }

    fun read(b: ByteArray): SongTags {
        val ilst = moov(b)?.second?.let { child(child(child(it, "udta")?.children, "meta")?.children, "ilst")?.children }
        val nam = child(ilst, "©nam")
        val art = child(ilst, "©ART")
        return SongTags(
            itemData(nam)?.decodeToString()?.trim().orEmpty(),
            itemData(art)?.decodeToString()?.trim().orEmpty(),
            itemData(child(ilst, "covr")),
        )
    }

    fun withCover(b: ByteArray, jpeg: ByteArray): ByteArray? {
        val (top, atoms) = moov(b) ?: return null
        var udta = child(atoms, "udta")
        if (udta == null) { udta = Atom("udta", ByteArray(0), ArrayList(), ByteArray(0)); atoms.add(udta) }
        var meta = child(udta.children, "meta")
        if (meta == null) {
            val hdlr = bytes { write(ByteArray(8)); write(latin1Bytes("mdirappl")); write(ByteArray(9)) }
            meta = Atom("meta", ByteArray(0), arrayListOf(Atom("hdlr", hdlr, null, ByteArray(0))), ByteArray(4))
            udta.children!!.add(meta)
        }
        var ilst = child(meta.children, "ilst")
        if (ilst == null) { ilst = Atom("ilst", ByteArray(0), ArrayList(), ByteArray(0)); meta.children!!.add(ilst) }
        val covrData = bytes { write(int32Bytes(16 + jpeg.size)); write(latin1Bytes("data")); write(int32Bytes(13)); write(ByteArray(4)); write(jpeg) }
        val items = ilst.children!!
        val at = items.indexOfFirst { it.type == "covr" }
        val covr = Atom("covr", covrData, null, ByteArray(0))
        if (at >= 0) items[at] = covr else items.add(covr)

        val oldSize = top.end - top.start
        val delta = write(Atom("moov", ByteArray(0), atoms, ByteArray(0))).size - oldSize
        // Chunk offsets point into mdat; any data after moov moves by delta.
        if (!shiftOffsets(atoms, top.start, delta)) return null
        val newMoov = write(Atom("moov", ByteArray(0), atoms, ByteArray(0)))
        return bytes {
            write(b, 0, top.start)
            write(newMoov)
            write(b, top.end, b.size)
        }
    }

    private fun shiftOffsets(atoms: List<Atom>, moovStart: Int, delta: Int): Boolean {
        for (a in atoms) {
            if (a.children != null) {
                if (!shiftOffsets(a.children, moovStart, delta)) return false
            } else if (a.type == "stco" || a.type == "co64") {
                val d = a.data
                if (d.size < 8) return false
                val n = int32(d, 4)
                val w = if (a.type == "stco") 4 else 8
                if (n < 0 || 8 + n.toLong() * w > d.size) return false
                for (i in 0 until n) {
                    val at = 8 + i * w
                    if (w == 4) {
                        val off = int32(d, at).toLong() and 0xFFFFFFFFL
                        if (off > moovStart) {
                            val moved = off + delta
                            if (moved < 0 || moved > 0xFFFFFFFFL) return false
                            int32Bytes(moved.toInt()).copyInto(d, at)
                        }
                    } else {
                        val off = int64(d, at)
                        if (off > moovStart) {
                            val moved = off + delta
                            int32Bytes((moved ushr 32).toInt()).copyInto(d, at)
                            int32Bytes(moved.toInt()).copyInto(d, at + 4)
                        }
                    }
                }
            }
        }
        return true
    }
}
