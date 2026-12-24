package com.vatt.gpc.ui.template

import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember;import androidx.compose.runtime.saveable.rememberSaveable; import androidx.compose.runtime.rememberCoroutineScope; import kotlinx.coroutines.Dispatchers; import kotlinx.coroutines.launch; import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext;import androidx.compose.ui.res.stringResource;import com.vatt.gpc.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vatt.gpc.ai.core.AiResult;import com.vatt.gpc.model.AppliedTemplate
import com.vatt.gpc.ai.template.TemplateBrain
import com.vatt.gpc.ai.template.TemplateRecommendationReport
import com.vatt.gpc.ai.template.TemplateRecommendationRequest
import com.vatt.gpc.ui.theme.VattBackground
import com.vatt.gpc.ui.theme.VattCard
import com.vatt.gpc.ui.theme.VattError
import com.vatt.gpc.ui.theme.VattPrimary
import com.vatt.gpc.ui.theme.VattSecondary
import com.vatt.gpc.ui.theme.VattSuccess
import com.vatt.gpc.ui.theme.VattTextPrimary
import com.vatt.gpc.ui.theme.VattTextSecondary
import com.vatt.gpc.ui.theme.VattWarning

@Composable
fun TemplateStudioScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier, onApplyTemplate: (AppliedTemplate) -> Unit = {}
) {
    val context = LocalContext.current
    val templateBrain = remember { TemplateBrain() }; val scope = rememberCoroutineScope(); var isAnalyzing by remember { mutableStateOf(false) }
    var selectedVideo by rememberSaveable { mutableStateOf<Uri?>(null) }
    var videoWidth by rememberSaveable { mutableIntStateOf(0) }
    var videoHeight by rememberSaveable { mutableIntStateOf(0) }
    var durationMs by rememberSaveable { mutableLongStateOf(0L) }
    var speechRatio by rememberSaveable { mutableFloatStateOf(0.5f) }
    var sceneCountText by rememberSaveable { mutableStateOf("1") }
    var hasSubtitles by rememberSaveable { mutableStateOf(false) }
    var report by remember { mutableStateOf<TemplateRecommendationReport?>(null) }
    val initialStatus = stringResource(R.string.template_status_initial); val analysisComplete = stringResource(R.string.template_analysis_complete); val noWarnings = stringResource(R.string.template_no_warnings); var status by rememberSaveable { mutableStateOf(initialStatus) }
    var error by rememberSaveable { mutableStateOf("") }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
        }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val rotated = rotation == 90 || rotation == 270
            selectedVideo = uri
            videoWidth = if (rotated) height else width
            videoHeight = if (rotated) width else height
            durationMs = duration
            report = null
            error = ""
            status = if (videoWidth > 0 && videoHeight > 0 && durationMs > 0L) {
                context.getString(R.string.template_metadata_read_success, videoWidth, videoHeight, durationMs / 1000)
            } else {
                context.getString(R.string.template_metadata_incomplete)
            }
        } catch (exception: Exception) {
            error = context.getString(R.string.template_metadata_read_error, exception.message ?: exception.javaClass.simpleName)
        } finally {
            retriever.release()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VattBackground)
            .verticalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) })
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.template_apply_to_auto_edit)); AppliedTemplate.PRESETS.forEach { preset -> Button(onClick = { onApplyTemplate(preset.sanitized()) }) { Text(stringResource(R.string.template_use_preset, preset.name)) } }; TextButton(onClick = onBack) {
            Text("← " + stringResource(R.string.common_back), color = VattSecondary)
        }
        Text(
            text = stringResource(R.string.template_title),
            color = VattTextPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.template_description),
            color = VattTextSecondary,
            fontSize = 14.sp
        )

        Button(
            onClick = { videoPicker.launch(arrayOf("video/*")) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (selectedVideo == null) stringResource(R.string.template_choose_video) else stringResource(R.string.template_choose_other))
        }
        Text(status, color = VattTextSecondary, fontSize = 14.sp)
        if (selectedVideo != null && videoWidth > 0) {
            Text(
                text = stringResource(R.string.template_video_info, videoWidth, videoHeight, durationMs / 1000),
                color = VattTextPrimary,
                fontSize = 14.sp
            )
        }

        Text(
            text = stringResource(R.string.template_speech_ratio) + ": ${(speechRatio.coerceIn(0f, 1f) * 100).toInt()}%",
            color = VattTextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Slider(
            value = speechRatio,
            onValueChange = { speechRatio = it },
            valueRange = 0f..1f,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = sceneCountText,
            onValueChange = { sceneCountText = it.filter { char -> char.isDigit() } },
            label = { Text(stringResource(R.string.template_scene_count)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = hasSubtitles,
                onCheckedChange = { hasSubtitles = it }
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.template_has_subtitles), color = VattTextPrimary, fontSize = 15.sp)
        }

        Button(
            onClick = {
                if (isAnalyzing) return@Button; val sceneCount = sceneCountText.toIntOrNull()
                when {
                    selectedVideo == null || videoWidth <= 0 || videoHeight <= 0 || durationMs <= 0L -> {
                        error = context.getString(R.string.template_metadata_select_video)
                        report = null
                    }
                    sceneCount == null -> {
                        error = context.getString(R.string.template_metadata_scene_count_invalid)
                        report = null
                    }
                    else -> {
                        error = ""
                        isAnalyzing = true; scope.launch { val result = withContext(Dispatchers.Default) { templateBrain.execute(
                            TemplateRecommendationRequest(
                                videoWidth = videoWidth,
                                videoHeight = videoHeight,
                                durationMs = durationMs,
                                speechRatio = speechRatio.toDouble(),
                                sceneCount = sceneCount,
                                hasSubtitles = hasSubtitles))}; when (result) {
                            is AiResult.Success -> {
                                report = result.output
                                status = analysisComplete; isAnalyzing = false
                            }
                            is AiResult.Failure -> {
                                report = null
                                error = context.getString(R.string.template_error_brain, result.error.message ?: result.error.javaClass.simpleName); isAnalyzing = false } } } }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isAnalyzing) stringResource(R.string.template_analyzing) else stringResource(R.string.template_analyze))
        }

        if (error.isNotBlank()) {
            Text(error, color = VattError, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }

        report?.let { result ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = VattCard)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = result.name,
                        color = VattTextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(stringResource(R.string.template_result_id, result.templateId), color = VattSecondary, fontSize = 14.sp)
                    Text(
                        text = "${stringResource(R.string.template_aspect_ratio)}: ${result.aspectRatio} · ${stringResource(R.string.template_output_size)} ${result.outputWidth}x${result.outputHeight}",
                        color = VattTextPrimary,
                        fontSize = 14.sp
                    )
                    Text("${stringResource(R.string.template_subtitle_style)}: ${result.subtitleStyle}", color = VattTextPrimary, fontSize = 14.sp)
                    Text("${stringResource(R.string.template_transition_style)}: ${result.transitionStyle}", color = VattTextPrimary, fontSize = 14.sp)
                    Text("${stringResource(R.string.template_music_mood)}: ${result.musicMood}", color = VattTextPrimary, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.template_recommended),
                        color = VattPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    result.reasons.forEach { reason ->
                        Text("• $reason", color = VattTextSecondary, fontSize = 14.sp)
                    }
                    if (result.warnings.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.template_warnings),
                            color = VattWarning,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        result.warnings.forEach { warning ->
                            Text("• $warning", color = VattWarning, fontSize = 14.sp)
                        }
                    } else {
                        Text(
                            text = noWarnings,
                            color = VattSuccess,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}
