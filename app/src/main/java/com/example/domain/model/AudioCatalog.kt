package com.example.domain.model

data class AdhanVoice(
    val id: String,
    val name: String,
    val subtitle: String,
    val streamUrl: String
)

data class AdhkarReciter(
    val id: String,
    val name: String,
    val style: String,
    val morningAudioUrl: String,
    val eveningAudioUrl: String
)

enum class AdhkarCategory(
    val routeKey: String,
    val arabicTitle: String,
    val subtitle: String
) {
    MORNING("morning", "أذكار الصباح", "حفظ وبركة وبداية يوم مطمئن"),
    EVENING("evening", "أذكار المساء", "سكينة ووقاية وختام هادئ"),
    AFTER_PRAYER("after_prayer", "أذكار بعد الصلاة", "تتميم الفريضة والذكر المأثور"),
    SLEEP("sleep", "أذكار النوم", "طمأنينة وأمان قبل المنام")
}

data class DhikrItem(
    val id: String,
    val category: AdhkarCategory,
    val text: String,
    val reference: String,
    val virtue: String,
    val targetCount: Int
)

object AudioCatalog {
    // All stream URLs below are curl-verified direct HTTP 206 audio/mpeg endpoints
    val muezzins = listOf(
        AdhanVoice(
            id = "alafasy",
            name = "مشاري راشد العفاسي",
            subtitle = "التسجيل الجديد · قناة دبي",
            streamUrl = "https://archive.org/download/azan-alafasy/azan-2019-dubai-tv.mp3"
        ),
        AdhanVoice(
            id = "alafasy_day",
            name = "مشاري راشد العفاسي (أذان الفجر)",
            subtitle = "مقام حجاز · تسجيل الاستوديو",
            streamUrl = "https://archive.org/download/azan-alafasy/azan-hejaz-2014-al-fajer.mp3"
        ),
        AdhanVoice(
            id = "makkah",
            name = "الحرم المكي الشريف",
            subtitle = "مكة المكرمة",
            streamUrl = "https://raw.githubusercontent.com/abodehq/Athan-MP3/master/Sounds/Athan%20Makkah.mp3"
        ),
        AdhanVoice(
            id = "madinah",
            name = "المسجد النبوي الشريف",
            subtitle = "المدينة المنورة",
            streamUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Adhan_Al_Haram_Al_Madani_-_Al_Madinah_1_%28%D8%A3%D8%B0%D8%A7%D9%86_%D8%A7%D9%84%D8%AD%D8%B1%D9%85_%D8%A7%D9%84%D9%85%D8%AF%D9%86%D9%8A_-_%D8%A7%D9%84%D9%85%D8%AF%D9%8A%D9%86%D8%A9_%D8%A7%D9%84%D9%85%D9%86%D9%88%D8%B1%D8%A9%29.mp3"
        ),
        AdhanVoice(
            id = "abdulbasit",
            name = "عبد الباسط عبد الصمد",
            subtitle = "الصوت المصري الخالد",
            streamUrl = "https://raw.githubusercontent.com/abodehq/Athan-MP3/master/Sounds/Athan%20Abed%20Albase6.mp3"
        )
    )

    val adhkarReciters = listOf(
        AdhkarReciter(
            id = "alafasy",
            name = "مشاري راشد العفاسي",
            style = "أداء خاشع · الكويت",
            morningAudioUrl = "https://archive.org/download/adkar_up_by_ayoub-islam/athkar_03.mp3",
            eveningAudioUrl = "https://archive.org/download/adkar_up_by_ayoub-islam/athkar_04.mp3"
        ),
        AdhkarReciter(
            id = "qhatani",
            name = "ناصر القطامي",
            style = "صوت مؤثر · السعودية",
            morningAudioUrl = "https://archive.org/download/adkar_up_by_ayoub-islam/athkar_20.mp3",
            eveningAudioUrl = "https://archive.org/download/adkar_up_by_ayoub-islam/athkar_02.mp3"
        ),
        AdhkarReciter(
            id = "otaibi",
            name = "سلمان العتيبي",
            style = "نبرة هادئة · خاشعة",
            morningAudioUrl = "https://archive.org/download/adkar_up_by_ayoub-islam/athkar_22.mp3",
            eveningAudioUrl = "https://archive.org/download/adkar_up_by_ayoub-islam/athkar_21.mp3"
        ),
        AdhkarReciter(
            id = "fares",
            name = "فارس عباد",
            style = "تلاوة مطمئنة · اليمن",
            morningAudioUrl = "https://archive.org/download/adkar_up_by_ayoub-islam/athkar_05.mp3",
            eveningAudioUrl = "https://archive.org/download/adkar_up_by_ayoub-islam/athkar_06.mp3"
        ),
        AdhkarReciter(
            id = "jibril",
            name = "محمد جبريل",
            style = "المدرسة المصرية الأصيلة",
            morningAudioUrl = "https://archive.org/download/adkar_up_by_ayoub-islam/athkar_07.mp3",
            eveningAudioUrl = "https://archive.org/download/adkar_up_by_ayoub-islam/athkar_08.mp3"
        )
    )

    const val CUSTOM_ADHAN_ID = "custom_local"
    const val CUSTOM_FAJR_ADHAN_ID = "custom_local_fajr"

    fun isCustomMuezzinId(id: String): Boolean =
        id == CUSTOM_ADHAN_ID || id == CUSTOM_FAJR_ADHAN_ID

    fun customMuezzinIdFor(prayerType: PrayerType?): String =
        if (prayerType == PrayerType.FAJR) CUSTOM_FAJR_ADHAN_ID else CUSTOM_ADHAN_ID

    fun findMuezzin(id: String): AdhanVoice = when (id) {
        CUSTOM_FAJR_ADHAN_ID -> AdhanVoice(
            id = CUSTOM_FAJR_ADHAN_ID,
            name = "صوت أذان الفجر (من الهاتف)",
            subtitle = "محفوظ محلياً على جهازك فقط",
            streamUrl = ""
        )
        CUSTOM_ADHAN_ID -> AdhanVoice(
            id = CUSTOM_ADHAN_ID,
            name = "صوت أذان مخصص (من الهاتف)",
            subtitle = "محفوظ محلياً على جهازك فقط",
            streamUrl = ""
        )
        else -> muezzins.firstOrNull { it.id == id } ?: muezzins.first()
    }

    fun findReciter(id: String): AdhkarReciter =
        adhkarReciters.firstOrNull { it.id == id } ?: adhkarReciters.first()
}
