package app.tadtor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Job

/** An export in progress: [progress] is -1 before it starts, then 0..1. */
class ExportJob {
    var progress by mutableStateOf(-1f)
    var error by mutableStateOf("")
    var done by mutableStateOf("")
    var job: Job? = null
}

/** Pick one of a few [options]. */
@Composable
fun ChoiceRow(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column {
        if (label.isNotEmpty()) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = Palette.textDim)
            Spacer(Modifier.height(6.dp))
        }
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEachIndexed { i, o ->
                val on = i == selected
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) Palette.accent.copy(alpha = .14f) else Palette.raised)
                        .border(1.dp, if (on) Palette.accent else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable { onSelect(i) }.padding(horizontal = 12.dp, vertical = 7.dp),
                ) { Text(o, style = MaterialTheme.typography.labelLarge, color = if (on) Palette.accent else Palette.text) }
            }
        }
    }
}

/** Export settings, then a progress bar, then where the file went. */
@Composable
fun ExportDialog(title: String, job: ExportJob, onStart: () -> Unit, onClose: () -> Unit, options: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = { if (job.progress < 0f) onClose() }) {
        Column(Modifier.width(460.dp).clip(RoundedCornerShape(14.dp)).background(Palette.raised).padding(24.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(18.dp))
            if (job.done.isNotEmpty()) {
                Text(tr("บันทึกไฟล์แล้ว", "Saved"), style = MaterialTheme.typography.titleSmall, color = Palette.accent)
                Text(job.done, style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Button(onClick = onClose) { Text(tr("ปิด", "Close")) } }
            } else if (job.progress >= 0f) {
                Text(tr("กำลังส่งออก… ${(job.progress * 100).toInt()}%", "Exporting… ${(job.progress * 100).toInt()}%"), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth(), color = Palette.accent, trackColor = Palette.line)
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { job.job?.cancel() }) { Text(tr("หยุด", "Stop")) }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { options() }
                if (job.error.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(job.error, style = MaterialTheme.typography.bodySmall, color = Palette.danger, maxLines = 6)
                }
                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onClose) { Text(tr("ยกเลิก", "Cancel")) }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = onStart) { Text(tr("เลือกที่บันทึกและส่งออก", "Choose where and export")) }
                }
            }
        }
    }
}

/** Shown instead of an audio/video editor when ffmpeg cannot be found. */
@Composable
fun FfmpegMissing(onSettings: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.width(520.dp)) {
            if (ON_ANDROID) {
                Text(tr("ยังตัดต่อวิดีโอและเสียงบน Android ไม่ได้", "Video and sound editing is not on Android yet"), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                Text(tr("รุ่นนี้แต่งรูปได้ ส่วนวิดีโอกับเสียงจะมาในรุ่นถัดไป", "This version edits pictures; video and sound come in the next one."), style = MaterialTheme.typography.bodyMedium, color = Palette.textDim)
                return@Column
            }
            Text(tr("ต้องมี FFmpeg ก่อน", "FFmpeg is needed"), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(10.dp))
            Text(
                tr(
                    "Tadtor ใช้ FFmpeg ตัด ต่อ และส่งออกเสียงกับวิดีโอ ติดตั้งได้ด้วยคำสั่ง winget install Gyan.FFmpeg แล้วเปิดแอปใหม่ หรือระบุที่อยู่ไฟล์ ffmpeg.exe ในหน้าตั้งค่า",
                    "Tadtor uses FFmpeg to cut, join and export sound and video. Install it with \"winget install Gyan.FFmpeg\" and reopen the app, or point Settings at your ffmpeg.exe.",
                ),
                style = MaterialTheme.typography.bodyMedium, color = Palette.textDim,
            )
            Spacer(Modifier.height(18.dp))
            Button(onClick = onSettings) { Text(tr("ไปที่ตั้งค่า", "Open Settings")) }
        }
    }
}

/** A blocking task with a message and a bar; [progress] below 0 shows a moving bar. */
@Composable
fun BusyDialog(text: String, progress: Float, onCancel: () -> Unit) {
    Dialog(onDismissRequest = {}) {
        Column(Modifier.width(420.dp).clip(RoundedCornerShape(14.dp)).background(Palette.raised).padding(24.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            if (progress < 0f) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Palette.accent, trackColor = Palette.line)
            else LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Palette.accent, trackColor = Palette.line)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = onCancel) { Text(tr("ยกเลิก", "Cancel")) } }
        }
    }
}
