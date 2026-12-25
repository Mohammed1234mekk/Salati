package com.example.domain.prayer

import com.example.domain.model.AppLanguage
import java.util.Calendar
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

object QiblaCalculator {
    private const val KAABA_LAT = 21.422487
    private const val KAABA_LNG = 39.826206

    fun bearingDegrees(lat: Double, lng: Double): Double {
        val lat1 = Math.toRadians(lat)
        val lat2 = Math.toRadians(KAABA_LAT)
        val dLng = Math.toRadians(KAABA_LNG - lng)
        val y = sin(dLng)
        val x = cos(lat1) * tanSafe(lat2) - sin(lat1) * cos(dLng)
        val bearing = Math.toDegrees(atan2(y, x))
        return (bearing + 360.0) % 360.0
    }

    fun distanceKm(lat: Double, lng: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(KAABA_LAT - lat)
        val dLng = Math.toRadians(KAABA_LNG - lng)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat)) * cos(Math.toRadians(KAABA_LAT)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return r * c
    }

    private fun tanSafe(rad: Double): Double = sin(rad) / cos(rad)
}

object HijriDateHelper {
    data class HijriDateParts(
        val year: Int,
        val month: Int, // 1..12
        val day: Int    // 1..30
    )

    val arabicMonthNames = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر",
        "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان",
        "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )

    val englishMonthNames = listOf(
        "Muharram", "Safar", "Rabi' al-Awwal", "Rabi' al-Thani",
        "Jumada al-Ula", "Jumada al-Akhirah", "Rajab", "Sha'ban",
        "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah"
    )

    fun currentParts(
        nowMillis: Long = System.currentTimeMillis(),
        dayOffset: Int = 0,
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): HijriDateParts {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            if (dayOffset != 0) add(Calendar.DAY_OF_YEAR, dayOffset)
        }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val jd = gregorianToJd(y, m, d)
        val (hy, hm, hd) = jdToHijri(jd)
        return HijriDateParts(hy, hm, hd)
    }

    fun formatParts(parts: HijriDateParts, lang: AppLanguage = AppLanguage.ARABIC): String =
        if (lang == AppLanguage.ENGLISH) {
            val monthName = englishMonthNames.getOrElse(parts.month - 1) { "Muharram" }
            "${parts.day} $monthName ${parts.year} AH"
        } else {
            val monthName = arabicMonthNames.getOrElse(parts.month - 1) { "محرم" }
            "${parts.day} $monthName ${parts.year} هـ"
        }

    fun formatTodayArabic(
        nowMillis: Long = System.currentTimeMillis(),
        lang: AppLanguage = AppLanguage.ARABIC,
        dayOffset: Int = 0,
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): String = formatParts(currentParts(nowMillis, dayOffset, timeZone), lang)

    fun offsetDaysForTargetHijri(
        targetYear: Int,
        targetMonth: Int,
        targetDay: Int,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault(),
        minOffset: Int = -30,
        maxOffset: Int = 30
    ): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val baseJd = gregorianToJd(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        val targetJd = hijriToJd(
            year = targetYear.coerceIn(1300, 1600),
            month = targetMonth.coerceIn(1, 12),
            day = targetDay.coerceIn(1, 30)
        )
        return (targetJd - baseJd).coerceIn(minOffset, maxOffset)
    }

    private fun gregorianToJd(year: Int, month: Int, day: Int): Int {
        var y = year
        var m = month
        if (m < 3) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0).toInt()
        val b = 2 - a + floor(a / 4.0).toInt()
        return floor(365.25 * (y + 4716)).toInt() +
            floor(30.6001 * (m + 1)).toInt() +
            day + b - 1524
    }

    private fun hijriToJd(year: Int, month: Int, day: Int): Int {
        return floor((11 * year + 3) / 30.0).toInt() +
            354 * year +
            30 * month -
            floor((month - 1) / 2.0).toInt() +
            day +
            1948440 -
            385
    }

    private fun jdToHijri(jd: Int): Triple<Int, Int, Int> {
        var l = jd - 1948440 + 10632
        val n = floor((l - 1) / 10631.0).toInt()
        l = l - 10631 * n + 354
        val j = (floor((10985 - l) / 5316.0).toInt() *
            floor((50 * l) / 17719.0).toInt()) +
            (floor(l / 5670.0).toInt() *
                floor((43 * l) / 15238.0).toInt())
        l = l - (floor((30 - j) / 15.0).toInt() *
            floor((17719 * j) / 50.0).toInt()) -
            (floor(j / 16.0).toInt() *
                floor((15238 * j) / 43.0).toInt()) + 29
        val month = floor((24 * l) / 709.0).toInt()
        val day = l - floor((709 * month) / 24.0).toInt()
        val year = 30 * n + j - 30
        return Triple(year, month.coerceIn(1, 12), day.coerceIn(1, 30))
    }
}
