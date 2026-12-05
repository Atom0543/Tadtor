package app.tadtor

import kotlin.math.roundToLong

/**
 * One piece of sound on a timeline: source seconds [inS]..[outS] of input number [input],
 * starting at timeline second [at], played at [speed].
 */
data class MixPart(
    val input: Int,
    val inS: Double,
    val outS: Double,
    val at: Double,
    val volume: Float = 1f,
    val fadeIn: Double = 0.0,
    val fadeOut: Double = 0.0,
    val speed: Float = 1f,
) {
    val length get() = (outS - inS) / speed
}

/** Seconds as ffmpeg wants them: plain decimals, never "1.0E-4". */
fun sec(d: Double): String {
    val ms = (maxOf(d, 0.0) * 1000).roundToLong()
    return "${ms / 1000}.${(ms % 1000).toString().padStart(3, '0')}"
}

/** atempo takes 0.5..2 per step, so bigger changes are chained. */
private fun tempo(speed: Float): String {
    var s = speed.toDouble()
    val steps = mutableListOf<String>()
    while (s > 2.0) { steps += "atempo=2"; s /= 2.0 }
    while (s < 0.5) { steps += "atempo=0.5"; s /= 0.5 }
    if (kotlin.math.abs(s - 1.0) > 1e-3) steps += "atempo=${sec(s)}"
    return steps.joinToString("") { "$it," }
}

/**
 * ffmpeg arguments (inputs, filters, -map) that mix [parts] of the files [inputs] into one stereo track
 * covering timeline seconds [from]..[to]. Silence fills the gaps, so the result is always that long.
 */
fun mixArgs(inputs: List<String>, parts: List<MixPart>, from: Double, to: Double): List<String> {
    val used = parts.filter { it.at < to && it.at + it.length > from && it.length > 0.001 }
    val g = StringBuilder("anullsrc=r=44100:cl=stereo,atrim=duration=${sec(to)}[base];")
    used.forEachIndexed { i, p ->
        val len = p.length
        g.append("[${p.input}:a]atrim=start=${sec(p.inS)}:end=${sec(p.outS)},asetpts=PTS-STARTPTS,")
        g.append(tempo(p.speed))
        g.append("aresample=44100,aformat=channel_layouts=stereo,volume=${sec(p.volume.toDouble())},")
        if (p.fadeIn > 0) g.append("afade=t=in:st=0:d=${sec(p.fadeIn)},")
        if (p.fadeOut > 0) g.append("afade=t=out:st=${sec(maxOf(0.0, len - p.fadeOut))}:d=${sec(p.fadeOut)},")
        val ms = (p.at * 1000).roundToLong()
        g.append("adelay=delays=$ms:all=1[p$i];")
    }
    g.append("[base]")
    used.indices.forEach { g.append("[p$it]") }
    g.append("amix=inputs=${used.size + 1}:normalize=0:duration=first,atrim=start=${sec(from)},asetpts=PTS-STARTPTS[mix]")
    val args = mutableListOf<String>()
    // only the files a used part reads are opened; the others are given as tiny silent stand-ins to keep numbering
    inputs.forEachIndexed { i, path ->
        if (used.any { it.input == i }) args += listOf("-i", path) else args += listOf("-f", "lavfi", "-t", "0.01", "-i", "anullsrc")
    }
    return args + listOf("-filter_complex", g.toString(), "-map", "[mix]")
}
