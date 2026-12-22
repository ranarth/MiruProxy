package com.ranarth.miruproxy

import android.app.Application
import com.ranarth.miruproxy.core.CacheManager
import com.ranarth.miruproxy.core.Endpoint
import com.ranarth.miruproxy.core.UsageCounter
import com.ranarth.miruproxy.core.detectLanIp
import com.ranarth.miruproxy.core.resolveEndpoint
import com.ranarth.miruproxy.core.LogStore
import com.ranarth.miruproxy.core.PortBindReason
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
    lateinit var usage: UsageCounter
    lateinit var engine: RequestEngine
    lateinit var server: ProxyServer
    val transport = UrlConnectionTransport()
    val proxyRunning = MutableStateFlow(false)
    val proxyError = MutableStateFlow<String?>(null)

    /** Port aktual yang terikat saat proxy berjalan (bisa beda dari port pilihan bila fallback). */
    val activePort = MutableStateFlow<Int?>(null)
    val bindReason = MutableStateFlow<PortBindReason?>(null)

    /** Alamat dihitung dari mode dan IP perangkat saat ini, tidak pernah ditulis tetap. */
    fun endpoint(): Endpoint = repo.state.value.let {
        resolveEndpoint(it.mode, activePort.value ?: it.port, detectLanIp())
    }

    override fun onCreate() {
        super.onCreate()
        repo = ConfigRepository(this)
        cache = CacheManager(File(cacheDir, "translations.json"))
        logs = LogStore(File(filesDir, "logs.jsonl"))
        usage = UsageCounter(File(filesDir, "usage.json"))
        engine = RequestEngine(transport, cache, logs, { repo.state.value.config }, usageCounter = usage)
        server = ProxyServer(engine, { repo.state.value.config }, { repo.state.value.token })
    }
}
