package app.tadtor

import kotlin.math.roundToLong

/**
 * One piece of sound on a timeline: source seconds [inS]..[outS] of input number [input],
 * starting at timeline second [at], played at [speed]. With [gains] (seconds into the part, volume)
 * the volume slides between those points instead of staying at [volume]. With [steps] (source seconds into
 * the part where a step starts, its speed) the speed changes at those points instead of staying at [speed].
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
    val gains: List<Pair<Double, Float>> = emptyList(),
    val steps: List<Pair<Double, Float>> = emptyList(),
) {
    val length get() = if (steps.isEmpty()) (outS - inS) / speed else steps.indices.sumOf { k -> ((if (k + 1 < steps.size) steps[k + 1].first else outS - inS) - steps[k].first) / steps[k].second }
}

/** Seconds as ffmpeg wants them: plain decimals, never "1.0E-4". */
fun sec(d: Double): String {
    val ms = (maxOf(d, 0.0) * 1000).roundToLong()
    return "${ms / 1000}.${(ms % 1000).toString().padStart(3, '0')}"
}

/** Seconds with six decimals, for ffmpeg options that place a frame or a sample exactly. */
fun usec(d: Double): String {
    val us = (maxOf(d, 0.0) * 1e6).roundToLong()
    return "${us / 1000000}.${(us % 1000000).toString().padStart(6, '0')}"
}

/** Like [sec] but keeps the sign. */
private fun num(d: Double) = if (d < 0) "-" + sec(-d) else sec(d)

