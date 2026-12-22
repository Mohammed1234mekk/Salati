package com.example.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.LocalPreferencesStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.PrayerType
import com.example.service.AlarmScheduler
import com.example.ui.i18n.displayName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Displays gentle reminder notifications:
 * - 15 minutes before prayer: "اقتربت الصلاة — صلاة {name}"
 * - 10 minutes after Adhan: "اقتربت إقامة صلاة {name}"
 * - 40 minutes after Adhan: "هل صليت {name}؟" (skipped if already marked completed)
 */
class PrayerReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val typeName = intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER_TYPE) ?: return
        val prayerType = enumValues<PrayerType>().firstOrNull { it.name == typeName } ?: return
        val kind = intent.getStringExtra(AlarmScheduler.EXTRA_REMINDER_KIND) ?: return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = LocalPreferencesStore(context.applicationContext)
                val prefs = store.getPreferences()
                val alreadyPrayed = if (kind == AlarmScheduler.REMINDER_CHECK_IN_40) {
                    store.todayLogFlow.first().isPrayerDone(prayerType)
                } else {
                    false
                }
                if (!alreadyPrayed) {
                    showReminderNotification(context, prayerType, kind, prefs.appLanguage)
                }
                AlarmScheduler.scheduleAllUpcoming(context.applicationContext, prefs)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "salati_reminders_channel"

        fun showReminderNotification(
            context: Context,
            prayerType: PrayerType,
            kind: String,
            lang: AppLanguage = AppLanguage.ARABIC
        ) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "تذكيرات الصلاة والإقامة",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "رسالة قبل الصلاة بـ 15 دقيقة وبعد الأذان بـ 10 دقائق و40 دقيقة"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }

            val prayerLabel = prayerType.displayName(lang)
            val isEn = lang == AppLanguage.ENGLISH
            val (title, body, notificationId) = when (kind) {
                AlarmScheduler.REMINDER_PRE_ADHAN_15 -> Triple(
                    if (isEn) "Prayer is approaching" else "اقتربت الصلاة",
                    if (isEn) "$prayerLabel prayer is in 15 minutes"
                    else "اقتربت صلاة $prayerLabel — متبقي 15 دقيقة",
                    5000 + prayerType.ordinal
                )
                AlarmScheduler.REMINDER_CHECK_IN_40 -> Triple(
                    if (isEn) "Did you pray $prayerLabel?" else "هل صليت $prayerLabel؟",
                    if (isEn) "40 minutes have passed since $prayerLabel Adhan"
                    else "مرّت 40 دقيقة على أذان $prayerLabel — لا تنسَ صلاتك",
                    7000 + prayerType.ordinal
                )
                else -> Triple(
                    if (isEn) "Iqama is approaching for $prayerLabel" else "اقتربت إقامة صلاة $prayerLabel",
                    if (isEn) "10 minutes have passed since $prayerLabel Adhan"
                    else "مضت 10 دقائق على أذان $prayerLabel — استعد للإقامة",
                    6000 + prayerType.ordinal
                )
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(openPending)
                .build()

            try {
                manager.notify(notificationId, notification)
            } catch (_: SecurityException) {
                // POST_NOTIFICATIONS not granted yet
            }
        }
    }
}
