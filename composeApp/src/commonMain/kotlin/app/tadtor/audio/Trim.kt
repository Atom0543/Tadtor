package app.tadtor.audio

import app.tadtor.PREROLL
import app.tadtor.usec

/** Export format: the song's own kind of file, nothing lost (see [trimArgs]). */
const val FMT_ORIGINAL = 3

/** Kinds of file that can be saved again as they are. */
val copyExts = listOf("mp3", "m4a", "aac", "flac", "wav")

/** Kinds of file whose sound is stored without loss: written again, they cut exactly and can fade. */
val losslessExts = listOf("flac", "wav")

// kinds of file that can carry a cover picture
private val coverExts = listOf("mp3", "m4a", "flac")

/** File extension of an export of [src] in [format]. */
fun trimExt(src: String, format: Int) =
    if (format == FMT_ORIGINAL) src.substringAfterLast('.').lowercase() else audioCodec(format).second

/** Whether [format] can give the cut [src] with fades of [fadeIn] and [fadeOut] seconds: copied sound cannot fade. */
fun canFade(src: String, format: Int, fadeIn: Double, fadeOut: Double) =
    format != FMT_ORIGINAL || (fadeIn <= 0 && fadeOut <= 0) || trimExt(src, format) in losslessExts

/**
 * ffmpeg arguments that save source seconds [from]..[to] of [src] into [out] in [format] (one of FMT_*). The song's own tags go along, and so
 * does its cover picture when it has one ([cover]) and the new file can hold it. With [FMT_ORIGINAL] a compressed song's sound is copied as it
 * is, cut at the nearest sound frame (a few hundredths of a second) and without fades; WAV and FLAC are written again in their own coding
 * ([srcCodec], ffmpeg's name for it), which loses nothing and cuts to the sample. Everything else is decoded and cut to the sample.
 */
fun trimArgs(src: String, from: Double, to: Double, fadeIn: Double, fadeOut: Double, format: Int, cover: Boolean, out: String, srcCodec: String = ""): List<String> {
    val len = to - from
    val ext = out.substringAfterLast('.').lowercase()
    // a copied WAV or FLAC would run on to the end of its last block, or keep the whole song's length in its header
    val codec = if (format != FMT_ORIGINAL) audioCodec(format).first
        // a set block size: after a cut the first piece of sound can be a few samples long, and the encoder would take that as its size and stop
        else if (ext == "flac") listOf("-c:a", "flac", "-frame_size", "4096")
        else if (ext == "wav" && srcCodec.startsWith("pcm_")) listOf("-c:a", srcCodec)
        else listOf("-c:a", "copy")
    val copy = codec[1] == "copy"
    // decoded sound starts a little before the cut and is trimmed to it, so the decoder has settled by then (see PREROLL)
    val pre = if (copy) 0.0 else minOf(from, PREROLL)
    val args = mutableListOf("-ss", usec(from - pre), "-t", usec(len + pre), "-i", src, "-map", "0:a:0")
    if (cover && ext in coverExts) args += listOf("-map", "0:v:0", "-c:v", "copy", "-disposition:v:0", "attached_pic")
    args += listOf("-map_metadata", "0")
    if (!copy) {
        val filters = mutableListOf<String>()
        if (pre > 0) filters += "atrim=start=${usec(pre)},asetpts=PTS-STARTPTS"
        if (fadeIn > 0) filters += "afade=t=in:st=0:d=${usec(fadeIn)}"
        if (fadeOut > 0) filters += "afade=t=out:st=${usec(len - fadeOut)}:d=${usec(fadeOut)}"
        if (filters.isNotEmpty()) args += listOf("-af", filters.joinToString(","))
    }
    args += codec
    if (ext == "mp3" && format == FMT_ORIGINAL) args += listOf("-id3v2_version", "3")
    return args + out
}
