package com.example.waaibridge

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Ek button se: IDs dhoondna → Relay deploy → webhook set → subscribe → test → bot start. */
object AutoSetup {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines = _lines.asStateFlow()
    val busy = MutableStateFlow(false)

    private fun log(s: String) {
        _lines.update { it + s }
        LogStore.add(s)
    }

    fun start(ctx: Context, store: SettingsStore) {
        if (busy.value) return
        busy.value = true
        _lines.value = emptyList()
        scope.launch {
            try {
                run(ctx.applicationContext, store)
            } catch (e: Exception) {
                log("❌ ${e.message}")
            } finally {
                busy.value = false
            }
        }
    }

    private fun run(ctx: Context, store: SettingsStore) {
        val provider = store.providerEnum()
        if (store.waToken.isBlank()) { log("❌ Pehle WhatsApp Access Token paste karein."); return }
        if (store.keyFor(provider).isBlank()) { log("❌ ${provider.label} ki API key paste karein."); return }

        // 1) WhatsApp IDs
        if (store.waPhoneId.isBlank() || store.wabaId.isBlank()) {
            log("🔎 WhatsApp ka Phone Number ID khud dhoond raha hoon...")
            try {
                val ids = MetaApi.detect(store.waToken)
                if (store.waPhoneId.isBlank()) store.waPhoneId = ids.phoneId
                if (store.wabaId.isBlank()) store.wabaId = ids.wabaId
                log("✅ Mil gaya: ${ids.display}")
            } catch (e: Exception) {
                log("⚠️ Auto-detect nahi hua: ${e.message}")
            }
        }
        if (store.waPhoneId.isBlank()) {
            log("❌ Phone Number ID nahi mila. Advanced tab → WhatsApp mein khud daalein (Meta API Setup page par likha hota hai), phir dobara dabayein.")
            return
        }
        try {
            log("✅ WhatsApp token theek hai — ${WhatsAppClient(store.waToken, store.waPhoneId).phoneInfo()}")
        } catch (e: Exception) {
            log("❌ WhatsApp token ya Phone Number ID mein masla: ${e.message}")
            return
        }

        // 2) AI
        try {
            AiFactory.create(store).reply("", emptyList(), UserInput("Sirf ek lafz likhein: OK", emptyList()))
            log("✅ ${provider.label} chal raha hai")
        } catch (e: Exception) {
            log("❌ ${provider.label}: ${e.message}")
            return
        }

        // 3) Connection
        val callback: String
        if (store.mode == "RELAY") {
            if (store.cfToken.isNotBlank()) {
                log("☁️ Cloudflare par relay bana raha hoon (1 minute tak lag sakta hai)...")
                try {
                    val js = ctx.assets.open("relay.js").bufferedReader().readText()
                    val name = "wa-relay-" + store.relaySecret.lowercase().filter { it.isLetterOrDigit() }.take(8)
                    store.relayUrl = CloudflareClient(store.cfToken)
                        .deployRelay(js, name, store.cfAccountId) { log(it) }
                } catch (e: Exception) {
                    log("❌ Cloudflare: ${e.message}")
                    log("   Hint: token 'Edit Cloudflare Workers' template se banayein. Phir bhi masla ho to Advanced → Cloudflare Account ID daalein.")
                    return
                }
            } else if (!store.relayUrl.startsWith("https://")) {
                log("❌ Cloudflare token paste karein (relay khud ban jayega), ya Advanced mein Relay URL daalein.")
                return
            }
            val client = RelayClient(store.relayUrl, store.relaySecret)
            var ok = false
            for (i in 1..14) {
                try {
                    client.setup(store.verifyToken)
                    client.status()
                    ok = true
                    break
                } catch (e: Exception) {
                    if (e.message?.contains("claim") == true) throw e
                    if (i == 1) log("⏳ Relay online aa raha hai, intezar...")
                    Thread.sleep(6000)
                }
            }
            if (!ok) {
                log("❌ Relay abhi jawab nahi de raha. 2 minute baad dobara 'Sab kuch khud set karein' dabayein.")
                return
            }
            log("✅ Relay tayyar: ${store.relayUrl}")
            callback = store.relayUrl.trim().trimEnd('/') + "/webhook"
        } else {
            if (!store.publicUrl.startsWith("https://")) {
                log("❌ Local mode ke liye Advanced mein Public HTTPS URL (tunnel) daalein.")
                return
            }
            callback = store.publicUrl.trim().trimEnd('/') + "/webhook"
        }

        // 4) Meta webhook
        if (store.appId.isNotBlank() && store.appSecret.isNotBlank()) {
            try {
                MetaApi.setWebhook(store.appId, store.appSecret, callback, store.verifyToken)
                log("✅ Meta mein webhook khud set ho gaya")
            } catch (e: Exception) {
                log("⚠️ Meta webhook khud set nahi hua: ${e.message}")
                log("   Manual: Meta → WhatsApp → Configuration mein Callback URL aur Verify token (Setup tab ke neeche) paste karein.")
            }
        } else {
            log("ℹ️ Meta App ID/Secret nahi diya, is liye webhook Meta mein ek dafa khud daalna hoga (Setup tab ke neeche copy buttons).")
        }

        // 5) WABA subscribe
        if (store.wabaId.isNotBlank()) {
            try {
                WhatsAppClient(store.waToken, store.waPhoneId).subscribeWaba(store.wabaId)
                log("✅ Messages ke liye subscribe ho gaya")
            } catch (e: Exception) {
                log("⚠️ Subscribe nahi hua: ${e.message}")
            }
        }

        // 6) Bot start
        val i = Intent(ctx, BotService::class.java)
        if (BotState.running.value) {
            ctx.stopService(i)
            Thread.sleep(800)
        }
        ContextCompat.startForegroundService(ctx, i)
        log("🎉 Bot chal gaya! Ab WhatsApp se apne business number ko message karein.")
    }
}
