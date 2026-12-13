package com.example.waaibridge.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
        "Connect" to Icons.Default.Link,
        "WhatsApp" to Icons.Default.Chat,
        "AI" to Icons.Default.SmartToy,
        "Help" to Icons.Default.Help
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
                        label = { Text(label, maxLines = 1) }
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
                    1 -> ConnectScreen(store)
                    2 -> WhatsAppScreen(store)
                    3 -> AiScreen(store)
                    else -> HelpScreen()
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
            contentDescription = if (ok) "Theek" else "Baaqi hai",
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
        Text(label)
    }
}

// ───────────────────────── HOME ─────────────────────────
@Composable
fun HomeScreen(store: SettingsStore) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val running by BotState.running.collectAsState()
    val logs by LogStore.lines.collectAsState()
    var checking by remember { mutableStateOf(false) }
    var diag by remember { mutableStateOf<List<String>>(emptyList()) }

    val provider = store.providerEnum()
    val waOk = store.waToken.isNotBlank() && store.waPhoneId.isNotBlank()
    val aiOk = store.keyFor(provider).isNotBlank()
    val connOk = if (store.mode == "RELAY") store.relayUrl.startsWith("https://") && store.relaySecret.isNotBlank() else true

    Section(
        if (running) "Bot chal raha hai ✅" else "Bot band hai",
        "Teen cheezein tayyar hon to Start dabayein."
    ) {
        StatusRow(waOk, "WhatsApp token + Phone Number ID (WhatsApp tab)")
        StatusRow(aiOk, "${provider.label} API key (AI tab)")
        StatusRow(connOk, if (store.mode == "RELAY") "Relay URL (Connect tab)" else "Local mode (Connect tab)")
        ActionButton(
            text = if (running) "Bot Stop karein" else "Bot Start karein",
            description = if (running) "Bot ko rok deta hai. Iske baad WhatsApp messages ka jawab nahi aayega."
            else "Bot shuru karta hai: WhatsApp ka message AI ko jata hai aur AI ka jawab wapas WhatsApp mein aata hai.",
            icon = if (running) Icons.Default.Stop else Icons.Default.PlayArrow,
            enabled = running || (waOk && aiOk && connOk),
            onClick = {
                val i = Intent(ctx, BotService::class.java)
                if (running) ctx.stopService(i) else ContextCompat.startForegroundService(ctx, i)
            }
        )
    }

    Section("Jawab nahi aa raha? Jaanch karein", "Neeche ka button sab kuch test karke batata hai ke masla kahan hai.") {
        ActionButton(
            text = "Sab kuch check karein",
            description = "WhatsApp token, AI key, Relay/connection aur Meta ke webhook ki jaanch ek saath karta hai.",
            icon = Icons.Default.BugReport,
            primary = false,
            enabled = !checking,
            onClick = {
                checking = true
                diag = listOf("⏳ Jaanch ho rahi hai...")
                scope.launch {
                    diag = withContext(Dispatchers.IO) { Diagnostics.run(store) }
                    checking = false
                }
            }
        )
        ResultLines(diag)
    }

    Section("Background mein chalane ke liye") {
        ActionButton(
            text = "Battery restriction hataein",
            description = "Phone screen off hone par bot ko band hone se rokta hai. Dabayein aur 'Allow' chunein.",
            icon = Icons.Default.BatteryChargingFull,
            primary = false,
            onClick = {
                runCatching {
                    ctx.startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                            .setData(Uri.parse("package:${ctx.packageName}"))
                    )
                }.onFailure {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                }
            }
        )
    }

    Section("Activity log", "Yahan har message aur error nazar aata hai (taaza sab se upar).") {
        if (logs.isEmpty()) {
            Text("Abhi koi activity nahi.", style = MaterialTheme.typography.bodySmall)
        } else {
            logs.take(40).forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
        }
    }
}