/** ffmpeg expression of the volume at part time t: straight lines between the points of [g], flat before the first and after the last. */
private fun gainExpr(g: List<Pair<Double, Float>>): String {
    var e = num(g.last().second.toDouble())
    for (i in g.size - 2 downTo 0) {
        val (t0, v0) = g[i]
        val (t1, v1) = g[i + 1]
        val seg = if (t1 - t0 < 1e-3) num(v1.toDouble()) else "${num(v0.toDouble())}+(${num((v1 - v0).toDouble())})*(t-(${num(t0)}))/${num(t1 - t0)}"
        e = "if(lt(t,${num(t1)}),$seg,$e)"
    }
    return "if(lt(t,${num(g[0].first)}),${num(g[0].second.toDouble())},$e)"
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
 * Seconds of sound decoded before the first one heard after a jump, so the decoder has settled when it counts: an MP3 decoded from the
 * frame it lands on gives silence and then a crackle for up to a sixth of a second (longer the lower its bit rate), as its frames lean
 * on the ones before them.
 */
const val PREROLL = .5

/** The sample rate everything is mixed at. */
const val MIX_RATE = 44100

/**
 * Where decoding of [p] starts for a mix beginning at timeline second [from]: timeline seconds into the part ([first]),
 * source seconds past its in-point ([second]), and the speed steps from there on ([third]). As late as [from] allows,
 * so a jump into a long file does not decode everything before it; but never in the middle of a fade (it starts at the
 * fade then, a few seconds early at most) and at the start of a speed step.
 */
private fun startOf(p: MixPart, from: Double): Triple<Double, Double, List<Pair<Double, Float>>> {
    var skip = maxOf(0.0, from - p.at)
    if (skip < p.fadeIn) skip = 0.0
    if (p.fadeOut > 0) skip = minOf(skip, maxOf(0.0, p.length - p.fadeOut))
    if (p.steps.size <= 1) return Triple(skip, skip * (p.steps.firstOrNull()?.second ?: p.speed), p.steps)
    var k = 0
    var t = 0.0
    var tk = 0.0
    for (j in p.steps.indices) {
        if (t > skip + 1e-9) break
        k = j
        tk = t
        val next = if (j + 1 < p.steps.size) p.steps[j + 1].first else p.outS - p.inS
        t += (next - p.steps[j].first) / p.steps[j].second
    }
    val s0 = p.steps[k].first
    return Triple(tk, s0, p.steps.drop(k).map { (it.first - s0) to it.second })
}

/**
 * Input arguments and a filter graph (ending in the label [mix]) that mix [parts] of the files [inputs] into one
 * stereo track covering timeline seconds [from]..[to]; inputs are numbered from [first] on. Silence fills the gaps, so
 * the result is always that long. Each part opens its file on its own and jumps straight to the first second it needs,
 * so starting halfway through an hour of sound is as quick as starting at the top.
 */
fun mixGraph(inputs: List<String>, parts: List<MixPart>, from: Double, to: Double, first: Int = 0): Pair<List<String>, String> {
    val used = parts.filter { it.at < to && it.at + it.length > from && it.length > 0.001 }
    val args = mutableListOf<String>()
    val g = StringBuilder("anullsrc=r=$MIX_RATE:cl=stereo,atrim=duration=${usec(to - from)}[abase];")
    used.forEachIndexed { i, p ->
        val len = p.length
        val (skip, srcSkip, steps) = startOf(p, from)
        val target = p.inS + srcSkip
        // whole milliseconds for the jump; the trim after it makes up the rest to the sample
        val seek = maxOf(0.0, (((target - PREROLL) * 1000).roundToLong() / 1000.0))
        args += listOf("-ss", sec(seek), "-t", usec(p.outS - seek + .1), "-i", inputs[p.input])
        g.append("[${first + i}:a]atrim=start=${usec(target - seek)}:end=${usec(p.outS - seek)},asetpts=PTS-STARTPTS,")
        if (steps.size > 1) {
            // one chain whatever the number of steps: cut at the steps, each at its own speed, joined again
            g.append("asegment=timestamps=${steps.drop(1).joinToString("|") { usec(it.first) }}")
            steps.indices.forEach { g.append("[as${i}_$it]") }
            g.append(";")
            steps.forEachIndexed { k, s -> g.append("[as${i}_$k]${tempo(s.second)}anull[at${i}_$k];") }
            steps.indices.forEach { g.append("[at${i}_$it]") }
            g.append("concat=n=${steps.size}:v=0:a=1,")
        } else g.append(tempo(if (steps.size == 1) steps[0].second else p.speed))
        g.append("aresample=$MIX_RATE,aformat=channel_layouts=stereo,")
        // the volume line and the fades count from the part's start; this stream starts [skip] seconds in
        g.append(if (p.gains.isEmpty()) "volume=${sec(p.volume.toDouble())}," else "volume='${gainExpr(p.gains.map { (t, v) -> t - skip to v })}':eval=frame,")
        if (p.fadeIn > 0 && skip == 0.0) g.append("afade=t=in:st=0:d=${sec(p.fadeIn)},")
        if (p.fadeOut > 0) g.append("afade=t=out:st=${usec(maxOf(0.0, len - p.fadeOut - skip))}:d=${sec(p.fadeOut)},")
        // started before [from] (to stay out of a fade or a step): drop what lies before it; else wait until it is due
        val early = from - (p.at + skip)
        if (early > 1e-6) g.append("atrim=start=${usec(early)},asetpts=PTS-STARTPTS,")
        g.append("adelay=delays=${maxOf(0L, (-early * MIX_RATE).roundToLong())}S:all=1[ap$i];")
    }
    g.append("[abase]")
    used.indices.forEach { g.append("[ap$it]") }
    g.append("amix=inputs=${used.size + 1}:normalize=0:duration=first[mix]")
    return args to g.toString()
}

/** ffmpeg arguments (inputs, filters, -map) for [mixGraph] on its own: the mixed sound is the output's only stream. */
fun mixArgs(inputs: List<String>, parts: List<MixPart>, from: Double, to: Double): List<String> {
    val (args, graph) = mixGraph(inputs, parts, from, to)
    return args + listOf("-filter_complex", graph, "-map", "[mix]")
}
