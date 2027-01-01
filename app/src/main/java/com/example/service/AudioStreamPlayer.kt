package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.domain.model.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL

data class AudioPlaybackState(
    val activeKey: String? = null,
    val title: String = "",
    val subtitle: String = "",
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val isBuffering: Boolean = false,
    val isOffline: Boolean = false,
    val isSeekable: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val errorMessage: String? = null
)

class AudioStreamPlayer(private val appContext: Context? = null) {
    private var mediaPlayer: MediaPlayer? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var bufferingTimeoutRunnable: Runnable? = null
    private var prepareJob: Job? = null
    private var progressJob: Job? = null
    private val playerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun toggleOrPlay(
        key: String,
        url: String,
        title: String,
        subtitle: String,
        localFile: File? = null,
        rawResId: Int? = null,
        isSeekable: Boolean = false,
        lang: AppLanguage = AppLanguage.ARABIC
    ) {
        val current = _state.value
        if (current.activeKey == key && !current.isBuffering && current.errorMessage == null) {
            if (togglePause()) return
        }

        stop()
        val useLocal = localFile != null && localFile.exists() && localFile.length() > 16_384L
        val useRaw = !useLocal && rawResId != null && appContext != null
        val isInstant = useLocal || useRaw
        val isEn = lang == AppLanguage.ENGLISH

        _state.value = AudioPlaybackState(
            activeKey = key,
            title = title,
            subtitle = subtitle,
            isPlaying = false,
            isPaused = false,
            isBuffering = !isInstant,
            isOffline = isInstant,
            isSeekable = isSeekable,
            positionMs = 0,
            durationMs = 0,
            errorMessage = null
        )

        prepareJob = playerScope.launch {
            val finalUrl = if (!isInstant && url.startsWith("http")) {
                withContext(Dispatchers.IO) { resolveFinalAudioUrl(url) }
            } else {
                url
            }

            if (!isInstant && finalUrl.isBlank()) {
                _state.value = AudioPlaybackState(
                    activeKey = key,
                    title = title,
                    subtitle = subtitle,
                    isSeekable = isSeekable,
                    errorMessage = if (isEn) {
                        "Unable to reach audio stream. Please try downloading it from Settings."
                    } else {
                        "تعذر الوصول إلى الصوت، يمكنك تنزيله من الإعدادات للاستماع بدون إنترنت"
                    }
                )
                return@launch
            }

            startMediaPlayer(
                key = key,
                title = title,
                subtitle = subtitle,
                finalUrl = finalUrl,
                localFile = if (useLocal) localFile else null,
                rawResId = if (useRaw) rawResId else null,
                isInstant = isInstant,
                isSeekable = isSeekable,
                isEn = isEn
            )
        }
    }

    fun togglePause(): Boolean {
        val current = _state.value
        val mp = mediaPlayer ?: return false
        if (current.isBuffering || current.errorMessage != null) return false
        return try {
            if (mp.isPlaying) {
                mp.pause()
                stopProgressUpdates()
                abandonFocus()
                val pos = runCatching { mp.currentPosition }.getOrDefault(current.positionMs)
                _state.value = current.copy(
                    isPlaying = false,
                    isPaused = true,
                    positionMs = pos.coerceAtLeast(0)
                )
            } else {
                requestFocus()
                mp.start()
                val dur = runCatching { mp.duration }.getOrDefault(current.durationMs)
                val pos = runCatching { mp.currentPosition }.getOrDefault(current.positionMs)
                _state.value = current.copy(
                    isPlaying = true,
                    isPaused = false,
                    positionMs = pos.coerceAtLeast(0),
                    durationMs = dur.coerceAtLeast(0)
                )
                startProgressUpdates()
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "togglePause failed", e)
            false
        }
    }

    fun seekBy(deltaMs: Int) {
        val current = _state.value
        val mp = mediaPlayer ?: return
        if (current.isBuffering || current.errorMessage != null) return
        try {
            val nowPos = mp.currentPosition.coerceAtLeast(0)
            val duration = mp.duration.coerceAtLeast(0)
            val rawTarget = nowPos + deltaMs
            val target = if (duration > 0) {
                rawTarget.coerceIn(0, (duration - 250).coerceAtLeast(0))
            } else {
                rawTarget.coerceAtLeast(0)
            }
            mp.seekTo(target)
            _state.value = current.copy(
                positionMs = target,
                durationMs = if (duration > 0) duration else current.durationMs
            )
        } catch (e: Exception) {
            Log.w(TAG, "seekBy($deltaMs) failed", e)
        }
    }

    private fun startProgressUpdates() {
        stopProgressUpdates()
        progressJob = playerScope.launch {
            while (isActive) {
                val mp = mediaPlayer ?: break
                val isPlayingNow = runCatching { mp.isPlaying }.getOrDefault(false)
                if (!isPlayingNow) break
                val pos = runCatching { mp.currentPosition }.getOrDefault(0).coerceAtLeast(0)
                val dur = runCatching { mp.duration }.getOrDefault(0).coerceAtLeast(0)
                _state.value = _state.value.copy(
                    positionMs = pos,
                    durationMs = if (dur > 0) dur else _state.value.durationMs
                )
                delay(500L)
            }
        }
    }

