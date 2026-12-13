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
        "Setup" to Icons.Default.AutoFixHigh,
        "Advanced" to Icons.Default.Tune,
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
                    0 -> HomeScreen(store, goSetup = { tab = 1 })
                    1 -> SetupScreen(store)
                    2 -> AdvancedScreen(store)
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
fun HomeScreen(store: SettingsStore, goSetup: () -> Unit) {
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

    if (!(waOk && aiOk && connOk)) {
        Section("Pehle Setup karein", "Sirf 3 tokens paste karne hain; baaqi sab app khud kar leti hai.") {
            ActionButton(
                text = "Setup kholein",
                description = "WhatsApp token, AI key aur Cloudflare token paste karne ka page.",
                icon = Icons.Default.AutoFixHigh,
                onClick = goSetup
            )
        }
    }

    Section(
        if (running) "Bot chal raha hai ✅" else "Bot band hai",
        "Teen cheezein tayyar hon to Start dabayein."
    ) {
        StatusRow(waOk, "WhatsApp token + Phone Number ID (Setup tab)")
        StatusRow(aiOk, "${provider.label} API key (Setup tab)")
        StatusRow(connOk, if (store.mode == "RELAY") "Relay (Setup tab, khud ban jata hai)" else "Local mode (Advanced tab)")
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
    var cfAcc by remember { mutableStateOf(store.cfAccountId) }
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
                "Sifarish: Setup tab ka Cloudflare token dene se relay khud ban jata hai. Uska URL kabhi nahi badalta, tunnel ki zaroorat nahi."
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
                help = "Setup tab khud bhar deta hai. Sirf tab badlein jab aap ne relay khud (manually) deploy kiya ho.",
                placeholder = "https://wa-ai-relay.naam.workers.dev",
                keyboardType = KeyboardType.Uri
            )
            AppField(
                "Cloudflare Account ID (optional)", cfAcc, { cfAcc = it; store.cfAccountId = it },
                help = "Aam taur par khali chhorein. Sirf tab jab Setup 'account nahi mila' kahe: dash.cloudflare.com → Workers & Pages → right side 'Account ID'."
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

// ───────────────────────── SETUP (aasan, ek button) ─────────────────────────
@Composable
fun SetupScreen(store: SettingsStore) {
    val ctx = LocalContext.current
    val lines by AutoSetup.lines.collectAsState()
    val busy by AutoSetup.busy.collectAsState()

    var waToken by remember { mutableStateOf(store.waToken) }
    var provider by remember { mutableStateOf(store.providerEnum()) }
    var aiKey by remember(provider) { mutableStateOf(store.keyFor(provider)) }
    var cf by remember { mutableStateOf(store.cfToken) }
    var appId by remember { mutableStateOf(store.appId) }
    var appSecret by remember { mutableStateOf(store.appSecret) }

    Section(
        "Aasan Setup",
        "Neeche sirf 3 tokens paste karein aur ek button dabayein. Phone Number ID, relay URL, verify token, secret, model aur baaqi sab app khud bhar deti hai. Sab kuch sirf aap ke phone mein save hota hai."
    ) {}

    Section("1) WhatsApp Access Token", "Zaroori") {
        SecretField(
            "WhatsApp Access Token", waToken,
            { waToken = it; store.waToken = it },
            help = "Meta ki taraf se di gayi lambi 'EAA...' chaabi jis se app WhatsApp par message le aur bhej sakti hai. " +
                "Kahan se: developers.facebook.com → My Apps → aap ki App → WhatsApp → API Setup → 'Generate access token'. " +
                "Phone Number ID app khud dhoond legi."
        )
        if (store.waPhoneId.isNotBlank()) {
            Text("Phone Number ID: ${store.waPhoneId}", style = MaterialTheme.typography.bodySmall)
        }
    }

    Section("2) AI ki API key", "Zaroori — jis AI se jawab chahiye us ki chaabi") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Provider.entries.forEach { p ->
                FilterChip(
                    selected = provider == p,
                    onClick = { provider = p; store.provider = p.name },
                    label = { Text(p.label) }
                )
            }
        }
        Text(provider.hint, style = MaterialTheme.typography.bodySmall)
        SecretField(
            "${provider.label} API key", aiKey,
            { aiKey = it; store.setKey(provider, it) },
            help = when (provider) {
                Provider.GEMINI -> "Google ke Gemini AI ki chaabi. Kahan se: aistudio.google.com → 'Get API key' (free). Is se text, voice, images aur PDF sab chalte hain."
                Provider.OPENROUTER -> "OpenRouter ki chaabi (bohat se AI models ek jagah). Kahan se: openrouter.ai → Keys → Create Key."
                Provider.GROQ -> "Groq ki chaabi (tez AI + voice Whisper). Kahan se: console.groq.com → API Keys → Create (free)."
            }
        )
        Text("Model: ${store.modelFor(provider)} (khud chuna hua; badalna ho to Advanced tab)", style = MaterialTheme.typography.bodySmall)
    }

    Section("3) Cloudflare token (free relay ke liye)", "Zaroori — tunnel ki jagah") {
        SecretField(
            "Cloudflare API Token", cf,
            { cf = it; store.cfToken = it },
            help = "Is se app aap ke free Cloudflare account par ek chhota 'postman' (relay) khud bana leti hai jo WhatsApp ke messages phone tak pohanchata hai. " +
                "Kahan se: dash.cloudflare.com (free account) → My Profile → API Tokens → Create Token → template 'Edit Cloudflare Workers' → Continue → Create Token."
        )
    }

    Section("4) Meta App ID aur Secret", "Optional — dene se Meta ka webhook bhi khud set ho jata hai") {
        AppField(
            "Meta App ID", appId, { appId = it; store.appId = it },
            help = "Aap ki Meta app ka number. Kahan se: developers.facebook.com → App settings → Basic → 'App ID'.",
            keyboardType = KeyboardType.Number
        )
        SecretField(
            "Meta App Secret", appSecret, { appSecret = it; store.appSecret = it },
            help = "Isi page par 'App secret' (Show dabayein). Sirf Meta ka webhook khud set karne ke liye; kisi aur ko nahi jata."
        )
    }

    Section("Shuru karein") {
        ActionButton(
            text = if (busy) "Ho raha hai..." else "Sab kuch khud set karein",
            description = "Phone Number ID dhoondta hai, relay banata hai, webhook set karta hai, AI test karta hai aur bot start kar deta hai. Kuch ghalat ho to neeche saaf likha aata hai.",
            icon = Icons.Default.AutoFixHigh,
            enabled = !busy && waToken.isNotBlank() && aiKey.isNotBlank() &&
                (cf.isNotBlank() || store.relayUrl.startsWith("https://") || store.mode == "LOCAL"),
            onClick = { AutoSetup.start(ctx, store) }
        )
        ResultLines(lines)
    }

    if (store.relayUrl.startsWith("https://")) {
        Section("Agar Meta mein khud daalna ho", "Sirf tab jab App ID/Secret nahi diya. Meta → WhatsApp → Configuration → Webhook.") {
            CopyRow("Callback URL", store.relayUrl.trim().trimEnd('/') + "/webhook", "Meta ke 'Callback URL' box mein paste karein.")
            CopyRow("Verify token", store.verifyToken, "Meta ke 'Verify token' box mein paste karein; phir 'messages' Subscribe karein.")
        }
    }
}

