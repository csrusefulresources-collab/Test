package com.example.waaibridge

import okhttp3.FormBody
import java.io.IOException
import java.net.URLEncoder

object MetaApi {
    private const val B = "https://graph.facebook.com/v21.0"

    class Ids(val wabaId: String, val phoneId: String, val display: String)

    /** Sirf token se WABA ID aur Phone Number ID dhoondta hai. */
    fun detect(token: String): Ids {
        val h = mapOf("Authorization" to "Bearer $token")
        val enc = URLEncoder.encode(token, "UTF-8")
        val data = Net.getJson("$B/debug_token?input_token=$enc", h).optJSONObject("data")
            ?: throw IOException("Token ki maloomat nahi mili")
        val wabas = mutableListOf<String>()
        val scopes = data.optJSONArray("granular_scopes")
        if (scopes != null) for (i in 0 until scopes.length()) {
            val sc = scopes.getJSONObject(i)
            if (sc.optString("scope").startsWith("whatsapp_business")) {
                val ids = sc.optJSONArray("target_ids")
                if (ids != null) for (j in 0 until ids.length()) wabas += ids.getString(j)
            }
        }
        if (wabas.isEmpty()) throw IOException("Is token mein WhatsApp Business Account nahi mila")
        for (w in wabas.distinct()) {
            val arr = Net.getJson("$B/$w/phone_numbers?fields=id,display_phone_number,verified_name", h).optJSONArray("data")
            if (arr != null && arr.length() > 0) {
                val o = arr.getJSONObject(0)
                return Ids(w, o.getString("id"), "${o.optString("verified_name")} • ${o.optString("display_phone_number")}")
            }
        }
        throw IOException("WhatsApp account mila lekin us mein phone number nahi")
    }

    /** Meta app ka webhook khud set karta hai (dashboard mein jane ki zaroorat nahi). */
    fun setWebhook(appId: String, appSecret: String, callbackUrl: String, verifyToken: String) {
        val form = FormBody.Builder()
            .add("object", "whatsapp_business_account")
            .add("callback_url", callbackUrl)
            .add("verify_token", verifyToken)
            .add("fields", "messages")
            .add("access_token", "$appId|$appSecret")
            .build()
        val j = Net.postForm("$B/$appId/subscriptions", form)
        if (!j.optBoolean("success", false)) throw IOException("Meta ka jawab: $j")
    }
}
