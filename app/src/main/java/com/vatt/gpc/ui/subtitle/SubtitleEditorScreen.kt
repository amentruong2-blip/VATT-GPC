package com.vatt.gpc.ui.subtitle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vatt.gpc.R
import com.vatt.gpc.model.SubtitleEditorState
import com.vatt.gpc.model.SubtitleValidator

@Composable
fun SubtitleEditorScreen(
    state: SubtitleEditorState,
    onStateChange: (SubtitleEditorState) -> Unit,
    onImportRequested: (() -> Unit)? = null,
    onExportRequested: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val selected = state.selectedSegment
    val validationIssues = SubtitleValidator.validate(state.segments)

    var startInput by rememberSaveable(selected?.id) {
        mutableStateOf(
            selected?.let {
                SubtitleTimeFormatter.format(it.startMs)
            } ?: ""
        )
    }

    var endInput by rememberSaveable(selected?.id) {
        mutableStateOf(
            selected?.let {
                SubtitleTimeFormatter.format(it.endMs)
            } ?: ""
        )
    }

    var timingError by rememberSaveable(selected?.id) {
        mutableStateOf("")
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) })
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.subtitle_title),
            style = MaterialTheme.typography.headlineSmall
        )

        Text(
            text = "Số đoạn: ${state.segmentCount}",
            style = MaterialTheme.typography.bodyMedium
        )

        if (!state.sourceName.isNullOrBlank()) {
            Text(
                text = "Nguồn: ${state.sourceName}",
                style = MaterialTheme.typography.bodySmall
            )
        }

        SubtitleValidationPanel(
            issues = validationIssues
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    onStateChange(
                        state.addSegmentAfterSelected()
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.subtitle_editor_add_segment))
            }

            Button(
                onClick = {
                    onStateChange(
                        state.duplicateSelectedSegment()
                    )
                },
                enabled = selected != null,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.subtitle_editor_duplicate))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(
                onClick = {
                    onImportRequested?.invoke()
                },
                enabled = onImportRequested != null
            ) {
                Text(stringResource(R.string.subtitle_editor_import_srt))
            }

            TextButton(
                onClick = {
                    onExportRequested?.invoke()
                },
                enabled = onExportRequested != null
            ) {
                Text(stringResource(R.string.subtitle_editor_export_srt))
            }
        }

        Text(
            text = "DANH SÁCH PHỤ ĐỀ",
            style = MaterialTheme.typography.titleMedium
        )

        if (state.isEmpty) {
            Text(
                text = stringResource(R.string.subtitle_empty)
            )
        }

        state.segments.forEach { segment ->
            key(segment.id) {
                SubtitleSegmentCard(
                    segment = segment,
                    selected = segment.id == state.selectedSegmentId,
                    onSelect = {
                        onStateChange(
                            state.selectSegment(segment.id)
                        )
                    }
                )
            }
        }

        if (selected != null) {
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "CHỈNH SỬA ĐOẠN ĐANG CHỌN",
                style = MaterialTheme.typography.titleMedium
            )

            OutlinedTextField(
                value = selected.text,
                onValueChange = { newText ->
                    onStateChange(
                        state.updateSelectedText(newText)
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(stringResource(R.string.subtitle_editor_content))
                },
                minLines = 3
            )

            OutlinedTextField(
                value = startInput,
                onValueChange = {
                    startInput = it
                    timingError = ""
                },
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(stringResource(R.string.subtitle_editor_start_time))
                },
                singleLine = true
            )

            OutlinedTextField(
                value = endInput,
                onValueChange = {
                    endInput = it
                    timingError = ""
                },
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(stringResource(R.string.subtitle_editor_end_time))
                },
                singleLine = true
            )

            if (timingError.isNotBlank()) {
                Text(
                    text = timingError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = {
                    val startMs =
                        SubtitleTimeFormatter.parseToMillis(startInput)

                    val endMs =
                        SubtitleTimeFormatter.parseToMillis(endInput)

                    if (startMs == null || endMs == null) {
                        timingError =
                            "Định dạng thời gian phải là HH:MM:SS,mmm."
                    } else if (startMs < 0L || endMs <= startMs) {
                        timingError =
                            "Thời điểm kết thúc phải lớn hơn thời điểm bắt đầu."
                    } else {
                        onStateChange(
                            state.updateSelectedTiming(
                                startMs = startMs,
                                endMs = endMs
                            )
                        )
                        timingError = ""
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.subtitle_editor_apply_time))
            }

            TextButton(
                onClick = {
                    onStateChange(
                        state.deleteSelectedSegment()
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.subtitle_delete_segment),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        if (state.isModified) {
            Text(
                text = "Có thay đổi chưa lưu",
                color = MaterialTheme.colorScheme.tertiary,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
