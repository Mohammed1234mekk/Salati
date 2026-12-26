package com.example.receiver

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.LocalPreferencesStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.PrayerType
import com.example.service.AdhanForegroundService
import com.example.service.AlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AdhanAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appCtx = context.applicationContext
        val typeName = intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER_TYPE) ?: PrayerType.FAJR.name
        val prayerType = enumValues<PrayerType>().firstOrNull { it.name == typeName } ?: PrayerType.FAJR
        val muezzinId = intent.getStringExtra(AlarmScheduler.EXTRA_MUEZZIN_ID) ?: "alafasy"
        val isPreview = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_PREVIEW, false)
        val langName = intent.getStringExtra(AlarmScheduler.EXTRA_APP_LANG) ?: AppLanguage.ARABIC.name
        val lang = enumValues<AppLanguage>().firstOrNull { it.name == langName } ?: AppLanguage.ARABIC

        // Acquire short wake lock immediately so CPU cannot sleep before audio service starts
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Salati::AlarmReceiverWakeLock")
        runCatching { wakeLock?.acquire(20_000L) }

        // Sunrise sends a normal message notification only — never Adhan audio or overlay.
        if (prayerType == PrayerType.SUNRISE) {
            com.example.receiver.PrayerReminderReceiver.showSunriseNotification(appCtx, lang)
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    if (!isPreview) {
                        val prefs = LocalPreferencesStore(appCtx).getPreferences()
                        AlarmScheduler.scheduleAllUpcoming(appCtx, prefs)
                    }
                } catch (e: Exception) {
                    Log.w("AdhanAlarmReceiver", "Failed to reschedule upcoming alarms", e)
                } finally {
                    runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                    pendingResult.finish()
                }
            }
            return
        }

        // Start foreground service synchronously inside the AlarmManager background-launch exemption window
        val serviceIntent = Intent(appCtx, AdhanForegroundService::class.java).apply {
            action = AdhanForegroundService.ACTION_START_ADHAN
            putExtra(AlarmScheduler.EXTRA_PRAYER_TYPE, prayerType.name)
            putExtra(AlarmScheduler.EXTRA_MUEZZIN_ID, muezzinId)
            putExtra(AlarmScheduler.EXTRA_IS_PREVIEW, isPreview)
            putExtra(AdhanForegroundService.EXTRA_APP_LANG, lang.name)
        }
        val started = try {
            ContextCompat.startForegroundService(appCtx, serviceIntent)
            true
        } catch (e: Exception) {
            Log.e("AdhanAlarmReceiver", "Foreground service blocked, posting sound notification fallback", e)
            AdhanForegroundService.postFallbackSoundNotification(appCtx, prayerType, muezzinId, isPreview, lang)
            false
        }

        // Reschedule upcoming prayer alarms in the background without delaying the Adhan
        if (!isPreview || !started) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    if (!isPreview) {
                        val prefs = LocalPreferencesStore(appCtx).getPreferences()
                        AlarmScheduler.scheduleAllUpcoming(appCtx, prefs)
                    }
                } catch (e: Exception) {
                    Log.w("AdhanAlarmReceiver", "Failed to reschedule upcoming alarms", e)
                } finally {
                    runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                    pendingResult.finish()
                }
            }
        } else {
            runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        ) {
            val appCtx = context.applicationContext
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val prefs = LocalPreferencesStore(appCtx).getPreferences()
                    AlarmScheduler.scheduleAllUpcoming(appCtx, prefs)
                } catch (e: Exception) {
                    Log.w("BootReceiver", "Could not reschedule alarms on $action", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}

/**
 * Fires daily at 00:01 AM in the selected city's timezone to recalculate the new day's
 * prayer times, pull any updated Owner prayer/date overrides if online, reschedule all
 * Adhan & reminder alarms, and arm tomorrow's daily rollover trigger.
 */
class DailyPrayerRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appCtx = context.applicationContext
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Salati::DailyRefreshWakeLock")
        runCatching { wakeLock?.acquire(15_000L) }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = LocalPreferencesStore(appCtx).getPreferences()
                val cachedOverrides = com.example.data.PrayerOverridesStore.load(appCtx)
                val freshOverrides = runCatching {
                    kotlinx.coroutines.withTimeoutOrNull(4_000L) {
                        com.example.data.PrayerOverridesRepository(appCtx)
                            .fetchOverridesFromServer()
                            .getOrNull()
                    }
                }.getOrNull()
                val effectiveOverrides = if (freshOverrides != null) {
                    com.example.data.PrayerOverridesStore.save(appCtx, freshOverrides)
                    freshOverrides
                } else {
                    cachedOverrides
                }
                AlarmScheduler.scheduleAllUpcoming(appCtx, prefs, effectiveOverrides)
            } catch (e: Exception) {
                Log.w("DailyPrayerRefresh", "Daily prayer refresh failed", e)
                runCatching {
                    val prefs = LocalPreferencesStore(appCtx).getPreferences()
                    AlarmScheduler.scheduleDailyMidnightRefresh(appCtx, prefs)
                }
            } finally {
                runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                pendingResult.finish()
            }
        }
    }
}
