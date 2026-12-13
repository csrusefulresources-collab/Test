package com.example.waaibridge

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

enum class Provider(val label: String, val defaultModel: String, val hint: String) {
    GEMINI("Gemini", "gemini-2.5-flash", "Text, voice, images aur documents (PDF/TXT/CSV) sab support."),
    OPENROUTER("OpenRouter", "google/gemini-2.5-flash", "Model par depend: images/PDF ok. Voice ke liye Groq key bhi save karein (behtar), warna model direct audio le sakta ho to chalega."),
    GROQ("Groq", "llama-3.3-70b-versatile", "Text + voice (Whisper) + images (auto vision model). PDF support nahi, TXT/CSV/JSON ok.")
}

private class Pref(val sp: SharedPreferences, val key: String, val def: String) : ReadWriteProperty<Any?, String> {
    override fun getValue(thisRef: Any?, property: KProperty<*>): String = sp.getString(key, def) ?: def
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) {
        sp.edit().putString(key, value.trim()).apply()
    }
}

class SettingsStore(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    var waToken by Pref(sp, "waToken", "")
    var waPhoneId by Pref(sp, "waPhoneId", "")
    var verifyToken by Pref(sp, "verifyToken", "")
    var allowed by Pref(sp, "allowed", "")
    var publicUrl by Pref(sp, "publicUrl", "")
    var port by Pref(sp, "port", "8080")
    var mode by Pref(sp, "mode", "RELAY") // RELAY | LOCAL
    var relayUrl by Pref(sp, "relayUrl", "")
    var relaySecret by Pref(sp, "relaySecret", "")
    var wabaId by Pref(sp, "wabaId", "")
    var testNumber by Pref(sp, "testNumber", "")
    var cfToken by Pref(sp, "cfToken", "")
    var cfAccountId by Pref(sp, "cfAccountId", "")
    var appId by Pref(sp, "appId", "")
    var appSecret by Pref(sp, "appSecret", "")
    var provider by Pref(sp, "provider", Provider.GEMINI.name)
    var geminiKey by Pref(sp, "geminiKey", "")
    var geminiModel by Pref(sp, "geminiModel", "")
    var openrouterKey by Pref(sp, "openrouterKey", "")
    var openrouterModel by Pref(sp, "openrouterModel", "")
    var groqKey by Pref(sp, "groqKey", "")
    var groqModel by Pref(sp, "groqModel", "")
    var systemPrompt by Pref(
        sp, "systemPrompt",
        "Aap ek helpful WhatsApp assistant hain. User jis zabaan mein likhe (Urdu, Roman Urdu ya English) usi mein mukhtasar aur saaf jawab dein. Zyada heavy markdown se parhez karein."
    )

    init {
        if (verifyToken.isBlank()) verifyToken = "wa-" + UUID.randomUUID().toString().take(8)
        if (relaySecret.isBlank()) relaySecret = UUID.randomUUID().toString().replace("-", "").take(24)
    }

    fun providerEnum(): Provider = runCatching { Provider.valueOf(provider) }.getOrDefault(Provider.GEMINI)

    fun keyFor(p: Provider): String = when (p) {
        Provider.GEMINI -> geminiKey
        Provider.OPENROUTER -> openrouterKey
        Provider.GROQ -> groqKey
    }

    fun setKey(p: Provider, v: String) {
        when (p) {
            Provider.GEMINI -> geminiKey = v
            Provider.OPENROUTER -> openrouterKey = v
            Provider.GROQ -> groqKey = v
        }
    }

    fun modelRaw(p: Provider): String = when (p) {
        Provider.GEMINI -> geminiModel
        Provider.OPENROUTER -> openrouterModel
        Provider.GROQ -> groqModel
    }

    fun setModel(p: Provider, v: String) {
        when (p) {
            Provider.GEMINI -> geminiModel = v
            Provider.OPENROUTER -> openrouterModel = v
            Provider.GROQ -> groqModel = v
        }
    }

    fun modelFor(p: Provider): String = modelRaw(p).ifBlank { p.defaultModel }
}

object LogStore {
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines = _lines.asStateFlow()

    fun add(msg: String) {
        val t = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        _lines.update { (listOf("$t  $msg") + it).take(100) }
    }
}

object BotState {
    val running = MutableStateFlow(false)
}
