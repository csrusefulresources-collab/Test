package com.example.waaibridge

import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject

class WebhookServer(
    port: Int,
    private val verifyToken: String,
    private val onPayload: (JSONObject) -> Unit
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        val path = session.uri ?: "/"
        val isWebhook = path.startsWith("/webhook")

        if (session.method == Method.GET) {
            if (!isWebhook) return newFixedLengthResponse("WA AI Bridge chal raha hai ✅")
            val p = session.parms
            return if (p["hub.mode"] == "subscribe" && p["hub.verify_token"] == verifyToken) {
                LogStore.add("✅ Webhook verify ho gaya")
                newFixedLengthResponse(Response.Status.OK, "text/plain", p["hub.challenge"] ?: "")
            } else {
                LogStore.add("⛔ Webhook verify fail (token match nahi hua)")
                newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "forbidden")
            }
        }

        if (session.method == Method.POST && isWebhook) {
            val files = HashMap<String, String>()
            try {
                session.parseBody(files)
                val raw = files["postData"].orEmpty()
                if (raw.isNotBlank()) onPayload(JSONObject(raw))
            } catch (e: Exception) {
                LogStore.add("❌ Webhook parse error: ${e.message}")
            }
            // Meta ko hamesha jaldi 200 chahiye warna retry karta hai
            return newFixedLengthResponse(Response.Status.OK, "text/plain", "ok")
        }
        return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "not found")
    }
}
