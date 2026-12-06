package app.tadtor.video

import app.tadtor.Fonts
import app.tadtor.appDataDir
import app.tadtor.audio.newId
import app.tadtor.downloadFile
import app.tadtor.mixArgs
import app.tadtor.postTranscription
import app.tadtor.readTextOrNull
import app.tadtor.runFfmpeg
import app.tadtor.textLines
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** Turns speech into text on this computer, with ffmpeg's whisper filter and a downloaded model. */
const val STT_LOCAL = 0
/** Turns speech into text with OpenAI's whisper-1 (needs an API key; the sound is sent over the internet). */
const val STT_CLOUD = 1

/** A stretch of speech found by transcription: timeline seconds [start]..[end]. */
data class Speech(val start: Double, val end: Double, val text: String)

/** A whisper model the app can download: file [file] from the whisper.cpp model page, about [mb] MB. */
data class SttModel(val file: String, val mb: Int)

/** Accurate (default) and small/quick. Both understand Thai. */
val STT_MODELS = listOf(SttModel("ggml-large-v3-turbo-q5_0.bin", 574), SttModel("ggml-base.bin", 142))

/** Where models and the working files of a transcription live. */
fun sttDir() = Path(appDataDir(), "whisper")

fun sttModelPath(model: Int) = Path(sttDir(), STT_MODELS[model.coerceIn(0, STT_MODELS.size - 1)].file)

fun sttModelReady(model: Int) = SystemFileSystem.exists(sttModelPath(model))

/** Downloads model [model] into [sttDir]; [onProgress] gets 0..1. True once it is there. */
suspend fun downloadSttModel(model: Int, onProgress: (Float) -> Unit): Boolean {
    val m = STT_MODELS[model.coerceIn(0, STT_MODELS.size - 1)]
    SystemFileSystem.createDirectories(sttDir())
    return downloadFile("https://huggingface.co/ggerganov/whisper.cpp/resolve/main/${m.file}", sttModelPath(model).toString(), onProgress)
}

/** Lines of whisper's json output ({"start": ms, "end": ms, "text": ...} each). */
fun parseWhisperJson(text: String): List<Speech> = text.lines().mapNotNull { l ->
    val o = runCatching { Json.parseToJsonElement(l.trim()).jsonObject }.getOrNull() ?: return@mapNotNull null
    val s = o["start"]?.jsonPrimitive?.double ?: return@mapNotNull null
    val e = o["end"]?.jsonPrimitive?.double ?: return@mapNotNull null
    Speech(s / 1000, e / 1000, o["text"]?.jsonPrimitive?.content?.trim().orEmpty())
}.filter { it.text.isNotEmpty() }

/** OpenAI's verbose_json answer: its segments, moved [offset] seconds along. */
fun parseOpenAiSegments(text: String, offset: Double): List<Speech> {
    val root = runCatching { Json.parseToJsonElement(text) as JsonObject }.getOrNull() ?: return emptyList()
    return root["segments"]?.jsonArray?.mapNotNull { e ->
        val o = e.jsonObject
        Speech(
            offset + (o["start"]?.jsonPrimitive?.double ?: return@mapNotNull null),
            offset + (o["end"]?.jsonPrimitive?.double ?: return@mapNotNull null),
            o["text"]?.jsonPrimitive?.content?.trim().orEmpty(),
        )
    }?.filter { it.text.isNotEmpty() } ?: emptyList()
}

/**
 * Speech into subtitles that fit the frame: each stretch is broken into lines the way the screen will wrap them
 * (between words, Thai too), two lines per subtitle, its time shared out by length, none longer than 6 s.
 */
fun VideoDoc.cuesFrom(speech: List<Speech>): List<Sub> {
    val (cw, _) = canvas
    val f = Fonts.find(subStyle.font)
    val out = mutableListOf<Sub>()
    for (sp in speech) {
        val lines = textLines(subStyle.copy(text = sp.text), f?.regular, f?.bold, cw * .86f).ifEmpty { listOf(sp.text) }
        val chunks = lines.chunked(2).map { it.joinToString("\n") }
        val total = chunks.sumOf { it.length }.coerceAtLeast(1)
        val span = max(.2, sp.end - sp.start)
        var t = sp.start
        for (c in chunks) {
            val len = span * c.length / total
            out += Sub(newId(), t, min(len, 6.0), c)
            t += len
        }
    }
    return out
}

/** Seconds as SRT wants them: 00:01:02,345. */
fun srtTime(s: Double): String {
    val ms = (max(0.0, s) * 1000).roundToLong()
    fun two(n: Long) = n.toString().padStart(2, '0')
    return "${two(ms / 3_600_000)}:${two(ms / 60_000 % 60)}:${two(ms / 1000 % 60)},${(ms % 1000).toString().padStart(3, '0')}"
}

