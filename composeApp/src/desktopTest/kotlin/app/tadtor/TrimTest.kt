package app.tadtor

import app.tadtor.audio.FMT_M4A
import app.tadtor.audio.FMT_MP3
import app.tadtor.audio.FMT_ORIGINAL
import app.tadtor.audio.FMT_WAV
import app.tadtor.audio.trimArgs
import app.tadtor.audio.trimExt
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The simple audio editor's cut, checked in the files it writes: the sound starts and ends where it was cut (compared sample by sample
 * with the source), the length is right, fades are there, and the song's tags and cover come along.
 */
class TrimTest {
    private val dir = File(System.getenv("APPDATA"), "fixtures").apply { mkdirs() }
    private val out = File(System.getenv("APPDATA"), "trim-out").apply { deleteRecursively(); mkdirs() }

    // noise in bursts: any shift of even one sample shows
    private fun make(
        name: String, seconds: Int, codec: List<String>, extra: List<String> = emptyList(),
        sound: String = "(random(0)*2-1)*(0.25+0.6*gt(sin(2*PI*t*1.37)*sin(2*PI*t*0.29),0))|(random(1)*2-1)*0.4",
    ): String = runBlocking {
        ffmpegExe = assertNotNull(findFfmpeg(""), "ffmpeg must be installed for this test")
        val f = File(dir, name)
        if (!f.exists()) {
            val src = "aevalsrc=exprs='$sound':s=44100:d=$seconds"
            assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", src) + extra + codec + f.path))
        }
        f.path
    }

