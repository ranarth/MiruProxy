package com.ranarth.miruproxy

import android.app.Application
import com.ranarth.miruproxy.core.CacheManager
import com.ranarth.miruproxy.core.LogStore
import com.ranarth.miruproxy.core.ProxyServer
import com.ranarth.miruproxy.core.RequestEngine
import com.ranarth.miruproxy.core.UrlConnectionTransport
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

/** Satu instance engine, cache, dan log dipakai bersama oleh UI dan service proxy. */
class MiruApp : Application() {
    lateinit var repo: ConfigRepository
    lateinit var cache: CacheManager
    lateinit var logs: LogStore
    lateinit var engine: RequestEngine
    lateinit var server: ProxyServer
    val transport = UrlConnectionTransport()
    val proxyRunning = MutableStateFlow(false)
    val proxyError = MutableStateFlow<String?>(null)

    override fun onCreate() {
        super.onCreate()
        repo = ConfigRepository(this)
        cache = CacheManager(File(cacheDir, "translations.json"))
        logs = LogStore(File(filesDir, "logs.jsonl"))
        engine = RequestEngine(transport, cache, logs, { repo.state.value.config })
        server = ProxyServer(engine, { repo.state.value.config }, { repo.state.value.token })
    }
}