/** The subtitles as an .srt file. */
fun List<Sub>.toSrt(): String = sortedBy { it.at }.mapIndexed { i, s -> "${i + 1}\n${srtTime(s.at)} --> ${srtTime(s.end)}\n${s.text}\n" }.joinToString("\n")

/**
 * Transcribes the sound of [doc] (the timeline's mix, so times line up) with [engine] in [language] ("th", "en" or "auto").
 * [onStage] reports what is happening. Returns the speech, or an error message.
 */
suspend fun transcribe(
    doc: VideoDoc, projectId: String, engine: Int, language: String, model: Int, apiKey: String, onStage: (String) -> Unit,
): Pair<List<Speech>, String?> {
    val dir = sttDir()
    SystemFileSystem.createDirectories(dir)
    val end = doc.length
    if (end <= 0) return emptyList<Speech>() to "no sound"
    val inputs = mutableListOf<String>()
    val parts = doc.mixParts(projectId, inputs)
    if (parts.isEmpty()) return emptyList<Speech>() to "no sound"
    onStage("mix")
    if (engine == STT_CLOUD) {
        if (apiKey.isBlank()) return emptyList<Speech>() to "no API key"
        // 10-minute pieces of small mono mp3 stay far under the 25 MB upload limit
        val piece = 600.0
        val out = mutableListOf<Speech>()
        var from = 0.0
        var n = 0
        while (from < end) {
            val to = min(end, from + piece)
            val file = Path(dir, "piece$n.mp3").toString()
            runFfmpeg(mixArgs(inputs, parts, from, to) + listOf("-ac", "1", "-ar", "16000", "-b:a", "48k", file))?.let { return out to it }
            onStage("upload ${n + 1}/${((end - 0.001) / piece).toInt() + 1}")
            val (body, err) = postTranscription(file, language, apiKey)
            runCatching { SystemFileSystem.delete(Path(file), mustExist = false) }
            if (err != null || body == null) return out to (err ?: "no answer")
            out += parseOpenAiSegments(body, from)
            from = to
            n++
        }
        return out to null
    }
    if (!sttModelReady(model)) return emptyList<Speech>() to "model missing"
    val wav = Path(dir, "mix.wav")
    runFfmpeg(mixArgs(inputs, parts, 0.0, end) + listOf("-ac", "1", "-ar", "16000", wav.toString()))?.let { return emptyList<Speech>() to it }
    val result = Path(dir, "speech.json")
    runCatching { SystemFileSystem.delete(result, mustExist = false) }
    onStage("listen")
    // run inside the model folder with bare names: a Windows path's ":" would end the filter option
    val err = runFfmpeg(
        listOf("-i", "mix.wav", "-af", "silencedetect=noise=-35dB:d=0.3,ametadata=mode=print:file=silence.txt,whisper=model=${sttModelPath(model).name}:language=$language:queue=20:destination=speech.json:format=json", "-f", "null", "-"),
        dir = dir.toString(),
    ) { t -> onStage("listen ${(t / end * 100).toInt().coerceIn(0, 99)}%") }
    runCatching { SystemFileSystem.delete(wav, mustExist = false) }
    if (err != null) return emptyList<Speech>() to err
    val text = readTextOrNull(result) ?: return emptyList<Speech>() to "no result"
    // whisper counts quiet stretches into its lines; pull each line in to where the talking is
    val quiet = parseSilence(readTextOrNull(Path(dir, "silence.txt")).orEmpty(), end)
    return parseWhisperJson(text).map { it.trimmedTo(quiet) } to null
}

/** Quiet stretches (start, end) from ffmpeg's silencedetect lines; one still open at the end runs to [end]. */
fun parseSilence(text: String, end: Double): List<Pair<Double, Double>> {
    val out = mutableListOf<Pair<Double, Double>>()
    var from = -1.0
    for (l in text.lines()) {
        if (l.startsWith("lavfi.silence_start=")) from = l.substringAfter('=').toDoubleOrNull() ?: -1.0
        else if (l.startsWith("lavfi.silence_end=") && from >= 0) { out += from to (l.substringAfter('=').toDoubleOrNull() ?: from); from = -1.0 }
    }
    if (from >= 0) out += from to end
    return out
}

/** This line with a start or end that falls in a quiet stretch moved to that stretch's edge (kept as is if too little would be left). */
fun Speech.trimmedTo(quiet: List<Pair<Double, Double>>): Speech {
    val s = quiet.firstOrNull { start >= it.first && start < it.second }?.second ?: start
    val e = quiet.firstOrNull { end > it.first && end <= it.second }?.first ?: end
    return if (e - s >= .3) copy(start = s, end = e) else this
}
