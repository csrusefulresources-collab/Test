# WA AI Bridge v2 (WhatsApp Cloud API ⇄ Gemini / OpenRouter / Groq)

Android app (Kotlin + Jetpack Compose) + ek free Cloudflare **Relay** (tunnel ki zaroorat nahi).

```
WhatsApp ─► Meta ─► Relay (Cloudflare, permanent URL) ◄─ App har 2 sec mein message uthati hai
                                                          │
                          WhatsApp ◄─ App ◄─ Gemini/OpenRouter/Groq
```

## 1) APK banana (GitHub)
Repo mein push karein → Actions → "Build APK" → Artifacts se APK download.

## 2) Relay deploy (ek dafa, free)
**Aasan tareeqa (Cloudflare dashboard):**
Workers & Pages → Create → *Import a repository* (GitHub) → yeh repo → **Root directory: `relay`** → Deploy.
Jo `https://wa-ai-relay.<naam>.workers.dev` URL mile, woh app mein daalna hai.

**Doosra tareeqa (GitHub Actions):** repo secrets `CLOUDFLARE_API_TOKEN` + `CLOUDFLARE_ACCOUNT_ID` banayein,
phir Actions → "Deploy Relay" → Run workflow.

## 3) App setup
1. **Connect tab**: Relay URL paste → *Relay ko connect karein*.
2. Meta Developer → WhatsApp → Configuration → Webhook: Callback URL (app mein dikhta hai, `/webhook` ke saath) + Verify token → Verify and save → **messages** Subscribe.
3. **WhatsApp tab**: Access token, Phone Number ID, WABA ID → Save → *Webhook subscribe karein* → *Token check*.
4. **AI tab**: provider + key → *API key test*.
5. **Home**: *Bot Start* → *Sab kuch check karein*.

## Jawab na aaye to
Home → "Sab kuch check karein" batata hai: token theek hai? AI chal raha hai? Relay jawab de raha hai?
Meta ne aakhri webhook kab bheja? Bot poll kar raha hai? Activity log mein har message/error aur "Delivery fail" ka Meta error code dikhta hai.

## Local mode (purana tareeqa)
Connect tab mein "Local + tunnel": phone par server + cloudflared/ngrok. Free URL badalta rehta hai, is liye Relay behtar hai.

## Support
| | Gemini | OpenRouter | Groq |
|---|---|---|---|
| Text | ✅ | ✅ | ✅ |
| Images | ✅ | ✅ | ✅ (auto vision model) |
| Voice | ✅ | ✅ (Groq key ho to Whisper) | ✅ Whisper |
| PDF | ✅ | ✅ | ❌ |
| TXT/CSV/JSON | ✅ | ✅ | ✅ |

## Notes
- Relay free plan ke andar rehta hai (2-second polling ≈ 43k requests/din, limit 100k).
- Relay secret bhool jayein to Cloudflare par worker delete karke dobara deploy karein.
- Bot sirf pichle 24 ghante mein message karne wale ko jawab de sakta hai (WhatsApp ka rule).
- WhatsApp mein `/reset` = chat history clear.
