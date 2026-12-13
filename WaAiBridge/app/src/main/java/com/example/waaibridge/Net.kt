package com.example.waaibridge

import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

object Net {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val JSON = "application/json; charset=utf-8".toMediaType()

    private fun errorText(code: Int, txt: String): String {
        val msg = runCatching {
            JSONObject(txt).let { j ->
                j.optJSONObject("error")?.let { e -> e.optString("message") + " (code " + e.opt("code") + ")" }
                    ?: j.optString("error").ifBlank { null }
            }
        }.getOrNull()
        return "HTTP $code: ${(msg ?: txt).take(300)}"
    }

    fun postJson(url: String, body: JSONObject, headers: Map<String, String> = emptyMap()): JSONObject {
        val rb = Request.Builder().url(url).post(body.toString().toRequestBody(JSON))
        headers.forEach { (k, v) -> rb.header(k, v) }
        http.newCall(rb.build()).execute().use { r ->
            val txt = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException(errorText(r.code, txt))
            return if (txt.isBlank()) JSONObject() else JSONObject(txt)
        }
    }

    fun getJson(url: String, headers: Map<String, String> = emptyMap()): JSONObject {
        val rb = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> rb.header(k, v) }
        http.newCall(rb.build()).execute().use { r ->
            val txt = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException(errorText(r.code, txt))
            return if (txt.isBlank()) JSONObject() else JSONObject(txt)
        }
    }

    fun postForm(url: String, form: FormBody, headers: Map<String, String> = emptyMap()): JSONObject {
        val rb = Request.Builder().url(url).post(form)
        headers.forEach { (k, v) -> rb.header(k, v) }
        http.newCall(rb.build()).execute().use { r ->
            val txt = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException(errorText(r.code, txt))
            return if (txt.isBlank()) JSONObject() else JSONObject(txt)
        }
    }
}
