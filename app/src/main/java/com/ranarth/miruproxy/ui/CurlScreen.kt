package com.ranarth.miruproxy.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranarth.miruproxy.MainViewModel
import com.ranarth.miruproxy.R
import com.ranarth.miruproxy.core.Outcome
import com.ranarth.miruproxy.core.Translation
import com.ranarth.miruproxy.localize
import com.ranarth.miruproxy.tr
import java.util.Locale

@Composable
fun CurlScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val autoDetect = vm.source == Translation.AUTO

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("API Playground", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                StatusBadge(
                    "✦ Auto Proxy Config",
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                    showDot = false,
                )
            }
            Text(
                tr(
                    "Uji API key aktif, primary model, dan rantai fallback-mu di ruang kerja terjemahan sederhana.",
                    "Test your active API key, primary model, and fallback chain in a simple translation workspace.",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        MiruCard {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("Bahasa Sumber", "Source Language"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Picker(
                        label = tr("Bahasa Sumber", "Source Language"),
                        value = if (autoDetect) tr("Deteksi Otomatis", "Auto Detect") else languageName(vm.source),
                        options = Translation.languages.map(::languageName),
                        showLabel = false,
                    ) { name -> vm.source = Translation.languages.first { languageName(it) == name } }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("Bahasa Tujuan", "Target Language"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Picker(
                        label = tr("Bahasa Tujuan", "Target Language"),
                        value = languageName(vm.target),
                        options = Translation.languages.map(::languageName),
                        showLabel = false,
                    ) { name -> vm.target = Translation.languages.first { languageName(it) == name } }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                MiruSwitch(
                    checked = autoDetect,
                    onCheckedChange = { on -> vm.source = if (on) Translation.AUTO else "English" },
                )
                Text(tr("Deteksi Otomatis", "Auto Detect"), Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Timeout: ${state.config.route.defaultTimeoutSec}s",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("Teks Novel", "Novel Text"), style = MaterialTheme.typography.labelLarge)
                MiruTextField(
                    vm.input, { vm.input = it }, Modifier.fillMaxWidth(),
                    minLines = 5, maxLines = 10,
                )
            }
            if (vm.running) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                OutlinedButton(onClick = vm::cancelTest, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(tr("Batal", "Cancel"))
                }
            } else {
                Button(onClick = vm::runTest, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(tr("▶ Jalankan Uji", "▶ Run Test"), style = MaterialTheme.typography.titleMedium)
                }
            }
        }

        vm.result?.let { result ->
            val log = result.log
            val success = result.status == 200 && log.outcome == Outcome.SUCCESS
            val text = if (result.status == 200) Translation.extractText(result.body) else localize(log.error)
            val retries = log.attempts.count { it.outcome != "OK" }
            MiruCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Hasil Terjemahan", "Translation Result"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    StatusBadge(
                        if (success) tr("Sukses", "Success") else tr("Gagal", "Failed"),
                        container = if (success) SuccessContainer else MaterialTheme.colorScheme.errorContainer,
                        content = if (success) OnSuccessContainer else MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                SelectionContainer {
                    Text(
                        text,
                        Modifier.fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tr("Waktu Respons", "Response Time"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("%.2fs".format(Locale.US, log.durationMs / 1000.0), style = MaterialTheme.typography.bodyLarge)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Provider", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(log.provider.ifBlank { "—" }, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tr("Model yang Dipakai", "Actual Model Used"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(log.model.ifBlank { "—" }, fontFamily = MonoFont, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tr("Percobaan Ulang", "Retries"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(tr("$retries kali", "$retries retries"), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Fallback Status", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        when {
                            log.fallbackUsed -> tr(
                                "Fallback digunakan — model cadangan yang menjawab.",
                                "Fallback used — a backup model answered.",
                            )
                            success -> tr(
                                "Primary model berhasil — fallback tidak terpicu",
                                "Primary model succeeded — fallback not triggered",
                            )
                            else -> tr(
                                "Request gagal — lihat Informasi Request di bawah.",
                                "Request failed — see Request Information below.",
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (result.status == 200) {
                    FilledTonalButton(onClick = { copyText(context, text); vm.message = tr("Terjemahan disalin", "Translation copied") }) {
                        Text(tr("⧉ Salin Terjemahan", "⧉ Copy Translation"))
                    }
                }
            }
            MiruCard(tr("Informasi Request", "Request Information")) { LogDetails(log, includeBodies = true) }
        }

        MiruCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("✦ Miru's Reading Corner", style = MaterialTheme.typography.titleMedium)
                    Text(
                        tr("Siap menerjemahkan baris light novel favoritmu.", "Ready to translate your favorite light novel lines."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Image(
                    painterResource(R.drawable.mascot_reading),
                    contentDescription = null,
                    modifier = Modifier.width(118.dp).height(88.dp).clip(RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

private val INDONESIAN_NAMES = mapOf(
    Translation.AUTO to "Deteksi Otomatis", "English" to "Inggris", "Indonesian" to "Indonesia", "Japanese" to "Jepang",
    "Chinese" to "Mandarin", "Korean" to "Korea", "French" to "Prancis", "German" to "Jerman", "Spanish" to "Spanyol",
    "Arabic" to "Arab", "Italian" to "Italia", "Portuguese" to "Portugis", "Russian" to "Rusia", "Thai" to "Thailand",
    "Vietnamese" to "Vietnam", "Malay" to "Melayu",
)

/** Nilai yang dikirim ke model tetap bahasa Inggris; hanya tampilannya yang diterjemahkan. */
private fun languageName(value: String) = tr(INDONESIAN_NAMES[value] ?: value, value)
