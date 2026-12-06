package app.tadtor

import androidx.compose.ui.graphics.toAwtImage
import app.tadtor.audio.AudioClip
import app.tadtor.video.STT_LOCAL
import app.tadtor.video.STT_MODELS
import app.tadtor.video.Speech
import app.tadtor.video.Sub
import app.tadtor.video.VIDEO_DOC
import app.tadtor.video.VideoDoc
import app.tadtor.video.cuesFrom
import app.tadtor.video.parseWhisperJson
import app.tadtor.video.renderStill
import app.tadtor.video.sttDir
import app.tadtor.video.toSrt
import app.tadtor.video.transcribe
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SubtitleTest {
    private val thai = "วันนี้พวกเราจะพาทุกคนไปเที่ยวทะเลที่สวยที่สุดในประเทศไทย อากาศดีมากและน้ำทะเลใสจนเห็นปลาว่ายอยู่ข้างล่าง"

    @Test
    fun thaiLinesBreakBetweenWords() = runBlocking {
        Fonts.install()
        val f = Fonts.find("Anuphan")
        val lines = textLines(TextSpec(thai, "Anuphan", 64f, bold = true), f?.regular, f?.bold, 900f)
        assertTrue(lines.size >= 2, lines.toString())
        // nothing lost or doubled, and no line starts with a mark that belongs to the letter before it
        assertEquals(thai.replace(" ", ""), lines.joinToString("").replace(" ", ""))
        for (l in lines) assertTrue(l.first() !in "ะาำิีึืุูั่้๊๋็์ๆ", "split inside a word: $lines")
        // the same text breaks the same way into subtitles of at most two lines
        val cues = VideoDoc().cuesFrom(listOf(Speech(1.0, 9.0, thai + " " + thai)))
        assertTrue(cues.size >= 2 && cues.all { it.text.count { c -> c == '\n' } <= 1 }, cues.toString())
        assertEquals(1.0, cues.first().at, 1e-6)
        assertTrue(cues.last().end <= 9.0 + 1e-6)
    }

    @Test
    fun srtAndWhisperOutput() {
        val srt = listOf(Sub("b", 62.345, 1.5, "สอง"), Sub("a", 0.0, 1.0, "หนึ่ง\nบรรทัด")).toSrt()
        assertEquals("1\n00:00:00,000 --> 00:00:01,000\nหนึ่ง\nบรรทัด\n\n2\n00:01:02,345 --> 00:01:03,845\nสอง\n", srt)
        val sp = parseWhisperJson("{\"start\":0,\"end\":6640,\"text\":\" Hello there.\",\"language\":\"en\"}\n{\"start\":7600,\"end\":8800,\"text\":\"Bye\"}\n")
        assertEquals(listOf(Speech(0.0, 6.64, "Hello there."), Speech(7.6, 8.8, "Bye")), sp)
    }

    /** Real listening with the small model, if it was downloaded into build/whisper (skipped otherwise). */
    @Test
    fun transcribesAndDraws() = runBlocking {
        Fonts.install()
        val model = File("build/whisper/ggml-base.bin")
        val speech = File("build/whisper/speech-en.wav")
        if (!model.exists() || !speech.exists()) return@runBlocking
        ffmpegExe = assertNotNull(findFfmpeg(""))
        File(sttDir().toString()).mkdirs()
        model.copyTo(File(sttDir().toString(), STT_MODELS[1].file), overwrite = true)
        val meta = Store.createProject(TYPE_VIDEO, "ซับ")
        val a = Store.importAsset(meta.id, speech.path)
        val doc = VideoDoc(audio = listOf(AudioClip("a", a, "speech", 0.0, 9.8, 9.8, 1.0)))
        val (found, err) = transcribe(doc, meta.id, STT_LOCAL, "en", 1, "") {}
        assertNull(err)
        assertTrue(found.joinToString(" ") { it.text }.contains("beach", ignoreCase = true), found.toString())
        // times follow the timeline: the sound starts 1 s in
        assertTrue(found.first().start >= .9, found.toString())
        val withSubs = doc.copy(subs = doc.cuesFrom(found))
        Store.writeProjectFile(meta, VIDEO_DOC, json.encodeToString(VideoDoc.serializer(), withSubs))
        val frame = renderStill(withSubs, meta.id, withSubs.subs.first().at + .2, 720, emptyMap())
        ImageIO.write(frame.toAwtImage(), "png", File("build/screens/subtitle-frame.png").apply { parentFile.mkdirs() })
        // white subtitle letters land in the lower part of an otherwise black frame
        val img = frame.toAwtImage()
        var bright = 0
        for (y in (img.height * .75).toInt() until img.height) for (x in 0 until img.width step 2) if (img.getRGB(x, y) and 0xFF > 200) bright++
        assertTrue(bright > 50, "no subtitle drawn")
        Store.deleteProject(meta.id)
    }
}
