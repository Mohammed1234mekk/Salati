package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.domain.model.PrayerType
import com.example.domain.model.UserPreferences
import com.example.domain.prayer.PrayerTimeCalculator
import com.example.receiver.AdhanAlarmReceiver
import com.example.receiver.PrayerReminderReceiver
import java.util.Calendar

object AlarmScheduler {
    const val EXTRA_PRAYER_TYPE = "extra_prayer_type"
    const val EXTRA_MUEZZIN_ID = "extra_muezzin_id"
    const val EXTRA_IS_PREVIEW = "extra_is_preview"
    const val EXTRA_REMINDER_KIND = "extra_reminder_kind"

    const val REMINDER_PRE_ADHAN_15 = "pre_adhan_15"
    const val REMINDER_IQAMA_10 = "iqama_10"
    const val REMINDER_CHECK_IN_40 = "check_in_40"

    private const val PRE_ADHAN_OFFSET_MS = 15L * 60L * 1000L
    private const val IQAMA_OFFSET_MS = 10L * 60L * 1000L
    private const val CHECK_IN_40_OFFSET_MS = 40L * 60L * 1000L

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleAllUpcoming(context: Context, prefs: UserPreferences) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        val cityTz = PrayerTimeCalculator.resolveTimeZone(prefs)
        val cal = Calendar.getInstance(cityTz)
        val offsets = mapOf(
            PrayerType.FAJR to prefs.fajrOffsetMin,
            PrayerType.SUNRISE to prefs.sunriseOffsetMin,
            PrayerType.DHUHR to prefs.dhuhrOffsetMin,
            PrayerType.ASR to prefs.asrOffsetMin,
            PrayerType.MAGHRIB to prefs.maghribOffsetMin,
            PrayerType.ISHA to prefs.ishaOffsetMin
        )

        val today = PrayerTimeCalculator.calculateDay(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
            latitude = prefs.latitude,
            longitude = prefs.longitude,
            method = prefs.calculationMethod,
            madhab = prefs.asrMadhab,
            timeZone = cityTz,
            offsets = offsets
        )

        cal.add(Calendar.DAY_OF_YEAR, 1)
        val tomorrow = PrayerTimeCalculator.calculateDay(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
            latitude = prefs.latitude,
            longitude = prefs.longitude,
            method = prefs.calculationMethod,
            madhab = prefs.asrMadhab,
            timeZone = cityTz,
            offsets = offsets
        )

        PrayerType.entries.forEach { type ->
            val pending = createAdhanPendingIntent(context, type, prefs.muezzinId)
            alarmManager.cancel(pending)

            val prePending = createReminderPendingIntent(context, type, REMINDER_PRE_ADHAN_15)
            alarmManager.cancel(prePending)

            val iqamaPending = createReminderPendingIntent(context, type, REMINDER_IQAMA_10)
            alarmManager.cancel(iqamaPending)

            val checkInPending = createReminderPendingIntent(context, type, REMINDER_CHECK_IN_40)
            alarmManager.cancel(checkInPending)

            val todayTime = today.times[type] ?: 0L
            val tomorrowTime = tomorrow.times[type] ?: 0L

            // 1. Main Adhan Alarm
            if (prefs.isAlertEnabled(type)) {
                val adhanTrigger = when {
                    todayTime > now + 5_000L -> todayTime
                    tomorrowTime > now + 5_000L -> tomorrowTime
                    else -> 0L
                }
                if (adhanTrigger > 0L) {
                    scheduleExactOrFallback(alarmManager, adhanTrigger, pending, useAlarmClock = true, tag = type.name)
                }
            }

            // 2. Pre-Adhan (15 min before) & Iqama (10 min after) reminders for obligatory prayers
            if (type.isObligatory && prefs.isAlertEnabled(type)) {
                if (prefs.preAdhanReminderEnabled) {
                    val todayPre = todayTime - PRE_ADHAN_OFFSET_MS
                    val tomorrowPre = tomorrowTime - PRE_ADHAN_OFFSET_MS
                    val preTrigger = when {
                        todayPre > now + 5_000L -> todayPre
                        tomorrowPre > now + 5_000L -> tomorrowPre
                        else -> 0L
                    }
                    if (preTrigger > 0L) {
                        scheduleExactOrFallback(
                            alarmManager,
                            preTrigger,
                            prePending,
                            useAlarmClock = false,
                            tag = "${type.name}_PRE15"
                        )
                    }
                }

                if (prefs.iqamaReminderEnabled) {
                    val todayIqama = todayTime + IQAMA_OFFSET_MS
                    val tomorrowIqama = tomorrowTime + IQAMA_OFFSET_MS
                    val iqamaTrigger = when {
                        todayIqama > now + 5_000L -> todayIqama
                        tomorrowIqama > now + 5_000L -> tomorrowIqama
                        else -> 0L
                    }
                    if (iqamaTrigger > 0L) {
                        scheduleExactOrFallback(
                            alarmManager,
                            iqamaTrigger,
                            iqamaPending,
                            useAlarmClock = false,
                            tag = "${type.name}_IQAMA10"
                        )
                    }
                }

                if (prefs.checkIn40ReminderEnabled) {
                    val todayCheckIn = todayTime + CHECK_IN_40_OFFSET_MS
                    val tomorrowCheckIn = tomorrowTime + CHECK_IN_40_OFFSET_MS
                    val checkInTrigger = when {
                        todayCheckIn > now + 5_000L -> todayCheckIn
                        tomorrowCheckIn > now + 5_000L -> tomorrowCheckIn
                        else -> 0L
                    }
                    if (checkInTrigger > 0L) {
                        scheduleExactOrFallback(
                            alarmManager,
                            checkInTrigger,
                            checkInPending,
                            useAlarmClock = false,
                            tag = "${type.name}_CHECKIN40"
                        )
                    }
                }
            }
        }
    }

    private fun scheduleExactOrFallback(
        alarmManager: AlarmManager,
        triggerAt: Long,
        pending: PendingIntent,
        useAlarmClock: Boolean,
        tag: String
    ) {
        try {
            if (useAlarmClock) {
                val info = AlarmManager.AlarmClockInfo(triggerAt, pending)
                alarmManager.setAlarmClock(info, pending)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        } catch (se: SecurityException) {
            Log.w("AlarmScheduler", "Falling back to inexact alarm for $tag", se)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    private fun createAdhanPendingIntent(
        context: Context,
        type: PrayerType,
        muezzinId: String
    ): PendingIntent {
        val intent = Intent(context, AdhanAlarmReceiver::class.java).apply {
            action = "com.example.salati.ACTION_ADHAN_${type.name}"
            putExtra(EXTRA_PRAYER_TYPE, type.name)
            putExtra(EXTRA_MUEZZIN_ID, muezzinId)
        }
        return PendingIntent.getBroadcast(
            context,
            type.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createReminderPendingIntent(
        context: Context,
        type: PrayerType,
        reminderKind: String
    ): PendingIntent {
        val requestCode = when (reminderKind) {
            REMINDER_PRE_ADHAN_15 -> 3000 + type.ordinal
            REMINDER_IQAMA_10 -> 4000 + type.ordinal
            else -> 4500 + type.ordinal
        }
        val intent = Intent(context, PrayerReminderReceiver::class.java).apply {
            action = "com.example.salati.ACTION_REMINDER_${reminderKind}_${type.name}"
            putExtra(EXTRA_PRAYER_TYPE, type.name)
            putExtra(EXTRA_REMINDER_KIND, reminderKind)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
