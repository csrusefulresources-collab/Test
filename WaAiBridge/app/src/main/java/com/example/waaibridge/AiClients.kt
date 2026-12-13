package com.example.waaibridge

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

enum class Kind { IMAGE, AUDIO, DOCUMENT }

class Attachment(val bytes: ByteArray, val mime: String, val name: String, val kind: Kind) {
    val baseMime: String get() = mime.substringBefore(';').trim().lowercase()
}

class Turn(val role: String, val text: String) // role: "user" | "assistant"
class UserInput(val text: String, val attachments: List<Attachment>)

interface AiClient {
    fun reply(system: String, history: List<Turn>, input: UserInput): String
}

private const val GROQ_VISION = "meta-llama/llama-4-scout-17b-16e-instruct"
private const val GROQ_WHISPER = "whisper-large-v3-turbo"

private fun b64(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP)

private fun isTextFile(a: Attachment): Boolean {
    val ext = a.name.substringAfterLast('.', "").lowercase()
    return a.baseMime.startsWith("text/") ||
        a.baseMime in setOf("application/json", "application/xml", "application/csv") ||
        ext in setOf("txt", "csv", "json", "md", "xml", "log", "html")
}

/** Text-type documents ko message text mein inline kar deta hai. PDF ko alag rakhta hai. */
private fun foldDocs(input: UserInput, allowPdf: Boolean): Pair<String, List<Attachment>> {
    val sb = StringBuilder(input.text)
    val rest = mutableListOf<Attachment>()
    for (a in input.attachments) {
        if (a.kind != Kind.DOCUMENT) { rest += a; continue }
        when {
            isTextFile(a) -> sb.append("\n\n[File: ${a.name}]\n").append(String(a.bytes, Charsets.UTF_8).take(60000))
            a.baseMime == "application/pdf" && allowPdf -> rest += a
            else -> throw IOException("Yeh file type (${a.name}) is provider par support nahi. PDF/TXT/CSV/JSON bhejein (PDF ke liye Gemini ya OpenRouter).")
        }
    }
    return sb.toString() to rest
}

class GeminiClient(private val key: String, private val model: String) : AiClient {
    override fun reply(system: String, history: List<Turn>, input: UserInput): String {
        val (text, atts) = foldDocs(input, allowPdf = true)
        val contents = JSONArray()
        for (t in history) {
            contents.put(
                JSONObject()
                    .put("role", if (t.role == "user") "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", t.text)))
            )
        }
        val parts = JSONArray().put(JSONObject().put("text", text.ifBlank { "." }))
        for (a in atts) {
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().put("mime_type", a.baseMime).put("data", b64(a.bytes))
                )
            )
        }
        contents.put(JSONObject().put("role", "user").put("parts", parts))

        val body = JSONObject().put("contents", contents)
        if (system.isNotBlank()) {
            body.put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${model.removePrefix("models/")}:generateContent"
        val res = Net.postJson(url, body, mapOf("x-goog-api-key" to key))

        val ps = res.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
        val out = buildString {
            if (ps != null) for (i in 0 until ps.length()) append(ps.getJSONObject(i).optString("text", ""))
        }.trim()
        if (out.isBlank()) {
            val reason = res.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            throw IOException(if (reason.isNotBlank()) "Gemini ne block kiya: $reason" else "Gemini ne khali jawab diya")
        }
        return out
    }
}

