package com.ranarth.miruproxy

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.ranarth.miruproxy.core.ApiKey
import com.ranarth.miruproxy.core.AppConfig
import com.ranarth.miruproxy.core.BindMode
import com.ranarth.miruproxy.core.DEFAULT_PORT
import com.ranarth.miruproxy.core.isValidPort
import com.ranarth.miruproxy.core.ModelInfo
import com.ranarth.miruproxy.core.ProviderType
import com.ranarth.miruproxy.core.RouteConfig
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.dataStore by preferencesDataStore("miruproxy")

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

data class AppState(
    val config: AppConfig = AppConfig(),
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val port: Int = DEFAULT_PORT,
    /** Automatic Port Selection: port pilihan -> 8788..8799 -> ephemeral. */
    val autoPort: Boolean = true,
    val mode: BindMode = BindMode.LOCAL,
    val lang: Lang = Lang.ID,
    val token: String = "",
    val models: Map<String, List<ModelInfo>> = emptyMap(),
)

private data class StoredKey(
    val id: String = "", val provider: String = "", val identifier: String = "", val secret: String = "",
    val baseUrl: String = "", val advanced: String = "", val enabled: Boolean = true,
)

private data class Stored(
    val keys: List<StoredKey> = emptyList(),
    val route: RouteConfig = RouteConfig(),
    val theme: String = "SYSTEM",
    val port: Int = DEFAULT_PORT,
    val autoPort: Boolean? = null,
    val mode: String = "LOCAL",
    val lang: String = "",
    val token: String = "",
    val models: Map<String, List<ModelInfo>> = emptyMap(),
)

private fun newToken(): String {
    val bytes = ByteArray(18).also { SecureRandom().nextBytes(it) }
    return "miru-" + bytes.joinToString("") { "%02x".format(it) }
}

class ConfigRepository(private val context: Context) {
    private val gson = Gson()
    private val prefKey = stringPreferencesKey("state")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state

    init {
        // File kecil; dimuat sekali agar service proxy tidak pernah melihat konfigurasi kosong.
        runBlocking(Dispatchers.IO) {
            val raw = context.dataStore.data.first()[prefKey]
            val stored = raw?.let { runCatching { gson.fromJson(it, Stored::class.java) }.getOrNull() } ?: Stored()
            val keys = stored.keys.mapNotNull { k ->
                val provider = ProviderType.entries.firstOrNull { it.name == k.provider } ?: return@mapNotNull null
                ApiKey(k.id, provider, k.identifier, SecureStore.decrypt(k.secret), k.baseUrl,
                    SecureStore.decrypt(k.advanced), k.enabled)
            }
            _state.value = AppState(
                config = AppConfig(keys, stored.route),
                theme = ThemeMode.entries.firstOrNull { it.name == stored.theme } ?: ThemeMode.SYSTEM,
                port = stored.port.takeIf(::isValidPort) ?: DEFAULT_PORT,
                autoPort = stored.autoPort ?: true,
                mode = BindMode.entries.firstOrNull { it.name == stored.mode } ?: BindMode.LOCAL,
                lang = Lang.entries.firstOrNull { it.name == stored.lang } ?: Lang.ofDevice(),
                token = SecureStore.decrypt(stored.token).ifEmpty { newToken() },
                models = stored.models,
            )
        }
        update { it }
    }

    fun update(change: (AppState) -> AppState) {
        I18n.lang = _state.updateAndGet(change).lang
        scope.launch {
            writeLock.withLock {
                val s = _state.value
                val stored = Stored(
                    keys = s.config.keys.map {
                        StoredKey(it.id, it.provider.name, it.identifier, SecureStore.encrypt(it.secret), it.baseUrl,
                            SecureStore.encrypt(it.advanced), it.enabled)
                    },
                    route = s.config.route,
                    theme = s.theme.name,
                    port = s.port,
                    autoPort = s.autoPort,
                    mode = s.mode.name,
                    lang = s.lang.name,
                    token = SecureStore.encrypt(s.token),
                    models = s.models,
                )
                context.dataStore.edit { it[prefKey] = gson.toJson(stored) }
            }
        }
    }

    fun reset() = update { AppState(token = newToken(), lang = it.lang) }
}
