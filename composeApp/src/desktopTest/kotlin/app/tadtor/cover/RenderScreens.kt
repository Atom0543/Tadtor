package app.tadtor.cover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tadtor.BackBar
import app.tadtor.HomeScreen
import app.tadtor.Palette
import app.tadtor.ProjectMeta
import app.tadtor.Settings
import app.tadtor.SettingsScreen
import app.tadtor.TYPE_AUDIO
import app.tadtor.TYPE_IMAGE
import app.tadtor.TYPE_VIDEO
import app.tadtor.renderScreen
import app.tadtor.samplePicture
import kotlin.test.Test

class RenderScreens {
    @Test
    fun renderAll() {
        val now = System.currentTimeMillis()
        val projects = listOf(
            ProjectMeta("a", "ทริปเชียงใหม่ ตัดรวม", TYPE_VIDEO, now, now - 120_000),
            ProjectMeta("b", "เพลงงานแต่ง (ตัดสั้น)", TYPE_AUDIO, now, now - 7_200_000),
            ProjectMeta("c", "ปกคลิป YouTube ตอนที่ 12", TYPE_IMAGE, now, now - 90_000_000),
        )
        renderScreen("home") { HomeScreen(projects, {}, {}, {}, { _, _ -> }, {}, {}, {}) }
        renderScreen("home-empty") { HomeScreen(emptyList(), {}, {}, {}, { _, _ -> }, {}, {}, {}) }
        renderScreen("settings") { SettingsScreen(Settings(), "C:/ffmpeg/bin/ffmpeg.exe", {}, {}) }
        renderScreen("cover-empty") { CoverTool {} }
        val cover = samplePicture(600, 600)
        val songs = listOf(
            Song("1", "แผลเป็น.mp3", "mp3", "แผลเป็น", "Atom ชนกันต์", cover).apply { status = SAVED },
            Song("2", "ธรรมดาแสนพิเศษ.m4a", "m4a", "ธรรมดาแสนพิเศษ", "Whal & Dolph", null),
            Song("3", "Dust.mp3", "mp3", "Dust", "Tilly Birds", cover),
        )
        renderScreen("cover-song") {
            Column(Modifier.fillMaxSize().background(Palette.ground)) {
                BackBar("ใส่ปกเพลง", {})
                Row(Modifier.fillMaxSize()) {
                    SongList(songs, 1) {}
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                    SongEditor(songs[1], 2, 3, {}, {}, {})
                }
            }
        }
    }
}