class ChatCompletionsClient(
    private val provider: Provider,
    private val key: String,
    private val model: String,
    private val groqKey: String
) : AiClient {

    override fun reply(system: String, history: List<Turn>, input: UserInput): String {
        val isGroq = provider == Provider.GROQ
        val (folded, atts) = foldDocs(input, allowPdf = !isGroq)
        var text = folded
        val media = JSONArray()
        var hasImage = false

        for (a in atts) {
            when (a.kind) {
                Kind.IMAGE -> {
                    hasImage = true
                    media.put(
                        JSONObject().put("type", "image_url")
                            .put("image_url", JSONObject().put("url", "data:${a.baseMime};base64,${b64(a.bytes)}"))
                    )
                }
                Kind.AUDIO -> {
                    val gk = if (isGroq) key else groqKey
                    if (gk.isNotBlank()) {
                        val tr = transcribe(gk, a)
                        text = (text + "\n\n[Voice message transcript]: " + tr).trim()
                    } else if (!isGroq) {
                        val m = a.baseMime
                        val fmt = when {
                            "mpeg" in m || "mp3" in m -> "mp3"
                            "wav" in m -> "wav"
                            "aac" in m -> "aac"
                            "mp4" in m || "m4a" in m -> "m4a"
                            "flac" in m -> "flac"
                            else -> "ogg"
                        }
                        media.put(
                            JSONObject().put("type", "input_audio")
                                .put("input_audio", JSONObject().put("data", b64(a.bytes)).put("format", fmt))
                        )
                    } else {
                        throw IOException("Voice ke liye Groq key chahiye.")
                    }
                }
                Kind.DOCUMENT -> {
                    media.put(
                        JSONObject().put("type", "file").put(
                            "file",
                            JSONObject().put("filename", a.name)
                                .put("file_data", "data:application/pdf;base64,${b64(a.bytes)}")
                        )
                    )
                }
            }
        }

        val messages = JSONArray()
        if (system.isNotBlank()) messages.put(JSONObject().put("role", "system").put("content", system))
        for (t in history) messages.put(JSONObject().put("role", t.role).put("content", t.text))

        val userText = text.ifBlank { "." }
        if (media.length() == 0) {
            messages.put(JSONObject().put("role", "user").put("content", userText))
        } else {
            val arr = JSONArray().put(JSONObject().put("type", "text").put("text", userText))
            for (i in 0 until media.length()) arr.put(media.get(i))
            messages.put(JSONObject().put("role", "user").put("content", arr))
        }

        val url = if (isGroq) "https://api.groq.com/openai/v1/chat/completions"
        else "https://openrouter.ai/api/v1/chat/completions"
        val useModel = if (isGroq && hasImage) GROQ_VISION else model
        val headers = mutableMapOf("Authorization" to "Bearer $key")
        if (!isGroq) headers["X-Title"] = "WA AI Bridge"

        val res = Net.postJson(url, JSONObject().put("model", useModel).put("messages", messages), headers)
        res.optJSONObject("error")?.let { throw IOException(it.optString("message", it.toString()).take(300)) }
        val out = res.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            ?.optString("content").orEmpty().trim()
        if (out.isBlank()) throw IOException("Model ne khali jawab diya")
        return out
    }

    private fun transcribe(groqApiKey: String, a: Attachment): String {
        val m = a.baseMime
        val ext = when {
            "mpeg" in m || "mp3" in m -> "mp3"
            "wav" in m -> "wav"
            "mp4" in m || "m4a" in m || "aac" in m -> "m4a"
            "webm" in m -> "webm"
            else -> "ogg"
        }
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("model", GROQ_WHISPER)
            .addFormDataPart("response_format", "json")
            .addFormDataPart("file", "audio.$ext", a.bytes.toRequestBody(m.toMediaType()))
            .build()
        val req = Request.Builder()
            .url("https://api.groq.com/openai/v1/audio/transcriptions")
            .header("Authorization", "Bearer $groqApiKey")
            .post(body).build()
        Net.http.newCall(req).execute().use { r ->
            val txt = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException("Whisper HTTP ${r.code}: ${txt.take(300)}")
            return JSONObject(txt).optString("text", "").trim()
        }
    }
}

object AiFactory {
    fun create(s: SettingsStore): AiClient {
        val p = s.providerEnum()
        val key = s.keyFor(p)
        require(key.isNotBlank()) { "${p.label} ki API key save nahi hai" }
        return when (p) {
            Provider.GEMINI -> GeminiClient(key, s.modelFor(p))
            else -> ChatCompletionsClient(p, key, s.modelFor(p), s.groqKey)
        }
    }
}
