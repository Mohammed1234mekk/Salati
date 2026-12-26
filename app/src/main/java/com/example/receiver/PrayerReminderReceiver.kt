package com.example.receiver

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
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
 * Displays gentle reminder notifications with sound and lockscreen visibility:
 * - 15 minutes before prayer: "اقتربت الصلاة — صلاة {name}"
 * - 10 minutes after Adhan: "اقتربت إقامة صلاة {name}"
 * - 40 minutes after Adhan: "هل صليت {name}؟" (skipped if already marked completed)
 */
class PrayerReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appCtx = context.applicationContext
        val typeName = intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER_TYPE) ?: return
        val prayerType = enumValues<PrayerType>().firstOrNull { it.name == typeName } ?: return
        val kind = intent.getStringExtra(AlarmScheduler.EXTRA_REMINDER_KIND) ?: return

        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Salati::ReminderWakeLock")
        runCatching { wakeLock?.acquire(10_000L) }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = LocalPreferencesStore(appCtx)
                val prefs = store.getPreferences()
                if (kind == AlarmScheduler.REMINDER_SUNRISE) {
                    showSunriseNotification(appCtx, prefs.appLanguage)
                } else {
                    val alreadyPrayed = if (kind == AlarmScheduler.REMINDER_CHECK_IN_40) {
                        store.todayLogFlow.first().isPrayerDone(prayerType)
                    } else {
                        false
                    }
                    if (!alreadyPrayed) {
                        showReminderNotification(appCtx, prayerType, kind, prefs.appLanguage)
                    }
                }
                AlarmScheduler.scheduleAllUpcoming(appCtx, prefs)
            } finally {
                runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "salati_reminders_v2_channel"
        private const val SUNRISE_NOTIFICATION_ID = 5502

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "تذكيرات الصلاة والإقامة",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "رسالة قبل الصلاة بـ 15 دقيقة وبعد الأذان بـ 10 دقائق و40 دقيقة، ورسالة وقت الشروق"
                    setSound(defaultSound, attrs)
                    enableVibration(true)
                    enableLights(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }

        fun showSunriseNotification(
            context: Context,
            lang: AppLanguage = AppLanguage.ARABIC
        ) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannel(context)

            val isEn = lang == AppLanguage.ENGLISH
            val title = if (isEn) "Sunrise" else "شروق الشمس"
            val body = if (isEn) {
                "It is now Sunrise time. Duha prayer begins shortly after."
            } else {
                "حان الآن وقت شروق الشمس."
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                SUNRISE_NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(openPending)
                .build()

            try {
                manager.notify(SUNRISE_NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
                // POST_NOTIFICATIONS not granted yet
            }
        }

        fun showReminderNotification(
            context: Context,
            prayerType: PrayerType,
            kind: String,
            lang: AppLanguage = AppLanguage.ARABIC
        ) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannel(context)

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
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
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
