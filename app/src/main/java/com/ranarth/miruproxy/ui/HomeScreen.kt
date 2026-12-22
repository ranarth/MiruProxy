package com.ranarth.miruproxy.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.res.painterResource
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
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
import com.ranarth.miruproxy.R
import com.ranarth.miruproxy.localize
import com.ranarth.miruproxy.tr
import com.ranarth.miruproxy.MainViewModel
import com.ranarth.miruproxy.ProxyService
import com.ranarth.miruproxy.core.Advanced
import com.ranarth.miruproxy.core.ApiKey
import com.ranarth.miruproxy.core.AppConfig
import com.ranarth.miruproxy.core.BindMode
import com.ranarth.miruproxy.core.Endpoint
import com.ranarth.miruproxy.core.ModelInfo
import com.ranarth.miruproxy.core.ModelRef
import com.ranarth.miruproxy.core.Pricing
import com.ranarth.miruproxy.core.ProviderType
import com.ranarth.miruproxy.core.validateBaseUrl
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private fun AppConfig.describe(ref: ModelRef): String {
    val key = key(ref.keyId) ?: return "${ref.model} ${tr("(key dihapus)", "(key deleted)")}"
    return "${ref.model} · ${key.identifier}" + if (key.enabled) "" else tr(" (nonaktif)", " (disabled)")
}

/** Dipakai Beranda dan Pengaturan: IP LAN diperiksa ulang tiap beberapa detik. */
@Composable
fun rememberEndpoint(vm: MainViewModel, mode: BindMode, port: Int): Endpoint? {
    val endpoint by produceState<Endpoint?>(null, mode, port) {
        while (true) {
            value = withContext(Dispatchers.IO) { vm.app.endpoint() }
            delay(5_000)
        }
    }
    return endpoint
}

private enum class PickTarget { PRIMARY, FALLBACK }