// ───────────────────────── CONNECT ─────────────────────────
@Composable
fun ConnectScreen(store: SettingsStore) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(store.mode) }
    var verify by remember { mutableStateOf(store.verifyToken) }
    var relayUrl by remember { mutableStateOf(store.relayUrl) }
    var relaySecret by remember { mutableStateOf(store.relaySecret) }
    var publicUrl by remember { mutableStateOf(store.publicUrl) }
    var port by remember { mutableStateOf(store.port) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<List<String>>(emptyList()) }

    Section("Connection ka tareeqa", "Meta (WhatsApp) ke messages aap ke phone tak kaise pohanchen. Yahan ki settings khud save hoti hain.") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = mode == "RELAY",
                onClick = { mode = "RELAY"; store.mode = "RELAY" },
                label = { Text("Relay (tunnel nahi)") }
            )
            FilterChip(
                selected = mode == "LOCAL",
                onClick = { mode = "LOCAL"; store.mode = "LOCAL" },
                label = { Text("Local + tunnel") }
            )
        }
        Text(
            if (mode == "RELAY")
                "Sifarish: Ek free Cloudflare Relay (relay folder) ek dafa deploy karein. Uska URL kabhi nahi badalta, tunnel ki zaroorat nahi, aur app sirf message uthati hai."
            else
                "Phone par server chalta hai, lekin aap ko cloudflared/ngrok jaisa tunnel alag se chalana parta hai aur free URL baar baar badalta hai.",
            style = MaterialTheme.typography.bodySmall
        )
    }

    Section("Verify token", "Meta ke saath handshake ka password.") {
        AppField(
            "Verify token", verify, { verify = it; store.verifyToken = it },
            help = "Meta mein webhook set karte waqt yehi likhna hai. Chahein to apna likh lein."
        )
    }

    if (mode == "RELAY") {
        Section("Relay settings") {
            AppField(
                "Relay URL", relayUrl, { relayUrl = it; store.relayUrl = it },
                help = "Cloudflare par deploy karne ke baad jo https://....workers.dev link mile woh yahan paste karein.",
                placeholder = "https://wa-ai-relay.naam.workers.dev",
                keyboardType = KeyboardType.Uri
            )
            SecretField(
                "Relay secret", relaySecret, { relaySecret = it; store.relaySecret = it },
                help = "App ne khud bana diya hai. Yeh aap ke relay ka password hai; kisi ko na dein. Kam az kam 12 characters."
            )
            ActionButton(
                text = "Relay ko connect karein",
                description = "Relay ko aap ka secret aur verify token bata deta hai aur check karta hai ke relay jawab de raha hai. Pehli dafa aur token badalne par dabayein.",
                icon = Icons.Default.CloudDone,
                enabled = !busy,
                onClick = {
                    if (!relayUrl.trim().startsWith("https://")) {
                        result = listOf("❌ Relay URL https:// se shuru hona chahiye.")
                    } else if (verify.isBlank() || relaySecret.trim().length < 12) {
                        result = listOf("❌ Verify token khali hai ya secret 12 characters se chhota hai.")
                    } else {
                        busy = true
                        result = listOf("⏳ Connect ho raha hai...")
                        scope.launch {
                            result = withContext(Dispatchers.IO) {
                                runCatching {
                                    val c = RelayClient(relayUrl, relaySecret)
                                    c.setup(verify)
                                    c.status()
                                }.fold(
                                    { listOf("✅ Relay connect ho gaya.", "Ab neeche wala Callback URL aur Verify token Meta mein daalein.") },
                                    { listOf("❌ ${it.message}") }
                                )
                            }
                            busy = false
                        }
                    }
                }
            )
            ResultLines(result)
            val base = relayUrl.trim().trimEnd('/')
            if (base.startsWith("https://")) {
                CopyRow(
                    "Callback URL (Meta mein paste karein)", "$base/webhook",
                    "Meta Developer → WhatsApp → Configuration → Webhook → Callback URL"
                )
            }
        }
    } else {
        Section("Local server settings") {
            AppField(
                "Public HTTPS URL (tunnel ka)", publicUrl, { publicUrl = it; store.publicUrl = it },
                help = "cloudflared/ngrok se mila https link. Sirf Meta ko batane ke liye; app is se connect nahi hoti.",
                placeholder = "https://xxxx.trycloudflare.com",
                keyboardType = KeyboardType.Uri
            )
            AppField(
                "Local port", port, { port = it; store.port = it },
                help = "Phone par server isi port par chalta hai (tunnel ko yehi port dein). Badalne par bot dobara start karein.",
                keyboardType = KeyboardType.Number
            )
            val base = publicUrl.trim().trimEnd('/')
            if (base.isNotBlank()) CopyRow("Callback URL (Meta mein paste karein)", "$base/webhook")
        }
    }

    Section("Meta mein yeh daalna hai") {
        CopyRow("Verify token", verify, "Callback URL ke saath 'Verify token' wali jagah par.")
        Text(
            "Phir 'Verify and save' dabayein aur Webhook fields mein 'messages' ko Subscribe karein.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

// ───────────────────────── WHATSAPP ─────────────────────────
@Composable
fun WhatsAppScreen(store: SettingsStore) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf(store.waToken) }
    var phoneId by remember { mutableStateOf(store.waPhoneId) }
    var wabaId by remember { mutableStateOf(store.wabaId) }
    var allowed by remember { mutableStateOf(store.allowed) }
    var testNumber by remember { mutableStateOf(store.testNumber) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }

    fun save() {
        store.waToken = token
        store.waPhoneId = phoneId
        store.wabaId = wabaId
        store.allowed = allowed
        store.testNumber = testNumber
    }

    fun runTask(block: () -> String) {
        save()
        busy = true
        msg = "⏳ Ho raha hai..."
        scope.launch {
            msg = withContext(Dispatchers.IO) {
                runCatching(block).fold({ "✅ $it" }, { "❌ ${it.message}" })
            }
            busy = false
        }
    }

    Section("WhatsApp Cloud API", "Meta Developer → WhatsApp → API Setup se yeh cheezein milti hain.") {
        SecretField(
            "Access Token", token, { token = it },
            help = "WhatsApp se message bhejne ki ijazat. Temporary token 24 ghante mein expire hota hai; permanent ke liye System User token banayein."
        )
        AppField(
            "Phone Number ID", phoneId, { phoneId = it },
            help = "Lambe number wali ID (aap ka phone number NAHI). API Setup page par 'Phone number ID' ke neeche hoti hai.",
            keyboardType = KeyboardType.Number
        )
        AppField(
            "WhatsApp Business Account ID (WABA ID)", wabaId, { wabaId = it },
            help = "Optional lekin tajweez: 'Webhook subscribe' button ke liye chahiye. API Setup page par Phone number ID ke saath milti hai.",
            keyboardType = KeyboardType.Number
        )
        AppField(
            "Allowed numbers (optional)", allowed, { allowed = it },
            help = "Sirf in logon ko bot jawab dega (country code ke saath, + ke baghair, comma se alag). Khali = sab ko.",
            singleLine = false, minLines = 2, placeholder = "923001234567, 923331234567"
        )
        ActionButton(
            text = "Save",
            description = "Upar ki WhatsApp settings is phone mein mehfooz karta hai.",
            icon = Icons.Default.Save,
            onClick = {
                save()
                Toast.makeText(ctx, "WhatsApp settings save ho gayi", Toast.LENGTH_SHORT).show()
            }
        )
    }

    Section("WhatsApp ki jaanch", "Yeh buttons pehle khud save karte hain, phir test chalate hain.") {
        ActionButton(
            text = "Token check karein",
            description = "Meta se poochta hai ke token aur Phone Number ID sahi hain; theek hon to aap ke business ka naam/number dikhata hai.",
            icon = Icons.Default.VerifiedUser, primary = false, enabled = !busy,
            onClick = { runTask { WhatsAppClient(token.trim(), phoneId.trim()).phoneInfo() } }
        )
        ActionButton(
            text = "Webhook subscribe karein",
            description = "Aap ki app ko is WhatsApp Business Account ke incoming messages ke liye register karta hai. Agar message app tak nahi aa rahe to yeh zaroor dabayein (WABA ID chahiye).",
            icon = Icons.Default.NotificationsActive, primary = false,
            enabled = !busy && wabaId.isNotBlank(),
            onClick = { runTask { WhatsAppClient(token.trim(), phoneId.trim()).subscribeWaba(wabaId.trim()); "Subscribe ho gaya" } }
        )
        AppField(
            "Test number", testNumber, { testNumber = it },
            help = "Jis number par test message bhejna hai (country code ke saath, + ke baghair). Test mode mein yeh number Meta ki 'To' list mein verified hona chahiye.",
            keyboardType = KeyboardType.Phone
        )
        ActionButton(
            text = "Test message bhejein",
            description = "Is number par Meta ka 'hello_world' template bhejta hai. Pohanch jaye to bhejne wala raasta (token, Phone ID) bilkul theek hai.",
            icon = Icons.Default.Send, primary = false,
            enabled = !busy && testNumber.isNotBlank(),
            onClick = { runTask { WhatsAppClient(token.trim(), phoneId.trim()).sendHelloTemplate(testNumber.trim().removePrefix("+")); "Test message bhej diya, WhatsApp check karein" } }
        )
        if (msg.isNotBlank()) ResultLines(listOf(msg))
    }
}

