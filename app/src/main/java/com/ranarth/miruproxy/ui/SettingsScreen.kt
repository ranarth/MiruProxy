package com.ranarth.miruproxy.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranarth.miruproxy.BuildConfig
import com.ranarth.miruproxy.Lang
import com.ranarth.miruproxy.MainViewModel
import com.ranarth.miruproxy.ProxyService
import com.ranarth.miruproxy.R
import com.ranarth.miruproxy.ThemeMode
import com.ranarth.miruproxy.core.BindMode
import com.ranarth.miruproxy.core.DEFAULT_PORT
import com.ranarth.miruproxy.core.PORT_FALLBACK_RANGE
import com.ranarth.miruproxy.core.PortBindReason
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
            if (valid && text.toInt() != value) TextButton(onClick = { onValid(text.toInt()) }) { Text(tr("Simpan", "Save")) }
        },
    )
}

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val running by vm.app.proxyRunning.collectAsStateWithLifecycle()
    val activePort by vm.app.activePort.collectAsStateWithLifecycle()
    val bindReason by vm.app.bindReason.collectAsStateWithLifecycle()
    val route = state.config.route
    var confirmReset by remember { mutableStateOf(false) }
    var confirmLogs by remember { mutableStateOf(false) }
    var advancedOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val endpoint = rememberEndpoint(vm, state.mode, state.port)

    fun applyServer(mode: BindMode, port: Int) {
        vm.app.repo.update { it.copy(mode = mode, port = port) }
        if (running) ProxyService.start(context) // langsung pindah ke alamat baru
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header with sleeping kitten mascot
        MiruCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Pengaturan ✦", "Settings ✦"), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        tr(
                            "Atur proxy lokal, fallback, timeout, cache, dan tampilanmu.",
                            "Configure your local proxy, fallback, timeout, cache, and appearance.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    Image(
                        painterResource(R.drawable.mascot_kitten),
                        contentDescription = tr("Maskot kucing putih yang tertidur", "Sleeping white kitten mascot"),
                        modifier = Modifier.width(112.dp),
                    )
                    Text(
                        "zZ",
                        Modifier.align(Alignment.TopEnd),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Proxy Mode
        SectionHeader(tr("Mode Proxy", "Proxy Mode"))
        MiruCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Proxy Status", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                RunningBadge(running)
            }
            SegmentedPill(
                options = listOf(tr("Hanya Lokal", "Local Only"), tr("Akses LAN", "LAN Access")),
                selectedIndex = if (state.mode == BindMode.LOCAL) 0 else 1,
            ) { index -> applyServer(if (index == 0) BindMode.LOCAL else BindMode.LAN, state.port) }
            Column(
                Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (state.mode == BindMode.LOCAL) tr("Endpoint Lokal", "Local Endpoint") else tr("Endpoint LAN", "LAN Endpoint"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(endpoint?.displayUrl ?: "…", fontFamily = MonoFont, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Button(
                    enabled = endpoint != null,
                    onClick = {
                        copyText(context, endpoint!!.displayUrl); vm.message = tr("Endpoint disalin", "Endpoint copied")
                    },
                ) { Text("⧉ Copy Endpoint") }
            }
            EndpointWarnings(endpoint)
        }

        // Fallback
        SectionHeader("✦ Fallback")
        MiruCard {
            SwitchRow(tr("Aktifkan Fallback", "Enable Fallback"), route.fallbackEnabled) { on -> vm.route { it.copy(fallbackEnabled = on) } }
            NumberField(tr("Maksimum percobaan fallback", "Maximum Fallback Attempts"), route.maxFallbackAttempts, 0..10) { n -> vm.route { it.copy(maxFallbackAttempts = n) } }
            Text(
                tr("Urutan prioritas diatur di Beranda.", "Priority order is set on Home."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Timeout
        SectionHeader("✦ Timeout")
        MiruCard {
            NumberField(tr("Default per percobaan, detik", "Default per attempt, seconds"), route.defaultTimeoutSec, 5..300) { n -> vm.route { it.copy(defaultTimeoutSec = n) } }
            NumberField(tr("Batas total per request, detik", "Total limit per request, seconds"), route.deadlineSec, 10..600) { n -> vm.route { it.copy(deadlineSec = n) } }
            (listOfNotNull(route.primary) + route.fallbacks).forEach { ref ->
                NumberField(tr("${ref.model}, detik", "${ref.model}, seconds"), route.timeoutFor(ref), 5..300) { n -> vm.route { it.copy(timeoutsSec = it.timeoutsSec + (ref.id to n)) } }
            }
        }

        // Cache & Chunk
        SectionHeader("✦ Cache & Chunk")
        MiruCard {
            SwitchRow(tr("Aktifkan cache", "Enable cache"), route.cacheEnabled) { on -> vm.route { it.copy(cacheEnabled = on) } }
            NumberField(tr("Masa berlaku cache, jam", "Cache lifetime, hours"), route.cacheTtlHours, 1..720) { n -> vm.route { it.copy(cacheTtlHours = n) } }
            NumberField(tr("Maks item per chunk", "Max items per chunk"), route.chunkMax, 4..100) { n -> vm.route { it.copy(chunkMax = n) } }
            OutlinedButton(onClick = vm::clearCache) { Text(tr("Hapus Cache", "Clear Cache")) }
        }

        // Network Configuration
        SectionHeader(tr("Konfigurasi Jaringan", "Network Configuration"))
        MiruCard {
            SwitchRow(tr("Pemilihan Port Otomatis", "Automatic Port Selection"), state.autoPort) { on ->
                vm.app.repo.update { it.copy(autoPort = on) }
                if (running) ProxyService.start(context)
            }
            Text(
                tr(
                    "Memilih port bebas otomatis: ${state.port}, lalu ${PORT_FALLBACK_RANGE.first}–${PORT_FALLBACK_RANGE.last}, terakhir port dari sistem.",
                    "Picks an open local port automatically: ${state.port}, then ${PORT_FALLBACK_RANGE.first}–${PORT_FALLBACK_RANGE.last}, finally an OS-assigned port.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (running && activePort != null) {
                val reasonText = when (bindReason) {
                    PortBindReason.PREFERRED -> tr("port pilihan", "preferred")
                    PortBindReason.FALLBACK_RANGE -> tr("fallback", "fallback")
                    PortBindReason.EPHEMERAL -> tr("dari sistem", "auto OS")
                    else -> tr("manual", "manual")
                }
                StatusBadge(
                    tr("Aktif :$activePort ($reasonText)", "Active :$activePort ($reasonText)"),
                    container = SuccessContainer,
                    content = OnSuccessContainer,
                )
            }
            Row(
                Modifier.fillMaxWidth().clickable { advancedOpen = !advancedOpen },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Pengaturan Lanjutan", "Advanced Settings"), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Icon(
                    if (advancedOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                )
            }
            if (advancedOpen) {
                NumberField(if (state.autoPort) tr("Port pilihan", "Preferred Port") else tr("Port manual", "Manual Port"), state.port, 1024..65535) { n -> if (isValidPort(n)) applyServer(state.mode, n) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        enabled = state.port != DEFAULT_PORT,
                        modifier = Modifier.weight(1f),
                        onClick = { applyServer(state.mode, DEFAULT_PORT) },
                    ) { Text(tr("Reset ke $DEFAULT_PORT", "Reset to $DEFAULT_PORT"), maxLines = 1) }
                    FilledTonalButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            copyText(context, state.token); vm.message = tr("Token disalin", "Token copied")
                        },
                    ) { Text("⚿ Copy Token", maxLines = 1) }
                }
                Text(
                    tr(
                        "Token dipakai sebagai API key oleh aplikasi pembaca. Jangan dibagikan.",
                        "The token is used as the API key by reader apps. Do not share it.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Appearance
        SectionHeader(tr("Tampilan", "Appearance"))
        MiruCard {
            val modes = listOf(
                Triple(ThemeMode.LIGHT, "☀", tr("Mode Terang", "Light Mode")),
                Triple(ThemeMode.DARK, "☾", tr("Mode Gelap", "Dark Mode")),
                Triple(ThemeMode.SYSTEM, "◐", tr("Ikuti Sistem", "System Default")),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                modes.forEach { (mode, glyph, label) ->
                    val selected = state.theme == mode
                    val colors = MaterialTheme.colorScheme
                    Column(
                        Modifier.weight(1f).height(78.dp)
                            .background(
                                if (selected) colors.secondaryContainer else colors.surfaceContainer,
                                RoundedCornerShape(16.dp),
                            )
                            .border(
                                1.dp,
                                if (selected) colors.primary else colors.outlineVariant,
                                RoundedCornerShape(16.dp),
                            )
                            .selectable(selected = selected, role = Role.RadioButton) {
                                vm.app.repo.update { it.copy(theme = mode) }
                            }
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(glyph, fontSize = 22.sp, color = colors.onSurface)
                        Text(
                            label,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                }
            }
        }

        // Language
        SectionHeader(tr("Bahasa", "Language"))
        MiruCard {
            SegmentedPill(
                options = listOf("English", "Bahasa Indonesia"),
                selectedIndex = if (state.lang == Lang.EN) 0 else 1,
            ) { index ->
                val lang = if (index == 0) Lang.EN else Lang.ID
                vm.app.repo.update { it.copy(lang = lang) }
                if (running) ProxyService.start(context) // teks notifikasi ikut diganti
            }
        }

        // About
        SectionHeader(tr("Tentang", "About"))
        MiruCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.width(56.dp).height(56.dp)
                        .clip(RoundedCornerShape(14.dp)).background(Color(0xFF241C35)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(painterResource(R.drawable.ic_launcher_art), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("MiruProxy", style = MaterialTheme.typography.titleLarge)
                    Text(
                        tr("Versi ${BuildConfig.VERSION_NAME}", "Version ${BuildConfig.VERSION_NAME}"),
                        fontFamily = MonoFont,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        tr("Dibuat oleh MiruLab untuk pembaca light novel", "Built by MiruLab for light novel readers"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(
                    modifier = Modifier.weight(1f),
                    onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ranarth/MiruProxy"))) },
                ) { Text("</> GitHub", maxLines = 1) }
                FilledTonalButton(
                    modifier = Modifier.weight(1f),
                    onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ranarth/MiruProxy#readme"))) },
                ) { Text(tr("▤ Dokumentasi", "▤ Documentation"), maxLines = 1) }
            }
        }

        // General
        SectionHeader(tr("Umum", "General"))
        MiruCard {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(modifier = Modifier.weight(1f), onClick = { confirmLogs = true }) {
                    Text(tr("Hapus Log", "Clear Logs"), maxLines = 1)
                }
                OutlinedButton(modifier = Modifier.weight(1f), onClick = { confirmReset = true }) {
                    Text(tr("Reset Konfigurasi", "Reset Configuration"), maxLines = 1)
                }
            }
        }
    }

    if (confirmLogs) ClearLogsDialog(vm) { confirmLogs = false }
    if (confirmReset) ConfirmDialog(
        tr("Reset Konfigurasi?", "Reset Configuration?"),
        tr("Semua API key, model, dan pengaturan akan dihapus. Log tidak ikut dihapus.", "All API keys, models, and settings will be deleted. Logs are kept."),
        "Reset", onConfirm = vm::reset, onDismiss = { confirmReset = false },
    )
}
