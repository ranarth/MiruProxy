package com.ranarth.miruproxy.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranarth.miruproxy.Availability
import com.ranarth.miruproxy.MainViewModel
import com.ranarth.miruproxy.ProxyService
import com.ranarth.miruproxy.core.Advanced
import com.ranarth.miruproxy.core.ApiKey
import com.ranarth.miruproxy.core.AppConfig
import com.ranarth.miruproxy.core.ModelInfo
import com.ranarth.miruproxy.core.ModelRef
import com.ranarth.miruproxy.core.Pricing
import com.ranarth.miruproxy.core.ProviderType
import com.ranarth.miruproxy.core.validateBaseUrl
import java.util.UUID

private fun AppConfig.describe(ref: ModelRef): String {
    val key = key(ref.keyId) ?: return "${ref.model} (key dihapus)"
    return "${ref.model} · ${key.identifier}" + if (key.enabled) "" else " (nonaktif)"
}

@Composable
fun HomeScreen(vm: MainViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<ApiKey?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ApiKey?>(null) }
    var browsing by remember { mutableStateOf<String?>(null) }
    val config = state.config
    val route = config.route

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("📖 MiruProxy", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("Your cozy reading companion ✨", color = MaterialTheme.colorScheme.onSurfaceVariant)
                ReadingIllustration()
            }
        }
        item { ProxyCard(vm) }
        item {
            MiruCard("Primary Model") {
                val primary = route.primary
                if (primary == null) Text("Belum dipilih. Tambahkan API key, ambil daftar model, lalu pilih.")
                else Text("● ${config.describe(primary)}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            MiruCard("Fallback Models") {
                SwitchRow("Aktifkan fallback", route.fallbackEnabled) { on -> vm.route { it.copy(fallbackEnabled = on) } }
                if (route.fallbacks.isEmpty()) Text("Belum ada model cadangan.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                route.fallbacks.forEachIndexed { i, ref ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}. ${config.describe(ref)}", Modifier.weight(1f))
                        IconButton(enabled = i > 0, onClick = { vm.moveFallback(i, -1) }) { Icon(Icons.Filled.KeyboardArrowUp, "Naikkan") }
                        IconButton(enabled = i < route.fallbacks.lastIndex, onClick = { vm.moveFallback(i, 1) }) { Icon(Icons.Filled.KeyboardArrowDown, "Turunkan") }
                        IconButton(onClick = { vm.removeFallback(ref) }) { Icon(Icons.Filled.Close, "Hapus") }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("API Keys", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Button(onClick = { adding = true }) { Text("+ Add API Key") }
            }
        }
        items(config.keys, key = { it.id }) { key ->
            MiruCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(key.identifier, fontWeight = FontWeight.SemiBold)
                        Text(key.provider.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(key.masked)
                        Text(if (key.enabled) "● Active" else "○ Disabled", color = if (key.enabled) SuccessColor else FailedColor)
                    }
                    Switch(checked = key.enabled, onCheckedChange = { vm.saveKey(key.copy(enabled = it)) })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        browsing = key.id
                        if (state.models[key.id].isNullOrEmpty()) vm.fetchModels(key)
                    }) { Text("Models") }
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    IconButton(onClick = { editing = key }) { Icon(Icons.Filled.Edit, "Edit") }
                    IconButton(onClick = { deleting = key }) { Icon(Icons.Filled.Delete, "Delete", tint = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }

    if (adding || editing != null) {
        KeyDialog(editing, onSave = { vm.saveKey(it) }, onDismiss = { adding = false; editing = null })
    }
    deleting?.let { key ->
        ConfirmDialog("Delete API Key?", "Hapus ${key.identifier}? Model terkait juga dilepas dari Primary/Fallback.", "Delete",
            onConfirm = { vm.deleteKey(key.id) }, onDismiss = { deleting = null })
    }
    browsing?.let { id ->
        val key = config.key(id)
        if (key != null) ModelSheet(vm, key, state.models[id].orEmpty(), onDismiss = { browsing = null })
    }
}

@Composable
private fun ProxyCard(vm: MainViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val running by vm.app.proxyRunning.collectAsStateWithLifecycle()
    val error by vm.app.proxyError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val url = "http://127.0.0.1:${state.port}/v1"
    // Proxy tetap dimulai walau izin notifikasi ditolak.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ProxyService.start(context) }

    MiruCard("Proxy Lokal") {
        SwitchRow(if (running) "Berjalan di $url" else "Mati", running) { on ->
            if (!on) ProxyService.stop(context)
            else if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else ProxyService.start(context)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text("Di aplikasi light novel, isi Base URL dan pakai token ini sebagai API key.", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { copyText(context, url); vm.message = "Base URL disalin" }) { Text("Copy Base URL") }
            OutlinedButton(onClick = { copyText(context, state.token); vm.message = "Token disalin" }) { Text("Copy Token") }
        }
    }
}

@Composable
private fun KeyDialog(existing: ApiKey?, onSave: (ApiKey) -> Unit, onDismiss: () -> Unit) {
    var provider by remember { mutableStateOf(existing?.provider ?: ProviderType.GEMINI) }
    var secret by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var identifier by remember { mutableStateOf(existing?.identifier ?: "") }
    var baseUrl by remember { mutableStateOf(existing?.baseUrl ?: "") }
    var advanced by remember { mutableStateOf(existing?.advanced ?: "") }
    var enabled by remember { mutableStateOf(existing?.enabled ?: true) }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        val newSecret = secret.trim()
        // Key lama tidak boleh terkirim ke host lain tanpa diketik ulang.
        val hostChanged = existing != null && (existing.provider != provider || existing.baseUrl.trim() != baseUrl.trim())
        val finalSecret = newSecret.ifEmpty { if (hostChanged) "" else existing?.secret ?: "" }
        val url = baseUrl.trim().ifEmpty { provider.defaultBaseUrl }
        error = when {
            finalSecret.isEmpty() && provider != ProviderType.CUSTOM ->
                if (hostChanged) "Provider/Base URL berubah, masukkan ulang API key" else "API key wajib diisi"
            finalSecret.any { it.isWhitespace() } -> "API key tidak boleh mengandung spasi"
            url.isEmpty() -> "Base URL wajib untuk provider Custom"
            validateBaseUrl(url) != null -> validateBaseUrl(url)
            runCatching { Advanced.parse(advanced) }.isFailure -> "Advanced Input harus JSON {\"headers\":{},\"body\":{}}"
            else -> null
        }
        if (error != null) return
        onSave(ApiKey(existing?.id ?: UUID.randomUUID().toString(), provider, identifier.trim().ifEmpty { provider.label },
            finalSecret, baseUrl.trim(), advanced.trim(), enabled))
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add API Key" else "Edit API Key") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Picker("Provider", provider.label, ProviderType.entries.map { it.label }) { label ->
                    provider = ProviderType.entries.first { it.label == label }
                }
                OutlinedTextField(
                    value = secret, onValueChange = { secret = it }, singleLine = true,
                    label = { Text(if (existing == null) "API Key" else "API Key (kosong = tetap)") },
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = { TextButton(onClick = { show = !show }) { Text(if (show) "Hide" else "Show") } },
                )
                OutlinedTextField(identifier, { identifier = it.take(40) }, label = { Text("Identifier (opsional)") }, singleLine = true)
                OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text("Base URL (opsional)") }, singleLine = true,
                    placeholder = { Text(provider.defaultBaseUrl.ifEmpty { "https://host/v1" }) })
                OutlinedTextField(advanced, { advanced = it }, label = { Text("Advanced Input JSON (opsional)") }, minLines = 2)
                SwitchRow("Active", enabled) { enabled = it }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = ::save) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ModelSheet(vm: MainViewModel, key: ApiKey, models: List<ModelInfo>, onDismiss: () -> Unit) {
    var filter by remember { mutableStateOf<Pricing?>(null) }
    var query by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf("") }
    val shown = models.filter { (filter == null || it.pricing == filter) && (query.isBlank() || it.id.contains(query.trim(), true)) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 600.dp), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Models · ${key.identifier}", style = MaterialTheme.typography.titleLarge)
                    // Snackbar tertutup oleh sheet, jadi pesan ditampilkan di sini juga.
                    vm.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    Button(onClick = { vm.fetchModels(key) }, enabled = vm.loadingKey != key.id) {
                        Text(if (vm.loadingKey == key.id) "Mengambil…" else "Fetch / Refresh Models")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("All" to null, "Free" to Pricing.FREE, "Paid" to Pricing.PAID).forEach { (label, value) ->
                            FilterChip(selected = filter == value, onClick = { filter = value }, label = { Text(label) })
                        }
                    }
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Cari model") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(manual, { manual = it }, Modifier.weight(1f), label = { Text("Atau ketik ID model") }, singleLine = true)
                        TextButton(enabled = manual.isNotBlank(), onClick = {
                            val added = ModelInfo(manual.trim(), manual.trim(), Pricing.UNKNOWN)
                            vm.app.repo.update { it.copy(models = it.models + (key.id to (models.filterNot { m -> m.id == added.id } + added))) }
                            manual = ""
                        }) { Text("Tambah") }
                    }
                }
            }
            items(shown, key = { it.id }) { model ->
                val ref = ModelRef(key.id, model.id)
                val status = vm.availability[ref.id] ?: Availability.UNKNOWN
                Column(Modifier.fillMaxWidth()) {
                    HorizontalDivider()
                    Text(model.name, fontWeight = FontWeight.SemiBold)
                    Text("${key.provider.label} · ${model.pricing.name.lowercase().replaceFirstChar { it.uppercase() }} · ${status.label}",
                        color = if (status == Availability.ONLINE) SuccessColor else if (status == Availability.OFFLINE) FailedColor else MaterialTheme.colorScheme.onSurfaceVariant)
                    if (model.description.isNotBlank()) Text(model.description.take(180), style = MaterialTheme.typography.bodySmall)
                    FlowRow {
                        TextButton(onClick = { vm.checkModel(key, model.id) }, enabled = status != Availability.CHECKING) { Text("Check") }
                        TextButton(onClick = { vm.setPrimary(ref); vm.message = "${model.id} jadi Primary" }) { Text("Set Primary") }
                        TextButton(onClick = { vm.addFallback(ref); vm.message = "${model.id} ditambahkan ke fallback" }) { Text("+ Fallback") }
                    }
                }
            }
        }
    }
}
