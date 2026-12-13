package com.example.waaibridge

object Diagnostics {
    /** Sab kuch check karke saaf lines wapas deta hai. Background thread par chalayein. */
    fun run(store: SettingsStore): List<String> {
        val out = mutableListOf<String>()

        // 1) WhatsApp
        if (store.waToken.isBlank() || store.waPhoneId.isBlank()) {
            out += "❌ WhatsApp: token ya Phone Number ID khali hai (WhatsApp tab)."
        } else {
            runCatching { WhatsAppClient(store.waToken, store.waPhoneId).phoneInfo() }
                .onSuccess { out += "✅ WhatsApp token theek hai — $it" }
                .onFailure {
                    out += "❌ WhatsApp: ${it.message}"
                    out += "   Hint: temporary token 24 ghante mein expire hota hai; System User se permanent token banayein. Phone Number ID bhi check karein."
                }
        }

        // 2) AI
        val p = store.providerEnum()
        runCatching {
            AiFactory.create(store).reply("", emptyList(), UserInput("Sirf ek lafz likhein: OK", emptyList()))
        }.onSuccess { out += "✅ ${p.label} chal raha hai (jawab: ${it.take(30)})" }
            .onFailure { out += "❌ ${p.label}: ${it.message}" }

        // 3) Connection
        if (store.mode == "RELAY") {
            if (!store.relayUrl.startsWith("https://")) {
                out += "❌ Relay URL set nahi (Connect tab)."
            } else {
                runCatching { RelayClient(store.relayUrl, store.relaySecret).status() }
                    .onSuccess { st ->
                        val now = st.optLong("now", 0L)
                        val hit = st.optLong("lastHit", 0L)
                        val poll = st.optLong("lastPoll", 0L)
                        out += "✅ Relay jawab de raha hai (queue mein ${st.optInt("queued")} message)"
                        if (hit == 0L) {
                            out += "⚠️ Meta ne abhi tak relay ko koi webhook NAHI bheja."
                            out += "   Meta → WhatsApp → Configuration mein Callback URL + Verify token dobara check karein, 'messages' Subscribe karein, aur WhatsApp tab mein WABA ID daal kar 'Webhook subscribe karein' dabayein."
                        } else {
                            out += "✅ Meta ka aakhri webhook ${(now - hit) / 1000} second pehle aaya"
                        }
                        if (BotState.running.value) {
                            if (poll == 0L || now - poll > 20_000) out += "⚠️ Bot relay se poll nahi kar raha — Bot Stop/Start karke dekhein."
                            else out += "✅ Bot relay se message utha raha hai"
                        }
                    }
                    .onFailure { out += "❌ Relay: ${it.message}" }
            }
        } else {
            out += if (store.publicUrl.startsWith("https://"))
                "ℹ️ Local mode: Meta ko ${store.publicUrl.trimEnd('/')}/webhook par bhejna hoga; tunnel chalta rehna chahiye."
            else "⚠️ Local mode mein Public HTTPS URL (tunnel) set nahi."
        }

        // 4) Service
        out += if (BotState.running.value) "✅ Bot service chal rahi hai"
        else "❌ Bot Start nahi hai — Home par 'Bot Start karein' dabayein."
        return out
    }
}