@Composable
fun HomeScreen(vm: MainViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<ApiKey?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ApiKey?>(null) }
    var picking by remember { mutableStateOf<PickTarget?>(null) }
    var pickerKey by remember { mutableStateOf<String?>(null) }
    val config = state.config
    val route = config.route
    val usable = config.keys.filter { it.enabled }

    fun openPicker(target: PickTarget) {
        val key = usable.firstOrNull { it.id == pickerKey } ?: usable.firstOrNull() ?: return
        pickerKey = key.id
        picking = target
        if (state.models[key.id].isNullOrEmpty()) vm.fetchModels(key)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(72.dp))
                    Column {
                        Text("MiruProxy", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(tr("Proxy API AI untuk terjemahan light novel ✨", "AI API Proxy for Light Novel Translation ✨"),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                ReadingIllustration()
            }
        }
        item {
            MiruCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🔑 API Keys", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    FilledTonalButton(onClick = { adding = true }) { Text(tr("+ Tambah", "+ Add")) }
                }
                if (config.keys.isEmpty()) Text(tr("Belum ada API key. Mulai dari sini.", "No API key yet. Start here."))
                config.keys.forEach { key ->
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().clickable { editing = key }, verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                            Text(key.provider.label.take(1), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(key.identifier, fontWeight = FontWeight.SemiBold)
                            Text(key.masked, fontFamily = MonoFont, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            StatusBadge(
                                if (key.enabled) tr("Aktif", "Active") else tr("Nonaktif", "Disabled"),
                                container = if (key.enabled) SuccessContainer else MaterialTheme.colorScheme.errorContainer,
                                content = if (key.enabled) OnSuccessContainer else MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        IconButton(onClick = { deleting = key }) { Icon(Icons.Filled.Delete, tr("Hapus", "Delete"), tint = MaterialTheme.colorScheme.error) }
                        MiruSwitch(checked = key.enabled, onCheckedChange = { vm.saveKey(key.copy(enabled = it)) })
                    }
                }
            }
        }
        item { EndpointCard(vm, hasKey = usable.isNotEmpty()) }
        item {
            MiruCard("Primary Model") {
                val primary = route.primary
                if (primary == null) Text(tr("Belum dipilih.", "Not selected."))
                else Text("● ${config.describe(primary)}", fontFamily = MonoFont, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Button(onClick = { openPicker(PickTarget.PRIMARY) }, enabled = usable.isNotEmpty()) { Text(tr("🔍 Pilih Model", "🔍 Choose Model")) }
                if (usable.isEmpty()) Text(tr("Tambahkan API key dulu.", "Add an API key first."), style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            MiruCard("Fallback Models") {
                SwitchRow(tr("Aktifkan fallback", "Enable fallback"), route.fallbackEnabled) { on -> vm.route { it.copy(fallbackEnabled = on) } }
                if (route.fallbacks.isEmpty()) Text(tr("Belum ada model cadangan.", "No backup model yet."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                route.fallbacks.forEachIndexed { i, ref ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}. ${config.describe(ref)}", Modifier.weight(1f), fontFamily = MonoFont, style = MaterialTheme.typography.bodyMedium)
                        IconButton(enabled = i > 0, onClick = { vm.moveFallback(i, -1) }) { Icon(Icons.Filled.KeyboardArrowUp, tr("Naikkan", "Move up")) }
                        IconButton(enabled = i < route.fallbacks.lastIndex, onClick = { vm.moveFallback(i, 1) }) { Icon(Icons.Filled.KeyboardArrowDown, tr("Turunkan", "Move down")) }
                        IconButton(onClick = { vm.removeFallback(ref) }) { Icon(Icons.Filled.Close, tr("Hapus", "Remove")) }
                    }
                }
                Button(onClick = { openPicker(PickTarget.FALLBACK) }, enabled = usable.isNotEmpty()) { Text(tr("🔍 Tambah Model", "🔍 Add Model")) }
            }
        }
    }

    if (adding || editing != null) {
        KeyDialog(editing, onSave = { vm.saveKey(it) }, onDismiss = { adding = false; editing = null })
    }
    deleting?.let { key ->
        ConfirmDialog(tr("Hapus API Key?", "Delete API Key?"),
            tr("Hapus ${key.identifier}? Modelnya juga dilepas dari Primary/Fallback.", "Delete ${key.identifier}? Its models are also removed from Primary/Fallback."),
            tr("Hapus", "Delete"), onConfirm = { vm.deleteKey(key.id) }, onDismiss = { deleting = null })
    }
    val target = picking
    val key = usable.firstOrNull { it.id == pickerKey }
    if (target != null && key != null) {
        ModelSheet(vm, usable, key, target, state.models[key.id].orEmpty(),
            onKey = { next -> pickerKey = next.id; if (state.models[next.id].isNullOrEmpty()) vm.fetchModels(next) },
            onDismiss = { picking = null })
    }
}

@Composable
private fun EndpointCard(vm: MainViewModel, hasKey: Boolean) {
    val state by vm.state.collectAsStateWithLifecycle()
    val running by vm.app.proxyRunning.collectAsStateWithLifecycle()
    val error by vm.app.proxyError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val endpoint = rememberEndpoint(vm, state.mode, state.port)
    // Proxy tetap dimulai walau izin notifikasi ditolak.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ProxyService.start(context) }

    // Key terakhir dihapus atau dimatikan saat proxy berjalan.
    LaunchedEffect(hasKey, running) { if (!hasKey && running) ProxyService.stop(context) }

    LaunchedEffect(state.lang) { if (vm.app.proxyRunning.value) ProxyService.start(context) }

    MiruCard(tr("Endpoint kamu", "Your Endpoint")) {
        Text(endpoint?.displayUrl ?: "…", fontFamily = MonoFont, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.titleLarge)
        Button(enabled = endpoint != null, modifier = Modifier.fillMaxWidth(), onClick = {
            copyText(context, endpoint!!.displayUrl); vm.message = tr("Endpoint disalin", "Endpoint copied")
        }) { Text("Copy Endpoint") }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
            copyText(context, state.token); vm.message = tr("Token disalin", "Token copied")
        }) { Text(tr("Copy Token (isi sebagai API key)", "Copy Token (use as API key)")) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (running) tr("Proxy aktif", "Proxy is running") else tr("Start Proxy (mati)", "Start Proxy (off)"), Modifier.weight(1f))
            MiruSwitch(checked = running, enabled = hasKey || running, onCheckedChange = { on ->
                if (!on) ProxyService.stop(context)
                else if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else ProxyService.start(context)
            })
        }
        if (!hasKey) Text(tr("Isi API Key dulu untuk menyalakan proxy.", "Add an API Key first to start the proxy."), color = FailedColor)
        EndpointWarnings(endpoint)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
fun EndpointWarnings(endpoint: Endpoint?) {
    if (endpoint == null || !endpoint.shareableWithOtherDevices) return
    if (endpoint.lanIpMissing) {
        Text(tr("IP Wi-Fi tidak terdeteksi. Cek sambungan Wi-Fi.", "Wi-Fi IP not detected. Check your Wi-Fi connection."), color = TimeoutColor)
    }
    Text(tr("Mode LAN: perangkat lain di Wi-Fi yang sama bisa menjangkau alamat ini, dan lalu lintasnya tidak dienkripsi. Jangan bagikan token, dan jangan pakai di Wi-Fi umum.",
        "LAN mode: other devices on the same Wi-Fi can reach this address, and traffic is not encrypted. Do not share the token or use this on public Wi-Fi."),
        style = MaterialTheme.typography.bodySmall, color = TimeoutColor)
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
                if (hostChanged) tr("Provider/Base URL berubah, masukkan ulang API key", "Provider/Base URL changed, enter the API key again") else tr("API key wajib diisi", "API key is required")
            finalSecret.any { it.isWhitespace() } -> tr("API key tidak boleh mengandung spasi", "API key must not contain spaces")
            url.isEmpty() -> tr("Base URL wajib untuk provider Custom", "Base URL is required for Custom")
            validateBaseUrl(url) != null -> localize(validateBaseUrl(url)!!)
            runCatching { Advanced.parse(advanced) }.isFailure -> tr("Advanced Input harus JSON", "Advanced Input must be JSON") + " {\"headers\":{},\"body\":{}}"
            else -> null
        }
        if (error != null) return
        onSave(ApiKey(existing?.id ?: UUID.randomUUID().toString(), provider, identifier.trim().ifEmpty { provider.label },
            finalSecret, baseUrl.trim(), advanced.trim(), enabled))
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        title = { Text(if (existing == null) tr("Tambah API Key", "Add API Key") else tr("Ubah API Key", "Edit API Key"), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Picker("Provider", provider.label, ProviderType.entries.map { it.label }) { label ->
                    provider = ProviderType.entries.first { it.label == label }
                }
                MiruTextField(
                    value = secret, onValueChange = { secret = it }, singleLine = true,
                    label = { Text(if (existing == null) "API Key" else tr("API Key (kosong = tetap)", "API Key (empty = keep)")) },
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFont),
                    trailingIcon = { TextButton(onClick = { show = !show }) { Text(if (show) tr("Sembunyi", "Hide") else tr("Lihat", "Show")) } },
                )
                MiruTextField(identifier, { identifier = it.take(40) }, label = { Text(tr("Identifier (opsional)", "Identifier (optional)")) }, singleLine = true)
                MiruTextField(baseUrl, { baseUrl = it }, label = { Text(tr("Base URL (opsional)", "Base URL (optional)")) }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFont),
                    placeholder = { Text(provider.defaultBaseUrl.ifEmpty { "https://host/v1" }) })
                MiruTextField(advanced, { advanced = it }, label = { Text(tr("Advanced Input JSON (opsional)", "Advanced Input JSON (optional)")) }, minLines = 2,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFont))
                SwitchRow(tr("Aktif", "Active"), enabled) { enabled = it }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = ::save) { Text(tr("Simpan", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Batal", "Cancel")) } },
    )
}

@Composable
private fun ModelSheet(
    vm: MainViewModel,
    keys: List<ApiKey>,
    key: ApiKey,
    target: PickTarget,
    models: List<ModelInfo>,
    onKey: (ApiKey) -> Unit,
    onDismiss: () -> Unit,
) {
    var filter by remember { mutableStateOf<Pricing?>(null) }
    var query by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf("") }
    val shown = models.filter { (filter == null || it.pricing == filter) && (query.isBlank() || it.id.contains(query.trim(), true)) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 600.dp), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (target == PickTarget.PRIMARY) tr("Pilih Primary Model", "Choose Primary Model") else tr("Tambah Fallback Model", "Add Fallback Model"),
                        style = MaterialTheme.typography.titleLarge)
                    Picker("API Key", "${key.identifier} (${key.provider.label})", keys.map { "${keys.indexOf(it) + 1}. ${it.identifier} (${it.provider.label})" }) { label ->
                        keys.getOrNull(label.substringBefore('.').toInt() - 1)?.let(onKey)
                    }
                    // Snackbar tertutup oleh sheet, jadi pesan ditampilkan di sini juga.
                    vm.message?.let { Text(localize(it), color = MaterialTheme.colorScheme.primary) }
                    Button(onClick = { vm.fetchModels(key) }, enabled = vm.loadingKey != key.id) {
                        Text(if (vm.loadingKey == key.id) tr("Mengambil…", "Fetching…") else tr("Ambil / Segarkan Model", "Fetch / Refresh Models"))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(tr("Semua", "All") to null, tr("Gratis", "Free") to Pricing.FREE, tr("Berbayar", "Paid") to Pricing.PAID).forEach { (label, value) ->
                            FilterChip(
                                selected = filter == value, onClick = { filter = value }, label = { Text(label) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                            )
                        }
                    }
                    MiruTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(tr("Cari model", "Search model")) }, singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFont))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MiruTextField(manual, { manual = it }, Modifier.weight(1f), label = { Text(tr("Atau ketik ID model", "Or type a model ID")) }, singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFont))
                        TextButton(enabled = manual.isNotBlank(), onClick = {
                            val added = ModelInfo(manual.trim(), manual.trim(), Pricing.UNKNOWN)
                            vm.app.repo.update { it.copy(models = it.models + (key.id to (models.filterNot { m -> m.id == added.id } + added))) }
                            manual = ""
                        }) { Text(tr("Tambah", "Add")) }
                    }
                }
            }
            items(shown, key = { it.id }) { model ->
                val ref = ModelRef(key.id, model.id)
                val status = vm.availability[ref.id] ?: Availability.UNKNOWN
                Column(Modifier.fillMaxWidth()) {
                    HorizontalDivider()
                    Text(model.name, fontFamily = MonoFont, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    val price = when (model.pricing) { Pricing.FREE -> tr("Gratis", "Free"); Pricing.PAID -> tr("Berbayar", "Paid"); Pricing.UNKNOWN -> tr("Tidak diketahui", "Unknown") }
                    val health = when (status) { Availability.ONLINE -> "Online"; Availability.OFFLINE -> "Offline"; Availability.CHECKING -> tr("Memeriksa", "Checking"); Availability.UNKNOWN -> tr("Tidak diketahui", "Unknown") }
                    Text("${key.provider.label} · $price · $health",
                        color = if (status == Availability.ONLINE) SuccessColor else if (status == Availability.OFFLINE) FailedColor else MaterialTheme.colorScheme.onSurfaceVariant)
                    if (model.description.isNotBlank()) Text(model.description.take(180), style = MaterialTheme.typography.bodySmall)
                    FlowRow {
                        TextButton(onClick = { vm.checkModel(key, model.id) }, enabled = status != Availability.CHECKING) { Text(tr("Cek", "Check")) }
                        TextButton(onClick = {
                            if (target == PickTarget.PRIMARY) {
                                vm.setPrimary(ref); onDismiss()
                            } else {
                                vm.addFallback(ref); vm.message = tr("${model.id} ditambahkan ke fallback", "${model.id} added to fallback")
                            }
                        }) { Text(if (target == PickTarget.PRIMARY) tr("Pakai", "Use") else tr("+ Tambah", "+ Add")) }
                    }
                }
            }
        }
    }
}
