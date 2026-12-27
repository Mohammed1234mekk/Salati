package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.model.AppLanguage
import com.example.domain.model.AudioCatalog
import com.example.domain.model.PrayerType
import com.example.ui.i18n.displayName
import com.example.ui.overlay.AdhanAlertActivity
import java.io.FileInputStream

class AdhanForegroundService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var overlayView: View? = null
    private var windowManager: WindowManager? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var streamWatchdog: Runnable? = null
    private var maxDurationWatchdog: Runnable? = null

    private var currentPrayerType: PrayerType = PrayerType.FAJR
    private var currentMuezzinId: String = "alafasy"
    private var currentIsPreview: Boolean = false
    private var currentLang: AppLanguage = AppLanguage.ARABIC

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ADHAN -> {
                stopAllAndFinish(completedNaturally = false)
                return START_NOT_STICKY
            }

            ACTION_START_ADHAN -> {
                val typeName = intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER_TYPE)
                val prayerType = enumValues<PrayerType>().firstOrNull { it.name == typeName }
                    ?: PrayerType.FAJR
                val muezzinId = intent.getStringExtra(AlarmScheduler.EXTRA_MUEZZIN_ID) ?: "alafasy"
                val isPreview = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_PREVIEW, false)
                val langCode = intent.getStringExtra(EXTRA_APP_LANG)
                val lang = enumValues<AppLanguage>().firstOrNull { it.name == langCode }
                    ?: AppLanguage.ARABIC

                if (prayerType == PrayerType.SUNRISE) {
                    com.example.receiver.PrayerReminderReceiver.showSunriseNotification(this, lang)
                    stopSelf()
                    return START_NOT_STICKY
                }

                currentPrayerType = prayerType
                currentMuezzinId = muezzinId
                currentIsPreview = isPreview
                currentLang = lang

                ensureAllChannels(this, muezzinId, prayerType)
                val notification = buildNotification(prayerType, muezzinId, isPreview, lang)
                val startedFg = try {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                        } else {
                            0
                        }
                    )
                    true
                } catch (e: Exception) {
                    Log.e(TAG, "startForeground failed; falling back to Adhan-sound notification", e)
                    postFallbackSoundNotification(this, prayerType, muezzinId, isPreview, lang)
                    false
                }

                if (!startedFg) {
                    notifyAdhanFinished(this)
                    stopSelf()
                    return START_NOT_STICKY
                }

                _isAdhanActive.value = true
                scheduleMaxDurationGuard()
                acquireWakeLock()
                vibrateGently()
                showOverlayIfPermitted(prayerType, muezzinId, isPreview, lang)
                playAdhanAudio(muezzinId, prayerType)
            }
        }
        return START_NOT_STICKY
    }

    private fun resolveAudioUsage(): Int {
        return try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val alarmVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val mediaVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            // On devices/emulators where Alarm volume is muted while Media volume is up,
            // route Adhan over USAGE_MEDIA so it stays clearly audible.
            if (alarmVol == 0 && mediaVol > 0) {
                AudioAttributes.USAGE_MEDIA
            } else {
                AudioAttributes.USAGE_ALARM
            }
        } catch (_: Exception) {
            AudioAttributes.USAGE_ALARM
        }
    }

    private fun requestAudioFocus(usage: Int) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener { }
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                val streamType = if (usage == AudioAttributes.USAGE_MEDIA) {
                    AudioManager.STREAM_MUSIC
                } else {
                    AudioManager.STREAM_ALARM
                }
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, streamType, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        } catch (e: Exception) {
            Log.w(TAG, "AudioFocus request skipped", e)
        }
    }

    private fun abandonAudioFocus() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock?.release()
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "Salati::AdhanWakeLock"
            ).apply {
                acquire(4 * 60 * 1000L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "WakeLock failed", e)
        }
    }

    private fun vibrateGently() {
        try {
            val pattern = longArrayOf(0, 300, 200, 300)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(pattern, -1)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration skipped", e)
        }
    }

    private fun playAdhanAudio(muezzinId: String, prayerType: PrayerType) {
        releasePlayer()
        val voice = AudioCatalog.findMuezzin(muezzinId)
        val localFile = OfflineAudioManager.getDownloadedAdhanFile(this, voice.id)
        val rawResId = OfflineAudioManager.bundledAdhanResId(voice.id, prayerType)
        val url = voice.streamUrl

        val usage = resolveAudioUsage()
        requestAudioFocus(usage)

        // Watchdog guarantees fallback audio starts even if MediaPlayer hangs while preparing
        val watchdog = Runnable {
            Log.w(TAG, "Adhan prepare timeout for ${voice.id}, retrying bundled Adhan synchronously")
            playBundledAdhan(rawResId, usage)
        }
        streamWatchdog = watchdog
        mainHandler.postDelayed(watchdog, STREAM_TIMEOUT_MS)

        try {
            val player = MediaPlayer().apply {
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setVolume(1.0f, 1.0f)
                when {
                    localFile != null -> {
                        FileInputStream(localFile).use { fis ->
                            setDataSource(fis.fd)
                        }
                    }
                    else -> {
                        val afd = resources.openRawResourceFd(rawResId)
                        afd.use { descriptor ->
                            setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
                        }
                    }
                }
                setOnPreparedListener { mp ->
                    cancelWatchdog()
                    mp.start()
                }
                setOnCompletionListener {
                    cancelWatchdog()
                    stopAllAndFinish(completedNaturally = true)
                }
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "Playback error ($what, $extra) for ${voice.id}, retrying bundled Adhan")
                    cancelWatchdog()
                    if (localFile != null) {
                        playBundledAdhan(rawResId, usage)
                    } else {
                        playSystemRingtoneFallback(usage)
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.w(TAG, "MediaPlayer failed for ${voice.id} ($url), retrying bundled Adhan", e)
            cancelWatchdog()
            if (localFile != null) {
                playBundledAdhan(rawResId, usage)
            } else {
                playSystemRingtoneFallback(usage)
            }
        }
    }

    private fun playBundledAdhan(rawResId: Int, usage: Int) {
        releasePlayer()
        requestAudioFocus(usage)
        try {
            val afd = resources.openRawResourceFd(rawResId)
            val player = MediaPlayer().apply {
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setVolume(1.0f, 1.0f)
                afd.use { descriptor ->
                    setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
                }
                setOnCompletionListener { stopAllAndFinish(completedNaturally = true) }
                setOnErrorListener { _, _, _ ->
                    playSystemRingtoneFallback(usage)
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.w(TAG, "Bundled Adhan failed, trying system alarm ringtone", e)
            playSystemRingtoneFallback(usage)
        }
    }

    private fun playSystemRingtoneFallback(usage: Int) {
        releasePlayer()
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (uri == null) {
                mainHandler.postDelayed({ stopAllAndFinish(completedNaturally = true) }, 5000L)
                return
            }
            val player = MediaPlayer().apply {
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AdhanForegroundService, uri)
                isLooping = false
                setOnCompletionListener {
                    mainHandler.postDelayed({ stopAllAndFinish(completedNaturally = true) }, 3000L)
                }
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e(TAG, "System fallback tone failed", e)
            mainHandler.postDelayed({ stopAllAndFinish(completedNaturally = true) }, 6000L)
        }
    }

    private fun showOverlayIfPermitted(
        prayerType: PrayerType,
        muezzinId: String,
        isPreview: Boolean,
        lang: AppLanguage
    ) {
        if (!Settings.canDrawOverlays(this)) return
        val isEn = lang == AppLanguage.ENGLISH
        mainHandler.post {
            removeOverlay()
            try {
                val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                windowManager = wm
                val voice = AudioCatalog.findMuezzin(muezzinId)
                val dp = { v: Int ->
                    TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP,
                        v.toFloat(),
                        resources.displayMetrics
                    ).toInt()
                }

                val container = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutDirection = if (isEn) View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL
                    setPadding(dp(20), dp(18), dp(20), dp(18))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#F5093427"))
                        cornerRadius = dp(24).toFloat()
                        setStroke(dp(2), Color.parseColor("#E5B95C"))
                    }
                    elevation = dp(12).toFloat()
                }

                val header = TextView(this).apply {
                    text = if (isPreview) {
                        if (isEn) "Adhan Overlay Preview" else "تجربة نافذة الأذان فوق التطبيقات"
                    } else {
                        if (isEn) "It is time for prayer" else "حان الآن موعد الصلاة"
                    }
                    setTextColor(Color.parseColor("#E5B95C"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                }

                val title = TextView(this).apply {
                    val pLabel = prayerType.displayName(lang)
                    text = if (isEn) "$pLabel Prayer" else "صلاة $pLabel"
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setPadding(0, dp(6), 0, dp(2))
                }

                val subtitle = TextView(this).apply {
                    val vLabel = voice.displayName(lang)
                    text = if (isEn) "By: $vLabel" else "بصوت: $vLabel"
                    setTextColor(Color.parseColor("#D5E7DF"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    gravity = Gravity.CENTER
                    setPadding(0, 0, 0, dp(14))
                }

                val buttonsRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                }

                val stopButton = Button(this).apply {
                    text = if (isEn) "Stop Adhan" else "إيقاف الأذان"
                    setTextColor(Color.parseColor("#093427"))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#E5B95C"))
                        cornerRadius = dp(14).toFloat()
                    }
                    minHeight = dp(48)
                    setPadding(dp(20), dp(8), dp(20), dp(8))
                    setOnClickListener { stopAllAndFinish() }
                }

                val openButton = Button(this).apply {
                    text = if (isEn) "Open Salati" else "فتح صلاتي"
                    setTextColor(Color.WHITE)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#1B5E4A"))
                        cornerRadius = dp(14).toFloat()
                    }
                    minHeight = dp(48)
                    setPadding(dp(18), dp(8), dp(18), dp(8))
                    setOnClickListener {
                        val openIntent = Intent(this@AdhanForegroundService, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        }
                        startActivity(openIntent)
                        removeOverlay()
                    }
                }

                val spacer = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(12), 1)
                }

                buttonsRow.addView(stopButton)
                buttonsRow.addView(spacer)
                buttonsRow.addView(openButton)

                container.addView(header)
                container.addView(title)
                container.addView(subtitle)
                container.addView(buttonsRow)

                val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    layoutType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = dp(48)
                }

                val wrapper = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), 0, dp(16), 0)
                    addView(container)
                }

                wm.addView(wrapper, params)
                overlayView = wrapper
            } catch (e: Exception) {
                Log.e(TAG, "Failed to display overlay window", e)
            }
        }
    }

    private fun removeOverlay() {
        overlayView?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (_: Exception) {
            }
        }
        overlayView = null
    }

    private fun scheduleMaxDurationGuard() {
        maxDurationWatchdog?.let { mainHandler.removeCallbacks(it) }
        val guard = Runnable {
            Log.w(TAG, "Max Adhan duration reached — auto-closing overlay & releasing wake lock to save battery")
            stopAllAndFinish(completedNaturally = true)
        }
        maxDurationWatchdog = guard
        mainHandler.postDelayed(guard, MAX_ADHAN_DURATION_MS)
    }

    private fun cancelWatchdog() {
        streamWatchdog?.let { mainHandler.removeCallbacks(it) }
        streamWatchdog = null
    }

    private fun releasePlayer() {
        cancelWatchdog()
        maxDurationWatchdog?.let { mainHandler.removeCallbacks(it) }
        maxDurationWatchdog = null
        abandonAudioFocus()
        mediaPlayer?.let {
            try {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            } catch (_: Exception) {
            }
        }
        mediaPlayer = null
    }

    private fun stopAllAndFinish(completedNaturally: Boolean = false) {
        mainHandler.removeCallbacksAndMessages(null)
        releasePlayer()
        mainHandler.post { removeOverlay() }
        wakeLock?.let {
            try {
                if (it.isHeld) it.release()
            } catch (_: Exception) {
            }
        }
        wakeLock = null
        notifyAdhanFinished(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (completedNaturally && !currentIsPreview) {
            postCompletedSummaryNotification(this, currentPrayerType, currentMuezzinId, currentLang)
        }
        stopSelf()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        releasePlayer()
        removeOverlay()
        wakeLock?.let {
            try {
                if (it.isHeld) it.release()
            } catch (_: Exception) {
            }
        }
        notifyAdhanFinished(this)
        super.onDestroy()
    }

    private fun buildNotification(
        prayerType: PrayerType,
        muezzinId: String,
        isPreview: Boolean,
        lang: AppLanguage = AppLanguage.ARABIC
    ): Notification {
        val voice = AudioCatalog.findMuezzin(muezzinId)
        val fullScreenIntent = Intent(this, AdhanAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmScheduler.EXTRA_PRAYER_TYPE, prayerType.name)
            putExtra(AlarmScheduler.EXTRA_MUEZZIN_ID, muezzinId)
            putExtra(AlarmScheduler.EXTRA_IS_PREVIEW, isPreview)
        }
        val fullScreenPending = PendingIntent.getActivity(
            this,
            9001,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AdhanForegroundService::class.java).apply {
            action = ACTION_STOP_ADHAN
        }
        val stopPending = PendingIntent.getService(
            this,
            9002,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isEn = lang == AppLanguage.ENGLISH
        val pLabel = prayerType.displayName(lang)
        val vLabel = voice.displayName(lang)
        return NotificationCompat.Builder(this, CHANNEL_SERVICE_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(
                if (isPreview) {
                    if (isEn) "Adhan preview — $pLabel" else "تجربة الأذان — صلاة $pLabel"
                } else {
                    if (isEn) "Time for $pLabel prayer" else "حان الآن موعد صلاة $pLabel"
                }
            )
            .setContentText(if (isEn) "By: $vLabel" else "بصوت: $vLabel")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(fullScreenPending)
            .setFullScreenIntent(fullScreenPending, true)
            .addAction(0, if (isEn) "Stop Adhan" else getString(R.string.stop_adhan), stopPending)
            .build()
    }

    companion object {
        private const val TAG = "AdhanService"
        private const val STREAM_TIMEOUT_MS = 6_000L
        const val MAX_ADHAN_DURATION_MS = 4 * 60 * 1000L + 30_000L
        const val CHANNEL_SERVICE_ID = "salati_adhan_service_v2"
        const val CHANNEL_SOUND_PREFIX = "salati_adhan_sound_v2_"
        const val NOTIFICATION_ID = 7701
        const val ACTION_START_ADHAN = "com.example.salati.START_ADHAN"
        const val ACTION_STOP_ADHAN = "com.example.salati.STOP_ADHAN"
        const val ACTION_ADHAN_FINISHED = "com.example.salati.ADHAN_FINISHED"
        const val EXTRA_APP_LANG = "extra_app_lang"

        private val _isAdhanActive = kotlinx.coroutines.flow.MutableStateFlow(false)
        val isAdhanActive: kotlinx.coroutines.flow.StateFlow<Boolean> = _isAdhanActive

        private fun notifyAdhanFinished(context: Context) {
            _isAdhanActive.value = false
            runCatching {
                context.sendBroadcast(
                    Intent(ACTION_ADHAN_FINISHED).setPackage(context.packageName)
                )
            }
        }

        fun soundChannelId(muezzinId: String, prayerType: PrayerType = PrayerType.DHUHR): String {
            val resId = OfflineAudioManager.bundledAdhanResId(muezzinId, prayerType)
            return "${CHANNEL_SOUND_PREFIX}$resId"
        }

        fun ensureAllChannels(
            context: Context,
            muezzinId: String = "alafasy",
            prayerType: PrayerType = PrayerType.DHUHR
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // 1. Active foreground service channel (silent so it doesn't double-echo over MediaPlayer)
            val serviceChannel = NotificationChannel(
                CHANNEL_SERVICE_ID,
                context.getString(R.string.adhan_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.adhan_channel_desc)
                setSound(null, null)
                enableVibration(true)
                enableLights(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
            manager.createNotificationChannel(serviceChannel)

            // 2. Sound-enabled fallback channel carrying the real bundled Adhan audio URI
            val rawResId = OfflineAudioManager.bundledAdhanResId(muezzinId, prayerType)
            val soundUri = Uri.parse("android.resource://${context.packageName}/$rawResId")
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val soundChannel = NotificationChannel(
                soundChannelId(muezzinId, prayerType),
                context.getString(R.string.adhan_sound_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.adhan_sound_channel_desc)
                setSound(soundUri, attrs)
                enableVibration(true)
                enableLights(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
            manager.createNotificationChannel(soundChannel)
        }

        /**
         * Guarantees the user still hears the real Adhan sound and receives a lock-screen
         * alert notification even if Android blocks foreground service startup.
         */
        fun postFallbackSoundNotification(
            context: Context,
            prayerType: PrayerType,
            muezzinId: String,
            isPreview: Boolean,
            lang: AppLanguage
        ) {
            ensureAllChannels(context, muezzinId, prayerType)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val voice = AudioCatalog.findMuezzin(muezzinId)
            val fullScreenIntent = Intent(context, AdhanAlertActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(AlarmScheduler.EXTRA_PRAYER_TYPE, prayerType.name)
                putExtra(AlarmScheduler.EXTRA_MUEZZIN_ID, muezzinId)
                putExtra(AlarmScheduler.EXTRA_IS_PREVIEW, isPreview)
            }
            val fullScreenPending = PendingIntent.getActivity(
                context,
                9100 + prayerType.ordinal,
                fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val isEn = lang == AppLanguage.ENGLISH
            val pLabel = prayerType.displayName(lang)
            val vLabel = voice.displayName(lang)
            val rawResId = OfflineAudioManager.bundledAdhanResId(muezzinId, prayerType)
            val soundUri = Uri.parse("android.resource://${context.packageName}/$rawResId")
            val notification = NotificationCompat.Builder(context, soundChannelId(muezzinId, prayerType))
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(
                    if (isPreview) {
                        if (isEn) "Adhan preview — $pLabel" else "تجربة الأذان — صلاة $pLabel"
                    } else {
                        if (isEn) "Time for $pLabel prayer" else "حان الآن موعد صلاة $pLabel"
                    }
                )
                .setContentText(if (isEn) "By: $vLabel" else "بصوت: $vLabel")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setSound(soundUri)
                .setAutoCancel(true)
                .setContentIntent(fullScreenPending)
                .setFullScreenIntent(fullScreenPending, true)
                .build()
            try {
                manager.notify(7800 + prayerType.ordinal, notification)
            } catch (_: SecurityException) {
                // POST_NOTIFICATIONS not granted yet
            }
        }

        private fun postCompletedSummaryNotification(
            context: Context,
            prayerType: PrayerType,
            muezzinId: String,
            lang: AppLanguage
        ) {
            ensureAllChannels(context, muezzinId, prayerType)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(AlarmScheduler.EXTRA_PRAYER_TYPE, prayerType.name)
            }
            val openPending = PendingIntent.getActivity(
                context,
                9200 + prayerType.ordinal,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val isEn = lang == AppLanguage.ENGLISH
            val pLabel = prayerType.displayName(lang)
            val notification = NotificationCompat.Builder(context, CHANNEL_SERVICE_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(
                    if (isEn) "It is time for $pLabel prayer" else "حان وقت صلاة $pLabel"
                )
                .setContentText(
                    if (isEn) "Tap to open Salati and log your prayer" else "اضغط لفتح صلاتي وتسجيل صلاتك"
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(openPending)
                .build()
            try {
                manager.notify(7900 + prayerType.ordinal, notification)
            } catch (_: SecurityException) {
                // POST_NOTIFICATIONS not granted yet
            }
        }

        fun startPreview(
            context: Context,
            prayerType: PrayerType,
            muezzinId: String,
            lang: AppLanguage = AppLanguage.ARABIC
        ) {
            val intent = Intent(context, AdhanForegroundService::class.java).apply {
                action = ACTION_START_ADHAN
                putExtra(AlarmScheduler.EXTRA_PRAYER_TYPE, prayerType.name)
                putExtra(AlarmScheduler.EXTRA_MUEZZIN_ID, muezzinId)
                putExtra(AlarmScheduler.EXTRA_IS_PREVIEW, true)
                putExtra(EXTRA_APP_LANG, lang.name)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                postFallbackSoundNotification(context, prayerType, muezzinId, true, lang)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AdhanForegroundService::class.java).apply {
                action = ACTION_STOP_ADHAN
            }
            runCatching { context.startService(intent) }
        }
    }
}
