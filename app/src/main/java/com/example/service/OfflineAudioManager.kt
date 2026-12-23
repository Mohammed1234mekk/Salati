package com.example.service

import android.content.Context
import android.util.Log
import com.example.domain.model.AudioCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

enum class DownloadStatus {
    NOT_DOWNLOADED,
    DOWNLOADING,
    DOWNLOADED,
    ERROR
}

data class AudioDownloadState(
    val status: DownloadStatus = DownloadStatus.NOT_DOWNLOADED,
    val progress: Float = 0f,
    val bytesOnDisk: Long = 0L,
    val error: String? = null
)

object OfflineAudioManager {
    private const val TAG = "OfflineAudio"
    private const val DIR_NAME = "offline_audio"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    private val _downloads = MutableStateFlow<Map<String, AudioDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, AudioDownloadState>> = _downloads.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()

    fun adhanKey(muezzinId: String): String = when (muezzinId) {
        "alafasy" -> "adhan_alafasy_2019"
        "alafasy_day" -> "adhan_alafasy_h14"
        else -> "adhan_$muezzinId"
    }
    fun adhkarKey(reciterId: String, isMorning: Boolean): String =
        "adhkar_${reciterId}_${if (isMorning) "morning" else "evening"}"

    private fun audioDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun fileForKey(context: Context, key: String): File =
        File(audioDir(context), "$key.mp3")

    fun bundledAdhanResId(
        muezzinId: String,
        prayerType: com.example.domain.model.PrayerType? = null
    ): Int {
        if (prayerType == com.example.domain.model.PrayerType.FAJR && muezzinId == "alafasy") {
            return com.example.R.raw.adhan_alafasy_fajr
        }
        return when (muezzinId) {
            "alafasy" -> com.example.R.raw.adhan_alafasy
            "alafasy_day" -> com.example.R.raw.adhan_alafasy_fajr
            "makkah" -> com.example.R.raw.adhan_makkah
            "madinah" -> com.example.R.raw.adhan_madinah
            "abdulbasit" -> com.example.R.raw.adhan_abdulbasit
            else -> com.example.R.raw.adhan_alafasy
        }
    }

    fun getDownloadedAdhanFile(context: Context, muezzinId: String): File? {
        val file = fileForKey(context, adhanKey(muezzinId))
        return file.takeIf { it.exists() && it.length() > 16_384L }
    }

    fun getDownloadedAdhkarFile(context: Context, reciterId: String, isMorning: Boolean): File? {
        val file = fileForKey(context, adhkarKey(reciterId, isMorning))
        return file.takeIf { it.exists() && it.length() > 32_768L }
    }

    fun isDownloaded(context: Context, key: String): Boolean {
        val file = fileForKey(context, key)
        return file.exists() && file.length() > 16_384L
    }

    fun refreshSnapshot(context: Context) {
        val appCtx = context.applicationContext
        val map = mutableMapOf<String, AudioDownloadState>()

        AudioCatalog.muezzins.forEach { voice ->
            val key = adhanKey(voice.id)
            val current = _downloads.value[key]
            if (current?.status == DownloadStatus.DOWNLOADING) {
                map[key] = current
            } else {
                val file = fileForKey(appCtx, key)
                map[key] = if (file.exists() && file.length() > 16_384L) {
                    AudioDownloadState(DownloadStatus.DOWNLOADED, 1f, file.length())
                } else {
                    AudioDownloadState(DownloadStatus.NOT_DOWNLOADED, 0f, 0L)
                }
            }
        }

        AudioCatalog.adhkarReciters.forEach { reciter ->
            listOf(true, false).forEach { isMorning ->
                val key = adhkarKey(reciter.id, isMorning)
                val current = _downloads.value[key]
                if (current?.status == DownloadStatus.DOWNLOADING) {
                    map[key] = current
                } else {
                    val file = fileForKey(appCtx, key)
                    map[key] = if (file.exists() && file.length() > 32_768L) {
                        AudioDownloadState(DownloadStatus.DOWNLOADED, 1f, file.length())
                    } else {
                        AudioDownloadState(DownloadStatus.NOT_DOWNLOADED, 0f, 0L)
                    }
                }
            }
        }

        _downloads.value = map
    }

