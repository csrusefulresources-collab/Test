# Accessible Media Player (Kotlin + Jetpack Compose)

Created by Mir Nasir

Lua wale Accessible Media Player ka mukammal Kotlin / Jetpack Compose version.
Video aur audio player, folder browse, search, sort, repeat, speed, rename, share, delete,
background playback aur About (usage guide) ke saath.

## APK banane ke 3 tareeqe

### 1) GitHub Actions (sab se aasan, PC par kuch install karne ki zaroorat nahi)
1. GitHub par naya repository banayen.
2. Is folder ki saari files (hidden folder `.github` samet) us repository mein upload / push karein.
3. Repository ke **Actions** tab mein **Build APK** workflow khud chalega (ya **Run workflow** dabayen).
4. Workflow khatam hone par us run ke page ke neeche **Artifacts** se `MirMediaPlayer-debug-apk` download karein.
   Us zip ke andar `app-debug.apk` hai; use phone mein install karein.

### 2) Android Studio
1. Android Studio (Koala ya naya) mein **Open** se is folder ko kholen.
2. Gradle sync mukammal hone den.
3. **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. APK yahan milega: `app/build/outputs/apk/debug/app-debug.apk`

### 3) Command line
Gradle 8.9+, JDK 17 aur Android SDK (platform 34) install hon, phir:

    gradle assembleDebug

(Agar `gradlew` chahiye ho to aik dafa `gradle wrapper --gradle-version 8.9` chalayen.)

## Technical maloomat
- minSdk 26 (Android 8.0), targetSdk / compileSdk 34
- Kotlin 1.9.24, Compose BOM 2024.06.00, Media3 (ExoPlayer) 1.3.1, AGP 8.5.2
- Files MediaStore se aati hain (scoped storage); Rename / Delete par naye Android mein system ka tasdeeqi dialog aata hai.
