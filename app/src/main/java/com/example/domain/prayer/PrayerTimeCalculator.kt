package com.example.domain.prayer

import com.example.data.PrayerOverridesDoc
import com.example.domain.model.AppLanguage
import com.example.domain.model.AsrMadhab
import com.example.domain.model.CalculationMethod
import com.example.domain.model.PrayerTimeItem
import com.example.domain.model.PrayerType
import com.example.domain.model.PresetCities
import com.example.domain.model.UserPreferences
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * High-precision astronomical prayer times engine (two-pass Jean Meeus / PrayTimes algorithm).
 * Properly computes and formats prayer times in the selected city's official IANA timezone
 * (never distorted by emulator/device timezone), with normalized Equation of Time (zero Dec/Jan wrap bug),
 * official method safety adjustments, and optional per-prayer user minute calibration.
 */
object PrayerTimeCalculator {

    data class DayPrayerTimes(
        val dateKey: String,
        val times: Map<PrayerType, Long>
    )

    fun inferTimeZoneId(
        cityName: String,
        latitude: Double,
        longitude: Double,
        fallbackTzId: String = TimeZone.getDefault().id
    ): String {
        val presetMatch = PresetCities.findByName(cityName)
        if (presetMatch != null) return presetMatch.timeZoneId

        val cleanFallback = fallbackTzId.ifBlank { TimeZone.getDefault().id }
        val fallbackTz = TimeZone.getTimeZone(cleanFallback)
        val solarOffsetHours = longitude / 15.0
        val fallbackStdOffsetHours = fallbackTz.rawOffset / 3_600_000.0
        if (abs(fallbackStdOffsetHours - solarOffsetHours) <= 1.75) {
            return fallbackTz.id
        }

        // Fallback timezone disagrees strongly with coordinates (e.g. emulator UTC/PST paired with Cairo).
        // Match the nearest preset city within ~800 km to keep accurate DST-aware IANA rules.
        val nearest = PresetCities.all.minByOrNull { city ->
            approxDistanceKm(latitude, longitude, city.latitude, city.longitude)
        }
        if (nearest != null && approxDistanceKm(latitude, longitude, nearest.latitude, nearest.longitude) <= 800.0) {
            return nearest.timeZoneId
        }

        val roundedOffset = solarOffsetHours.roundToInt().coerceIn(-12, 14)
        // POSIX Etc/GMT signs are inverted: UTC+2 is "Etc/GMT-2".
        return when {
            roundedOffset > 0 -> "Etc/GMT-$roundedOffset"
            roundedOffset < 0 -> "Etc/GMT+${-roundedOffset}"
            else -> "UTC"
        }
    }

