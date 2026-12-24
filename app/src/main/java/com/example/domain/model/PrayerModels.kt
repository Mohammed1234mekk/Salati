package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PrayerType(
    val arabicName: String,
    val isObligatory: Boolean,
    val notificationId: Int,
    val requestCode: Int
) {
    FAJR("الفجر", true, 1001, 2001),
    SUNRISE("الشروق", false, 1002, 2002),
    DHUHR("الظهر", true, 1003, 2003),
    ASR("العصر", true, 1004, 2004),
    MAGHRIB("المغرب", true, 1005, 2005),
    ISHA("العشاء", true, 1006, 2006)
}

enum class CalculationMethod(
    val arabicName: String,
    val fajrAngle: Double,
    val ishaAngle: Double,
    val ishaIsIntervalMinutes: Boolean = false,
    val ishaIntervalMinutes: Int = 90
) {
    EGYPT("الهيئة المصرية العامة للمساحة", 19.5, 17.5),
    UMM_AL_QURA("أم القرى (مكة المكرمة)", 18.5, 0.0, true, 90),
    MWL("رابطة العالم الإسلامي", 18.0, 17.0),
    ISNA("أمريكا الشمالية (ISNA)", 15.0, 15.0),
    KARACHI("جامعة العلوم الإسلامية (كراتشي)", 18.0, 18.0),
    DUBAI("دبي", 18.2, 18.2),
    KUWAIT("الكويت", 18.0, 17.5)
}

enum class AsrMadhab(val arabicName: String, val shadowFactor: Double) {
    SHAFI("الشافعي والمالكي والحنبلي", 1.0),
    HANAFI("الحنفي", 2.0)
}

enum class ThemeMode(val arabicName: String) {
    SYSTEM("تلقائي حسب النظام"),
    LIGHT("نهاري دافئ"),
    DARK("ليلي هادئ")
}

enum class AppLanguage(val code: String, val nativeName: String) {
    ARABIC("ar", "العربية"),
    ENGLISH("en", "English")
}

data class PrayerTimeItem(
    val type: PrayerType,
    val timeMillis: Long,
    val formattedTime: String,
    val isNext: Boolean = false,
    val alertEnabled: Boolean = true,
    val completed: Boolean = false
)

data class CityPreset(
    val name: String,
    val country: String,
    val englishName: String,
    val englishCountry: String,
    val latitude: Double,
    val longitude: Double,
    val timeZoneId: String,
    val defaultMethod: CalculationMethod = CalculationMethod.MWL
)

object PresetCities {
    val all = listOf(
        CityPreset("القاهرة", "مصر", "Cairo", "Egypt", 30.0444, 31.2357, "Africa/Cairo", CalculationMethod.EGYPT),
        CityPreset("الإسكندرية", "مصر", "Alexandria", "Egypt", 31.2001, 29.9187, "Africa/Cairo", CalculationMethod.EGYPT),
        CityPreset("الجيزة", "مصر", "Giza", "Egypt", 30.0131, 31.2089, "Africa/Cairo", CalculationMethod.EGYPT),
        CityPreset("مكة المكرمة", "السعودية", "Makkah", "Saudi Arabia", 21.4225, 39.8262, "Asia/Riyadh", CalculationMethod.UMM_AL_QURA),
        CityPreset("المدينة المنورة", "السعودية", "Madinah", "Saudi Arabia", 24.4672, 39.6111, "Asia/Riyadh", CalculationMethod.UMM_AL_QURA),
        CityPreset("الرياض", "السعودية", "Riyadh", "Saudi Arabia", 24.7136, 46.6753, "Asia/Riyadh", CalculationMethod.UMM_AL_QURA),
        CityPreset("جدة", "السعودية", "Jeddah", "Saudi Arabia", 21.4858, 39.1925, "Asia/Riyadh", CalculationMethod.UMM_AL_QURA),
        CityPreset("القدس الشريف", "فلسطين", "Jerusalem", "Palestine", 31.7767, 35.2345, "Asia/Jerusalem", CalculationMethod.MWL),
        CityPreset("عمّان", "الأردن", "Amman", "Jordan", 31.9454, 35.9284, "Asia/Amman", CalculationMethod.MWL),
        CityPreset("دبي", "الإمارات", "Dubai", "UAE", 25.2048, 55.2708, "Asia/Dubai", CalculationMethod.DUBAI),
        CityPreset("أبوظبي", "الإمارات", "Abu Dhabi", "UAE", 24.4539, 54.3773, "Asia/Dubai", CalculationMethod.DUBAI),
        CityPreset("الكويت", "الكويت", "Kuwait City", "Kuwait", 29.3759, 47.9774, "Asia/Kuwait", CalculationMethod.KUWAIT),
        CityPreset("الدوحة", "قطر", "Doha", "Qatar", 25.2854, 51.5310, "Asia/Qatar", CalculationMethod.UMM_AL_QURA),
        CityPreset("بغداد", "العراق", "Baghdad", "Iraq", 33.3152, 44.3661, "Asia/Baghdad", CalculationMethod.MWL),
        CityPreset("دمشق", "سوريا", "Damascus", "Syria", 33.5138, 36.2765, "Asia/Damascus", CalculationMethod.MWL),
        CityPreset("الرباط", "المغرب", "Rabat", "Morocco", 34.0209, -6.8416, "Africa/Casablanca", CalculationMethod.MWL),
        CityPreset("تونس", "تونس", "Tunis", "Tunisia", 36.8065, 10.1815, "Africa/Tunis", CalculationMethod.MWL),
        CityPreset("الجزائر", "الجزائر", "Algiers", "Algeria", 36.7538, 3.0588, "Africa/Algiers", CalculationMethod.MWL),
        CityPreset("إسطنبول", "تركيا", "Istanbul", "Turkey", 41.0082, 28.9784, "Europe/Istanbul", CalculationMethod.MWL),
        CityPreset("لندن", "المملكة المتحدة", "London", "United Kingdom", 51.5072, -0.1276, "Europe/London", CalculationMethod.MWL)
    )

