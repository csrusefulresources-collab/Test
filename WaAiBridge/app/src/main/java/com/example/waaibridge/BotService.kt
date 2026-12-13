package com.example.waaibridge

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException

class BotService : Service() {
    private var server: WebhookServer? = null
    private var pollJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val store = SettingsStore(applicationContext)
        goForeground(store.mode)
        start(store)
        return START_STICKY
    }

    private fun goForeground(mode: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Bot status", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(
            this, 1, Intent(this, BotService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, CH)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle("WA AI Bridge chal raha hai")
            .setContentText(if (mode == "RELAY") "Relay se WhatsApp messages le raha hai" else "Local webhook server chal raha hai")
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 1, n, type)
    }

    private fun start(store: SettingsStore) {
        if (server != null || pollJob != null) return
        val processor = MessageProcessor(store)
        if (store.mode == "RELAY") startRelay(store, processor) else startLocal(store, processor)
    }

    private fun acquireWake() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "waaibridge:bot").apply { acquire() }
    }

    private fun startRelay(store: SettingsStore, processor: MessageProcessor) {
        if (!store.relayUrl.startsWith("https://") || store.relaySecret.isBlank()) {
            LogStore.add("❌ Relay URL/secret set nahi (Connect tab)")
            stopSelf()
            return
        }
        val relay = RelayClient(store.relayUrl, store.relaySecret)
        acquireWake()
        BotState.running.value = true
        LogStore.add("🔄 Relay polling shuru")
        pollJob = scope.launch {
            var fails = 0
            while (isActive) {
                try {
                    val items = relay.poll()
                    if (fails > 0) { LogStore.add("✅ Relay wapas connect ho gaya"); fails = 0 }
                    if (items.isNotEmpty()) {
                        LogStore.add("📥 Relay se ${items.size} webhook mila")
                        items.forEach { it.payload?.let { p -> processor.handle(p, scope) } }
                        relay.ack(items.map { it.id })
                    }
                    delay(2000)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    fails++
                    if (fails == 1 || fails % 15 == 0) LogStore.add("⚠️ Relay error: ${e.message?.take(150)}")
                    delay(minOf(30000L, 2000L * fails))
                }
            }
        }
    }

    private fun startLocal(store: SettingsStore, processor: MessageProcessor) {
        val port = store.port.toIntOrNull() ?: 8080
        val s = WebhookServer(port, store.verifyToken) { payload ->
            LogStore.add("📥 Webhook mila")
            processor.handle(payload, scope)
        }
        try {
            s.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
            server = s
            acquireWake()
            BotState.running.value = true
            LogStore.add("🚀 Local server chalu — port $port")
        } catch (e: IOException) {
            LogStore.add("❌ Server start nahi hua: ${e.message}")
            stopSelf()
        }
    }

    override fun onDestroy() {
        pollJob?.cancel(); pollJob = null
        server?.stop(); server = null
        wakeLock?.let { if (it.isHeld) it.release() }
        scope.cancel()
        BotState.running.value = false
        LogStore.add("⏹ Bot band")
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.waaibridge.STOP"
        private const val CH = "bot_status"
    }
}
