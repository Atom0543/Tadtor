package app.tadtor.video

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.tadtor.ChoiceRow
import app.tadtor.Gap
import app.tadtor.NumberField
import app.tadtor.OverlayArt
import app.tadtor.Palette
import app.tadtor.PanelDivider
import app.tadtor.PanelSection
import app.tadtor.Settings
import app.tadtor.ToolButton
import app.tadtor.fmtTime
import app.tadtor.tr
import kotlinx.coroutines.launch

/**
 * One subtitle line and the look shared by all of them. [onPreview]/[onChange] get the whole project;
 * [onGo] jumps to another subtitle; [onSrt] saves them as an .srt file; [onAuto] opens automatic subtitles.
 */
@Composable
fun SubPanel(
    sub: Sub,
    doc: VideoDoc,
    art: OverlayArt,
    onPreview: (VideoDoc) -> Unit,
    onChange: (VideoDoc) -> Unit,
    onAddFont: ((String) -> Unit) -> Unit,
    onGo: (Sub) -> Unit,
    onSrt: () -> Unit,
    onAuto: () -> Unit,
    onDelete: () -> Unit,
) {
    val sorted = doc.subs.sortedBy { it.at }
    val i = sorted.indexOfFirst { it.id == sub.id }
    fun with(s: Sub) = doc.copy(subs = doc.subs.map { if (it.id == sub.id) s else it })
    // the text box edits this line; font, size and colours apply to every line
    fun styled(s: app.tadtor.TextSpec) = doc.copy(subStyle = s.copy(text = ""), subs = doc.subs.map { if (it.id == sub.id) it.copy(text = s.text) else it })
    Title(tr("ซับไตเติล", "Subtitle"), tr("บรรทัด ${i + 1} จาก ${sorted.size}", "Line ${i + 1} of ${sorted.size}"))
    Row(Modifier.padding(horizontal = 12.dp)) {
        ToolButton(Icons.Outlined.ChevronLeft, tr("บรรทัดก่อนหน้า", "Previous line"), { sorted.getOrNull(i - 1)?.let(onGo) }, enabled = i > 0)
        ToolButton(Icons.Outlined.ChevronRight, tr("บรรทัดถัดไป", "Next line"), { sorted.getOrNull(i + 1)?.let(onGo) }, enabled = i < sorted.size - 1)
    }
    PanelSection(tr("ช่วงเวลา", "Timing")) {
        Row {
            NumberField(tr("เริ่ม", "Start"), sub.at.toFloat(), { v -> onPreview(with(sub.copy(at = v.toDouble()))) }, { v -> onChange(with(sub.copy(at = v.toDouble()))) }, Modifier.weight(1f), suffix = "s", step = .05f, min = 0f, decimals = 2)
            Gap(8)
            NumberField(tr("นาน", "Dur"), sub.length.toFloat(), { v -> onPreview(with(sub.copy(length = v.toDouble()))) }, { v -> onChange(with(sub.copy(length = v.toDouble()))) }, Modifier.weight(1f), suffix = "s", step = .05f, min = .1f, decimals = 2)
        }
    }
    TextSection(doc.subStyle.copy(text = sub.text), art, { s -> onPreview(styled(s)) }, { s -> onChange(styled(s)) }, { onAddFont { name -> onChange(doc.copy(subStyle = doc.subStyle.copy(font = name))) } })
    PanelSection(tr("ตำแหน่ง (ทุกบรรทัด)", "Position (all lines)")) {
        NumberField(
            tr("จากบน", "From top"), doc.subY * 100f, { v -> onPreview(doc.copy(subY = v / 100f)) }, { v -> onChange(doc.copy(subY = v / 100f)) },
            Modifier.fillMaxWidth(), suffix = "%", step = 1f, min = 5f, max = 95f,
        )
        Text(tr("ฟอนต์ ขนาด สี และตำแหน่ง ใช้กับซับทุกบรรทัด", "Font, size, colours and position apply to every line."), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint, modifier = Modifier.padding(top = 6.dp))
    }
    PanelDivider()
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onSrt, modifier = Modifier.fillMaxWidth()) { Text(tr("บันทึกเป็นไฟล์ .srt", "Save as .srt file")) }
        OutlinedButton(onClick = onAuto, modifier = Modifier.fillMaxWidth()) { Text(tr("ถอดเสียงใหม่อัตโนมัติ", "Transcribe again")) }
        Row {
            TextButton(onClick = onDelete) { Text(tr("ลบบรรทัดนี้", "Delete line"), color = Palette.danger) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { onChange(doc.copy(subs = emptyList())) }) { Text(tr("ลบซับทั้งหมด", "Delete all"), color = Palette.danger) }
        }
    }
}

