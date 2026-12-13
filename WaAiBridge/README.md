# WA AI Bridge v3 — WhatsApp ⇄ Gemini / OpenRouter / Groq

Sirf 3 tokens paste karein, baaqi sab app khud karti hai (tunnel nahi, URLs khud).

## APK banana
Repo mein push → Actions → "Build APK" → Artifacts se APK download.

## Istemal (Setup tab)
1. **WhatsApp Access Token** — developers.facebook.com → App → WhatsApp → API Setup → Generate access token.
2. **AI key** — Gemini (aistudio.google.com) / OpenRouter (openrouter.ai) / Groq (console.groq.com).
3. **Cloudflare API Token** — dash.cloudflare.com → My Profile → API Tokens → Create Token → template *Edit Cloudflare Workers*.
4. (Optional) **Meta App ID + Secret** — Meta webhook khud set ho jata hai.
5. **"Sab kuch khud set karein"** dabayein.

App khud: Phone Number ID/WABA ID dhoondti hai → Cloudflare par relay deploy karti hai (URL khud) →
verify token/secret set karti hai → Meta webhook set karti hai (agar App ID/Secret diya) →
messages ke liye subscribe karti hai → AI test karti hai → bot start karti hai.

Agar App ID/Secret nahi diya to Callback URL + Verify token Setup tab ke neeche copy buttons se Meta mein ek dafa paste karein.

## Jawab na aaye to
Home → "Sab kuch check karein". Activity log mein har message/error dikhta hai.

## Advanced tab
Phone ID, WABA ID, allowed numbers, test message, models, system prompt, manual Relay URL, local+tunnel mode.

## Support
| | Gemini | OpenRouter | Groq |
|---|---|---|---|
| Text | ✅ | ✅ | ✅ |
| Images | ✅ | ✅ | ✅ |
| Voice | ✅ | ✅ (Groq key ho to Whisper) | ✅ |
| PDF | ✅ | ✅ | ❌ |
| TXT/CSV/JSON | ✅ | ✅ | ✅ |

`relay/` folder wahi worker hai jo app Cloudflare par bhejti hai (manual deploy ke liye bhi: Cloudflare → Import repository → Root `relay`).
WhatsApp mein `/reset` = chat history clear. Bot sirf pichle 24 ghante mein message karne walon ko jawab de sakta hai.
