package com.example.waaibridge.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.waaibridge.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(store: SettingsStore) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        "Home" to Icons.Default.Home,
        "WhatsApp" to Icons.Default.Chat,
        "AI" to Icons.Default.SmartToy
    )
    Scaffold(
        topBar = { CenterAlignedTopAppBar(title = { Text("WhatsApp ⇄ AI Bridge") }) },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (tab) {
                    0 -> HomeScreen(store)
                    1 -> WhatsAppScreen(store)
                    else -> AiScreen(store)
                }
            }
        }
    }
}

@Composable
private fun StatusRow(ok: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            if (ok) Icons.Default.CheckCircle else Icons.Default.Cancel,
            contentDescription = null,
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
        Text(label)
    }
}

@Composable
fun HomeScreen(store: SettingsStore) {
    val ctx = LocalContext.current
    val running by BotState.running.collectAsState()
    val logs by LogStore.lines.collectAsState()
    var publicUrl by remember { mutableStateOf(store.publicUrl) }
    var port by remember { mutableStateOf(store.port) }

    val provider = store.providerEnum()
    val waOk = store.waToken.isNotBlank() && store.waPhoneId.isNotBlank()
    val aiOk = store.keyFor(provider).isNotBlank()

    Section(if (running) "Bot chal raha hai ✅" else "Bot band hai") {
        StatusRow(waOk, "WhatsApp token + Phone Number ID")
        StatusRow(aiOk, "${provider.label} API key")
        Button(
            onClick = {
                val i = Intent(ctx, BotService::class.java)
                if (running) ctx.stopService(i) else ContextCompat.startForegroundService(ctx, i)
            },
            enabled = running || (waOk && aiOk),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(if (running) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (running) "Bot Stop karein" else "Bot Start karein")
        }
        if (!running && !(waOk && aiOk)) {
            Text(
                "Pehle WhatsApp aur AI tab mein details save karein.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    Section("Webhook (Meta ke liye)") {
        AppField("Public HTTPS URL (tunnel ka)", publicUrl, {
            publicUrl = it; store.publicUrl = it
        }, placeholder = "https://xxxx.trycloudflare.com")
        AppField("Local port", port, {
            port = it; store.port = it
        }, keyboardType = KeyboardType.Number)
        val base = publicUrl.trim().trimEnd('/')
        if (base.isNotBlank()) CopyRow("Callback URL", "$base/webhook")
        CopyRow("Verify token", store.verifyToken)
        Text(
            "Yeh dono Meta Developer → WhatsApp → Configuration → Webhook mein paste karein, " +
                "phir 'messages' field subscribe karein. Port badalne par bot dobara start karein.",
            style = MaterialTheme.typography.bodySmall
        )
    }

    Section("Activity log") {
        if (logs.isEmpty()) {
            Text("Abhi koi activity nahi.", style = MaterialTheme.typography.bodySmall)
        } else {
            logs.take(30).forEach {
                Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun WhatsAppScreen(store: SettingsStore) {
    val ctx = LocalContext.current
    var token by remember { mutableStateOf(store.waToken) }
    var phoneId by remember { mutableStateOf(store.waPhoneId) }
    var verify by remember { mutableStateOf(store.verifyToken) }
    var allowed by remember { mutableStateOf(store.allowed) }

    Section("WhatsApp Cloud API") {
        SecretField("Access Token", token) { token = it }
        AppField("Phone Number ID", phoneId, { phoneId = it }, keyboardType = KeyboardType.Number)
        AppField("Verify Token (webhook ke liye)", verify, { verify = it })
        AppField(
            "Allowed numbers (optional)", allowed, { allowed = it },
            singleLine = false, minLines = 2, placeholder = "923001234567, 923331234567"
        )
        Text(
            "Allowed khali ho to har koi bot se baat kar sakta hai. Country code ke saath number likhein (+ ke baghair).",
            style = MaterialTheme.typography.bodySmall
        )
        Button(onClick = {
            store.waToken = token
            store.waPhoneId = phoneId
            if (verify.isNotBlank()) store.verifyToken = verify
            store.allowed = allowed
            Toast.makeText(ctx, "WhatsApp settings save ho gayi", Toast.LENGTH_SHORT).show()
        }, modifier = Modifier.fillMaxWidth()) { Text("Save") }
    }

    Section("Yeh cheezein kahan se milengi?") {
        Text(
            "1. developers.facebook.com par app banayein (type: Business) aur WhatsApp product add karein.\n" +
                "2. WhatsApp → API Setup mein 'Phone number ID' aur temporary token milta hai.\n" +
                "3. Permanent token ke liye Business Settings → System Users mein token banayein " +
                "(whatsapp_business_messaging permission).\n" +
                "4. Test mode mein 'To' list mein apna number add + verify karna zaroori hai.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun AiScreen(store: SettingsStore) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var provider by remember { mutableStateOf(store.providerEnum()) }
    var key by remember(provider) { mutableStateOf(store.keyFor(provider)) }
    var model by remember(provider) { mutableStateOf(store.modelRaw(provider)) }
    var prompt by remember { mutableStateOf(store.systemPrompt) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf("") }

    fun save() {
        store.provider = provider.name
        store.setKey(provider, key)
        store.setModel(provider, model)
        store.systemPrompt = prompt
    }

    Section("AI Provider chunein") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Provider.entries.forEach { p ->
                FilterChip(
                    selected = provider == p,
                    onClick = {
                        store.setKey(provider, key); store.setModel(provider, model)
                        provider = p
                    },
                    label = { Text(p.label) }
                )
            }
        }
        Text(provider.hint, style = MaterialTheme.typography.bodySmall)
        SecretField("${provider.label} API key", key) { key = it }
        AppField("Model (khali = ${provider.defaultModel})", model, { model = it })
        AppField("System prompt (bot ka andaaz)", prompt, { prompt = it }, singleLine = false, minLines = 3)

        Button(onClick = {
            save()
            Toast.makeText(ctx, "${provider.label} active hai aur save ho gaya", Toast.LENGTH_SHORT).show()
        }, modifier = Modifier.fillMaxWidth()) { Text("Save aur ${provider.label} active karein") }

        OutlinedButton(
            enabled = !testing,
            onClick = {
                save()
                testing = true
                testResult = "⏳ Test ho raha hai..."
                scope.launch {
                    testResult = withContext(Dispatchers.IO) {
                        runCatching {
                            AiFactory.create(store).reply("", emptyList(), UserInput("Ek chhoti si salam wali line likhein.", emptyList()))
                        }.fold({ "✅ $it" }, { "❌ ${it.message}" })
                    }
                    testing = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("API key test karein") }

        if (testResult.isNotBlank()) Text(testResult, style = MaterialTheme.typography.bodyMedium)
    }

    Section("Tips") {
        Text(
            "• Teeno providers ki keys alag alag save ho sakti hain; sirf selected wala use hota hai.\n" +
                "• WhatsApp mein '/reset' likhein to chat history clear ho jati hai.\n" +
                "• Voice ke liye sab se aasan: Gemini, ya Groq ki key (Whisper).",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
