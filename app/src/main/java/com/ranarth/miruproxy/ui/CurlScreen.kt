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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ranarth.miruproxy.MainViewModel
import com.ranarth.miruproxy.localize
import com.ranarth.miruproxy.tr
import com.ranarth.miruproxy.core.Translation

@Composable
fun CurlScreen(vm: MainViewModel) {
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("Uji Koneksi ✨", "Connection Test ✨"), style = MaterialTheme.typography.headlineSmall)
        MiruCard(tr("Uji Terjemahan", "Translation Test")) {
            MiruTextField(vm.input, { vm.input = it }, Modifier.fillMaxWidth(), label = { Text(tr("Teks", "Text")) }, minLines = 4, maxLines = 10)
            val sources = listOf(Translation.AUTO) + Translation.languages
            Picker(tr("Dari", "From"), languageName(vm.source), sources.map(::languageName)) { name -> vm.source = sources.first { languageName(it) == name } }
            Picker(tr("Ke", "To"), languageName(vm.target), Translation.languages.map(::languageName)) { name ->
                vm.target = Translation.languages.first { languageName(it) == name }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = vm::runTest, enabled = !vm.running) { Text(tr("▶ Uji Cepat", "▶ Run Test")) }
                if (vm.running) OutlinedButton(onClick = vm::cancelTest) { Text(tr("Batal", "Cancel")) }
            }
            if (vm.running) LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        vm.result?.let { result ->
            val log = result.log
            MiruCard(tr("Hasil Terjemahan", "Translation Result")) {
                StatusBadge(
                    statusLabel(log).removePrefix("● "),
                    container = statusColor(log).copy(alpha = 0.16f),
                    content = statusColor(log),
                )
                val text = if (result.status == 200) Translation.extractText(result.body) else localize(log.error)
                SelectionContainer { Text(text, style = MaterialTheme.typography.bodyLarge) }
                if (result.status == 200) {
                    OutlinedButton(onClick = { copyText(context, text); vm.message = tr("Terjemahan disalin", "Translation copied") }) { Text(tr("Salin Terjemahan", "Copy Translation")) }
                }
            }
            MiruCard(tr("Informasi Request", "Request Information")) { LogDetails(log, includeBodies = true) }
        }
        ReadingIllustration()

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