    fun findByName(name: String): CityPreset? = all.firstOrNull { it.name == name || it.englishName.equals(name, ignoreCase = true) }

    fun displayCityName(cityName: String, lang: AppLanguage): String {
        val preset = findByName(cityName)
        return when {
            preset != null && lang == AppLanguage.ENGLISH -> preset.englishName
            preset != null -> preset.name
            cityName == "موقعي الحالي" && lang == AppLanguage.ENGLISH -> "Current location"
            else -> cityName
        }
    }
}

data class UserPreferences(
    val cityName: String = "القاهرة",
    val latitude: Double = 30.0444,
    val longitude: Double = 31.2357,
    val timeZoneId: String = "Africa/Cairo",
    val calculationMethod: CalculationMethod = CalculationMethod.EGYPT,
    val asrMadhab: AsrMadhab = AsrMadhab.SHAFI,
    val muezzinId: String = "alafasy",
    val fajrMuezzinId: String = "alafasy_day",
    val dhuhrMuezzinId: String = "",
    val asrMuezzinId: String = "",
    val maghribMuezzinId: String = "",
    val ishaMuezzinId: String = "",
    val adhkarReciterId: String = "alafasy",
    val overlayEnabled: Boolean = false,
    val autoLocationEnabled: Boolean = true,
    val preAdhanReminderEnabled: Boolean = true,
    val iqamaReminderEnabled: Boolean = true,
    val checkIn40ReminderEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appLanguage: AppLanguage = AppLanguage.ARABIC,
    val fajrAlert: Boolean = true,
    val sunriseAlert: Boolean = false,
    val dhuhrAlert: Boolean = true,
    val asrAlert: Boolean = true,
    val maghribAlert: Boolean = true,
    val ishaAlert: Boolean = true,
    val fajrOffsetMin: Int = 0,
    val sunriseOffsetMin: Int = 0,
    val dhuhrOffsetMin: Int = 0,
    val asrOffsetMin: Int = 0,
    val maghribOffsetMin: Int = 0,
    val ishaOffsetMin: Int = 0
) {
    fun muezzinIdFor(type: PrayerType): String = when (type) {
        PrayerType.FAJR -> fajrMuezzinId.ifBlank { muezzinId }
        PrayerType.DHUHR -> dhuhrMuezzinId.ifBlank { muezzinId }
        PrayerType.ASR -> asrMuezzinId.ifBlank { muezzinId }
        PrayerType.MAGHRIB -> maghribMuezzinId.ifBlank { muezzinId }
        PrayerType.ISHA -> ishaMuezzinId.ifBlank { muezzinId }
        PrayerType.SUNRISE -> muezzinId
    }

    fun isAlertEnabled(type: PrayerType): Boolean = when (type) {
        PrayerType.FAJR -> fajrAlert
        PrayerType.SUNRISE -> sunriseAlert
        PrayerType.DHUHR -> dhuhrAlert
        PrayerType.ASR -> asrAlert
        PrayerType.MAGHRIB -> maghribAlert
        PrayerType.ISHA -> ishaAlert
    }

    fun offsetMinutes(type: PrayerType): Int = when (type) {
        PrayerType.FAJR -> fajrOffsetMin
        PrayerType.SUNRISE -> sunriseOffsetMin
        PrayerType.DHUHR -> dhuhrOffsetMin
        PrayerType.ASR -> asrOffsetMin
        PrayerType.MAGHRIB -> maghribOffsetMin
        PrayerType.ISHA -> ishaOffsetMin
    }
}

@Keep
@IgnoreExtraProperties
data class SyncedUserSettings(
    val userId: String = "",
    val displayName: String = "",
    val cityName: String = "القاهرة",
    val latitude: Double = 30.0444,
    val longitude: Double = 31.2357,
    val calculationMethod: String = CalculationMethod.EGYPT.name,
    val asrMadhab: String = AsrMadhab.SHAFI.name,
    val muezzinId: String = "alafasy",
    val adhkarReciterId: String = "alafasy",
    val overlayEnabled: Boolean = false,
    val themeMode: String = ThemeMode.SYSTEM.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DailyPrayerLog(
    val dateKey: String = "",
    val fajrDone: Boolean = false,
    val dhuhrDone: Boolean = false,
    val asrDone: Boolean = false,
    val maghribDone: Boolean = false,
    val ishaDone: Boolean = false,
    val morningAdhkarDone: Boolean = false,
    val eveningAdhkarDone: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isPrayerDone(type: PrayerType): Boolean = when (type) {
        PrayerType.FAJR -> fajrDone
        PrayerType.DHUHR -> dhuhrDone
        PrayerType.ASR -> asrDone
        PrayerType.MAGHRIB -> maghribDone
        PrayerType.ISHA -> ishaDone
        PrayerType.SUNRISE -> false
    }

    fun completedPrayersCount(): Int =
        listOf(fajrDone, dhuhrDone, asrDone, maghribDone, ishaDone).count { it }
}
