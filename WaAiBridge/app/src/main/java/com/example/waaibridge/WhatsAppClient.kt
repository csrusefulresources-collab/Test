package com.example.waaibridge

import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

class WhatsAppClient(private val token: String, private val phoneId: String) {
    private val base = "https://graph.facebook.com/v21.0"
    private val auth get() = mapOf("Authorization" to "Bearer $token")

    class Media(val bytes: ByteArray, val mime: String)

    fun downloadMedia(mediaId: String): Media {
        val metaReq = Request.Builder().url("$base/$mediaId").header("Authorization", "Bearer $token").build()
        val meta = Net.http.newCall(metaReq).execute().use { r ->
            val txt = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException("Media info HTTP ${r.code}: ${txt.take(200)}")
            JSONObject(txt)
        }
        val url = meta.getString("url")
        val mime = meta.optString("mime_type", "application/octet-stream")
        val fileReq = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
        val bytes = Net.http.newCall(fileReq).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Media download HTTP ${r.code}")
            r.body?.bytes() ?: ByteArray(0)
        }
        return Media(bytes, mime)
    }

    fun sendText(to: String, text: String) {
        for (part in split(text.ifBlank { "(khali jawab)" }, 3800)) {
            val body = JSONObject()
                .put("messaging_product", "whatsapp")
                .put("recipient_type", "individual")
                .put("to", to)
                .put("type", "text")
                .put("text", JSONObject().put("preview_url", false).put("body", part))
            Net.postJson("$base/$phoneId/messages", body, auth)
        }
    }

    /** Token + Phone Number ID ki jaanch: naam aur number wapas deta hai. */
    fun phoneInfo(): String {
        val j = Net.getJson("$base/$phoneId?fields=verified_name,display_phone_number,quality_rating", auth)
        return "${j.optString("verified_name")} • ${j.optString("display_phone_number")}"
    }

    /** App ko WhatsApp Business Account ke webhooks ke liye subscribe karta hai. */
    fun subscribeWaba(wabaId: String) {
        val j = Net.postJson("$base/$wabaId/subscribed_apps", JSONObject(), auth)
        if (!j.optBoolean("success", false)) throw IOException("Subscribe ka jawab: $j")
    }

    /** Meta ka standard 'hello_world' template (test ke liye; 24-ghante window ke baghair bhi chalta hai). */
    fun sendHelloTemplate(to: String) {
        val body = JSONObject()
            .put("messaging_product", "whatsapp")
            .put("to", to)
            .put("type", "template")
            .put("template", JSONObject().put("name", "hello_world").put("language", JSONObject().put("code", "en_US")))
        Net.postJson("$base/$phoneId/messages", body, auth)
    }

    fun markRead(messageId: String) {
        val body = JSONObject()
            .put("messaging_product", "whatsapp")
            .put("status", "read")
            .put("message_id", messageId)
        Net.postJson("$base/$phoneId/messages", body, auth)
    }

    private fun split(s: String, max: Int): List<String> {
        val out = mutableListOf<String>()
        var rest = s
        while (rest.length > max) {
            var cut = rest.lastIndexOf('\n', max)
            if (cut < max / 2) cut = max
            out += rest.substring(0, cut).trim()
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotBlank()) out += rest
        return out
    }
}
