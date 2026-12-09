package app.tadtor

import app.tadtor.audio.AudioClip
import app.tadtor.video.CLIP_VIDEO
import app.tadtor.video.Key
import app.tadtor.video.Look
import app.tadtor.video.OV_TEXT
import app.tadtor.video.Overlay
import app.tadtor.video.VClip
import app.tadtor.video.VideoDoc
import app.tadtor.video.exportVideo
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Sound and picture stay together in an export, whichever way it is made: a white flash and a beep that happen at the
 * same moment in the source come out at the same moment in the video, with the clip trimmed and a song on top.
 */
class SyncTest {
    private val dir = File(System.getenv("APPDATA"), "fixtures").apply { mkdirs() }

    private fun source(): File = runBlocking {
        ffmpegExe = assertNotNull(findFfmpeg(""), "ffmpeg must be installed for this test")
        val f = File(dir, "flash-beep.mp4")
        if (!f.exists()) assertNull(runFfmpeg(listOf(
            "-f", "lavfi", "-i", "color=c=black:s=320x180:r=30:d=8,geq=lum='if(between(T,5,5.1),255,16)':cb=128:cr=128",
            "-f", "lavfi", "-i", "aevalsrc='if(between(t,5,5.1),0.8*sin(2*PI*1000*t),0)':s=48000:d=8",
            "-c:v", "libx264", "-pix_fmt", "yuv420p", "-c:a", "aac", "-shortest", f.path,
        )))
        f
    }

    /** Seconds into [path] where its picture first turns bright and where its sound first gets loud. */
    private fun flashAndBeep(path: String): Pair<Double, Double> {
        val frames = ProcessBuilder(ffmpegExe, "-v", "error", "-i", path, "-vf", "scale=8:8,format=gray", "-f", "rawvideo", "-").start().inputStream.readBytes()
        val n = frames.size / 64
        val frame = (0 until n).first { k -> (0 until 64).map { frames[k * 64 + it].toInt() and 0xFF }.average() > 128 }
        val pcm = ProcessBuilder(ffmpegExe, "-v", "error", "-i", path, "-ac", "1", "-ar", "48000", "-f", "s16le", "-").start().inputStream.readBytes()
        val s = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        // the song underneath is a quiet hum; the beep is far louder
        var i = 0
        while (abs(s.get(i).toInt()) < 16000) i++
        return frame / 30.0 to i / 48000.0
    }

    @Test
    fun soundStaysWithPicture() = runBlocking {
        val src = source()
        val meta = Store.createProject(TYPE_VIDEO, "sync")
        val v = Store.importAsset(meta.id, src.path)
        val songFile = File(dir, "hum.m4a")
        if (!songFile.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "sine=frequency=200:d=30", "-af", "volume=0.05", songFile.path)))
        val song = Store.importAsset(meta.id, songFile.path)
        // the clip starts 2.5 s into the file, so the flash is due at 2.5 s; a song from 1 s on, cut from 4 s into itself
        val clip = VClip("c", v, "v", CLIP_VIDEO, 2.5, 8.0, 8.0, hasAudio = true)
        val base = VideoDoc(clips = listOf(clip), audio = listOf(AudioClip("a", song, "s", 4.0, 20.0, 30.0, 1.0)))
        val title = Overlay("t", "", "x", 0.0, 1.0, listOf(Key(0.0, 960f, 540f, 300f, 100f)), kind = OV_TEXT, text = TextSpec("x"))
        val ways = listOf(
            "cuts only" to base,
            "text on top" to base.copy(overlays = listOf(title)),
            "every frame drawn" to base.copy(clips = listOf(clip.copy(look = Look(brightness = .01f)))),
        )
        for ((name, doc) in ways) {
            val out = File(dir, "sync-$name.mp4")
            assertNull(exportVideo(doc, meta.id, out.path, 720, 30, emptyMap()) {}, name)
            val (flash, beep) = flashAndBeep(out.path)
            println("$name: flash at $flash s, beep at $beep s")
            assertTrue(abs(flash - 2.5) < .04 && abs(beep - 2.5) < .02, "$name: flash $flash, beep $beep")
        }
        Store.deleteProject(meta.id)
    }
}
