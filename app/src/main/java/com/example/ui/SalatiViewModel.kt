package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdhkarData
import com.example.data.LocalPreferencesStore
import com.example.data.PrayerOverridesDoc
import com.example.data.PrayerOverridesRepository
import com.example.data.PrayerOverridesStore
import com.example.data.SalatiCloudRepository
import com.example.domain.model.AdhkarCategory
import com.example.domain.model.AppLanguage
import com.example.domain.model.AsrMadhab
import com.example.domain.model.AudioCatalog
import com.example.domain.model.CalculationMethod
import com.example.domain.model.CityPreset
import com.example.domain.model.DailyPrayerLog
import com.example.domain.model.PrayerTimeItem
import com.example.domain.model.PrayerType
import com.example.domain.model.PresetCities
import com.example.domain.model.SebhaDhikrOption
import com.example.domain.model.SebhaState
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserPreferences
import com.example.domain.prayer.HijriDateHelper
import com.example.domain.prayer.PrayerTimeCalculator
import com.example.ui.i18n.displayName
import com.example.service.AlarmScheduler
import com.example.service.AudioDownloadState
import com.example.service.AudioPlaybackState
import com.example.service.AudioStreamPlayer
import com.example.service.OfflineAudioManager
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume

data class PrayerScheduleUi(
    val items: List<PrayerTimeItem> = emptyList(),
    val nextPrayer: PrayerTimeItem? = null,
    val countdownFormatted: String = "00:00:00",
    val progressToNext: Float = 0f,
    val hijriDate: String = "",
    val gregorianDate: String = "",
    val cityLocalClock: String = "",
    val hasOwnerPrayerAdjustments: Boolean = false
)

class SalatiViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val localStore = LocalPreferencesStore(appContext)
    private val audioPlayer = AudioStreamPlayer(appContext)

    private val cloudRepo: SalatiCloudRepository? by lazy {
        try {
            SalatiCloudRepository(appContext)
        } catch (e: Exception) {
            Log.w(TAG, "Cloud repository unavailable", e)
            null
        }
    }

    private val overridesRepo: PrayerOverridesRepository? by lazy {
        try {
            PrayerOverridesRepository(appContext)
        } catch (e: Exception) {
            Log.w(TAG, "Prayer overrides repository unavailable", e)
            null
        }
    }

    private val _ownerOverrides = MutableStateFlow(PrayerOverridesStore.load(appContext))
    val ownerOverrides: StateFlow<PrayerOverridesDoc> = _ownerOverrides.asStateFlow()

    private val _preferences = MutableStateFlow(UserPreferences())
    val preferences: StateFlow<UserPreferences> = _preferences.asStateFlow()

    private val _todayLog = MutableStateFlow(DailyPrayerLog(dateKey = PrayerTimeCalculator.todayDateKey()))
    val todayLog: StateFlow<DailyPrayerLog> = _todayLog.asStateFlow()

    private val _schedule = MutableStateFlow(PrayerScheduleUi())
    val schedule: StateFlow<PrayerScheduleUi> = _schedule.asStateFlow()

    private val _dhikrCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val dhikrCounts: StateFlow<Map<String, Int>> = _dhikrCounts.asStateFlow()

    private val _sebhaState = MutableStateFlow(SebhaState())
    val sebhaState: StateFlow<SebhaState> = _sebhaState.asStateFlow()

    val audioState: StateFlow<AudioPlaybackState> = audioPlayer.state

    val offlineDownloads: StateFlow<Map<String, AudioDownloadState>> = OfflineAudioManager.downloads

    private val _offlineBytesUsed = MutableStateFlow(0L)
    val offlineBytesUsed: StateFlow<Long> = _offlineBytesUsed.asStateFlow()

    private val _customAdhanRefreshTick = MutableStateFlow(0)
    val customAdhanRefreshTick: StateFlow<Int> = _customAdhanRefreshTick.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isRefreshingLocation = MutableStateFlow(false)
    val isRefreshingLocation: StateFlow<Boolean> = _isRefreshingLocation.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private var cloudSyncJobs: List<Job> = emptyList()
    private var syncedUid: String? = null
    private var lastObservedDateKey: String = ""
    private var lastAutoLocationMillis: Long = 0L

    private val systemClockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            viewModelScope.launch(Dispatchers.IO) {
                val prefs = _preferences.value
                val cityTz = PrayerTimeCalculator.resolveTimeZone(prefs)
                val todayKey = PrayerTimeCalculator.todayDateKey(System.currentTimeMillis(), cityTz)
                if (_todayLog.value.dateKey != todayKey) {
                    _todayLog.value = DailyPrayerLog(dateKey = todayKey)
                }
                lastObservedDateKey = todayKey
                refreshSchedule(prefs, _todayLog.value)
                AlarmScheduler.scheduleAllUpcoming(appContext, prefs, _ownerOverrides.value)
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            appContext,
            systemClockReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        viewModelScope.launch(Dispatchers.IO) {
            localStore.preferencesFlow.collect { prefs ->
                _preferences.value = prefs
                refreshSchedule(prefs, _todayLog.value)
                AlarmScheduler.scheduleAllUpcoming(appContext, prefs, _ownerOverrides.value)
            }
        }
        viewModelScope.launch(Dispatchers.Default) {
            localStore.todayLogFlow.collect { log ->
                _todayLog.value = log
                refreshSchedule(_preferences.value, log)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            overridesRepo?.observeOverrides()
                ?.catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    Log.w(TAG, "Prayer overrides observe error", fsError ?: error)
                }
                ?.collect { overrides ->
                    PrayerOverridesStore.save(appContext, overrides)
                    _ownerOverrides.value = overrides
                    val prefs = _preferences.value
                    refreshSchedule(prefs, _todayLog.value)
                    AlarmScheduler.scheduleAllUpcoming(appContext, prefs, overrides)
                }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _sebhaState.value = localStore.sebhaStateFlow.first()
        }
        viewModelScope.launch(Dispatchers.IO) {
            OfflineAudioManager.refreshSnapshot(appContext)
            _offlineBytesUsed.value = OfflineAudioManager.totalBytesUsed(appContext)
        }
        // Continuous automatic ticker: updates countdown, local clock, and rolls over at midnight
        viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                val prefs = _preferences.value
                val cityTz = PrayerTimeCalculator.resolveTimeZone(prefs)
                val todayKey = PrayerTimeCalculator.todayDateKey(System.currentTimeMillis(), cityTz)
                if (lastObservedDateKey.isNotEmpty() && lastObservedDateKey != todayKey) {
                    if (_todayLog.value.dateKey != todayKey) {
                        _todayLog.value = DailyPrayerLog(dateKey = todayKey)
                    }
                    withContext(Dispatchers.IO) {
                        AlarmScheduler.scheduleAllUpcoming(appContext, prefs, _ownerOverrides.value)
                    }
                    if (_ownerOverrides.value.autoUpdateEnabled) {
                        refreshRemoteOverridesSilently()
                    }
                    _dhikrCounts.value = emptyMap()
                    val rolled = _sebhaState.value.copy(totalTodayCount = 0, roundsCompleted = 0)
                    _sebhaState.value = rolled
                    localStore.saveSebhaState(rolled, cityTz)
                }
                lastObservedDateKey = todayKey
                refreshSchedule(prefs, _todayLog.value)
                delay(1000L)
            }
        }
    }

    private fun refreshRemoteOverridesSilently() {
        val repo = overridesRepo ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.fetchOverridesFromServer().onSuccess { fresh ->
                PrayerOverridesStore.save(appContext, fresh)
                _ownerOverrides.value = fresh
                val prefs = _preferences.value
                refreshSchedule(prefs, _todayLog.value)
                AlarmScheduler.scheduleAllUpcoming(appContext, prefs, fresh)
            }
        }
    }

    /**
     * Automatically refreshes location, daily prayer times, and alarms on app resume.
     */
    fun onAppResumed() {
        val prefs = _preferences.value
        val overrides = _ownerOverrides.value
        val cityTz = PrayerTimeCalculator.resolveTimeZone(prefs)
        val todayKey = PrayerTimeCalculator.todayDateKey(System.currentTimeMillis(), cityTz)
        val dayChanged = lastObservedDateKey.isNotEmpty() && lastObservedDateKey != todayKey
        if (_todayLog.value.dateKey != todayKey) {
            _todayLog.value = DailyPrayerLog(dateKey = todayKey)
        }
        lastObservedDateKey = todayKey
        refreshSchedule(prefs, _todayLog.value)
        AlarmScheduler.scheduleAllUpcoming(appContext, prefs, overrides)
        if (dayChanged && overrides.autoUpdateEnabled) {
            refreshRemoteOverridesSilently()
        }

        if (!overrides.autoUpdateEnabled || !prefs.autoLocationEnabled) return
        val now = System.currentTimeMillis()
        if (now - lastAutoLocationMillis < AUTO_LOCATION_INTERVAL_MS) return

        val fineOk = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseOk = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineOk || coarseOk) {
            lastAutoLocationMillis = now
            refreshGpsLocation(silent = true)
        }
    }

    fun attachCloudSync(userId: String) {
        if (syncedUid == userId) return
        detachCloudSync()
        val repo = cloudRepo ?: return
        if (Firebase.auth.currentUser?.uid != userId) return

        syncedUid = userId
        val cityTz = PrayerTimeCalculator.resolveTimeZone(_preferences.value)
        val dateKey = PrayerTimeCalculator.todayDateKey(System.currentTimeMillis(), cityTz)

        val settingsJob = viewModelScope.launch {
            repo.observeUserSettings(userId)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    Log.w(TAG, "Settings sync error", fsError ?: error)
                    _syncMessage.value = trStatus("تعذرت المزامنة السحابية مؤقتاً", "Cloud sync temporarily unavailable")
                }
                .collect { synced ->
                    if (synced != null) {
                        val method = enumValues<CalculationMethod>()
                            .firstOrNull { it.name == synced.calculationMethod }
                            ?: CalculationMethod.EGYPT
                        val madhab = enumValues<AsrMadhab>()
                            .firstOrNull { it.name == synced.asrMadhab }
                            ?: AsrMadhab.SHAFI
                        val theme = enumValues<ThemeMode>()
                            .firstOrNull { it.name == synced.themeMode }
                            ?: ThemeMode.SYSTEM
                        val currentLocalMuezzin = _preferences.value.muezzinId
                        val keepLocalCustom = AudioCatalog.isCustomMuezzinId(currentLocalMuezzin) &&
                            OfflineAudioManager.hasCustomAdhan(appContext, currentLocalMuezzin)
                        val resolvedMuezzinId = if (keepLocalCustom) {
                            currentLocalMuezzin
                        } else if (AudioCatalog.isCustomMuezzinId(synced.muezzinId)) {
                            "alafasy"
                        } else {
                            synced.muezzinId
                        }
                        localStore.applySyncedPreferences(
                            cityName = synced.cityName,
                            lat = synced.latitude,
                            lng = synced.longitude,
                            method = method,
                            madhab = madhab,
                            muezzinId = resolvedMuezzinId,
                            reciterId = synced.adhkarReciterId,
                            overlayEnabled = synced.overlayEnabled,
                            themeMode = theme
                        )
                        _syncMessage.value = trStatus("تمت المزامنة مع حساب جوجل", "Synced with Google account")
                    } else {
                        repo.saveUserSettings(_preferences.value, Firebase.auth.currentUser?.displayName)
                            .onSuccess { _syncMessage.value = trStatus("تم حفظ إعداداتك في السحابة", "Settings saved to cloud") }
                    }
                }
        }

        val logJob = viewModelScope.launch {
            repo.observeTodayLog(userId, dateKey)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    Log.w(TAG, "Log sync error", fsError ?: error)
                }
                .collect { log ->
                    if (log != null) {
                        localStore.applySyncedLog(log)
                    }
                }
        }

        cloudSyncJobs = listOf(settingsJob, logJob)
    }

    fun detachCloudSync() {
        cloudSyncJobs.forEach { it.cancel() }
        cloudSyncJobs = emptyList()
        syncedUid = null
        _syncMessage.value = null
    }

    private fun pushPrefsToCloudIfSignedIn() {
        val user = Firebase.auth.currentUser ?: return
        val repo = cloudRepo ?: return
        val snapshot = _preferences.value
        viewModelScope.launch {
            repo.saveUserSettings(snapshot, user.displayName)
                .onSuccess { _syncMessage.value = trStatus("تمت مزامنة الإعدادات", "Settings synced") }
                .onFailure { _syncMessage.value = trStatus("تم الحفظ محلياً (تعذرت المزامنة)", "Saved locally (sync unavailable)") }
        }
    }

    private fun pushLogToCloudIfSignedIn(log: DailyPrayerLog) {
        if (Firebase.auth.currentUser == null) return
        val repo = cloudRepo ?: return
        viewModelScope.launch {
            repo.savePrayerLog(log)
        }
    }

    private fun refreshSchedule(prefs: UserPreferences, log: DailyPrayerLog) {
        val now = System.currentTimeMillis()
        val cityTz = PrayerTimeCalculator.resolveTimeZone(prefs)
        val overrides = _ownerOverrides.value
        val (items, next) = PrayerTimeCalculator.getTodaySchedule(
            prefs = prefs,
            nowMillis = now,
            ownerOverrides = overrides,
            completedChecker = { log.isPrayerDone(it) }
        )
        val remainingMillis = (next.timeMillis - now).coerceAtLeast(0L)
        val hours = remainingMillis / 3_600_000L
        val minutes = (remainingMillis % 3_600_000L) / 60_000L
        val seconds = (remainingMillis % 60_000L) / 1000L
        val formatted = String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)

        val prevTime = items.lastOrNull { it.timeMillis <= now }?.timeMillis
            ?: (next.timeMillis - 6 * 3_600_000L)
        val totalSpan = (next.timeMillis - prevTime).coerceAtLeast(1L)
        val elapsed = (now - prevTime).coerceIn(0L, totalSpan)
        val progress = elapsed.toFloat() / totalSpan.toFloat()

        val isEn = prefs.appLanguage == AppLanguage.ENGLISH
        _schedule.value = PrayerScheduleUi(
            items = items,
            nextPrayer = next,
            countdownFormatted = formatted,
            progressToNext = progress,
            hijriDate = HijriDateHelper.formatTodayArabic(
                nowMillis = now,
                lang = prefs.appLanguage,
                dayOffset = overrides.hijriDayOffset,
                timeZone = cityTz
            ),
            gregorianDate = PrayerTimeCalculator.formatGregorianArabic(
                nowMillis = now,
                timeZone = cityTz,
                english = isEn,
                dayOffset = overrides.gregorianDayOffset
            ),
            cityLocalClock = PrayerTimeCalculator.formatTimeArabic(now, cityTz, english = isEn),
            hasOwnerPrayerAdjustments = overrides.hasPrayerAdjustments()
        )
    }

    fun selectCity(city: CityPreset) {
        viewModelScope.launch {
            // Lock out silent auto-GPS overwrite after the user explicitly chooses a city.
            localStore.updateLocation(
                cityName = city.name,
                lat = city.latitude,
                lng = city.longitude,
                timeZoneId = city.timeZoneId,
                method = city.defaultMethod,
                autoLocationEnabled = false
            )
            pushPrefsToCloudIfSignedIn()
            val lang = _preferences.value.appLanguage
            val cityLabel = if (lang == AppLanguage.ENGLISH) city.englishName else city.name
            val methodLabel = city.defaultMethod.displayName(lang)
            _statusMessage.value = trStatus(
                "تم ضبط المواقيت حسب $cityLabel ($methodLabel)",
                "Times updated for $cityLabel ($methodLabel)"
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshGpsLocation(silent: Boolean = false) {
        if (_isRefreshingLocation.value) return
        _isRefreshingLocation.value = true
        lastAutoLocationMillis = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                val client = LocationServices.getFusedLocationProviderClient(appContext)
                val location = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                    .await()
                    ?: client.lastLocation.await()

                if (location != null) {
                    val (cityName, countryCode) = resolvePlace(location.latitude, location.longitude)
                    val resolvedCity = cityName ?: "موقعي الحالي"
                    val inferredMethod = inferMethodForCountry(countryCode)
                        ?: inferMethodForCoordinates(location.latitude, location.longitude)
                    val tzId = PrayerTimeCalculator.inferTimeZoneId(
                        cityName = resolvedCity,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        fallbackTzId = TimeZone.getDefault().id
                    )
                    localStore.updateLocation(
                        cityName = resolvedCity,
                        lat = location.latitude,
                        lng = location.longitude,
                        timeZoneId = tzId,
                        method = inferredMethod
                    )
                    lastAutoLocationMillis = System.currentTimeMillis()
                    pushPrefsToCloudIfSignedIn()
                    if (!silent) {
                        _statusMessage.value = trStatus(
                            "تم التحديث التلقائي حسب موقعك: $resolvedCity",
                            "Location updated automatically: $resolvedCity"
                        )
                    }
                } else if (!silent) {
                    _statusMessage.value = trStatus(
                        "تعذر الحصول على الموقع حالياً، اختر مدينتك يدوياً",
                        "Unable to get location right now, please choose your city manually"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "GPS refresh failed", e)
                if (!silent) {
                    _statusMessage.value = "تعذر تحديد الموقع عبر GPS"
                }
            } finally {
                _isRefreshingLocation.value = false
            }
        }
    }

    private fun inferMethodForCountry(countryCode: String?): CalculationMethod? =
        when (countryCode?.uppercase(Locale.US)) {
            "EG" -> CalculationMethod.EGYPT
            "SA", "QA" -> CalculationMethod.UMM_AL_QURA
            "AE" -> CalculationMethod.DUBAI
            "KW" -> CalculationMethod.KUWAIT
            "PK", "IN", "BD" -> CalculationMethod.KARACHI
            "US", "CA" -> CalculationMethod.ISNA
            null -> null
            else -> CalculationMethod.MWL
        }

    private fun inferMethodForCoordinates(lat: Double, lng: Double): CalculationMethod? = when {
        lat in 22.0..31.8 && lng in 24.5..37.0 -> CalculationMethod.EGYPT
        lat in 16.0..32.5 && lng in 34.5..52.0 -> CalculationMethod.UMM_AL_QURA
        lat in 22.5..26.5 && lng in 51.5..56.5 -> CalculationMethod.DUBAI
        lat in 28.5..30.2 && lng in 46.5..48.6 -> CalculationMethod.KUWAIT
        lat in 24.0..72.0 && lng in -170.0..-52.0 -> CalculationMethod.ISNA
        else -> null
    }

    private suspend fun resolvePlace(lat: Double, lng: Double): Pair<String?, String?> =
        withContext(Dispatchers.IO) {
            try {
                val geocoder = Geocoder(appContext, Locale("ar"))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(
                            lat,
                            lng,
                            1,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<android.location.Address>) {
                                    val addr = addresses.firstOrNull()
                                    val city = addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea
                                    if (cont.isActive) cont.resume(city to addr?.countryCode)
                                }

                                override fun onError(errorMessage: String?) {
                                    if (cont.isActive) cont.resume(null to null)
                                }
                            }
                        )
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val list = geocoder.getFromLocation(lat, lng, 1)
                    val addr = list?.firstOrNull()
                    val city = addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea
                    city to addr?.countryCode
                }
            } catch (_: Exception) {
                null to null
            }
        }

    fun setCalculationMethod(method: CalculationMethod) {
        viewModelScope.launch {
            localStore.updateCalculationMethod(method)
            pushPrefsToCloudIfSignedIn()
        }
    }

    fun setAsrMadhab(madhab: AsrMadhab) {
        viewModelScope.launch {
            localStore.updateAsrMadhab(madhab)
            pushPrefsToCloudIfSignedIn()
        }
    }

    fun setMuezzin(id: String) {
        viewModelScope.launch {
            localStore.updateMuezzin(id)
            if (!AudioCatalog.isCustomMuezzinId(id)) {
                pushPrefsToCloudIfSignedIn()
            }
        }
    }

    fun setPrayerMuezzin(type: PrayerType, id: String) {
        viewModelScope.launch {
            localStore.updatePrayerMuezzin(type, id)
        }
    }

    fun setAdhkarReciter(id: String) {
        viewModelScope.launch {
            localStore.updateAdhkarReciter(id)
            pushPrefsToCloudIfSignedIn()
        }
    }

    fun setOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localStore.updateOverlayEnabled(enabled)
            pushPrefsToCloudIfSignedIn()
        }
    }

    fun setAutoLocationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localStore.updateAutoLocationEnabled(enabled)
            if (enabled) {
                lastAutoLocationMillis = 0L
                onAppResumed()
            }
        }
    }

    fun setPreAdhanReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localStore.updatePreAdhanReminderEnabled(enabled)
            _statusMessage.value = if (enabled) {
                trStatus("تم تفعيل رسالة التذكير قبل الصلاة بـ 15 دقيقة", "15-minute pre-prayer reminder enabled")
            } else {
                trStatus("تم إيقاف رسالة التذكير قبل الصلاة", "Pre-prayer reminder disabled")
            }
        }
    }

    fun setIqamaReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localStore.updateIqamaReminderEnabled(enabled)
            _statusMessage.value = if (enabled) {
                trStatus("تم تفعيل رسالة اقتراب الإقامة بعد الأذان بـ 10 دقائق", "Iqama reminder enabled")
            } else {
                trStatus("تم إيقاف رسالة اقتراب الإقامة", "Iqama reminder disabled")
            }
        }
    }

    fun setCheckIn40ReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localStore.updateCheckIn40ReminderEnabled(enabled)
            _statusMessage.value = if (enabled) {
                trStatus("تم تفعيل سؤال (هل صليت؟) بعد الأذان بـ 40 دقيقة", "40-minute prayer check-in enabled")
            } else {
                trStatus("تم إيقاف تذكير الـ 40 دقيقة", "40-minute prayer check-in disabled")
            }
        }
    }

    private fun trStatus(ar: String, en: String): String =
        if (_preferences.value.appLanguage == AppLanguage.ENGLISH) en else ar

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            localStore.updateThemeMode(mode)
            pushPrefsToCloudIfSignedIn()
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            localStore.updateAppLanguage(language)
            _statusMessage.value = if (language == AppLanguage.ENGLISH) {
                "Language changed to English"
            } else {
                "تم تغيير اللغة إلى العربية"
            }
        }
    }

    fun updatePrayerOffset(type: PrayerType, minutes: Int) {
        viewModelScope.launch {
            localStore.updatePrayerOffset(type, minutes)
        }
    }

    fun resetAllOffsets() {
        viewModelScope.launch {
            localStore.resetAllOffsets()
            _statusMessage.value = trStatus("تمت إعادة ضبط فروق الدقائق إلى الصفر", "All minute offsets reset to 0")
        }
    }

    fun togglePrayerAlert(type: PrayerType, enabled: Boolean) {
        viewModelScope.launch {
            localStore.updatePrayerAlert(type, enabled)
            val label = type.displayName(_preferences.value.appLanguage)
            _statusMessage.value = if (enabled) {
                trStatus("تم تفعيل تنبيه صلاة $label", "$label alert enabled")
            } else {
                trStatus("تم كتم تنبيه صلاة $label", "$label alert muted")
            }
        }
    }

    fun togglePrayerCompleted(type: PrayerType) {
        if (!type.isObligatory) return
        viewModelScope.launch {
            val nextDone = !_todayLog.value.isPrayerDone(type)
            val updated = localStore.setPrayerCompleted(type, nextDone)
            pushLogToCloudIfSignedIn(updated)
        }
    }

    fun incrementDhikr(dhikrId: String, target: Int, isMorning: Boolean? = null) {
        val current = _dhikrCounts.value[dhikrId] ?: 0
        if (current >= target) return
        val next = current + 1
        _dhikrCounts.update { it + (dhikrId to next) }

        if (isMorning != null && next == target) {
            val items = if (isMorning) {
                AdhkarData.byCategory(AdhkarCategory.MORNING)
            } else {
                AdhkarData.byCategory(AdhkarCategory.EVENING)
            }
            val allDone = items.all { (_dhikrCounts.value[it.id] ?: 0) >= it.targetCount }
            if (allDone) {
                viewModelScope.launch {
                    val updated = localStore.setAdhkarCompleted(isMorning, true)
                    pushLogToCloudIfSignedIn(updated)
                    _statusMessage.value = if (isMorning) {
                        "تقبل الله — اكتملت أذكار الصباح"
                    } else {
                        "تقبل الله — اكتملت أذكار المساء"
                    }
                }
            }
        }
    }

    fun resetDhikr(dhikrId: String) {
        _dhikrCounts.update { it + (dhikrId to 0) }
    }

    private fun persistSebha(state: SebhaState) {
        val tz = PrayerTimeCalculator.resolveTimeZone(_preferences.value)
        viewModelScope.launch {
            localStore.saveSebhaState(state, tz)
        }
    }

    fun tapSebha(): Boolean {
        val current = _sebhaState.value
        val nextCount = if (current.target > 0 && current.currentCount >= current.target) {
            1
        } else {
            current.currentCount + 1
        }
        val finishedRound = current.target > 0 && nextCount == current.target
        val updated = current.copy(
            currentCount = nextCount,
            totalTodayCount = current.totalTodayCount + 1,
            roundsCompleted = if (finishedRound) current.roundsCompleted + 1 else current.roundsCompleted
        )
        _sebhaState.value = updated
        persistSebha(updated)
        return finishedRound
    }

    fun resetSebha() {
        val updated = _sebhaState.value.copy(currentCount = 0)
        _sebhaState.value = updated
        persistSebha(updated)
    }

    fun selectSebhaPreset(option: SebhaDhikrOption) {
        val updated = _sebhaState.value.copy(
            selectedId = option.id,
            customText = null,
            currentCount = 0,
            target = option.defaultTarget
        )
        _sebhaState.value = updated
        persistSebha(updated)
    }

    fun selectSebhaTarget(target: Int) {
        val current = _sebhaState.value
        val safeCount = if (target > 0 && current.currentCount > target) 0 else current.currentCount
        val updated = current.copy(target = target, currentCount = safeCount)
        _sebhaState.value = updated
        persistSebha(updated)
    }

    fun setCustomSebhaDhikr(text: String, target: Int) {
        val trimmed = text.trim().take(160)
        if (trimmed.isEmpty()) return
        val updated = _sebhaState.value.copy(
            customText = trimmed,
            target = target,
            currentCount = 0
        )
        _sebhaState.value = updated
        persistSebha(updated)
    }

    fun playAdhkarAudio(isMorning: Boolean) {
        val lang = _preferences.value.appLanguage
        val reciter = AudioCatalog.findReciter(_preferences.value.adhkarReciterId)
        val url = if (isMorning) reciter.morningAudioUrl else reciter.eveningAudioUrl
        val localFile = OfflineAudioManager.getDownloadedAdhkarFile(appContext, reciter.id, isMorning)
        val key = "${reciter.id}_${if (isMorning) "morning" else "evening"}"
        val title = if (isMorning) trStatus("أذكار الصباح", "Morning Adhkar")
        else trStatus("أذكار المساء", "Evening Adhkar")
        val reciterName = reciter.displayName(lang)
        val offlineTag = if (localFile != null) trStatus(" · بدون إنترنت", " · Offline") else ""
        audioPlayer.toggleOrPlay(
            key = key,
            url = url,
            title = title,
            subtitle = trStatus("بصوت $reciterName$offlineTag", "By $reciterName$offlineTag"),
            localFile = localFile,
            isSeekable = true,
            lang = lang
        )
    }

    fun toggleAudioPause() {
        audioPlayer.togglePause()
    }

    fun seekAudioBy(deltaMs: Int) {
        audioPlayer.seekBy(deltaMs)
    }

    fun previewMuezzinVoice(muezzinId: String) {
        val lang = _preferences.value.appLanguage
        val voice = AudioCatalog.findMuezzin(muezzinId)
        val localFile = OfflineAudioManager.getDownloadedAdhanFile(appContext, voice.id)
        val rawResId = OfflineAudioManager.bundledAdhanResId(voice.id)
        val isCustom = AudioCatalog.isCustomMuezzinId(voice.id)
        val customName = if (isCustom) OfflineAudioManager.getCustomAdhanName(appContext, voice.id) else null
        val displayTitle = when {
            isCustom && !customName.isNullOrBlank() -> customName
            else -> voice.displayName(lang)
        }
        val offlineTag = when {
            isCustom -> trStatus(" · محلي فقط", " · Local only")
            localFile != null -> trStatus(" · مُنزّل", " · Downloaded")
            else -> trStatus(" · جاهز", " · Ready")
        }
        audioPlayer.toggleOrPlay(
            key = "preview_${voice.id}",
            url = voice.streamUrl,
            title = trStatus("معاينة الأذان", "Adhan preview"),
            subtitle = "$displayTitle$offlineTag",
            localFile = localFile,
            rawResId = rawResId,
            lang = lang
        )
    }

    fun importCustomAdhanFromUri(uri: android.net.Uri, targetPrayer: PrayerType?) {
        val customId = AudioCatalog.customMuezzinIdFor(targetPrayer)
        viewModelScope.launch {
            val result = OfflineAudioManager.importCustomAdhan(appContext, uri, customId)
            result.onSuccess { fileName ->
                if (targetPrayer != null) {
                    localStore.updatePrayerMuezzin(targetPrayer, customId)
                } else {
                    localStore.updateMuezzin(customId)
                }
                _customAdhanRefreshTick.update { it + 1 }
                val scopeLabel = when (targetPrayer) {
                    PrayerType.FAJR -> trStatus("لأذان الفجر", "for Fajr Adhan")
                    null -> trStatus("لباقي الصلوات", "for other prayers")
                    else -> trStatus(
                        "لصلاة ${targetPrayer.displayName(AppLanguage.ARABIC)}",
                        "for ${targetPrayer.displayName(AppLanguage.ENGLISH)}"
                    )
                }
                _statusMessage.value = trStatus(
                    "تم حفظ ($fileName) على هاتفك فقط $scopeLabel — لا يُرفع للسحابة",
                    "Saved ($fileName) on this phone only $scopeLabel — never uploaded to cloud"
                )
            }.onFailure { err ->
                _statusMessage.value = err.message ?: trStatus(
                    "تعذر استيراد الملف الصوتي من الهاتف",
                    "Failed to import audio file from phone"
                )
            }
        }
    }

    fun deleteCustomAdhan(targetPrayer: PrayerType?) {
        val customId = AudioCatalog.customMuezzinIdFor(targetPrayer)
        viewModelScope.launch {
            if (audioState.value.activeKey == "preview_$customId") {
                audioPlayer.stop()
            }
            OfflineAudioManager.deleteCustomAdhan(appContext, customId)
            val current = _preferences.value
            if (customId == AudioCatalog.CUSTOM_FAJR_ADHAN_ID) {
                if (current.fajrMuezzinId == customId) {
                    localStore.updatePrayerMuezzin(PrayerType.FAJR, "alafasy_day")
                }
            } else {
                if (current.muezzinId == customId) {
                    localStore.updateMuezzin("alafasy")
                }
                listOf(PrayerType.DHUHR, PrayerType.ASR, PrayerType.MAGHRIB, PrayerType.ISHA).forEach { type ->
                    val overrideId = when (type) {
                        PrayerType.DHUHR -> current.dhuhrMuezzinId
                        PrayerType.ASR -> current.asrMuezzinId
                        PrayerType.MAGHRIB -> current.maghribMuezzinId
                        PrayerType.ISHA -> current.ishaMuezzinId
                        else -> ""
                    }
                    if (overrideId == customId) {
                        localStore.updatePrayerMuezzin(type, "")
                    }
                }
            }
            _customAdhanRefreshTick.update { it + 1 }
            _statusMessage.value = trStatus(
                "تم حذف صوت الأذان المحلي من هاتفك",
                "Local custom Adhan audio deleted"
            )
        }
    }

    fun downloadAdhkarAudio(reciterId: String, isMorning: Boolean) {
        val reciter = AudioCatalog.findReciter(reciterId)
        val key = OfflineAudioManager.adhkarKey(reciter.id, isMorning)
        val url = if (isMorning) reciter.morningAudioUrl else reciter.eveningAudioUrl
        val label = if (isMorning) {
            trStatus("أذكار الصباح", "Morning Adhkar")
        } else {
            trStatus("أذكار المساء", "Evening Adhkar")
        }
        val name = reciter.displayName(_preferences.value.appLanguage)
        viewModelScope.launch(Dispatchers.IO) {
            val result = OfflineAudioManager.downloadFile(appContext, key, url)
            _offlineBytesUsed.value = OfflineAudioManager.totalBytesUsed(appContext)
            _statusMessage.value = if (result.isSuccess) {
                trStatus("تم تنزيل $label ($name) للاستماع بدون إنترنت", "Downloaded $label ($name) for offline use")
            } else {
                trStatus("تعذر تنزيل $label، تحقق من الاتصال بالإنترنت", "Failed to download $label")
            }
        }
    }

    fun downloadAdhanAudio(muezzinId: String) {
        val voice = AudioCatalog.findMuezzin(muezzinId)
        val key = OfflineAudioManager.adhanKey(voice.id)
        val name = voice.displayName(_preferences.value.appLanguage)
        viewModelScope.launch(Dispatchers.IO) {
            val result = OfflineAudioManager.downloadFile(appContext, key, voice.streamUrl)
            _offlineBytesUsed.value = OfflineAudioManager.totalBytesUsed(appContext)
            _statusMessage.value = if (result.isSuccess) {
                trStatus("تم تنزيل أذان $name على التطبيق", "Downloaded Adhan ($name) to app")
            } else {
                trStatus("تعذر تنزيل صوت الأذان، تحقق من الاتصال", "Failed to download Adhan audio")
            }
        }
    }

    fun deleteOfflineAudio(key: String) {
        viewModelScope.launch(Dispatchers.IO) {
            OfflineAudioManager.delete(appContext, key)
            _offlineBytesUsed.value = OfflineAudioManager.totalBytesUsed(appContext)
            _statusMessage.value = trStatus("تم حذف الملف المحفوظ", "Offline file deleted")
        }
    }

    fun stopAudio() {
        audioPlayer.stop()
    }

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        try {
            appContext.unregisterReceiver(systemClockReceiver)
        } catch (_: Exception) {
        }
        detachCloudSync()
        audioPlayer.release()
    }

    private companion object {
        const val TAG = "SalatiVM"
        const val AUTO_LOCATION_INTERVAL_MS = 30 * 60 * 1000L
    }
}
