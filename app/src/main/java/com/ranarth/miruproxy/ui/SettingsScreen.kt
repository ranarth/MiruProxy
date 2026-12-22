package com.ranarth.miruproxy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranarth.miruproxy.BuildConfig
import com.ranarth.miruproxy.MainViewModel
import com.ranarth.miruproxy.ThemeMode

@Composable
private fun NumberField(label: String, value: Int, range: IntRange, onValid: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    val valid = text.toIntOrNull()?.let { it in range } == true
    OutlinedTextField(
        value = text,
        onValueChange = { new ->
            text = new.filter(Char::isDigit).take(5)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("$label (${range.first}–${range.last})") },
        isError = !valid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        trailingIcon = {
            // Disimpan lewat tombol agar angka yang baru setengah diketik tidak terpakai.
            if (valid && text.toInt() != value) androidx.compose.material3.TextButton(onClick = { onValid(text.toInt()) }) { Text("Simpan") }
        },
    )
}

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val running by vm.app.proxyRunning.collectAsStateWithLifecycle()
    val route = state.config.route
    var confirmReset by remember { mutableStateOf(false) }
    var confirmLogs by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Settings ⚙️", style = MaterialTheme.typography.headlineSmall)
        MiruCard("Appearance") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(selected = state.theme == mode, onClick = { vm.app.repo.update { it.copy(theme = mode) } }, label = { Text(mode.label) })
                }
            }
        }
        MiruCard("Fallback") {
            SwitchRow("Enable Fallback", route.fallbackEnabled) { on -> vm.route { it.copy(fallbackEnabled = on) } }
            NumberField("Maximum Fallback Attempts", route.maxFallbackAttempts, 0..10) { n -> vm.route { it.copy(maxFallbackAttempts = n) } }
            Text("Urutan prioritas diatur di Home.", style = MaterialTheme.typography.bodySmall)
        }
        MiruCard("Timeout") {
            NumberField("Default per percobaan, detik", route.defaultTimeoutSec, 5..300) { n -> vm.route { it.copy(defaultTimeoutSec = n) } }
            NumberField("Batas total per request, detik", route.deadlineSec, 10..600) { n -> vm.route { it.copy(deadlineSec = n) } }
            (listOfNotNull(route.primary) + route.fallbacks).forEach { ref ->
                NumberField("${ref.model}, detik", route.timeoutFor(ref), 5..300) { n -> vm.route { it.copy(timeoutsSec = it.timeoutsSec + (ref.id to n)) } }
            }
        }
        MiruCard("Cache & Chunk") {
            SwitchRow("Aktifkan cache", route.cacheEnabled) { on -> vm.route { it.copy(cacheEnabled = on) } }
            NumberField("Masa berlaku cache, jam", route.cacheTtlHours, 1..720) { n -> vm.route { it.copy(cacheTtlHours = n) } }
            NumberField("Maks item per chunk", route.chunkMax, 4..100) { n -> vm.route { it.copy(chunkMax = n) } }
            OutlinedButton(onClick = vm::clearCache) { Text("Clear Cache") }
        }
        MiruCard("Proxy Lokal") {
            NumberField("Port", state.port, 1024..65535) { n -> vm.app.repo.update { it.copy(port = n) } }
            if (running) Text("Matikan lalu nyalakan proxy agar port baru dipakai.", style = MaterialTheme.typography.bodySmall)
            Text("Hanya mendengarkan di 127.0.0.1; tidak bisa diakses perangkat lain.", style = MaterialTheme.typography.bodySmall)
        }
        MiruCard("General") {
            OutlinedButton(onClick = { confirmLogs = true }) { Text("Clear Logs") }
            OutlinedButton(onClick = { confirmReset = true }) { Text("Reset Configuration") }
        }
        MiruCard("About MiruProxy") {
            Text("Gateway AI untuk menerjemahkan light novel, web novel, dan manga.")
            Text("Application Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        }
    }

    if (confirmLogs) ConfirmDialog("Clear All Logs?", "Are you sure you want to delete all activity logs? This action cannot be undone.",
        "Delete All", onConfirm = vm::clearLogs, onDismiss = { confirmLogs = false })
    if (confirmReset) ConfirmDialog("Reset Configuration?", "Semua API key, model, dan pengaturan akan dihapus. Log tidak ikut dihapus.",
        "Reset", onConfirm = vm::reset, onDismiss = { confirmReset = false })
}
