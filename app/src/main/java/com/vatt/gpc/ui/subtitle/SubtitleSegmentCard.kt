package com.vatt.gpc.ui.subtitle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource; import androidx.compose.ui.unit.dp; import com.vatt.gpc.R
import com.vatt.gpc.model.SubtitleSegment

@Composable
fun SubtitleSegmentCard(
    segment: SubtitleSegment,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        colors = CardDefaults.cardColors(
            containerColor = containerColor
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (selected) {
                        stringResource(R.string.subtitle_editor_selected)
                    } else {
                        stringResource(R.string.subtitle_editor_segment)
                    },
                    style = MaterialTheme.typography.labelMedium
                )

                Text(
                    text = "#${segment.id.take(6)}",
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Text(
                text = "${SubtitleTimeFormatter.format(segment.startMs)} → " +
                    SubtitleTimeFormatter.format(segment.endMs),
                style = MaterialTheme.typography.bodySmall
            )

            Text(
                text = segment.text.ifBlank {
                    stringResource(R.string.subtitle_editor_empty_content)
                },
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}
