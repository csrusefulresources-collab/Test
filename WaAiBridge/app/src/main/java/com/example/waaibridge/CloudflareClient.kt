package com.example.waaibridge

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

/** Aap ke free Cloudflare account par relay worker khud deploy karta hai. */
class CloudflareClient(private val token: String) {
    private val base = "https://api.cloudflare.com/client/v4"
    private val JSON = "application/json; charset=utf-8".toMediaType()

    private fun call(rb: Request.Builder): JSONObject {
        rb.header("Authorization", "Bearer $token")
        Net.http.newCall(rb.build()).execute().use { r ->
            val txt = r.body?.string().orEmpty()
            val j = runCatching { JSONObject(txt) }.getOrNull()
            if (!r.isSuccessful || j?.optBoolean("success", false) != true) {
                val errs = j?.optJSONArray("errors")
                val msg = buildString {
                    if (errs != null) for (i in 0 until errs.length()) append(errs.getJSONObject(i).optString("message")).append("; ")
                }.ifBlank { txt.take(200) }
                throw IOException("Cloudflare HTTP ${r.code}: $msg")
            }
            return j ?: JSONObject()
        }
    }

    fun accountId(): String {
        val arr = call(Request.Builder().url("$base/accounts").get()).optJSONArray("result")
        if (arr == null || arr.length() == 0) throw IOException("Is token se koi Cloudflare account nahi mila")
        return arr.getJSONObject(0).getString("id")
    }

    fun subdomain(acc: String): String {
        val url = "$base/accounts/$acc/workers/subdomain"
        val existing = runCatching {
            call(Request.Builder().url(url).get()).optJSONObject("result")?.optString("subdomain")
        }.getOrNull()
        if (!existing.isNullOrBlank()) return existing
        val name = "wa" + UUID.randomUUID().toString().replace("-", "").take(8)
        val res = call(Request.Builder().url(url).put(JSONObject().put("subdomain", name).toString().toRequestBody(JSON)))
        return res.optJSONObject("result")?.optString("subdomain")?.ifBlank { null } ?: name
    }

    fun deploy(acc: String, script: String, js: String) {
        fun attempt(withMigration: Boolean) {
            val meta = JSONObject()
                .put("main_module", "index.js")
                .put("compatibility_date", "2024-11-01")
                .put(
                    "bindings",
                    JSONArray().put(
                        JSONObject().put("type", "durable_object_namespace").put("name", "RELAY").put("class_name", "Relay")
                    )
                )
            if (withMigration) {
                meta.put("migrations", JSONObject().put("new_tag", "v1").put("new_sqlite_classes", JSONArray().put("Relay")))
            }
            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("metadata", null, meta.toString().toRequestBody(JSON))
                .addFormDataPart("index.js", "index.js", js.toRequestBody("application/javascript+module".toMediaType()))
                .build()
            call(Request.Builder().url("$base/accounts/$acc/workers/scripts/$script").put(body))
        }
        try {
            attempt(true)
        } catch (e1: IOException) {
            try {
                attempt(false)
            } catch (e2: IOException) {
                throw IOException("${e1.message} | ${e2.message}")
            }
        }
    }

    fun enableWorkersDev(acc: String, script: String) {
        call(
            Request.Builder().url("$base/accounts/$acc/workers/scripts/$script/subdomain")
                .post(JSONObject().put("enabled", true).toString().toRequestBody(JSON))
        )
    }

    /** Poora deploy: relay URL wapas deta hai. */
    fun deployRelay(js: String, scriptName: String, accountIdOverride: String, log: (String) -> Unit): String {
        val acc = accountIdOverride.ifBlank { accountId() }
        log("✅ Cloudflare account mil gaya")
        val sub = subdomain(acc)
        deploy(acc, scriptName, js)
        log("✅ Relay Cloudflare par upload ho gaya")
        enableWorkersDev(acc, scriptName)
        return "https://$scriptName.$sub.workers.dev"
    }
}
