package com.example.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.domain.model.AdhanVoice
import com.example.domain.model.AdhkarCategory
import com.example.domain.model.AdhkarReciter
import com.example.domain.model.AppLanguage
import com.example.domain.model.AsrMadhab
import com.example.domain.model.CalculationMethod
import com.example.domain.model.PrayerType
import com.example.domain.model.SebhaDhikrOption
import com.example.domain.model.ThemeMode

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ARABIC }

@Composable
fun tr(ar: String, en: String): String =
    if (LocalAppLanguage.current == AppLanguage.ENGLISH) en else ar

fun PrayerType.displayName(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) {
    when (this) {
        PrayerType.FAJR -> "Fajr"
        PrayerType.SUNRISE -> "Sunrise"
        PrayerType.DHUHR -> "Dhuhr"
        PrayerType.ASR -> "Asr"
        PrayerType.MAGHRIB -> "Maghrib"
        PrayerType.ISHA -> "Isha"
    }
} else {
    arabicName
}

fun CalculationMethod.displayName(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) {
    when (this) {
        CalculationMethod.EGYPT -> "Egyptian General Authority"
        CalculationMethod.UMM_AL_QURA -> "Umm al-Qura (Makkah)"
        CalculationMethod.MWL -> "Muslim World League"
        CalculationMethod.ISNA -> "North America (ISNA)"
        CalculationMethod.KARACHI -> "University of Karachi"
        CalculationMethod.DUBAI -> "Dubai"
        CalculationMethod.KUWAIT -> "Kuwait"
    }
} else {
    arabicName
}

fun AsrMadhab.displayName(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) {
    when (this) {
        AsrMadhab.SHAFI -> "Shafi'i / Maliki / Hanbali"
        AsrMadhab.HANAFI -> "Hanafi"
    }
} else {
    arabicName
}

fun ThemeMode.displayName(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) {
    when (this) {
        ThemeMode.SYSTEM -> "System default"
        ThemeMode.LIGHT -> "Warm light"
        ThemeMode.DARK -> "Calm dark"
    }
} else {
    arabicName
}

fun AdhkarCategory.displayTitle(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) {
    when (this) {
        AdhkarCategory.MORNING -> "Morning Adhkar"
        AdhkarCategory.EVENING -> "Evening Adhkar"
        AdhkarCategory.AFTER_PRAYER -> "After Prayer"
        AdhkarCategory.SLEEP -> "Sleep Adhkar"
    }
} else {
    arabicTitle
}

fun AdhanVoice.displayName(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) {
    when (id) {
        "alafasy" -> "Mishary Rashid Alafasy"
        "alafasy_day" -> "Mishary Rashid Alafasy (Fajr)"
        "makkah" -> "Masjid al-Haram (Makkah)"
        "madinah" -> "Al-Masjid an-Nabawi (Madinah)"
        "abdulbasit" -> "Abdul Basit Abdus Samad"
        "custom_local_fajr" -> "Fajr Adhan (From Phone)"
        "custom_local" -> "Custom Adhan (From Phone)"
        else -> name
    }
} else {
    name
}

fun AdhanVoice.displaySubtitle(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) {
    when (id) {
        "alafasy" -> "New recording · Dubai TV"
        "alafasy_day" -> "Fajr Adhan · Hijaz studio"
        "makkah" -> "Makkah"
        "madinah" -> "Madinah"
        "abdulbasit" -> "Classic Egyptian recitation"
        "custom_local_fajr", "custom_local" -> "Saved locally on this device only"
        else -> subtitle
    }
} else {
    subtitle
}

fun AdhkarReciter.displayName(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) {
    when (id) {
        "alafasy" -> "Mishary Rashid Alafasy"
        "qhatani" -> "Nasser Al-Qatami"
        "otaibi" -> "Salman Al-Otaibi"
        "fares" -> "Fares Abbad"
        "jibril" -> "Muhammad Jibril"
        else -> name
    }
} else {
    name
}

fun AdhkarReciter.displayStyle(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) {
    when (id) {
        "alafasy" -> "Serene · Kuwait"
        "qhatani" -> "Heartfelt · Saudi Arabia"
        "otaibi" -> "Calm tone · Serene"
        "fares" -> "Soothing recitation · Yemen"
        "jibril" -> "Classic Egyptian style"
        else -> style
    }
} else {
    style
}

fun SebhaDhikrOption.displayVirtue(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) {
    when (id) {
        "subhanallah" -> "Fills the scales; traditionally recited 33 times after prayer."
        "alhamdulillah" -> "The best supplication; fills what is between heaven and earth."
        "allahuakbar" -> "Exalting Allah and completing post-prayer glorification."
        "subhan_wabihamdihi" -> "Reciting 100 times brings forgiveness of sins."
        "subhan_azeem" -> "Two phrases light on the tongue, heavy on the scales."
        "istighfar" -> "Brings relief from worry, provision, and forgiveness."
        "tahlil" -> "The best remembrance, bringing immense reward and protection."
        "salawat" -> "Whoever sends one blessing upon the Prophet receives ten."
        "hawqala" -> "A treasure from the treasures of Paradise."
        "hasbi" -> "Sufficiency and reliance upon Allah in every affair."
        "rabbighfirli" -> "A comprehensive supplication for mercy and forgiveness."
        "custom" -> "Custom dhikr added by you"
        else -> virtue
    }
} else {
    virtue
}