// ───────────────────────── AI ─────────────────────────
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

    Section("AI Provider chunein", "Jo chunenge woh jawab dega. Teeno ki keys alag alag save rehti hain.") {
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
        SecretField(
            "${provider.label} API key", key, { key = it },
            help = when (provider) {
                Provider.GEMINI -> "aistudio.google.com se free key milti hai."
                Provider.OPENROUTER -> "openrouter.ai → Keys se banayein."
                Provider.GROQ -> "console.groq.com → API Keys se free key milti hai."
            }
        )
        AppField(
            "Model", model, { model = it },
            help = "Khali chhorein to default: ${provider.defaultModel}. Sirf tab badlein jab kisi khaas model ka naam pata ho."
        )
        AppField(
            "System prompt (bot ka andaaz)", prompt, { prompt = it },
            help = "Bot ko batata hai ke kaisa bartao kare, kis zabaan mein jawab de. Misal: 'Aap meri dukaan ke assistant hain.'",
            singleLine = false, minLines = 3
        )
        ActionButton(
            text = "Save aur ${provider.label} active karein",
            description = "Key mehfooz karta hai aur ${provider.label} ko WhatsApp jawabon ke liye chunta hai.",
            icon = Icons.Default.Save,
            onClick = {
                save()
                Toast.makeText(ctx, "${provider.label} active hai aur save ho gaya", Toast.LENGTH_SHORT).show()
            }
        )
        ActionButton(
            text = "API key test karein",
            description = "Ek chhota sawal bhej kar dekhta hai ke key aur model chal rahe hain. WhatsApp ki zaroorat nahi.",
            icon = Icons.Default.Science, primary = false, enabled = !testing,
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
            }
        )
        if (testResult.isNotBlank()) ResultLines(listOf(testResult))
    }

    Section("Tips") {
        Text(
            "• WhatsApp mein '/reset' likhein to us chat ki history saaf ho jati hai.\n" +
                "• Voice ke liye sab se aasan: Gemini, ya Groq ki key (Whisper).\n" +
                "• Documents: PDF/TXT/CSV/JSON. Images aur voice notes sab provider par chalte hain (upar jadwal dekhein).",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

// ───────────────────────── HELP ─────────────────────────
@Composable
fun HelpScreen() {
    Section("Shuru kaise karein (Relay, tunnel nahi)") {
        Text(
            "1. GitHub repo mein 'relay' folder maujood hai. Cloudflare (free account) → Workers & Pages → Create → " +
                "'Import a repository' → apna GitHub repo chunein → Root directory: relay → Deploy.\n\n" +
                "2. Deploy ke baad jo https://....workers.dev link mile use Connect tab mein 'Relay URL' mein paste karein " +
                "aur 'Relay ko connect karein' dabayein.\n\n" +
                "3. Connect tab ka Callback URL aur Verify token Meta → WhatsApp → Configuration → Webhook mein daalein, " +
                "Verify and save, phir 'messages' Subscribe karein.\n\n" +
                "4. WhatsApp tab: Token, Phone Number ID aur WABA ID save karein, phir 'Webhook subscribe karein'.\n\n" +
                "5. AI tab: provider chunein, key daalein, 'API key test karein'.\n\n" +
                "6. Home: 'Bot Start karein', phir 'Sab kuch check karein'.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
    Section("Jawab nahi aa raha to") {
        Text(
            "• Home → 'Sab kuch check karein' dabayein; woh batata hai masla kahan hai.\n" +
                "• 'Meta ne koi webhook nahi bheja' → Callback URL / Verify token / 'messages' subscribe / WABA subscribe dobara dekhein.\n" +
                "• Token error → temporary token expire ho gaya; naya token lein.\n" +
                "• Test mode mein aap ka number Meta ki 'To' list mein add + verified hona chahiye.\n" +
                "• Bot sirf us ke message ka jawab de sakta hai jis ne pichle 24 ghante mein aap ko message kiya ho.\n" +
                "• Screen off par band ho jaye to Home → 'Battery restriction hataein'.\n" +
                "• Log mein 'Delivery fail' dikhe to Meta ka error code us mein likha hota hai.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
    Section("Privacy") {
        Text(
            "Relay sirf Meta ke webhook ko thodi der queue mein rakhta hai (app uthate hi hata deta hai, warna 10 minute mein khud mit jata hai). " +
                "API keys sirf aap ke phone mein hain.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