    private fun stopProgressUpdates() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun startMediaPlayer(
        key: String,
        title: String,
        subtitle: String,
        finalUrl: String,
        localFile: File?,
        rawResId: Int?,
        isInstant: Boolean,
        isSeekable: Boolean,
        isEn: Boolean
    ) {
        requestFocus()
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            val player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setVolume(1.0f, 1.0f)
                when {
                    localFile != null -> {
                        FileInputStream(localFile).use { fis ->
                            setDataSource(fis.fd)
                        }
                    }
                    rawResId != null && appContext != null -> {
                        val afd = appContext.resources.openRawResourceFd(rawResId)
                        afd.use { d ->
                            setDataSource(d.fileDescriptor, d.startOffset, d.length)
                        }
                    }
                    appContext != null -> {
                        val headers = mapOf("User-Agent" to "SalatiAndroidApp/1.0")
                        setDataSource(appContext, Uri.parse(finalUrl), headers)
                    }
                    else -> setDataSource(finalUrl)
                }

                setOnPreparedListener { mp ->
                    cancelWatchdog()
                    val dur = runCatching { mp.duration }.getOrDefault(0).coerceAtLeast(0)
                    mp.start()
                    _state.value = _state.value.copy(
                        isPlaying = true,
                        isPaused = false,
                        isBuffering = false,
                        isSeekable = isSeekable,
                        positionMs = 0,
                        durationMs = dur,
                        errorMessage = null
                    )
                    startProgressUpdates()
                }
                setOnSeekCompleteListener { mp ->
                    val pos = runCatching { mp.currentPosition }.getOrDefault(_state.value.positionMs)
                    val dur = runCatching { mp.duration }.getOrDefault(_state.value.durationMs)
                    _state.value = _state.value.copy(
                        positionMs = pos.coerceAtLeast(0),
                        durationMs = if (dur > 0) dur else _state.value.durationMs
                    )
                }
                setOnCompletionListener {
                    cancelWatchdog()
                    stopProgressUpdates()
                    abandonFocus()
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        isPaused = false,
                        isBuffering = false,
                        positionMs = 0
                    )
                }
                setOnErrorListener { _, what, extra ->
                    cancelWatchdog()
                    stopProgressUpdates()
                    abandonFocus()
                    Log.w(TAG, "Error $what/$extra playing $finalUrl")
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        isPaused = false,
                        isBuffering = false,
                        errorMessage = if (isEn) {
                            "Unable to play audio. Check your connection or download it from Settings."
                        } else {
                            "تعذر تشغيل الصوت، تحقق من الاتصال أو نزّل الأذكار من الإعدادات"
                        }
                    )
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player

            if (!isInstant) {
                val watchdog = Runnable {
                    if (_state.value.activeKey == key && _state.value.isBuffering) {
                        Log.w(TAG, "Buffering timeout for $finalUrl")
                        stop()
                        _state.value = AudioPlaybackState(
                            activeKey = key,
                            title = title,
                            subtitle = subtitle,
                            isPlaying = false,
                            isPaused = false,
                            isBuffering = false,
                            isSeekable = isSeekable,
                            errorMessage = if (isEn) {
                                "Audio timed out. Try downloading it in Settings for offline playback."
                            } else {
                                "تأخر تحميل الصوت، يمكنك تنزيله من الإعدادات للاستماع بدون إنترنت"
                            }
                        )
                    }
                }
                bufferingTimeoutRunnable = watchdog
                mainHandler.postDelayed(watchdog, BUFFER_TIMEOUT_MS)
            }
        } catch (e: Exception) {
            cancelWatchdog()
            stopProgressUpdates()
            abandonFocus()
            Log.e(TAG, "Failed to start audio", e)
            _state.value = _state.value.copy(
                isPlaying = false,
                isPaused = false,
                isBuffering = false,
                errorMessage = if (isEn) "Unable to start audio right now" else "تعذر بدء تشغيل الصوت حالياً"
            )
        }
    }

    private fun resolveFinalAudioUrl(initialUrl: String, maxRedirects: Int = 6): String {
        var current = initialUrl
        repeat(maxRedirects) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "HEAD"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("User-Agent", "SalatiAndroidApp/1.0")
                }
                conn.connect()
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                    if (loc.isNullOrBlank()) return current
                    current = URL(URL(current), loc).toString()
                } else if (code in 200..299 || code == 405) {
                    return current
                } else {
                    return current
                }
            } catch (e: Exception) {
                Log.w(TAG, "Redirect resolve failed for $current", e)
                return current
            } finally {
                conn?.disconnect()
            }
        }
        return current
    }

    private fun requestFocus() {
        val ctx = appContext ?: return
        try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener { change ->
                        if (change == AudioManager.AUDIOFOCUS_LOSS ||
                            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                        ) {
                            runCatching {
                                if (mediaPlayer?.isPlaying == true) {
                                    mediaPlayer?.pause()
                                    stopProgressUpdates()
                                    _state.value = _state.value.copy(
                                        isPlaying = false,
                                        isPaused = true
                                    )
                                }
                            }
                        }
                    }
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
        } catch (_: Exception) {
        }
    }

    private fun abandonFocus() {
        val ctx = appContext ?: return
        try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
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

    private fun cancelWatchdog() {
        bufferingTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        bufferingTimeoutRunnable = null
    }

    fun stop() {
        prepareJob?.cancel()
        prepareJob = null
        stopProgressUpdates()
        cancelWatchdog()
        abandonFocus()
        mediaPlayer?.let {
            try {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            } catch (_: Exception) {
            }
        }
        mediaPlayer = null
        _state.value = AudioPlaybackState()
    }

    fun release() = stop()

    companion object {
        private const val TAG = "AudioStreamPlayer"
        private const val BUFFER_TIMEOUT_MS = 20_000L
    }
}
