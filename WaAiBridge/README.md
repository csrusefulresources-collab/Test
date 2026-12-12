# WA AI Bridge (WhatsApp Cloud API ⇄ Gemini / OpenRouter / Groq)

Android app (Kotlin + Jetpack Compose). Phone par ek chhota webhook server chalta hai;
WhatsApp message → AI → jawab wapas WhatsApp mein. Text, voice, images aur documents support.

## 1) APK GitHub se banana
1. GitHub par naya repo banayein aur is folder ki saari files upload/push karein (`.github` folder samet).
2. Repo → **Actions** → "Build APK" (push par khud chalta hai, ya *Run workflow*).
3. Complete hone par run ke andar **Artifacts → WaAiBridge-debug-apk** download karein, zip kholen, APK install karein.

## 2) WhatsApp Cloud API (Meta)
1. developers.facebook.com → Create App → Business → WhatsApp add karein.
2. API Setup se **Phone number ID** aur **Access token** lein (permanent token: System User se).
3. Test mode mein apna number "To" list mein add karein.

## 3) App mein setup
- **WhatsApp tab**: token + phone number ID paste karke Save.
- **AI tab**: Gemini / OpenRouter / Groq chunein, API key paste karein, *Test* dabayein, Save.
- **Home tab**: Bot Start.

## 4) Webhook ke liye public HTTPS URL (zaroori)
Meta sirf public HTTPS URL par message bhejta hai, aur phone ka local server internet par nahi hota.
Is liye ek tunnel chahiye. Sab se aasan (Termux mein):
```
pkg install cloudflared
cloudflared tunnel --url http://localhost:8080
```
Jo `https://....trycloudflare.com` link mile woh Home tab ke **Public HTTPS URL** mein paste karein.
Phir Meta → WhatsApp → Configuration → Webhook mein:
- Callback URL: (app mein dikhne wala, `.../webhook` ke saath)
- Verify token: (app mein dikhne wala)
- **messages** field ko Subscribe karein.

(ngrok bhi chal sakta hai. Free quick-tunnel URL har baar badalta hai.)

## Support table
| | Gemini | OpenRouter | Groq |
|---|---|---|---|
| Text | ✅ | ✅ | ✅ |
| Images | ✅ | ✅ (vision model) | ✅ (auto Llama-4 vision) |
| Voice | ✅ | ✅ (Groq key ho to Whisper, warna model audio) | ✅ Whisper |
| PDF | ✅ | ✅ | ❌ |
| TXT/CSV/JSON | ✅ | ✅ | ✅ |

## Commands
WhatsApp mein `/reset` bhejein to us chat ki history clear ho jati hai.

## Notes
- API keys SharedPreferences mein save hoti hain (device par).
- WhatsApp ka 24-ghante customer-service window: bot sirf user ke message ka jawab de sakta hai.
- Debug APK debug-key se sign hoti hai, seedha install ho jati hai.
