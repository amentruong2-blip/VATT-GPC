package com.vatt.gpc.ui.subtitle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vatt.gpc.model.SubtitleValidationIssue

/**
 * Displays validation issues produced by SubtitleValidator.
 *
 * This component does not run validation or mutate editor state.
 * The caller remains responsible for supplying the latest issues.
 */
@Composable
fun SubtitleValidationPanel(
    issues: List<SubtitleValidationIssue>,
    modifier: Modifier = Modifier
) {
    if (issues.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Subtitle validation · ${issues.size}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error
        )

        issues.forEachIndexed { index, issue ->
            Text(
                text = buildString {
                    append(index + 1)
                    append(". ")
                    append(issue.message)
                    issue.segmentId?.let { id ->
                        append(" · #")
                        append(id.take(6))
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
