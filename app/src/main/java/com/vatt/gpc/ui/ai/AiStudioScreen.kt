package com.vatt.gpc.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState;import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier;import androidx.compose.ui.res.stringResource;import com.vatt.gpc.R
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vatt.gpc.ai.audio.AudioBrain
import com.vatt.gpc.ai.core.AiAvailability
import com.vatt.gpc.ai.core.AiBrain
import com.vatt.gpc.ai.core.AiExecutionMode
import com.vatt.gpc.ai.director.DirectorBrain
import com.vatt.gpc.ai.quality.QualityBrain
import com.vatt.gpc.ai.render.RenderBrain
import com.vatt.gpc.ai.script.ScriptBrain
import com.vatt.gpc.ai.subtitle.SubtitleBrain
import com.vatt.gpc.ai.template.TemplateBrain
import com.vatt.gpc.ai.vision.VisionBrain
import com.vatt.gpc.ui.theme.VattBackground
import com.vatt.gpc.ui.theme.VattCard
import com.vatt.gpc.ui.theme.VattError
import com.vatt.gpc.ui.theme.VattPrimary
import com.vatt.gpc.ui.theme.VattSecondary
import com.vatt.gpc.ui.theme.VattSuccess
import com.vatt.gpc.ui.theme.VattTextPrimary
import com.vatt.gpc.ui.theme.VattTextSecondary
import com.vatt.gpc.ui.theme.VattWarning

private data class BrainStatusItem(
    val icon: String,
    val name: String,
    val description: String,
    val brain: AiBrain<*, *>,
    val extraNote: String? = null
)

@Composable
fun AiStudioScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val brains = remember {
        listOf(
            BrainStatusItem(
                icon = "🎬",
                name = "Director",
                description = "Lập kế hoạch dựng: cắt khoảng lặng theo đoạn nói, ghép clip và remap phụ đề.",
                brain = DirectorBrain()
            ),
            BrainStatusItem(
                icon = "👁️",
                name = "Vision",
                description = "Phát hiện chuyển cảnh bằng histogram độ sáng và chọn keyframe đầu mỗi cảnh.",
                brain = VisionBrain()
            ),
            BrainStatusItem(
                icon = "🎧",
                name = "Audio",
                description = "Phân tích PCM: đo RMS/peak dBFS, tách đoạn nói và khoảng lặng, gợi ý gain.",
                brain = AudioBrain()
            ),
            BrainStatusItem(
                icon = "✍️",
                name = "Script",
                description = "Trích hook, gợi ý tiêu đề, caption, hashtag và chương từ transcript/phụ đề.",
                brain = ScriptBrain()
            ),
            BrainStatusItem(
                icon = "💬",
                name = "Subtitle",
                description = "Tối ưu phụ đề có sẵn: tách câu dài, gộp đoạn ngắn, sửa chồng lấn và mốc thời gian.",
                brain = SubtitleBrain(),
                extraNote = "Nhận diện giọng nói ASR: MODEL CHƯA CÀI — chưa tự tạo transcript từ âm thanh."
            ),
            BrainStatusItem(
                icon = "🧩",
                name = "Template",
                description = "Đề xuất mẫu talking-head/vlog/cinematic/tutorial và khung dọc/ngang/vuông theo số liệu video.",
                brain = TemplateBrain()
            ),
            BrainStatusItem(
                icon = "🎞️",
                name = "Render",
                description = "Chọn preset xuất 1080p, bitrate, frame rate và ước lượng dung lượng file.",
                brain = RenderBrain()
            ),
            BrainStatusItem(
                icon = "✅",
                name = "Quality",
                description = "Kiểm tra độ phân giải, âm thanh và phụ đề trước khi xuất/đăng.",
                brain = QualityBrain()
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VattBackground)
            .verticalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) })
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) {
            Text("← " + stringResource(R.string.common_back), color = VattSecondary)
        }
        Text(
            text = stringResource(R.string.home_ai_studio),
            color = VattTextPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Hybrid Online + Offline",
            color = VattPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Offline rule-based đang chạy ngay trên máy. " +
                "AI online: MODEL CHƯA CÀI — chưa kết nối nhà cung cấp online, " +
                "chưa gửi dữ liệu ra ngoài.",
            color = VattTextSecondary,
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(4.dp))

        brains.forEach { item ->
            BrainStatusCard(item)
        }
    }
}

@Composable
private fun BrainStatusCard(item: BrainStatusItem) {
    val availability = remember(item.brain) { item.brain.availability() }
    val (statusLabel, statusColor, statusDetail) = statusPresentation(availability)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = VattCard)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(item.icon, fontSize = 28.sp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        color = VattTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = statusLabel,
                        color = statusColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.description,
                color = VattTextSecondary,
                fontSize = 14.sp
            )
            if (statusDetail.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = statusDetail,
                    color = VattTextSecondary,
                    fontSize = 12.sp
                )
            }
            if (item.extraNote != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.extraNote,
                    color = VattWarning,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun statusPresentation(availability: AiAvailability): Triple<String, Color, String> =
    when (availability) {
        is AiAvailability.Available -> {
            val label = when (availability.mode) {
                AiExecutionMode.RULE_BASED -> "● RULE-BASED ĐANG CHẠY"
                AiExecutionMode.OFFLINE -> "● OFFLINE ĐANG CHẠY"
                AiExecutionMode.ONLINE -> "● ONLINE ĐANG CHẠY"
            }
            val version = availability.modelVersion?.let { " · v$it" } ?: ""
            Triple(label, VattSuccess, "${availability.provider}$version")
        }
        is AiAvailability.Unavailable ->
            Triple("○ CHƯA KHẢ DỤNG", VattError, availability.reason)
        AiAvailability.NeedsConsent ->
            Triple("○ CẦN ĐỒNG Ý ONLINE", VattWarning, "Cần người dùng đồng ý trước khi gửi dữ liệu online.")
        AiAvailability.NeedsModelDownload ->
            Triple("○ MODEL CHƯA CÀI", VattWarning, "Cần tải model trước khi dùng.")
        AiAvailability.NeedsNetwork ->
            Triple("○ CẦN KẾT NỐI MẠNG", VattWarning, "Tính năng này cần mạng.")
        is AiAvailability.InsufficientResources ->
            Triple("○ THIẾU TÀI NGUYÊN", VattError, availability.reason)
    }