    /** A short song with a title, an artist and a cover picture. */
    private fun tagged(ext: String, codec: List<String>): String = runBlocking {
        val pic = File(dir, "cover.jpg")
        if (!pic.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "color=c=red:s=300x300", "-frames:v", "1", pic.path)))
        make(
            "tagged.$ext", 60, codec,
            listOf("-i", pic.path, "-map", "0:a", "-map", "1:v", "-c:v", "copy", "-disposition:v:0", "attached_pic", "-metadata", "title=เพลงทดสอบ", "-metadata", "artist=ศิลปิน") +
                (if (ext == "mp3") listOf("-id3v2_version", "3") else emptyList()),
        )
    }

    /**
     * [seconds] of sound decoded from [path] starting at [from], to the sample. The jump lands two seconds early and ffmpeg decodes on from
     * there, throwing away what comes before [from]: an MP3 decoded straight from where a jump lands starts with silence and a crackle.
     * [whole] decodes from the very start of the file instead, which is slow but cannot be wrong.
     */
    private fun pcm(path: String, from: Double, seconds: Double, whole: Boolean = false): ShortArray = runBlocking {
        val raw = File.createTempFile("trim", ".raw")
        try {
            val jump = if (whole) 0.0 else maxOf(0.0, from - 2)
            assertNull(runFfmpeg(listOf("-ss", usec(jump), "-i", path, "-ss", usec(from - jump), "-t", usec(seconds), "-f", "s16le", "-ac", "2", "-ar", "44100", raw.path)))
            val b = ByteBuffer.wrap(raw.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            ShortArray(b.remaining()).also { b.get(it) }
        } finally {
            raw.delete()
        }
    }

    /** The shift in samples at which [b] best matches [a] (b[i + shift] = a[i]), and how well (1 = the same). */
    private fun align(a: ShortArray, b: ShortArray, reach: Int): Pair<Int, Double> {
        val start = reach + 2205
        val n = minOf(a.size, b.size) / 2 - start - reach - 1
        var best = 0
        var bestC = -2.0
        for (lag in -reach..reach) {
            var ab = 0.0; var aa = 0.0; var bb = 0.0
            var i = start
            while (i < start + minOf(n, 22050)) {
                val x = a[i * 2].toDouble()
                val y = b[(i + lag) * 2].toDouble()
                ab += x * y; aa += x * x; bb += y * y
                i += 3
            }
            val c = if (aa == 0.0 || bb == 0.0) 0.0 else ab / sqrt(aa * bb)
            if (c > bestC) { bestC = c; best = lag }
        }
        return best to bestC
    }

    /** How alike [a] and [b] are, as they stand, over seconds [from]..[to] (1 = the same, 0 = unrelated or silent). */
    private fun likeness(a: ShortArray, b: ShortArray, from: Double, to: Double): Double {
        var ab = 0.0; var aa = 0.0; var bb = 0.0
        for (i in (from * 44100).toInt() until (to * 44100).toInt()) {
            val x = a[i * 2].toDouble()
            val y = b[i * 2].toDouble()
            ab += x * y; aa += x * x; bb += y * y
        }
        return if (aa == 0.0 || bb == 0.0) 0.0 else ab / sqrt(aa * bb)
    }

    private fun rms(a: ShortArray, from: Double, to: Double): Double {
        var s = 0.0
        val i0 = (from * 44100).toInt()
        val i1 = (to * 44100).toInt()
        for (i in i0 until i1) s += a[i * 2].toDouble() * a[i * 2]
        return sqrt(s / (i1 - i0))
    }

    /**
     * Cuts [from]..[to] of [src] in [format] and compares the start and the end of the file with the source. Returns how far off the start
     * and the length are, in seconds (positive: the file starts early / is too long). Copied sound may be off by up to a frame; decoded sound must not be.
     * Noise put through a lossy encoder again only roughly keeps its shape, so [match] is lower for those; where it lines up still shows plainly.
     */
    private fun cut(src: String, from: Double, to: Double, format: Int, tolerance: Double, match: Double = .99): Pair<Double, Double> = runBlocking {
        val ext = trimExt(src, format)
        val name = src.substringAfterLast(File.separatorChar).substringBeforeLast('.')
        val f = File(out, "$name-$format.$ext")
        val t0 = System.nanoTime()
        val codec = assertNotNull(probeMedia(src)).audioCodec
        assertNull(runFfmpeg(trimArgs(src, from, to, 0.0, 0.0, format, false, f.path, codec)), "cut $name to $ext")
        val ms = (System.nanoTime() - t0) / 1_000_000
        val info = assertNotNull(probeMedia(f.path))
        if (format == FMT_ORIGINAL) assertEquals(codec, info.audioCodec, "$name -> $ext keeps its coding")
        val reach = (tolerance * 44100).toInt() + 50
        // the start: the file's first seconds against the source from the cut
        val head = pcm(f.path, 0.0, 1.5)
        val ref = pcm(src, from, 1.5)
        val (lagA, cA) = align(ref, head, reach)
        val early = lagA / 44100.0
        // decoded sound must be right from its very first moment: no silence or crackle while the decoder settles
        if (tolerance < .001) {
            val first = likeness(ref, head, 0.0, .25)
            val loud = rms(head, 0.0, .25) / rms(ref, 0.0, .25)
            println("$name -> $ext: first quarter second ${"%.4f".format(first)}, loudness x${"%.3f".format(loud)}")
            assertTrue(first > match && abs(loud - 1) < .2, "$name -> $ext: the first quarter second is not the source's ($first, x$loud)")
        }
        // the end: the file's last second against the source where it should have come from
        val got = pcm(f.path, 0.0, to - from + 1)
        val samples = got.size / 2
        val tail = got.copyOfRange((samples - 44100) * 2, samples * 2)
        val (lagB, cB) = align(pcm(src, from - early + samples / 44100.0 - 1.0, 1.0), tail, 200)
        val longer = samples / 44100.0 - (to - from)
        println("$name -> $ext ($ms ms): starts ${"%+.4f".format(early)} s, length ${"%+.4f".format(longer)} s (ffmpeg says ${"%.3f".format(info.duration)}), match ${"%.4f".format(cA)} / tail lag $lagB ${"%.4f".format(cB)}")
        assertTrue(cA > match, "$name -> $ext: the start does not match the source ($cA)")
        assertTrue(abs(lagB) <= 2 && cB > match, "$name -> $ext: the end does not match the source (lag $lagB, $cB)")
        assertTrue(abs(early) <= tolerance && abs(longer) <= tolerance + .002, "$name -> $ext: starts $early s off, $longer s too long")
        early to longer
    }

    @Test
    fun cutsLandWhereAsked() {
        val mp3 = make("long-noise.mp3", 1200, listOf("-c:a", "libmp3lame", "-q:a", "2"))
        val m4a = make("long-noise.m4a", 1200, listOf("-c:a", "aac", "-b:a", "192k"))
        val wav = make("long-noise.wav", 1200, listOf("-c:a", "pcm_s16le"))
        val flac = make("short-noise.flac", 120, listOf("-c:a", "flac"))
        val aac = make("long-noise.aac", 1200, listOf("-c:a", "aac", "-b:a", "192k"))
        // a low bit rate MP3: its frames lean furthest on the ones before them, so a decoder needs longest to settle after a jump
        val low = make("long-noise-32k.mp3", 1200, listOf("-c:a", "libmp3lame", "-b:a", "32k"))
        // the reference itself: jumping and decoding on gives the same sound as decoding the whole file up to there
        assertTrue(likeness(pcm(low, 1003.37, 1.0), pcm(low, 1003.37, 1.0, whole = true), 0.0, 1.0) > .9999, "the reference decode lands exactly")
        // decoded again: exact to the sample
        for (src in listOf(mp3, m4a, wav)) for (format in listOf(FMT_MP3, FMT_M4A, FMT_WAV)) cut(src, 1003.37, 1100.81, format, .0005, if (format == FMT_WAV) .99 else .8)
        cut(low, 1003.37, 1100.81, FMT_WAV, .0005)
        // kept as they are: WAV and FLAC written again exactly (a 24-bit WAV stays 24-bit), the rest copied, off by less than a sound frame
        cut(wav, 1003.37, 1100.81, FMT_ORIGINAL, .0005)
        cut(make("short-noise-24.wav", 120, listOf("-c:a", "pcm_s24le")), 31.37, 90.81, FMT_ORIGINAL, .0005)
        cut(mp3, 1003.37, 1100.81, FMT_ORIGINAL, .027)
        cut(m4a, 1003.37, 1100.81, FMT_ORIGINAL, .025)
        cut(flac, 31.37, 90.81, FMT_ORIGINAL, .0005)
        cut(aac, 1003.37, 1100.81, FMT_ORIGINAL, .025)
    }

    @Test
    fun waveformPiecesLineUp() = runBlocking {
        val low = make("long-noise-32k.mp3", 1200, listOf("-c:a", "libmp3lame", "-b:a", "32k"))
        // a long song is read in pieces side by side: each must sit where it belongs and start with sound, not with the decoder settling
        val pieces = assertNotNull(audioPeaks(low, 50, 1200.0))
        val whole = assertNotNull(audioPeaks(low, 50))
        assertEquals(whole.size.toDouble(), pieces.size.toDouble(), 2.0, "same length")
        assertEquals(60000.0, pieces.size.toDouble(), 60.0, "50 a second")
        var worst = 0f
        var at = 0
        for (i in 2 until minOf(whole.size, pieces.size) - 2) {
            val d = abs(whole[i] - pieces[i])
            if (d > worst) { worst = d; at = i }
        }
        println("waveform read in pieces against read whole: worst difference $worst at ${at / 50.0} s")
        assertTrue(worst < .02f, "the pieces differ from the whole by $worst at ${at / 50.0} s")
    }

    @Test
    fun highNotesShowInTheWaveform() = runBlocking {
        // five seconds at 3 kHz, then five at 12 kHz, both at half of full scale
        val tones = make("high-tones.wav", 10, listOf("-c:a", "pcm_s16le"), emptyList(), "0.5*sin(2*PI*if(lt(t,5),3000,12000)*t)")
        val p = assertNotNull(audioPeaks(tones, 50))
        assertEquals(500.0, p.size.toDouble(), 2.0)
        val quiet = (5 until p.size - 5).filter { it !in 245..255 }.minOf { p[it] }
        println("high tones in the waveform: quietest ${"%.3f".format(quiet)}, loudest ${"%.3f".format(p.max())}")
        assertTrue(quiet > .25f && p.max() < .6f, "high notes look $quiet..${p.max()} loud, not about half of full scale")
    }

    @Test
    fun fadesAreInTheFile() = runBlocking {
        val mp3 = make("long-noise.mp3", 1200, listOf("-c:a", "libmp3lame", "-q:a", "2"))
        val f = File(out, "faded.wav")
        assertNull(runFfmpeg(trimArgs(mp3, 200.0, 230.0, 2.0, 3.0, FMT_WAV, false, f.path)))
        val got = pcm(f.path, 0.0, 31.0)
        val ref = pcm(mp3, 200.0, 30.0)
        assertEquals(30.0, got.size / 2 / 44100.0, .001)
        // quiet at the very start and end, half way up a second in, untouched in the middle
        assertTrue(rms(got, 0.0, .05) < rms(ref, 0.0, .05) * .05, "fade in")
        val mid = rms(got, .95, 1.05) / rms(ref, .95, 1.05)
        assertTrue(mid > .4 && mid < .6, "half way through the fade in: $mid")
        assertTrue(abs(rms(got, 10.0, 20.0) / rms(ref, 10.0, 20.0) - 1) < .01, "the middle")
        assertTrue(rms(got, 29.95, 30.0) < rms(ref, 29.95, 30.0) * .05, "fade out")
    }

    @Test
    fun tagsAndCoverComeAlong() = runBlocking {
        for ((ext, codec) in listOf("mp3" to listOf("-c:a", "libmp3lame", "-q:a", "2"), "m4a" to listOf("-c:a", "aac", "-b:a", "160k"), "flac" to listOf("-c:a", "flac"))) {
            val src = tagged(ext, codec)
            val info = assertNotNull(probeMedia(src))
            assertTrue(info.cover, "the $ext fixture has a cover")
            for (format in listOf(FMT_ORIGINAL, FMT_MP3, FMT_M4A, FMT_WAV)) {
                val e = trimExt(src, format)
                val f = File(out, "tagged-$ext-$format.$e")
                assertNull(runFfmpeg(trimArgs(src, 10.0, 40.0, 0.0, 0.0, format, true, f.path)), "$ext -> $e")
                val got = assertNotNull(probeMedia(f.path))
                println("$ext -> $e: ${"%.3f".format(got.duration)} s, title '${got.title}', artist '${got.artist}', cover ${got.cover}")
                assertEquals("เพลงทดสอบ", got.title, "$ext -> $e title")
                assertEquals("ศิลปิน", got.artist, "$ext -> $e artist")
                assertEquals(e != "wav", got.cover, "$ext -> $e cover")
                assertEquals(30.0, got.duration, .06, "$ext -> $e length")
            }
        }
    }
}