    fun totalBytesUsed(context: Context): Long {
        val dir = audioDir(context)
        return dir.listFiles()?.filter { it.isFile && it.name.endsWith(".mp3") }?.sumOf { it.length() } ?: 0L
    }

    fun delete(context: Context, key: String) {
        activeJobs.remove(key)?.cancel()
        val target = fileForKey(context, key)
        val part = File(target.parentFile, "${target.name}.part")
        runCatching { if (target.exists()) target.delete() }
        runCatching { if (part.exists()) part.delete() }
        _downloads.update {
            it + (key to AudioDownloadState(DownloadStatus.NOT_DOWNLOADED, 0f, 0L))
        }
    }

    suspend fun downloadFile(
        context: Context,
        key: String,
        urlString: String
    ): Result<File> = coroutineScope {
        val appCtx = context.applicationContext
        val target = fileForKey(appCtx, key)
        val part = File(target.parentFile, "${target.name}.part")

        if (target.exists() && target.length() > 16_384L) {
            _downloads.update {
                it + (key to AudioDownloadState(DownloadStatus.DOWNLOADED, 1f, target.length()))
            }
            return@coroutineScope Result.success(target)
        }

        // Prevent duplicate concurrent download of the same key
        activeJobs[key]?.cancel()
        val thisJob = launch(Dispatchers.IO) {
            _downloads.update {
                it + (key to AudioDownloadState(DownloadStatus.DOWNLOADING, 0f, 0L))
            }
            var connection: HttpURLConnection? = null
            try {
                connection = openFollowingRedirects(urlString)
                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    throw IllegalStateException("HTTP $responseCode")
                }

                val contentType = connection.contentType.orEmpty().lowercase()
                if (contentType.contains("text/html")) {
                    throw IllegalStateException("Invalid audio response")
                }

                val totalLength = connection.contentLengthLong
                var downloaded = 0L
                var lastReportedProgress = -1f

                connection.inputStream.use { input ->
                    FileOutputStream(part).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val prog = if (totalLength > 0L) {
                                (downloaded.toFloat() / totalLength.toFloat()).coerceIn(0f, 0.99f)
                            } else {
                                0.5f
                            }
                            if (prog - lastReportedProgress >= 0.02f || totalLength <= 0L) {
                                lastReportedProgress = prog
                                _downloads.update {
                                    it + (key to AudioDownloadState(DownloadStatus.DOWNLOADING, prog, downloaded))
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (!isActive) {
                    runCatching { part.delete() }
                    throw CancellationException("Download cancelled")
                }

                if (downloaded < 16_384L) {
                    runCatching { part.delete() }
                    throw IllegalStateException("Downloaded file too small")
                }

                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }

                _downloads.update {
                    it + (key to AudioDownloadState(DownloadStatus.DOWNLOADED, 1f, target.length()))
                }
            } catch (e: CancellationException) {
                runCatching { part.delete() }
                _downloads.update {
                    it + (key to AudioDownloadState(DownloadStatus.NOT_DOWNLOADED, 0f, 0L))
                }
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Download failed for $key ($urlString)", e)
                runCatching { part.delete() }
                _downloads.update {
                    it + (key to AudioDownloadState(DownloadStatus.ERROR, 0f, 0L, e.message))
                }
            } finally {
                connection?.disconnect()
                activeJobs.remove(key)
            }
        }

        activeJobs[key] = thisJob
        thisJob.join()

        return@coroutineScope withContext(Dispatchers.IO) {
            if (target.exists() && target.length() > 16_384L) {
                Result.success(target)
            } else {
                Result.failure(IllegalStateException(_downloads.value[key]?.error ?: "Download failed"))
            }
        }
    }

    private fun openFollowingRedirects(initialUrl: String, maxRedirects: Int = 5): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(maxRedirects) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "SalatiAndroidApp/1.0")
            }
            conn.connect()
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }
}
