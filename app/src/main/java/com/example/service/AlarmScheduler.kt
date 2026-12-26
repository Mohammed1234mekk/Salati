package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.MainActivity
import com.example.data.PrayerOverridesDoc
import com.example.data.PrayerOverridesStore
import com.example.domain.model.AppLanguage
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
    const val EXTRA_APP_LANG = "extra_app_lang"

    const val REMINDER_PRE_ADHAN_15 = "pre_adhan_15"
    const val REMINDER_IQAMA_10 = "iqama_10"
    const val REMINDER_CHECK_IN_40 = "check_in_40"
    const val REMINDER_SUNRISE = "sunrise_message"

    const val ACTION_DAILY_REFRESH = "com.example.salati.ACTION_DAILY_REFRESH"

    private const val PRE_ADHAN_OFFSET_MS = 15L * 60L * 1000L
    private const val IQAMA_OFFSET_MS = 10L * 60L * 1000L
    private const val CHECK_IN_40_OFFSET_MS = 40L * 60L * 1000L
    private const val TEST_ADHAN_REQUEST_CODE = 2999
    private const val DAILY_REFRESH_REQUEST_CODE = 5999

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    /**
     * Schedules a real AlarmManager Adhan trigger a few seconds from now so the user
     * can close or lock the phone and verify background audio + notification delivery.
     */
    fun scheduleTestAdhanInSeconds(
        context: Context,
        prayerType: PrayerType,
        muezzinId: String,
        lang: AppLanguage,
        delaySeconds: Int = 10
    ) {
        if (prayerType == PrayerType.SUNRISE) {
            PrayerReminderReceiver.showSunriseNotification(context, lang)
            return
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = System.currentTimeMillis() + (delaySeconds.coerceAtLeast(3) * 1000L)
        val intent = Intent(context, AdhanAlarmReceiver::class.java).apply {
            action = "com.example.salati.ACTION_ADHAN_TEST_BG"
            putExtra(EXTRA_PRAYER_TYPE, prayerType.name)
            putExtra(EXTRA_MUEZZIN_ID, muezzinId)
            putExtra(EXTRA_IS_PREVIEW, true)
            putExtra(EXTRA_APP_LANG, lang.name)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            TEST_ADHAN_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showPending = createAdhanShowPendingIntent(context, prayerType, TEST_ADHAN_REQUEST_CODE)
        alarmManager.cancel(pending)
        scheduleExactOrFallback(
            alarmManager = alarmManager,
            triggerAt = triggerAt,
            pending = pending,
            showPending = showPending,
            useAlarmClock = true,
            tag = "TEST_BG_ADHAN"
        )
    }

    fun scheduleAllUpcoming(
        context: Context,
        prefs: UserPreferences,
        ownerOverrides: PrayerOverridesDoc = PrayerOverridesStore.load(context)
    ) {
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
            offsets = offsets,
            ownerOverrides = ownerOverrides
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
            offsets = offsets,
            ownerOverrides = ownerOverrides
        )

        PrayerType.entries.forEach { type ->
            val pending = createAdhanPendingIntent(context, type, prefs.muezzinIdFor(type), prefs.appLanguage)
            val showPending = createAdhanShowPendingIntent(context, type, type.requestCode + 100)
            alarmManager.cancel(pending)

            val prePending = createReminderPendingIntent(context, type, REMINDER_PRE_ADHAN_15, prefs.appLanguage)
            alarmManager.cancel(prePending)

            val iqamaPending = createReminderPendingIntent(context, type, REMINDER_IQAMA_10, prefs.appLanguage)
            alarmManager.cancel(iqamaPending)

            val checkInPending = createReminderPendingIntent(context, type, REMINDER_CHECK_IN_40, prefs.appLanguage)
            alarmManager.cancel(checkInPending)

            val sunriseMsgPending = createReminderPendingIntent(context, type, REMINDER_SUNRISE, prefs.appLanguage)
            alarmManager.cancel(sunriseMsgPending)

            val todayTime = today.times[type] ?: 0L
            val tomorrowTime = tomorrow.times[type] ?: 0L

            // 1. Sunrise sends a message notification only; obligatory prayers play Adhan.
            if (type == PrayerType.SUNRISE) {
                val sunriseTrigger = when {
                    todayTime > now + 2_000L -> todayTime
                    tomorrowTime > now + 2_000L -> tomorrowTime
                    else -> 0L
                }
                if (sunriseTrigger > 0L) {
                    scheduleExactOrFallback(
                        alarmManager = alarmManager,
                        triggerAt = sunriseTrigger,
                        pending = sunriseMsgPending,
                        showPending = showPending,
                        useAlarmClock = false,
                        tag = "SUNRISE_MESSAGE"
                    )
                }
            } else if (prefs.isAlertEnabled(type)) {
                val adhanTrigger = when {
                    todayTime > now + 2_000L -> todayTime
                    tomorrowTime > now + 2_000L -> tomorrowTime
                    else -> 0L
                }
                if (adhanTrigger > 0L) {
                    scheduleExactOrFallback(
                        alarmManager = alarmManager,
                        triggerAt = adhanTrigger,
                        pending = pending,
                        showPending = showPending,
                        useAlarmClock = true,
                        tag = type.name
                    )
                }
            }

            // 2. Pre-Adhan (15 min before), Iqama (10 min after), & 40-min check-in reminders
            if (type.isObligatory && prefs.isAlertEnabled(type)) {
                if (prefs.preAdhanReminderEnabled) {
                    val todayPre = todayTime - PRE_ADHAN_OFFSET_MS
                    val tomorrowPre = tomorrowTime - PRE_ADHAN_OFFSET_MS
                    val preTrigger = when {
                        todayPre > now + 2_000L -> todayPre
                        tomorrowPre > now + 2_000L -> tomorrowPre
                        else -> 0L
                    }
                    if (preTrigger > 0L) {
                        scheduleExactOrFallback(
                            alarmManager = alarmManager,
                            triggerAt = preTrigger,
                            pending = prePending,
                            showPending = showPending,
                            useAlarmClock = false,
                            tag = "${type.name}_PRE15"
                        )
                    }
                }

                if (prefs.iqamaReminderEnabled) {
                    val todayIqama = todayTime + IQAMA_OFFSET_MS
                    val tomorrowIqama = tomorrowTime + IQAMA_OFFSET_MS
                    val iqamaTrigger = when {
                        todayIqama > now + 2_000L -> todayIqama
                        tomorrowIqama > now + 2_000L -> tomorrowIqama
                        else -> 0L
                    }
                    if (iqamaTrigger > 0L) {
                        scheduleExactOrFallback(
                            alarmManager = alarmManager,
                            triggerAt = iqamaTrigger,
                            pending = iqamaPending,
                            showPending = showPending,
                            useAlarmClock = false,
                            tag = "${type.name}_IQAMA10"
                        )
                    }
                }

                if (prefs.checkIn40ReminderEnabled) {
                    val todayCheckIn = todayTime + CHECK_IN_40_OFFSET_MS
                    val tomorrowCheckIn = tomorrowTime + CHECK_IN_40_OFFSET_MS
                    val checkInTrigger = when {
                        todayCheckIn > now + 2_000L -> todayCheckIn
                        tomorrowCheckIn > now + 2_000L -> tomorrowCheckIn
                        else -> 0L
                    }
                    if (checkInTrigger > 0L) {
                        scheduleExactOrFallback(
                            alarmManager = alarmManager,
                            triggerAt = checkInTrigger,
                            pending = checkInPending,
                            showPending = showPending,
                            useAlarmClock = false,
                            tag = "${type.name}_CHECKIN40"
                        )
                    }
                }
            }
        }

        // Always arm a daily 00:01 AM refresh in the selected city's timezone
        // so prayer times & alarms roll over every single day even if all prayers are muted
        // or the user does not open the app.
        scheduleDailyMidnightRefresh(context, prefs)
    }

    fun scheduleDailyMidnightRefresh(context: Context, prefs: UserPreferences) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val cityTz = PrayerTimeCalculator.resolveTimeZone(prefs)
        val now = System.currentTimeMillis()
        val nextRefresh = Calendar.getInstance(cityTz).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 1)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now + 5_000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }.timeInMillis

        val intent = Intent(context, com.example.receiver.DailyPrayerRefreshReceiver::class.java).apply {
            action = ACTION_DAILY_REFRESH
        }
        val pending = PendingIntent.getBroadcast(
            context,
            DAILY_REFRESH_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showPending = createAdhanShowPendingIntent(context, PrayerType.FAJR, DAILY_REFRESH_REQUEST_CODE + 1)
        alarmManager.cancel(pending)
        scheduleExactOrFallback(
            alarmManager = alarmManager,
            triggerAt = nextRefresh,
            pending = pending,
            showPending = showPending,
            useAlarmClock = false,
            tag = "DAILY_MIDNIGHT_REFRESH"
        )
    }

    private fun scheduleExactOrFallback(
        alarmManager: AlarmManager,
        triggerAt: Long,
        pending: PendingIntent,
        showPending: PendingIntent,
        useAlarmClock: Boolean,
        tag: String
    ) {
        try {
            if (useAlarmClock && canScheduleExactAlarmsInternal(alarmManager)) {
                val info = AlarmManager.AlarmClockInfo(triggerAt, showPending)
                alarmManager.setAlarmClock(info, pending)
            } else if (canScheduleExactAlarmsInternal(alarmManager)) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        } catch (se: SecurityException) {
            Log.w("AlarmScheduler", "Falling back to inexact alarm for $tag", se)
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }
    }

    private fun canScheduleExactAlarmsInternal(alarmManager: AlarmManager): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun createAdhanShowPendingIntent(
        context: Context,
        type: PrayerType,
        requestCode: Int
    ): PendingIntent {
        val showIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_PRAYER_TYPE, type.name)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createAdhanPendingIntent(
        context: Context,
        type: PrayerType,
        muezzinId: String,
        lang: AppLanguage
    ): PendingIntent {
        val intent = Intent(context, AdhanAlarmReceiver::class.java).apply {
            action = "com.example.salati.ACTION_ADHAN_${type.name}"
            putExtra(EXTRA_PRAYER_TYPE, type.name)
            putExtra(EXTRA_MUEZZIN_ID, muezzinId)
            putExtra(EXTRA_IS_PREVIEW, false)
            putExtra(EXTRA_APP_LANG, lang.name)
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
        reminderKind: String,
        lang: AppLanguage
    ): PendingIntent {
        val requestCode = when (reminderKind) {
            REMINDER_PRE_ADHAN_15 -> 3000 + type.ordinal
            REMINDER_IQAMA_10 -> 4000 + type.ordinal
            REMINDER_SUNRISE -> 4800 + type.ordinal
            else -> 4500 + type.ordinal
        }
        val intent = Intent(context, PrayerReminderReceiver::class.java).apply {
            action = "com.example.salati.ACTION_REMINDER_${reminderKind}_${type.name}"
            putExtra(EXTRA_PRAYER_TYPE, type.name)
            putExtra(EXTRA_REMINDER_KIND, reminderKind)
            putExtra(EXTRA_APP_LANG, lang.name)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
