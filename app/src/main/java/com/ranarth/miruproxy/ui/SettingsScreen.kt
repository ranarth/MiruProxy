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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranarth.miruproxy.BuildConfig
import com.ranarth.miruproxy.MainViewModel
import com.ranarth.miruproxy.ProxyService
import com.ranarth.miruproxy.ThemeMode
import com.ranarth.miruproxy.core.BindMode
import com.ranarth.miruproxy.core.DEFAULT_PORT
import com.ranarth.miruproxy.core.isValidPort
import com.ranarth.miruproxy.tr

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
            if (valid && text.toInt() != value) androidx.compose.material3.TextButton(onClick = { onValid(text.toInt()) }) { Text(tr("Simpan", "Save")) }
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
    val context = LocalContext.current
    val endpoint = rememberEndpoint(vm, state.mode, state.port)

    fun applyServer(mode: BindMode, port: Int) {
        vm.app.repo.update { it.copy(mode = mode, port = port) }
        if (running) ProxyService.start(context) // langsung pindah ke alamat baru
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("Pengaturan ⚙️", "Settings ⚙️"), style = MaterialTheme.typography.headlineSmall)
        MiruCard(tr("Tampilan", "Appearance")) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(selected = state.theme == mode, onClick = { vm.app.repo.update { it.copy(theme = mode) } }, label = {
                        Text(when (mode) { ThemeMode.SYSTEM -> tr("Ikuti sistem", "System"); ThemeMode.LIGHT -> tr("Terang", "Light"); ThemeMode.DARK -> tr("Gelap", "Dark") })
                    })
                }
            }
        }
        MiruCard(tr("Endpoint & Port", "Endpoint & Port")) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = state.mode == BindMode.LOCAL, onClick = { applyServer(BindMode.LOCAL, state.port) },
                    label = { Text(tr("Lokal (HP ini saja)", "Local (this device)")) })
                FilterChip(selected = state.mode == BindMode.LAN, onClick = { applyServer(BindMode.LAN, state.port) },
                    label = { Text("LAN (Wi-Fi)") })
            }
            Text(endpoint?.displayUrl ?: "…", color = MaterialTheme.colorScheme.primary)
            EndpointWarnings(endpoint)
            NumberField("Port", state.port, 1024..65535) { n -> if (isValidPort(n)) applyServer(state.mode, n) }
            OutlinedButton(enabled = state.port != DEFAULT_PORT, onClick = { applyServer(state.mode, DEFAULT_PORT) }) {
                Text(tr("Reset ke $DEFAULT_PORT", "Reset to $DEFAULT_PORT"))
            }
        }
        MiruCard("Fallback") {
            SwitchRow(tr("Aktifkan Fallback", "Enable Fallback"), route.fallbackEnabled) { on -> vm.route { it.copy(fallbackEnabled = on) } }
            NumberField(tr("Maksimum percobaan fallback", "Maximum Fallback Attempts"), route.maxFallbackAttempts, 0..10) { n -> vm.route { it.copy(maxFallbackAttempts = n) } }
            Text(tr("Urutan prioritas diatur di Beranda.", "Priority order is set on Home."), style = MaterialTheme.typography.bodySmall)
        }
        MiruCard("Timeout") {
            NumberField(tr("Default per percobaan, detik", "Default per attempt, seconds"), route.defaultTimeoutSec, 5..300) { n -> vm.route { it.copy(defaultTimeoutSec = n) } }
            NumberField(tr("Batas total per request, detik", "Total limit per request, seconds"), route.deadlineSec, 10..600) { n -> vm.route { it.copy(deadlineSec = n) } }
            (listOfNotNull(route.primary) + route.fallbacks).forEach { ref ->
                NumberField(tr("${ref.model}, detik", "${ref.model}, seconds"), route.timeoutFor(ref), 5..300) { n -> vm.route { it.copy(timeoutsSec = it.timeoutsSec + (ref.id to n)) } }
            }
        }
        MiruCard("Cache & Chunk") {
            SwitchRow(tr("Aktifkan cache", "Enable cache"), route.cacheEnabled) { on -> vm.route { it.copy(cacheEnabled = on) } }
            NumberField(tr("Masa berlaku cache, jam", "Cache lifetime, hours"), route.cacheTtlHours, 1..720) { n -> vm.route { it.copy(cacheTtlHours = n) } }
            NumberField(tr("Maks item per chunk", "Max items per chunk"), route.chunkMax, 4..100) { n -> vm.route { it.copy(chunkMax = n) } }
            OutlinedButton(onClick = vm::clearCache) { Text(tr("Hapus Cache", "Clear Cache")) }
        }
        MiruCard(tr("Umum", "General")) {
            OutlinedButton(onClick = { confirmLogs = true }) { Text(tr("Hapus Log", "Clear Logs")) }
            OutlinedButton(onClick = { confirmReset = true }) { Text(tr("Reset Konfigurasi", "Reset Configuration")) }
        }
        MiruCard(tr("Tentang MiruProxy", "About MiruProxy")) {
            Text(tr("Gateway AI untuk menerjemahkan light novel, web novel, dan manga.", "AI gateway for translating light novels, web novels, and manga."))
            Text(tr("Versi aplikasi", "Application Version") + ": ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        }
    }

    if (confirmLogs) ClearLogsDialog(vm) { confirmLogs = false }
    if (confirmReset) ConfirmDialog(tr("Reset Konfigurasi?", "Reset Configuration?"),
        tr("Semua API key, model, dan pengaturan akan dihapus. Log tidak ikut dihapus.", "All API keys, models, and settings will be deleted. Logs are kept."),
        "Reset", onConfirm = vm::reset, onDismiss = { confirmReset = false })
}
