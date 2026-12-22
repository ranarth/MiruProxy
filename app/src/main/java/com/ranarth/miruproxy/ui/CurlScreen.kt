package com.ranarth.miruproxy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranarth.miruproxy.MainViewModel
import com.ranarth.miruproxy.core.Translation

@Composable
fun CurlScreen(vm: MainViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val payload = Translation.payload(vm.input, vm.source, vm.target)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("API Testing ✨", style = MaterialTheme.typography.headlineSmall)
        MiruCard("Translation Test") {
            OutlinedTextField(vm.input, { vm.input = it }, Modifier.fillMaxWidth(), label = { Text("Teks") }, minLines = 4, maxLines = 10)
            Picker("Source", vm.source, listOf(Translation.AUTO) + Translation.languages) { vm.source = it }
            Picker("Target", vm.target, Translation.languages) { vm.target = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = vm::runTest, enabled = !vm.running) { Text("Run Test") }
                if (vm.running) OutlinedButton(onClick = vm::cancelTest) { Text("Cancel") }
            }
            if (vm.running) LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        vm.result?.let { result ->
            val log = result.log
            MiruCard("Translation Result") {
                Text(statusLabel(log), color = statusColor(log))
                val text = if (result.status == 200) Translation.extractText(result.body) else log.error
                SelectionContainer { Text(text) }
                if (result.status == 200) {
                    OutlinedButton(onClick = { copyText(context, text); vm.message = "Terjemahan disalin" }) { Text("Copy Translation") }
                }
            }
            MiruCard("Request Information") { LogDetails(log, includeBodies = true) }
        }

        MiruCard("Generated cURL") {
            val command = Translation.curl(state.port, state.token, payload)
            Text(command.replace(state.token, "<token-lokal>"), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            Text("Hasil salinan memuat token lokal MiruProxy (bukan API key provider). Proxy lokal harus aktif.",
                style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { copyText(context, command); vm.message = "cURL disalin" }) { Text("Copy cURL") }
        }
    }
}