// ───────────────────────── ADVANCED ─────────────────────────
@Composable
fun AdvancedScreen(store: SettingsStore) {
    Text(
        "Yahan woh settings hain jo app ne khud bhar di hain. Aam taur par yahan kuch badalne ki zaroorat nahi.",
        style = MaterialTheme.typography.bodyMedium
    )
    ConnectScreen(store)
    WhatsAppScreen(store)
    AiScreen(store)
}

// ───────────────────────── HELP ─────────────────────────
@Composable
fun HelpScreen() {
    Section("3 qadam mein shuru karein") {
        Text(
            "1. Setup tab kholein.\n" +
                "2. WhatsApp token, AI key aur Cloudflare token paste karein (har box ke neeche likha hai ke kahan se milta hai).\n" +
                "3. 'Sab kuch khud set karein' dabayein. Bas! Bot chal jayega aur WhatsApp ke messages AI tak jayenge.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
    Section("Yeh teeno cheezein kya hain?") {
        Text(
            "• WhatsApp Access Token: Meta ki chaabi jis se app WhatsApp par message le/bhej sakti hai.\n" +
                "• AI key: Gemini/OpenRouter/Groq ki chaabi jis se jawab banta hai.\n" +
                "• Cloudflare token: free relay banane ki ijazat. Relay ek chhota postman hai jis ka pata kabhi nahi badalta, is liye tunnel ki zaroorat nahi.\n" +
                "• Meta App ID/Secret (optional): Meta ka webhook khud set karne ke liye.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
    Section("Jawab nahi aa raha to") {
        Text(
            "• Home → 'Sab kuch check karein' dabayein; woh batata hai masla kahan hai.\n" +
                "• 'Meta ne koi webhook nahi bheja' → Meta App ID/Secret daal kar Setup dobara chalayein, ya Callback URL/Verify token Meta mein khud daalein aur 'messages' subscribe karein.\n" +
                "• Token error → temporary token 24 ghante mein expire hota hai; naya token paste karke Setup dobara chalayein.\n" +
                "• Test mode mein aap ka number Meta ki 'To' list mein add + verified hona chahiye.\n" +
                "• Bot sirf us ke message ka jawab de sakta hai jis ne pichle 24 ghante mein aap ko message kiya ho.\n" +
                "• Screen off par band ho jaye to Home → 'Battery restriction hataein'.\n" +
                "• Activity log mein 'Delivery fail' dikhe to Meta ka error code us mein likha hota hai.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
    Section("Privacy") {
        Text(
            "Relay sirf Meta ke webhook ko thodi der queue mein rakhta hai (app uthate hi hata deta hai, warna 10 minute mein khud mit jata hai). " +
                "Tokens aur keys sirf aap ke phone mein hain.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