/** What an automatic-subtitle run is doing: [stage] while busy (empty when idle), [error] when the last one failed. */
class SubJob {
    var stage by mutableStateOf("")
    var error by mutableStateOf("")
    var job: kotlinx.coroutines.Job? = null
    val busy get() = stage.isNotEmpty()
}

/** [SubJob.stage] in words. */
@Composable
fun stageText(stage: String): String =
    if (stage == "mix") tr("กำลังเตรียมเสียง…", "Preparing the sound…")
    else if (stage.startsWith("listen")) tr("กำลังฟังและถอดเสียง", "Listening") + stage.removePrefix("listen") + "…"
    else if (stage.startsWith("upload")) tr("กำลังส่งเสียงไปถอด", "Sending to transcribe") + stage.removePrefix("upload") + "…"
    else if (stage == "cues") tr("กำลังแบ่งบรรทัด…", "Making lines…")
    else stage

/**
 * Settings and start of automatic subtitles: how to listen (this computer or OpenAI), which model, which language.
 * [onSettings] keeps the choices; [onStart] runs it with them; [hasSubs] warns that the current subtitles get replaced.
 */
@Composable
fun AutoSubDialog(settings: Settings, job: SubJob, hasSubs: Boolean, onSettings: (Settings) -> Unit, onStart: (Settings) -> Unit, onClose: () -> Unit) {
    var s by remember { mutableStateOf(settings) }
    var download by remember { mutableStateOf(-1f) }
    var downloadFailed by remember { mutableStateOf(false) }
    var ready by remember(s.sttModel, download) { mutableStateOf(sttModelReady(s.sttModel)) }
    val scope = rememberCoroutineScope()
    fun set(n: Settings) { s = n; onSettings(n) }
    Dialog(onDismissRequest = { if (!job.busy && download < 0) onClose() }) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.raised).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(tr("ซับไตเติลอัตโนมัติ", "Automatic subtitles"), style = MaterialTheme.typography.titleLarge)
            Text(tr("ถอดเสียงพูดในวิดีโอเป็นข้อความ แล้ววางเป็นซับตามเวลาให้ แก้คำผิดได้ทีหลังที่แถวซับ", "Turns the speech into text and places it as timed subtitles. Fix any words afterwards on the subtitle row."), style = MaterialTheme.typography.bodyMedium, color = Palette.textDim)
            ChoiceRow(tr("ถอดเสียงด้วย", "Listen with"), listOf(tr("เครื่องนี้ (ฟรี)", "This computer (free)"), tr("OpenAI (ต้องมีคีย์)", "OpenAI (needs a key)")), s.sttEngine) { set(s.copy(sttEngine = it)) }
            if (s.sttEngine == STT_LOCAL) {
                ChoiceRow(tr("โมเดล", "Model"), listOf(tr("แม่นยำ · ${STT_MODELS[0].mb} MB", "Accurate · ${STT_MODELS[0].mb} MB"), tr("เล็ก เร็ว · ${STT_MODELS[1].mb} MB", "Small, quick · ${STT_MODELS[1].mb} MB")), s.sttModel) { set(s.copy(sttModel = it)) }
                if (download >= 0) {
                    Text(tr("กำลังดาวน์โหลดโมเดล ${(download * 100).toInt()}%", "Downloading the model ${(download * 100).toInt()}%"), style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
                    LinearProgressIndicator(progress = { download }, modifier = Modifier.fillMaxWidth(), color = Palette.accent, trackColor = Palette.line)
                } else if (!ready) {
                    Text(
                        tr("ต้องดาวน์โหลดโมเดลครั้งแรกครั้งเดียว (${STT_MODELS[s.sttModel].mb} MB จาก huggingface.co) หลังจากนั้นถอดเสียงได้โดยไม่ต้องใช้เน็ต", "The model is downloaded once (${STT_MODELS[s.sttModel].mb} MB from huggingface.co); after that it works offline."),
                        style = MaterialTheme.typography.bodySmall, color = Palette.textDim,
                    )
                    if (downloadFailed) Text(tr("ดาวน์โหลดไม่สำเร็จ ลองใหม่อีกครั้ง", "Download failed, try again"), style = MaterialTheme.typography.bodySmall, color = Palette.danger)
                    OutlinedButton(onClick = {
                        downloadFailed = false
                        download = 0f
                        scope.launch {
                            val ok = downloadSttModel(s.sttModel) { download = it }
                            downloadFailed = !ok
                            download = -1f
                            ready = sttModelReady(s.sttModel)
                        }
                    }) { Text(tr("ดาวน์โหลดโมเดล", "Download the model")) }
                } else {
                    Text(tr("โมเดลพร้อมใช้", "Model ready"), style = MaterialTheme.typography.bodySmall, color = Palette.accent)
                }
            } else {
                var key by remember { mutableStateOf(s.openAiKey) }
                OutlinedTextField(
                    key, { key = it; set(s.copy(openAiKey = it.trim())) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("OpenAI API key") }, visualTransformation = PasswordVisualTransformation(),
                )
                Text(
                    tr("เสียงจะถูกส่งไปถอดที่ OpenAI (whisper-1) คิดเงินตามนาทีจากบัญชีของคุณ คีย์เก็บไว้ในเครื่องนี้เท่านั้น", "The sound is sent to OpenAI (whisper-1) and billed per minute to your account. The key stays on this computer."),
                    style = MaterialTheme.typography.bodySmall, color = Palette.textDim,
                )
            }
            val langs = listOf("th", "en", "auto")
            ChoiceRow(tr("ภาษาที่พูด", "Spoken language"), listOf(tr("ไทย", "Thai"), tr("อังกฤษ", "English"), tr("ให้เดาเอง", "Detect")), langs.indexOf(s.sttLang).coerceAtLeast(0)) { set(s.copy(sttLang = langs[it])) }
            if (hasSubs) Text(tr("ซับเดิมจะถูกแทนที่ (กดย้อนกลับได้)", "The current subtitles get replaced (undo brings them back)."), style = MaterialTheme.typography.bodySmall, color = Palette.textFaint)
            if (job.busy) {
                Text(stageText(job.stage), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Palette.accent, trackColor = Palette.line)
            }
            if (job.error.isNotEmpty()) Text(job.error.take(400), style = MaterialTheme.typography.bodySmall, color = Palette.danger)
            Spacer(Modifier.height(2.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (job.busy) TextButton(onClick = { job.job?.cancel() }) { Text(tr("หยุด", "Stop")) }
                else TextButton(onClick = onClose) { Text(tr("ปิด", "Close")) }
                Gap(8)
                val can = !job.busy && download < 0 && (if (s.sttEngine == STT_LOCAL) ready else s.openAiKey.isNotBlank())
                Button(onClick = { onStart(s) }, enabled = can) { Text(tr("เริ่มถอดเสียง", "Start")) }
            }
        }
    }
}
