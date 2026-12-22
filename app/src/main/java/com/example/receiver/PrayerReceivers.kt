package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.data.LocalPreferencesStore
import com.example.domain.model.PrayerType
import com.example.service.AdhanForegroundService
import com.example.service.AlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AdhanAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val typeName = intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER_TYPE) ?: PrayerType.FAJR.name
        val muezzinId = intent.getStringExtra(AlarmScheduler.EXTRA_MUEZZIN_ID) ?: "alafasy"

        // Reschedule remaining alarms & pass user language into Adhan service
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = LocalPreferencesStore(context.applicationContext).getPreferences()
                val serviceIntent = Intent(context.applicationContext, AdhanForegroundService::class.java).apply {
                    action = AdhanForegroundService.ACTION_START_ADHAN
                    putExtra(AlarmScheduler.EXTRA_PRAYER_TYPE, typeName)
                    putExtra(AlarmScheduler.EXTRA_MUEZZIN_ID, muezzinId)
                    putExtra(AlarmScheduler.EXTRA_IS_PREVIEW, false)
                    putExtra(AdhanForegroundService.EXTRA_APP_LANG, prefs.appLanguage.name)
                }
                ContextCompat.startForegroundService(context.applicationContext, serviceIntent)
                AlarmScheduler.scheduleAllUpcoming(context.applicationContext, prefs)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val prefs = LocalPreferencesStore(context.applicationContext).getPreferences()
                    AlarmScheduler.scheduleAllUpcoming(context.applicationContext, prefs)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
