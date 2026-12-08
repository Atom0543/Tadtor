package app.tadtor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tadtor.video.CLIP_VIDEO
import app.tadtor.video.ClipPanel
import app.tadtor.video.FontPicker
import app.tadtor.video.SpeedPt
import app.tadtor.video.VClip
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** The font picker and the speed curve, drawn for a look. */
class RenderPickers {
    @Test
    fun pickers() = runBlocking {
        Fonts.install()
        renderScreen("font-picker") { FontPicker("Kanit", OverlayArt(), {}, {}, {}) }
        val clip = VClip("c", "x.mp4", "คลิปเร่ง", CLIP_VIDEO, 0.0, 8.0, 10.0, hasAudio = true, curve = listOf(SpeedPt(0f, 1f), SpeedPt(.4f, .5f), SpeedPt(.75f, 4f), SpeedPt(1f, 1f)))
        renderScreen("speed-curve") { Column(Modifier.width(300.dp).fillMaxHeight().background(Palette.panel)) { ClipPanel(clip, null, 0.0, 0.0, 1920, 1080, {}, {}, {}, {}) } }
    }
}
