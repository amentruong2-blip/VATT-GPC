package com.vatt.gpc.ui.diagnostics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll; import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember;import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource; import com.vatt.gpc.R; import com.vatt.gpc.diagnostics.AppLogStore

@Composable
fun DiagnosticsScreen(onBack: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    var logText by remember { mutableStateOf(AppLogStore.read()) }
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text(stringResource(R.string.diagnostics_title))
        Row(modifier = Modifier.horizontalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) })) {
            if (onBack != null) OutlinedButton(onClick = onBack) { Text(stringResource(R.string.diagnostics_back)) }
            Button(onClick = { logText = AppLogStore.read() }) { Text(stringResource(R.string.diagnostics_refresh)) }
            OutlinedButton(onClick = { AppLogStore.clear(); logText = "" }) { Text(stringResource(R.string.diagnostics_clear_log)) }
        }
        Text(if (logText.isBlank()) stringResource(R.string.diagnostics_empty_log) else logText, Modifier.weight(1f).verticalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }))
    }
}
