package com.mirnasir.mediaplayer.ui

data class GuideSection(val title: String, val body: String)

const val CREATED_BY = "Created by Mir Nasir"
const val APP_VERSION = "Version 1.0"

val GUIDE: List<GuideSection> = listOf(
    GuideSection(
        "Ye app kya hai",
        "Accessible Media Player aik video aur audio player hai jo khaas tor par screen reader (TalkBack / Jieshuo) " +
            "ke saath asaani se istemal karne ke liye banaya gaya hai. Is mein bare, saaf buttons hain, har button ki " +
            "awaaz wali tafseel hai, aur tamam folders aur files ko browse, search aur sort kiya ja sakta hai."
    ),
    GuideSection(
        "Pehli baar istemal",
        "1. App kholte hi storage / media ki permission mangi jati hai. 'Allow' karein.\n" +
            "2. Phir app aap ke phone ki saari video aur audio files khud scan kar leti hai. Scan ke dauran " +
            "upar likha hota hai 'Scanning storage'.\n" +
            "3. Scan mukammal hone par aakhri chuna hua folder khul jata hai (play nahi hota, aap Play dabayen).\n" +
            "4. Agar permission ghalti se 'Deny' ho gayi ho to Browse Folder dabayen, ya Phone Settings > Apps > " +
            "Accessible Media Player > Permissions se media / storage permission den."
    ),
    GuideSection(
        "Main screen ka layout",
        "Sab se upar track ki maloomat hoti hai: mode, folder ka naam, track number aur file ka naam.\n" +
            "Us ke neeche video screen (sirf Video Mode mein), phir waqt (guzra hua / kul) aur position slider.\n" +
            "Phir buttons ki panch qataren hain:\n" +
            "Qatar 1: Prev, Play/Pause, Next\n" +
            "Qatar 2: -10s, +10s, Audio Mode / Video Mode\n" +
            "Qatar 3: Repeat, Speed, Browse Folder, Search\n" +
            "Qatar 4: Vol -, Vol +, Rename, Share\n" +
            "Qatar 5: Delete, About"
    ),
    GuideSection(
        "Playback ke buttons",
        "Play / Pause: chalane ya rokne ke liye. Pehli dafa dabane par current list ki current file chalti hai.\n" +
            "Prev / Next: pichli ya agli file. List ke aakhir se aage jane par shuru ki file par aa jata hai.\n" +
            "-10s / +10s: 10 second peeche ya aage.\n" +
            "Slider: position badalne ke liye. TalkBack mein slider par upar / neeche swipe karke bhi position badal sakte hain; " +
            "slider guzra hua aur kul waqt bolta hai."
    ),
    GuideSection(
        "Video screen ke gestures",
        "Video Mode mein video ke upar:\n" +
            "• Aik dafa tap: Play / Pause\n" +
            "• Upar ki taraf swipe: Next file\n" +
            "• Neeche ki taraf swipe: Previous file\n" +
            "• Dayen swipe: 10 second aage\n" +
            "• Bayen swipe: 10 second peeche\n" +
            "TalkBack mein video screen par double tap karne se Play / Pause hota hai."
    ),
    GuideSection(
        "Audio Mode aur Video Mode",
        "Audio Mode / Video Mode button in dono ke darmiyan badalta hai. Video Mode mein sirf video files aur video " +
            "screen nazar aati hai. Audio Mode mein sirf audio files hoti hain aur screen par 'Audio Mode Active' likha hota hai. " +
            "Mode badalte hi us mode ka pasandida folder khul kar chalna shuru ho jata hai. Aap ka chuna hua mode agli dafa bhi yaad rehta hai."
    ),
    GuideSection(
        "Browse Folder",
        "Browse Folder se aap folders ki list dekhte hain. Sab se upar 'All Videos' ya 'All Audio' hota hai jis mein saari files " +
            "aik list mein hoti hain. Is ke baad har folder aur us mein files ki tadaad likhi hoti hai. Agar do folders ka naam same ho " +
            "to naam ke saath unka parent folder bhi likha hota hai.\n" +
            "Folder chunne par us ki files ki list aati hai; file chunte hi woh chalna shuru ho jati hai aur agli / pichli file isi folder ki hoti hai.\n" +
            "Folder aur file dono list mein neeche buttons hain: Sort (tarteeb), Search (talash), Rescan (storage dobara scan) aur Close / Back."
    ),
    GuideSection(
        "Search",
        "Main screen par Search button folder ya file ka naam likh kar talash karta hai. Nateeje mein 'Folders' aur 'Files' ke do hisse milte hain. " +
            "Folder list ya file list ke andar Search karne se sirf usi list mein talash hoti hai. File result chunne par woh chalti hai; " +
            "'Play All Matches' se tamam nateeje aik playlist ban kar chalte hain."
    ),
    GuideSection(
        "Sort (tarteeb)",
        "Sort ke 6 tareeqe hain: Name A se Z, Name Z se A, Size mein sab se bari pehle, sab se chhoti pehle, " +
            "Date mein sab se purani pehle, sab se nayi pehle. Ye tarteeb folders aur files dono par lagti hai. " +
            "Chalti hui file ki tarteeb badalne par gaana ya video ruk'ta nahi, sirf list ki tarteeb badalti hai. Tarteeb yaad rehti hai."
    ),
    GuideSection(
        "Repeat aur Speed",
        "Repeat button teen halaton mein badalta hai: Repeat All (poora folder dohrata hai), Repeat One (sirf maujooda file), " +
            "Repeat Off (aakhri file par ruk jata hai).\n" +
            "Speed button 1.0x, 1.25x, 1.5x, 1.75x aur 2.0x ke darmiyan badalta hai. Speed foran lagti hai aur agle tracks par bhi qaim rehti hai."
    ),
    GuideSection(
        "Volume",
        "Vol - aur Vol + media volume kam / zyada karte hain aur bolte hain ke ab volume kitne feesad hai."
    ),
    GuideSection(
        "Rename, Share aur Delete",
        "Rename: chalti hui file ka naam badalta hai. Agar aap extension (jaise .mp3) na likhen to purani extension khud lag jati hai.\n" +
            "Share: chalti hui file doosri app (WhatsApp, Bluetooth wagera) ko bhejta hai.\n" +
            "Delete: confirm karne ke baad file hamesha ke liye hata deta hai. Naye Android versions par system aik tasdeeqi dialog dikhata hai " +
            "(Allow / Delete); us par 'Allow' karna zaroori hai warna naam badalna ya hatana nahi hoga."
    ),
    GuideSection(
        "Background playback aur notification",
        "Audio ya video chalate hue Home dabane par chalta rehta hai (video Home dabane par ruk jati hai aur wapas aane par dobara chalti hai; " +
            "audio chalta rehta hai). Notification aur lock screen se Play, Pause, Next aur Previous control kiye ja sakte hain. " +
            "Poori tarah band karne ke liye Back dabayen ya recent apps se app hata den. " +
            "Android 13 aur us se naye mein notification dikhane ke liye notification permission 'Allow' karein."
    ),
    GuideSection(
        "TalkBack ke liye mashware",
        "• Har button aur uski haalat (Repeat, Speed, Play / Pause) bolti hai.\n" +
            "• Track badalne, pause / play, seek aur volume par screen reader khud elaan karta hai.\n" +
            "• List mein file par double tap karne se woh foran chalti hai.\n" +
            "• Browse Folder / Search ki list mein neeche ke buttons tak pahunchne ke liye aakhir tak swipe karein."
    ),
    GuideSection(
        "Masail aur hal",
        "• Koi file nahi milti: media permission check karein, phir Browse Folder > Rescan karein. Nayi copy ki hui file ko " +
            "Android ke media index mein aane mein kuch der lag sakti hai; phone ko aik dafa restart ya file manager se file khol kar dekhein.\n" +
            "• 'Unable to play this file': file ka format ya file kharab ho sakti hai. Next dabayen.\n" +
            "• Rename / Delete kaam nahi karta: system ka tasdeeqi dialog 'Allow' karein.\n" +
            "• Audio background mein ruk jata hai: battery optimization se is app ko mustasna (unrestricted) karein."
    )
)