    private fun approxDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2.0) * sin(dLon / 2.0)
        return 6371.0 * 2.0 * asin(kotlin.math.sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun resolveTimeZone(prefs: UserPreferences): TimeZone {
        val id = inferTimeZoneId(
            cityName = prefs.cityName,
            latitude = prefs.latitude,
            longitude = prefs.longitude,
            fallbackTzId = prefs.timeZoneId
        )
        return TimeZone.getTimeZone(id)
    }

    fun calculateDay(
        year: Int,
        month: Int, // 1..12
        day: Int,
        latitude: Double,
        longitude: Double,
        method: CalculationMethod,
        madhab: AsrMadhab,
        timeZone: TimeZone = TimeZone.getTimeZone("Africa/Cairo"),
        offsets: Map<PrayerType, Int> = emptyMap(),
        ownerOverrides: PrayerOverridesDoc = PrayerOverridesDoc()
    ): DayPrayerTimes {
        val effectiveMethod = ownerOverrides.effectiveCalculationMethod(method)
        val effectiveMadhab = ownerOverrides.effectiveAsrMadhab(madhab)
        val julianDate = toJulianDate(year, month, day) - longitude / (15.0 * 24.0)

        // Compute UTC offset hours specifically for this date (handles DST cleanly, e.g. Egypt summer time)
        val midDayCal = Calendar.getInstance(timeZone).apply {
            set(year, month - 1, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val tzHours = timeZone.getOffset(midDayCal.timeInMillis) / 3_600_000.0

        // Standard PrayTimes initial guesses (fraction of day)
        var tFajr = 5.0 / 24.0
        var tSunrise = 6.0 / 24.0
        var tDhuhr = 12.0 / 24.0
        var tAsr = 13.0 / 24.0
        var tSunset = 18.0 / 24.0
        var tIsha = 19.0 / 24.0

        var fajr = 5.0
        var sunrise = 6.0
        var dhuhr = 12.0
        var asr = 15.0
        var sunset = 18.0
        var isha = 19.0

        // Three-pass solar iteration for sub-second astronomical convergence
        repeat(3) {
            fajr = computeSunAngleTime(julianDate, effectiveMethod.fajrAngle, tFajr, latitude, true)
            sunrise = computeSunAngleTime(julianDate, 0.833, tSunrise, latitude, true)
            dhuhr = computeMidDay(julianDate, tDhuhr)
            asr = computeAsrTime(julianDate, effectiveMadhab.shadowFactor, tAsr, latitude)
            sunset = computeSunAngleTime(julianDate, 0.833, tSunset, latitude, false)
            isha = if (effectiveMethod.ishaIsIntervalMinutes) {
                sunset + effectiveMethod.ishaIntervalMinutes / 60.0
            } else {
                computeSunAngleTime(julianDate, effectiveMethod.ishaAngle, tIsha, latitude, false)
            }

            tFajr = fajr / 24.0
            tSunrise = sunrise / 24.0
            tDhuhr = dhuhr / 24.0
            tAsr = asr / 24.0
            tSunset = sunset / 24.0
            tIsha = isha / 24.0
        }

        val shift = tzHours - longitude / 15.0

        // Convert to local clock hours in city's TimeZone (exact solar calculation, zero artificial drift)
        var localFajr = fixHour(fajr + shift)
        var localSunrise = fixHour(sunrise + shift)
        var localDhuhr = fixHour(dhuhr + shift)
        var localAsr = fixHour(asr + shift)
        var localMaghrib = fixHour(sunset + shift)
        var localIsha = if (effectiveMethod.ishaIsIntervalMinutes) {
            fixHour(localMaghrib + effectiveMethod.ishaIntervalMinutes / 60.0)
        } else {
            fixHour(isha + shift)
        }

        // Apply user per-prayer fine-tuning offsets + Owner global offsets (minutes)
        localFajr += ((offsets[PrayerType.FAJR] ?: 0) + ownerOverrides.fajrOffsetMin) / 60.0
        localSunrise += ((offsets[PrayerType.SUNRISE] ?: 0) + ownerOverrides.sunriseOffsetMin) / 60.0
        localDhuhr += ((offsets[PrayerType.DHUHR] ?: 0) + ownerOverrides.dhuhrOffsetMin) / 60.0
        localAsr += ((offsets[PrayerType.ASR] ?: 0) + ownerOverrides.asrOffsetMin) / 60.0
        localMaghrib += ((offsets[PrayerType.MAGHRIB] ?: 0) + ownerOverrides.maghribOffsetMin) / 60.0
        localIsha += ((offsets[PrayerType.ISHA] ?: 0) + ownerOverrides.ishaOffsetMin) / 60.0

        fun resolveTime(type: PrayerType, calculatedHours: Double): Long {
            val fixed = PrayerOverridesDoc.parseFixedTime(ownerOverrides.fixedTime(type))
            return if (fixed != null) {
                fixedTimeToMillis(year, month, day, fixed.first, fixed.second, timeZone)
            } else {
                hoursToMillis(year, month, day, calculatedHours, timeZone)
            }
        }

        val map = mapOf(
            PrayerType.FAJR to resolveTime(PrayerType.FAJR, localFajr),
            PrayerType.SUNRISE to resolveTime(PrayerType.SUNRISE, localSunrise),
            PrayerType.DHUHR to resolveTime(PrayerType.DHUHR, localDhuhr),
            PrayerType.ASR to resolveTime(PrayerType.ASR, localAsr),
            PrayerType.MAGHRIB to resolveTime(PrayerType.MAGHRIB, localMaghrib),
            PrayerType.ISHA to resolveTime(PrayerType.ISHA, localIsha)
        )

        val key = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
        return DayPrayerTimes(key, map)
    }

    fun getTodaySchedule(
        prefs: UserPreferences,
        nowMillis: Long = System.currentTimeMillis(),
        ownerOverrides: PrayerOverridesDoc = PrayerOverridesDoc(),
        completedChecker: (PrayerType) -> Boolean = { false }
    ): Pair<List<PrayerTimeItem>, PrayerTimeItem> {
        val cityTz = resolveTimeZone(prefs)
        val cal = Calendar.getInstance(cityTz).apply { timeInMillis = nowMillis }
        val offsets = mapOf(
            PrayerType.FAJR to prefs.fajrOffsetMin,
            PrayerType.SUNRISE to prefs.sunriseOffsetMin,
            PrayerType.DHUHR to prefs.dhuhrOffsetMin,
            PrayerType.ASR to prefs.asrOffsetMin,
            PrayerType.MAGHRIB to prefs.maghribOffsetMin,
            PrayerType.ISHA to prefs.ishaOffsetMin
        )

        val today = calculateDay(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
            latitude = prefs.latitude,
            longitude = prefs.longitude,
            method = prefs.calculationMethod,
            madhab = prefs.asrMadhab,
            timeZone = cityTz,
            offsets = offsets,
            ownerOverrides = ownerOverrides
        )

        val orderedTypes = listOf(
            PrayerType.FAJR,
            PrayerType.SUNRISE,
            PrayerType.DHUHR,
            PrayerType.ASR,
            PrayerType.MAGHRIB,
            PrayerType.ISHA
        )

        val nextType = orderedTypes.firstOrNull { type ->
            val t = today.times[type] ?: 0L
            t > nowMillis
        }

        val isEnglish = prefs.appLanguage == AppLanguage.ENGLISH
        val items = orderedTypes.map { type ->
            val millis = today.times[type] ?: nowMillis
            PrayerTimeItem(
                type = type,
                timeMillis = millis,
                formattedTime = formatTimeArabic(millis, cityTz, english = isEnglish),
                isNext = (type == nextType),
                alertEnabled = prefs.isAlertEnabled(type),
                completed = completedChecker(type)
            )
        }

        val nextPrayerItem = if (nextType != null) {
            items.first { it.type == nextType }
        } else {
            val tomorrowCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
            val tomorrow = calculateDay(
                year = tomorrowCal.get(Calendar.YEAR),
                month = tomorrowCal.get(Calendar.MONTH) + 1,
                day = tomorrowCal.get(Calendar.DAY_OF_MONTH),
                latitude = prefs.latitude,
                longitude = prefs.longitude,
                method = prefs.calculationMethod,
                madhab = prefs.asrMadhab,
                timeZone = cityTz,
                offsets = offsets,
                ownerOverrides = ownerOverrides
            )
            val fajrTomorrow = tomorrow.times[PrayerType.FAJR] ?: (nowMillis + 3600_000L)
            PrayerTimeItem(
                type = PrayerType.FAJR,
                timeMillis = fajrTomorrow,
                formattedTime = formatTimeArabic(fajrTomorrow, cityTz, english = isEnglish),
                isNext = true,
                alertEnabled = prefs.isAlertEnabled(PrayerType.FAJR),
                completed = false
            )
        }

        return items to nextPrayerItem
    }

    fun formatTimeArabic(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        english: Boolean = false
    ): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val isPm = hour24 >= 12
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val period = if (english) {
            if (isPm) "PM" else "AM"
        } else {
            if (isPm) "م" else "ص"
        }
        return String.format(Locale.US, "%02d:%02d %s", hour12, minute, period)
    }

    fun formatClockWithSecondsArabic(
        millis: Long,
        timeZone: TimeZone,
        english: Boolean = false
    ): String = formatTimeArabic(millis, timeZone, english)

    fun todayDateKey(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }
        return sdf.format(Date(nowMillis))
    }

    fun formatGregorianArabic(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        english: Boolean = false,
        dayOffset: Int = 0
    ): String {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            if (dayOffset != 0) add(Calendar.DAY_OF_YEAR, dayOffset)
        }
        val pattern = if (english) "EEEE, d MMMM yyyy" else "EEEE، d MMMM yyyy"
        val locale = if (english) Locale.ENGLISH else Locale.forLanguageTag("ar")
        val sdf = SimpleDateFormat(pattern, locale).apply {
            this.timeZone = timeZone
        }
        return sdf.format(cal.time)
    }

    private fun toJulianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    /**
     * Computes solar declination (degrees) and normalized Equation of Time (hours in [-0.5, +0.5]).
     * Prevents the 24-hour discontinuity near Dec 21–Jan 5 when mean longitude wraps past 360° -> 0°.
     */
    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinDeg(g) + 0.020 * sinDeg(2.0 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = atan2Deg(cosDeg(e) * sinDeg(l), cosDeg(l)) / 15.0
        val declination = asinDeg(sinDeg(e) * sinDeg(l))

        // Properly normalize equation of time across the 0h/24h wrap boundary
        var eqt = fixHour(q / 15.0) - fixHour(ra)
        if (eqt > 12.0) eqt -= 24.0
        if (eqt < -12.0) eqt += 24.0

        return declination to eqt
    }

    private fun computeMidDay(jd: Double, t: Double): Double {
        val (_, eqt) = sunPosition(jd + t)
        return fixHour(12.0 - eqt)
    }

    private fun computeSunAngleTime(
        jd: Double,
        angle: Double,
        t: Double,
        latitude: Double,
        ccw: Boolean
    ): Double {
        val (decl, _) = sunPosition(jd + t)
        val noon = computeMidDay(jd, t)
        val cosH = (-sinDeg(angle) - sinDeg(decl) * sinDeg(latitude)) /
            (cosDeg(decl) * cosDeg(latitude))
        val clamped = cosH.coerceIn(-1.0, 1.0)
        val offset = acosDeg(clamped) / 15.0
        return noon + if (ccw) -offset else offset
    }

    private fun computeAsrTime(
        jd: Double,
        shadowFactor: Double,
        t: Double,
        latitude: Double
    ): Double {
        val (decl, _) = sunPosition(jd + t)
        val angle = -atanDeg(1.0 / (shadowFactor + tanDeg(abs(latitude - decl))))
        return computeSunAngleTime(jd, angle, t, latitude, false)
    }

    private fun hoursToMillis(year: Int, month: Int, day: Int, hours: Double, tz: TimeZone): Long {
        val totalMinutes = (hours * 60.0).roundToInt()
        val dayCarry = floor(totalMinutes / 1440.0).toInt()
        val minuteOfDay = ((totalMinutes % 1440) + 1440) % 1440
        val hour24 = minuteOfDay / 60
        val minute = minuteOfDay % 60
        val cal = Calendar.getInstance(tz).apply {
            set(year, month - 1, day, hour24, minute, 0)
            set(Calendar.MILLISECOND, 0)
            if (dayCarry != 0) add(Calendar.DAY_OF_YEAR, dayCarry)
        }
        return cal.timeInMillis
    }

    private fun fixedTimeToMillis(year: Int, month: Int, day: Int, hour24: Int, minute: Int, tz: TimeZone): Long {
        val cal = Calendar.getInstance(tz).apply {
            set(year, month - 1, day, hour24.coerceIn(0, 23), minute.coerceIn(0, 59), 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun fixAngle(a: Double): Double = a - 360.0 * floor(a / 360.0)
    private fun fixHour(h: Double): Double = h - 24.0 * floor(h / 24.0)
    private fun sinDeg(d: Double): Double = sin(Math.toRadians(d))
    private fun cosDeg(d: Double): Double = cos(Math.toRadians(d))
    private fun tanDeg(d: Double): Double = tan(Math.toRadians(d))
    private fun asinDeg(x: Double): Double = Math.toDegrees(asin(x.coerceIn(-1.0, 1.0)))
    private fun acosDeg(x: Double): Double = Math.toDegrees(acos(x.coerceIn(-1.0, 1.0)))
    private fun atanDeg(x: Double): Double = Math.toDegrees(atan(x))
    private fun atan2Deg(y: Double, x: Double): Double = Math.toDegrees(atan2(y, x))
}
