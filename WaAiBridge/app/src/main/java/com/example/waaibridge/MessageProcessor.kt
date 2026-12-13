package com.example.waaibridge

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

class MessageProcessor(private val store: SettingsStore) {
    private val histories = ConcurrentHashMap<String, MutableList<Turn>>()
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val seen: MutableSet<String> = Collections.synchronizedSet(LinkedHashSet())
    private val maxTurns = 12

    fun handle(payload: JSONObject, scope: CoroutineScope) {
        val entries = payload.optJSONArray("entry") ?: return
        for (i in 0 until entries.length()) {
            val changes = entries.getJSONObject(i).optJSONArray("changes") ?: continue
            for (j in 0 until changes.length()) {
                val value = changes.getJSONObject(j).optJSONObject("value") ?: continue
                val sts = value.optJSONArray("statuses")
                if (sts != null) for (x in 0 until sts.length()) {
                    val st = sts.getJSONObject(x)
                    if (st.optString("status") == "failed") {
                        val e = st.optJSONArray("errors")?.optJSONObject(0)
                        LogStore.add("📊 Delivery fail: ${e?.optString("title")} ${e?.optString("message")} (code ${e?.optInt("code")})")
                    }
                }
                val msgs = value.optJSONArray("messages") ?: continue
                for (k in 0 until msgs.length()) {
                    val m = msgs.getJSONObject(k)
                    val from = m.optString("from")
                    scope.launch {
                        locks.getOrPut(from) { Mutex() }.withLock { process(m) }
                    }
                }
            }
        }
    }

    private fun process(msg: JSONObject) {
        val id = msg.optString("id")
        if (id.isNotBlank()) {
            if (!seen.add(id)) return // Meta retry duplicate
            if (seen.size > 500) synchronized(seen) { seen.iterator().let { it.next(); it.remove() } }
        }
        val from = msg.optString("from")
        val type = msg.optString("type")

        val allowed = store.allowed.split(",", " ", "\n").map { it.trim().removePrefix("+") }.filter { it.isNotBlank() }
        if (allowed.isNotEmpty() && from.removePrefix("+") !in allowed) {
            LogStore.add("⛔ $from allowed list mein nahi — ignore")
            return
        }

        val wa = WhatsAppClient(store.waToken, store.waPhoneId)
        try {
            runCatching { if (id.isNotBlank()) wa.markRead(id) }
            var text = ""
            val atts = mutableListOf<Attachment>()
            var tag = ""

            when (type) {
                "text" -> text = msg.getJSONObject("text").optString("body")
                "image", "sticker" -> {
                    val o = msg.getJSONObject(type)
                    val m = wa.downloadMedia(o.getString("id"))
                    atts += Attachment(m.bytes, m.mime, "image", Kind.IMAGE)
                    text = o.optString("caption")
                    tag = "[image]"
                }
                "audio" -> {
                    val o = msg.getJSONObject("audio")
                    val m = wa.downloadMedia(o.getString("id"))
                    atts += Attachment(m.bytes, m.mime, "voice", Kind.AUDIO)
                    tag = "[voice]"
                }
                "document" -> {
                    val o = msg.getJSONObject("document")
                    val m = wa.downloadMedia(o.getString("id"))
                    val name = o.optString("filename", "document")
                    atts += Attachment(m.bytes, m.mime, name, Kind.DOCUMENT)
                    text = o.optString("caption")
                    tag = "[file: $name]"
                }
                else -> {
                    wa.sendText(from, "Yeh message type ($type) abhi support nahi. Text, voice, image ya document bhejein.")
                    return
                }
            }

            if (type == "text" && text.trim().lowercase() in setOf("/reset", "reset")) {
                histories.remove(from)
                wa.sendText(from, "Conversation reset ho gayi ✅")
                return
            }

            if (text.isBlank() && atts.isNotEmpty()) {
                text = when (atts[0].kind) {
                    Kind.IMAGE -> "Is image ko dekh kar batayein isme kya hai aur zaroori ho to jawab dein."
                    Kind.AUDIO -> "Yeh voice message hai. Isey sun kar uska jawab dein."
                    Kind.DOCUMENT -> "Is document ka khulasa dein."
                }
            }

            LogStore.add("📩 $from: ${(tag + " " + text).trim().take(60)}")
            val ai = AiFactory.create(store)
            val hist = histories.getOrPut(from) { Collections.synchronizedList(mutableListOf()) }
            val snapshot = synchronized(hist) { hist.toList() }
            val reply = ai.reply(store.systemPrompt, snapshot, UserInput(text, atts))

            synchronized(hist) {
                hist += Turn("user", (text + " " + tag).trim())
                hist += Turn("assistant", reply)
                while (hist.size > maxTurns) hist.removeAt(0)
            }
            wa.sendText(from, reply)
            LogStore.add("📤 $from: ${reply.take(60)}")
        } catch (e: Exception) {
            LogStore.add("❌ ${e.message?.take(150)}")
            runCatching { wa.sendText(from, "⚠️ Error: ${e.message?.take(300)}") }
        }
    }
}
