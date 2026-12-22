package com.ranarth.miruproxy.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.RadioButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.ranarth.miruproxy.Lang
import com.ranarth.miruproxy.R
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
    MiruTextField(
        value = text,
        onValueChange = { new ->
            text = new.filter(Char::isDigit).take(5)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("$label (${range.first}–${range.last})") },
        isError = !valid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFont),
        trailingIcon = {
            // Disimpan lewat tombol agar angka yang baru setengah diketik tidak terpakai.
            if (valid && text.toInt() != value) androidx.compose.material3.TextButton(onClick = { onValid(text.toInt()) }) { Text(tr("Simpan", "Save")) }
        },
    )
}

@Composable
private fun AccessOption(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) colors.secondaryContainer else colors.surface, RoundedCornerShape(16.dp))
            .border(1.dp, if (selected) InfoColor else colors.outlineVariant, RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        RadioButton(selected = selected, onClick = null)
    }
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Pengaturan ⚙️", "Settings ⚙️"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(tr("Atur MiruProxy sesukamu.", "Customize your MiruProxy experience."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Image(painterResource(R.drawable.art_cat), contentDescription = null, modifier = Modifier.width(110.dp))
        }
        MiruCard(tr("Bahasa", "Language")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Lang.entries.forEach { lang ->
                    val name = if (lang == Lang.ID) "Bahasa Indonesia" else "English"
                    val pick = {
                        vm.app.repo.update { it.copy(lang = lang) }
                        if (running) ProxyService.start(context) // teks notifikasi ikut diganti
                    }
                    if (state.lang == lang) Button(onClick = pick, modifier = Modifier.weight(1f)) { Text(name) }
                    else OutlinedButton(onClick = pick, modifier = Modifier.weight(1f)) { Text(name) }
                }
            }
        }
        MiruCard(tr("Tampilan", "Appearance")) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.theme == mode, onClick = { vm.app.repo.update { it.copy(theme = mode) } },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        label = {
                            Text(when (mode) { ThemeMode.SYSTEM -> tr("Ikuti sistem", "System"); ThemeMode.LIGHT -> tr("Terang", "Light"); ThemeMode.DARK -> tr("Gelap", "Dark") })
                        },
                    )
                }
            }
        }
        MiruCard(tr("Endpoint & Port", "Endpoint & Port")) {
            AccessOption(tr("Hanya Lokal", "Local Only"), tr("Hanya bisa diakses dari HP ini.", "Accessible from this device only."),
                state.mode == BindMode.LOCAL) { applyServer(BindMode.LOCAL, state.port) }
            AccessOption(tr("Akses LAN", "LAN Access"), tr("Perangkat lain di Wi-Fi yang sama bisa memakai proxy.", "Other devices on your Wi-Fi can use the proxy."),
                state.mode == BindMode.LAN) { applyServer(BindMode.LAN, state.port) }
            Text(endpoint?.displayUrl ?: "…", fontFamily = MonoFont, style = MaterialTheme.typography.bodyMedium)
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
