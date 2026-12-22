package com.ranarth.miruproxy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlin.concurrent.thread

/** Menjaga server loopback tetap hidup saat pengguna berpindah ke aplikasi light novel. */
class ProxyService : Service() {
    private val app get() = application as MiruApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val port = app.repo.state.value.port
        val type = if (android.os.Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 1, notification(port), type)
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        thread {
            runCatching { app.server.start(port) }
                .onSuccess { app.proxyRunning.value = true; app.proxyError.value = null }
                .onFailure {
                    app.proxyRunning.value = false
                    app.proxyError.value = "Gagal membuka port $port: ${it.message}"
                    stopSelf()
                }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        app.server.stop()
        app.proxyRunning.value = false
        super.onDestroy()
    }

    private fun notification(port: Int): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Proxy lokal", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, ProxyService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_book)
            .setContentTitle("MiruProxy aktif")
            .setContentText("http://127.0.0.1:$port/v1")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "Stop", stop)
            .build()
    }

    companion object {
        private const val CHANNEL = "proxy"
        private const val ACTION_STOP = "com.ranarth.miruproxy.STOP"
        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, ProxyService::class.java))
        fun stop(context: Context) { context.stopService(Intent(context, ProxyService::class.java)) }
    }
}
