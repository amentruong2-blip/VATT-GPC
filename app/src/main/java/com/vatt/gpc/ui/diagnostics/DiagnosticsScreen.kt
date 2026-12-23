package com.vatt.gpc.ui.diagnostics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vatt.gpc.diagnostics.AppLogStore

@Composable
fun DiagnosticsScreen(onBack: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    var logText by remember { mutableStateOf(AppLogStore.read()) }
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("Chẩn đoán / Diagnostics")
        Row {
            if (onBack != null) OutlinedButton(onClick = onBack) { Text("Quay lại") }
            Button(onClick = { logText = AppLogStore.read() }) { Text("Làm mới") }
            OutlinedButton(onClick = { AppLogStore.clear(); logText = "" }) { Text("Xoá log") }
        }
        Text(if (logText.isBlank()) "Chưa có log." else logText, Modifier.weight(1f).verticalScroll(rememberScrollState()))
    }
}
