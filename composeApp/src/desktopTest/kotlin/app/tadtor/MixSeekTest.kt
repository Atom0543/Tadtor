package app.tadtor

import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The mix jumps straight to where it starts instead of decoding everything before it. It must sound exactly like the
 * old mix (decoded from the top, then cut) did at that point: same samples, in the same place, for every kind of part.
 */
class MixSeekTest {
    private val dir = File(System.getenv("APPDATA"), "fixtures").apply { mkdirs() }

    /** 20 minutes of noise in bursts: any shift of even one sample shows, and so does a wrong loudness. */
    private fun fixture(ext: String, codec: List<String>): String = runBlocking {
        ffmpegExe = assertNotNull(findFfmpeg(""), "ffmpeg must be installed for this test")
        val f = File(dir, "long-noise.$ext")
        if (!f.exists()) {
            val src = "aevalsrc=exprs='(random(0)*2-1)*(0.25+0.6*gt(sin(2*PI*t*1.37)*sin(2*PI*t*0.29),0))|(random(1)*2-1)*0.4':s=44100:d=1200"
            assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", src) + codec + f.path))
        }
        f.path
    }

    private fun pcm(args: List<String>, seconds: Double): ShortArray = runBlocking {
        val out = File.createTempFile("mix", ".raw")
        try {
            assertNull(runFfmpeg(args + listOf("-t", usec(seconds), "-f", "s16le", "-ac", "2", "-ar", "44100", out.path)))
            val b = ByteBuffer.wrap(out.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            ShortArray(b.remaining()).also { b.get(it) }
        } finally {
            out.delete()
        }
    }

    /** The shift (in samples, left channel) at which [b] best matches [a], and how well (1 = the same). */
    private fun align(a: ShortArray, b: ShortArray, reach: Int): Pair<Int, Double> {
        val start = 4410 // the first 50 ms are left out: filters settle there
        val n = minOf(a.size, b.size) / 2 - start - reach - 1
        var best = 0
        var bestC = -2.0
        for (lag in -reach..reach) {
            var ab = 0.0; var aa = 0.0; var bb = 0.0
            var i = start
            while (i < start + n) {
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

    /** Loudness every 10 ms (left channel), for parts whose speed changes: those match in shape, not sample by sample. */
    private fun envelope(a: ShortArray): DoubleArray = DoubleArray(a.size / 2 / 441) { k ->
        var s = 0.0
        for (i in k * 441 until (k + 1) * 441) s += a[i * 2].toDouble() * a[i * 2]
        sqrt(s / 441)
    }

    /** Renders [parts] from [from] the new way and [reference] (the same parts unless given) the old way, and compares the two. */
    private fun check(name: String, path: String, parts: List<MixPart>, from: Double, exact: Boolean, reference: List<MixPart> = parts) {
        val inputs = listOf(path)
        val t0 = System.nanoTime()
        val new = pcm(mixArgs(inputs, parts, from, from + 3.0), seconds = 3.0)
        val tNew = (System.nanoTime() - t0) / 1e6
        val t1 = System.nanoTime()
        val old = pcm(oldMixArgs(inputs, reference, from, from + 3.0), seconds = 3.0)
        val tOld = (System.nanoTime() - t1) / 1e6
        assertTrue(abs(new.size - old.size) <= 4, "$name: ${new.size} vs ${old.size} samples")
        if (exact) {
            val (lag, c) = align(old, new, 200)
            println("$name from $from: lag $lag, match ${"%.5f".format(c)}, new ${tNew.roundToLong()} ms, old ${tOld.roundToLong()} ms")
            assertTrue(lag == 0 && c > .999, "$name from $from: lag $lag samples, match $c")
        } else {
            val ea = envelope(old)
            val eb = envelope(new)
            var best = 0
            var bestC = -2.0
            for (lag in -20..20) {
                var ab = 0.0; var aa = 0.0; var bb = 0.0
                for (i in 25 until ea.size - 25) { ab += ea[i] * eb[i + lag]; aa += ea[i] * ea[i]; bb += eb[i + lag] * eb[i + lag] }
                val c = ab / sqrt(aa * bb)
                if (c > bestC) { bestC = c; best = lag }
            }
            println("$name from $from: envelope lag ${best * 10} ms, match ${"%.4f".format(bestC)}, new ${tNew.roundToLong()} ms, old ${tOld.roundToLong()} ms")
            assertTrue(abs(best) <= 1 && bestC > .95, "$name from $from: envelope lag ${best * 10} ms, match $bestC")
        }
    }

    @Test
    fun jumpsMatchTheFullMix() {
        val mp3 = fixture("mp3", listOf("-c:a", "libmp3lame", "-q:a", "2"))
        val m4a = fixture("m4a", listOf("-c:a", "aac", "-b:a", "192k"))
        val wav = fixture("wav", listOf("-c:a", "pcm_s16le"))
        for ((name, path) in listOf("mp3 (VBR)" to mp3, "m4a" to m4a, "wav" to wav)) {
            // a whole file from the top, and from far into it
            for (from in listOf(0.0, 307.31, 1103.7)) check("$name whole", path, listOf(MixPart(0, 0.0, 1200.0, 0.0)), from, true)
        }
        // trimmed, placed later, quieter, with fades: before it starts, inside the fade in, in the middle, inside the fade out
        val faded = MixPart(0, 100.0, 700.0, 5.0, volume = .7f, fadeIn = 2.0, fadeOut = 3.0)
        for (from in listOf(3.5, 6.0, 300.2, 602.9)) check("mp3 faded", mp3, listOf(faded), from, true)
        // volume points sliding up and down
        val swell = MixPart(0, 50.0, 650.0, 0.0, gains = listOf(10.0 to 0f, 400.0 to 1.5f, 500.0 to .2f))
        for (from in listOf(200.0, 450.5)) check("mp3 volume points", mp3, listOf(swell), from, true)
        // the same file cut in two and played back to front
        val swapped = listOf(MixPart(0, 900.0, 1000.0, 0.0), MixPart(0, 10.0, 110.0, 100.0))
        for (from in listOf(50.0, 150.25)) check("mp3 two parts", mp3, swapped, from, true)
        // faster, and a speed that changes along the part
        for (from in listOf(120.0, 333.3)) check("m4a speed 1.5", m4a, listOf(MixPart(0, 30.0, 800.0, 0.0, speed = 1.5f)), from, false)
        // A speed curve plays in steps. The old mix ran every step from the top, and each step's rounding added up (20 ms by
        // the fourth), so the reference here is the step alone at the exact second it is due, as the picture shows it.
        val curve = MixPart(0, 0.0, 600.0, 0.0, steps = listOf(0.0 to 1f, 100.0 to 1.5f, 300.0 to .75f, 400.0 to 1.25f))
        check("wav speed steps", wav, listOf(curve), 80.0, false, listOf(MixPart(0, 0.0, 100.0, 0.0)))
        check("wav speed steps", wav, listOf(curve), 250.0, false, listOf(MixPart(0, 300.0, 400.0, 100 + 200 / 1.5, speed = .75f)))
        check("wav speed steps", wav, listOf(curve), 500.0, false, listOf(MixPart(0, 400.0, 600.0, 100 + 200 / 1.5 + 100 / .75, speed = 1.25f)))
    }
}

// ---- the mix as it was before jumping straight to [from]: decoded from the top, then cut. Kept here as the reference. ----

private fun oldNum(d: Double) = if (d < 0) "-" + sec(-d) else sec(d)

private fun oldGainExpr(g: List<Pair<Double, Float>>): String {
    var e = oldNum(g.last().second.toDouble())
    for (i in g.size - 2 downTo 0) {
        val (t0, v0) = g[i]
        val (t1, v1) = g[i + 1]
        val seg = if (t1 - t0 < 1e-3) oldNum(v1.toDouble()) else "${oldNum(v0.toDouble())}+(${oldNum((v1 - v0).toDouble())})*(t-(${oldNum(t0)}))/${oldNum(t1 - t0)}"
        e = "if(lt(t,${oldNum(t1)}),$seg,$e)"
    }
    return "if(lt(t,${oldNum(g[0].first)}),${oldNum(g[0].second.toDouble())},$e)"
}

private fun oldTempo(speed: Float): String {
    var s = speed.toDouble()
    val steps = mutableListOf<String>()
    while (s > 2.0) { steps += "atempo=2"; s /= 2.0 }
    while (s < 0.5) { steps += "atempo=0.5"; s /= 0.5 }
    if (abs(s - 1.0) > 1e-3) steps += "atempo=${sec(s)}"
    return steps.joinToString("") { "$it," }
}

fun oldMixArgs(inputs: List<String>, parts: List<MixPart>, from: Double, to: Double): List<String> {
    val used = parts.filter { it.at < to && it.at + it.length > from && it.length > 0.001 }
    val g = StringBuilder("anullsrc=r=44100:cl=stereo,atrim=duration=${sec(to)}[base];")
    used.forEachIndexed { i, p ->
        val len = p.length
        g.append("[${p.input}:a]atrim=start=${sec(p.inS)}:end=${sec(p.outS)},asetpts=PTS-STARTPTS,")
        if (p.steps.size > 1) {
            g.append("asegment=timestamps=${p.steps.drop(1).joinToString("|") { sec(it.first) }}")
            p.steps.indices.forEach { g.append("[s${i}_$it]") }
            g.append(";")
            p.steps.forEachIndexed { k, s -> g.append("[s${i}_$k]${oldTempo(s.second)}anull[t${i}_$k];") }
            p.steps.indices.forEach { g.append("[t${i}_$it]") }
            g.append("concat=n=${p.steps.size}:v=0:a=1,")
        } else g.append(oldTempo(if (p.steps.size == 1) p.steps[0].second else p.speed))
        g.append("aresample=44100,aformat=channel_layouts=stereo,")
        g.append(if (p.gains.isEmpty()) "volume=${sec(p.volume.toDouble())}," else "volume='${oldGainExpr(p.gains)}':eval=frame,")
        if (p.fadeIn > 0) g.append("afade=t=in:st=0:d=${sec(p.fadeIn)},")
        if (p.fadeOut > 0) g.append("afade=t=out:st=${sec(maxOf(0.0, len - p.fadeOut))}:d=${sec(p.fadeOut)},")
        val ms = (p.at * 1000).roundToLong()
        g.append("adelay=delays=$ms:all=1[p$i];")
    }
    g.append("[base]")
    used.indices.forEach { g.append("[p$it]") }
    g.append("amix=inputs=${used.size + 1}:normalize=0:duration=first,atrim=start=${sec(from)},asetpts=PTS-STARTPTS[mix]")
    val args = mutableListOf<String>()
    inputs.forEachIndexed { i, path ->
        if (used.any { it.input == i }) args += listOf("-i", path) else args += listOf("-f", "lavfi", "-t", "0.01", "-i", "anullsrc")
    }
    return args + listOf("-filter_complex", g.toString(), "-map", "[mix]")
}
