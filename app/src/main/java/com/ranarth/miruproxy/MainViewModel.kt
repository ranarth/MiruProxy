package com.ranarth.miruproxy

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ranarth.miruproxy.core.ApiKey
import com.ranarth.miruproxy.core.CancelToken
import com.ranarth.miruproxy.core.EngineResult
import com.ranarth.miruproxy.core.LogEntry
import com.ranarth.miruproxy.core.ModelRef
import com.ranarth.miruproxy.core.ProviderAdapter
import com.ranarth.miruproxy.core.RouteConfig
import com.ranarth.miruproxy.core.Translation
import com.ranarth.miruproxy.core.redact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Availability(val label: String) { ONLINE("Online"), OFFLINE("Offline"), UNKNOWN("Unknown"), CHECKING("Checking") }

class MainViewModel(application: Application) : AndroidViewModel(application) {
    val app = application as MiruApp
    val state = app.repo.state
    val logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val availability = mutableStateMapOf<String, Availability>()
    var message by mutableStateOf<String?>(null)
    var loadingKey by mutableStateOf<String?>(null)
        private set

    // State halaman cURL disimpan di ViewModel agar tidak hilang saat pindah tab.
    var input by mutableStateOf("I hope you break a leg in your performance!")
    var source by mutableStateOf("English")
    var target by mutableStateOf("Indonesian")
    var result by mutableStateOf<EngineResult?>(null)
        private set
    var running by mutableStateOf(false)
        private set
    private var cancel: CancelToken? = null

    init { app.logs.observe { logs.value = it } }

    fun saveKey(key: ApiKey) = app.repo.update { s ->
        val keys = if (s.config.keys.any { it.id == key.id }) s.config.keys.map { if (it.id == key.id) key else it }
        else s.config.keys + key
        s.copy(config = s.config.copy(keys = keys))
    }

    fun deleteKey(id: String) = app.repo.update { s ->
        val route = s.config.route
        s.copy(
            config = s.config.copy(
                keys = s.config.keys.filterNot { it.id == id },
                route = route.copy(
                    primary = route.primary?.takeIf { it.keyId != id },
                    fallbacks = route.fallbacks.filterNot { it.keyId == id },
                ),
            ),
            models = s.models - id,
        )
    }

    fun route(change: (RouteConfig) -> RouteConfig) =
        app.repo.update { it.copy(config = it.config.copy(route = change(it.config.route))) }

    fun setPrimary(ref: ModelRef) = route { it.copy(primary = ref, fallbacks = it.fallbacks - ref) }
    fun addFallback(ref: ModelRef) = route { if (ref == it.primary || ref in it.fallbacks) it else it.copy(fallbacks = it.fallbacks + ref) }
    fun removeFallback(ref: ModelRef) = route { it.copy(fallbacks = it.fallbacks - ref) }
    fun moveFallback(index: Int, delta: Int) = route {
        val list = it.fallbacks.toMutableList()
        val to = index + delta
        if (index in list.indices && to in list.indices) list.add(to, list.removeAt(index))
        it.copy(fallbacks = list)
    }

    fun fetchModels(key: ApiKey) {
        loadingKey = key.id
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val adapter = ProviderAdapter.of(key.provider)
                    val response = app.transport.send(adapter.listModelsRequest(key), 30_000, null)
                    check(response.status in 200..299) { "HTTP ${response.status}: ${response.body.take(200)}" }
                    adapter.parseModels(response.body)
                }
            }
            outcome.onSuccess { list ->
                app.repo.update { it.copy(models = it.models + (key.id to list)) }
                message = "${list.size} model ditemukan"
            }.onFailure { message = redact("Gagal mengambil model: ${it.message}", listOf(key.secret)) }
            loadingKey = null
        }
    }

    /** Mengirim request sangat kecil; tetap memakai sedikit kuota provider. */
    fun checkModel(key: ApiKey, model: String) {
        val ref = ModelRef(key.id, model)
        availability[ref.id] = Availability.CHECKING
        viewModelScope.launch {
            availability[ref.id] = withContext(Dispatchers.IO) {
                runCatching {
                    val request = ProviderAdapter.of(key.provider)
                        .chatRequest(key, model, Translation.payload("Hi", "English", "Indonesian"))
                    val status = app.transport.send(request, state.value.config.route.timeoutFor(ref) * 1000L, null).status
                    when (status) {
                        in 200..299 -> Availability.ONLINE
                        429 -> Availability.UNKNOWN
                        else -> Availability.OFFLINE
                    }
                }.getOrDefault(Availability.OFFLINE)
            }
        }
    }

    fun runTest() {
        if (running) return
        if (input.isBlank()) { message = "Teks masih kosong"; return }
        if (input.length > 20_000) { message = "Teks terlalu panjang (maks 20.000 karakter)"; return }
        val token = CancelToken()
        cancel = token
        running = true
        result = null
        val payload = Translation.payload(input, source, target)
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { app.engine.execute(payload, "cURL test", token) } }
            outcome.onSuccess { result = it }.onFailure { message = "Gagal: ${it.javaClass.simpleName}" }
            running = false
        }
    }

    fun cancelTest() {
        val token = cancel ?: return
        viewModelScope.launch(Dispatchers.IO) { token.cancel() }
    }

    fun clearLogs() { viewModelScope.launch(Dispatchers.IO) { app.logs.clear() } }
    fun clearCache() { viewModelScope.launch(Dispatchers.IO) { app.cache.clear() }; message = "Cache dihapus" }

    fun reset() {
        ProxyService.stop(app)
        app.repo.reset()
        availability.clear()
        result = null
        clearCache()
        message = "Konfigurasi direset"
    }

    override fun onCleared() { cancel?.cancel() }
}
