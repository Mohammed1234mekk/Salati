package com.example

import com.example.domain.model.AsrMadhab
import com.example.domain.model.CalculationMethod
import com.example.domain.model.PrayerType
import com.example.domain.model.UserPreferences
import com.example.domain.prayer.PrayerTimeCalculator
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PrayerTimeCalculatorTest {

    private fun hourAndMinute(millis: Long, tz: TimeZone): Pair<Int, Int> {
        val cal = Calendar.getInstance(tz).apply { timeInMillis = millis }
        return cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
    }

    private fun toMinutes(hm: Pair<Int, Int>): Int = hm.first * 60 + hm.second

    private fun assertNear(label: String, actual: Pair<Int, Int>, expectedH: Int, expectedM: Int, toleranceMin: Int = 4) {
        val diff = kotlin.math.abs(toMinutes(actual) - (expectedH * 60 + expectedM))
        assertTrue(
            "$label mismatch: actual=${actual.first}:${"%02d".format(actual.second)}, expected=$expectedH:${"%02d".format(expectedM)} (diff=${diff}m)",
            diff <= toleranceMin
        )
    }

    @Test
    fun cairoTimesMatchEgyptianAuthorityEvenWhenDeviceIsUtc() {
        val prevDefault = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
            // 2026-12-20 in Cairo (winter UTC+2):
            // Approx official Cairo times: Fajr ~05:13, Sunrise ~06:45, Dhuhr ~11:53, Asr ~14:41, Maghrib ~17:01, Isha ~18:24
            val day = PrayerTimeCalculator.calculateDay(
                year = 2026,
                month = 12,
                day = 20,
                latitude = 30.0444,
                longitude = 31.2357,
                method = CalculationMethod.EGYPT,
                madhab = AsrMadhab.SHAFI,
                timeZone = cairoTz
            )
            assertNear("Cairo Fajr", hourAndMinute(day.times[PrayerType.FAJR]!!, cairoTz), 5, 13)
            assertNear("Cairo Sunrise", hourAndMinute(day.times[PrayerType.SUNRISE]!!, cairoTz), 6, 45)
            assertNear("Cairo Dhuhr", hourAndMinute(day.times[PrayerType.DHUHR]!!, cairoTz), 11, 53)
            assertNear("Cairo Asr", hourAndMinute(day.times[PrayerType.ASR]!!, cairoTz), 14, 41)
            assertNear("Cairo Maghrib", hourAndMinute(day.times[PrayerType.MAGHRIB]!!, cairoTz), 17, 1)
            assertNear("Cairo Isha", hourAndMinute(day.times[PrayerType.ISHA]!!, cairoTz), 18, 24)

            // Verify getTodaySchedule ignores PST device timezone and formats Cairo time correctly
            val prefs = UserPreferences(cityName = "القاهرة", latitude = 30.0444, longitude = 31.2357, timeZoneId = "Africa/Cairo")
            val cal = Calendar.getInstance(cairoTz).apply { set(2026, Calendar.DECEMBER, 20, 10, 0, 0) }
            val (items, next) = PrayerTimeCalculator.getTodaySchedule(prefs, cal.timeInMillis)
            assertTrue("Expected next prayer DHUHR at 10:00 AM Cairo, got ${next.type}", next.type == PrayerType.DHUHR)
            assertTrue("Expected Dhuhr formatted near 11:53 ص, got ${items.first { it.type == PrayerType.DHUHR }.formattedTime}",
                items.first { it.type == PrayerType.DHUHR }.formattedTime.startsWith("11:5"))
        } finally {
            TimeZone.setDefault(prevDefault)
        }
    }

    @Test
    fun makkahTimesNoDiscontinuityAcrossNewYear() {
        val riyadhTz = TimeZone.getTimeZone("Asia/Riyadh")
        // Verify Dec 31 and Jan 1 produce continuous smooth times (no 24h Equation of Time wrap bug)
        val dec31 = PrayerTimeCalculator.calculateDay(
            2026, 12, 31, 21.4225, 39.8262, CalculationMethod.UMM_AL_QURA, AsrMadhab.SHAFI, riyadhTz
        )
        val jan01 = PrayerTimeCalculator.calculateDay(
            2027, 1, 1, 21.4225, 39.8262, CalculationMethod.UMM_AL_QURA, AsrMadhab.SHAFI, riyadhTz
        )
        val dhuhrDiff = kotlin.math.abs(
            toMinutes(hourAndMinute(jan01.times[PrayerType.DHUHR]!!, riyadhTz)) -
                toMinutes(hourAndMinute(dec31.times[PrayerType.DHUHR]!!, riyadhTz))
        )
        assertTrue("Dhuhr should shift < 2 min between Dec 31 and Jan 1, got ${dhuhrDiff}m", dhuhrDiff <= 2)
        // Verify Makkah Dhuhr ~12:24 PM
        assertNear("Makkah Dhuhr Jan 1", hourAndMinute(jan01.times[PrayerType.DHUHR]!!, riyadhTz), 12, 24)
        // Verify Makkah Isha is exactly 90 min after Maghrib (Umm al-Qura)
        val ishaGap = (jan01.times[PrayerType.ISHA]!! - jan01.times[PrayerType.MAGHRIB]!!) / 60_000L
        assertTrue("Umm al-Qura Isha must be 90 min after Maghrib, got ${ishaGap}m", ishaGap == 90L)
    }

    @Test
    fun userMinuteOffsetsShiftExactTimes() {
        val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
        val base = PrayerTimeCalculator.calculateDay(
            2026, 12, 20, 30.0444, 31.2357, CalculationMethod.EGYPT, AsrMadhab.SHAFI, cairoTz
        )
        val shifted = PrayerTimeCalculator.calculateDay(
            2026, 12, 20, 30.0444, 31.2357, CalculationMethod.EGYPT, AsrMadhab.SHAFI, cairoTz,
            offsets = mapOf(PrayerType.FAJR to 3, PrayerType.MAGHRIB to -2)
        )
        assertTrue((shifted.times[PrayerType.FAJR]!! - base.times[PrayerType.FAJR]!!) == 3 * 60_000L)
        assertTrue((shifted.times[PrayerType.MAGHRIB]!! - base.times[PrayerType.MAGHRIB]!!) == -2 * 60_000L)
    }
}
