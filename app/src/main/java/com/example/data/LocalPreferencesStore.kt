package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.AsrMadhab
import com.example.domain.model.CalculationMethod
import com.example.domain.model.DailyPrayerLog
import com.example.domain.model.PrayerType
import com.example.domain.model.PresetCities
import com.example.domain.model.SebhaCatalog
import com.example.domain.model.SebhaState
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserPreferences
import com.example.domain.prayer.PrayerTimeCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.TimeZone

private val Context.salatiDataStore: DataStore<Preferences> by preferencesDataStore(name = "salati_prefs")

class LocalPreferencesStore(private val context: Context) {

    private object Keys {
        val CITY_NAME = stringPreferencesKey("city_name")
        val LATITUDE = doublePreferencesKey("latitude")
        val LONGITUDE = doublePreferencesKey("longitude")
        val TIMEZONE_ID = stringPreferencesKey("timezone_id")
        val CALC_METHOD = stringPreferencesKey("calc_method")
        val ASR_MADHAB = stringPreferencesKey("asr_madhab")
        val MUEZZIN_ID = stringPreferencesKey("muezzin_id")
        val FAJR_MUEZZIN_ID = stringPreferencesKey("fajr_muezzin_id")
        val DHUHR_MUEZZIN_ID = stringPreferencesKey("dhuhr_muezzin_id")
        val ASR_MUEZZIN_ID = stringPreferencesKey("asr_muezzin_id")
        val MAGHRIB_MUEZZIN_ID = stringPreferencesKey("maghrib_muezzin_id")
        val ISHA_MUEZZIN_ID = stringPreferencesKey("isha_muezzin_id")
        val ADHKAR_RECITER_ID = stringPreferencesKey("adhkar_reciter_id")
        val OVERLAY_ENABLED = booleanPreferencesKey("overlay_enabled")
        val AUTO_LOCATION_ENABLED = booleanPreferencesKey("auto_location_enabled")
        val PRE_ADHAN_REMINDER = booleanPreferencesKey("pre_adhan_reminder")
        val IQAMA_REMINDER = booleanPreferencesKey("iqama_reminder")
        val CHECK_IN_40_REMINDER = booleanPreferencesKey("check_in_40_reminder")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")

        val ALERT_FAJR = booleanPreferencesKey("alert_fajr")
        val ALERT_SUNRISE = booleanPreferencesKey("alert_sunrise")
        val ALERT_DHUHR = booleanPreferencesKey("alert_dhuhr")
        val ALERT_ASR = booleanPreferencesKey("alert_asr")
        val ALERT_MAGHRIB = booleanPreferencesKey("alert_maghrib")
        val ALERT_ISHA = booleanPreferencesKey("alert_isha")

        val OFFSET_FAJR = intPreferencesKey("offset_fajr")
        val OFFSET_SUNRISE = intPreferencesKey("offset_sunrise")
        val OFFSET_DHUHR = intPreferencesKey("offset_dhuhr")
        val OFFSET_ASR = intPreferencesKey("offset_asr")
        val OFFSET_MAGHRIB = intPreferencesKey("offset_maghrib")
        val OFFSET_ISHA = intPreferencesKey("offset_isha")

        val LOG_DATE = stringPreferencesKey("log_date")
        val LOG_FAJR = booleanPreferencesKey("log_fajr")
        val LOG_DHUHR = booleanPreferencesKey("log_dhuhr")
        val LOG_ASR = booleanPreferencesKey("log_asr")
        val LOG_MAGHRIB = booleanPreferencesKey("log_maghrib")
        val LOG_ISHA = booleanPreferencesKey("log_isha")
        val LOG_MORNING_ADHKAR = booleanPreferencesKey("log_morning_adhkar")
        val LOG_EVENING_ADHKAR = booleanPreferencesKey("log_evening_adhkar")

        val SEBHA_DATE = stringPreferencesKey("sebha_date")
        val SEBHA_SELECTED_ID = stringPreferencesKey("sebha_selected_id")
        val SEBHA_CUSTOM_TEXT = stringPreferencesKey("sebha_custom_text")
        val SEBHA_CURRENT_COUNT = intPreferencesKey("sebha_current_count")
        val SEBHA_TARGET = intPreferencesKey("sebha_target")
        val SEBHA_TOTAL_TODAY = intPreferencesKey("sebha_total_today")
        val SEBHA_ROUNDS = intPreferencesKey("sebha_rounds")
    }

    val preferencesFlow: Flow<UserPreferences> = context.salatiDataStore.data.map { p ->
        val cityName = p[Keys.CITY_NAME] ?: "القاهرة"
        val lat = p[Keys.LATITUDE] ?: 30.0444
        val lng = p[Keys.LONGITUDE] ?: 31.2357
        val rawTz = p[Keys.TIMEZONE_ID]
            ?: PresetCities.findByName(cityName)?.timeZoneId
            ?: "Africa/Cairo"
        val resolvedTz = PrayerTimeCalculator.inferTimeZoneId(cityName, lat, lng, rawTz)

        UserPreferences(
            cityName = cityName,
            latitude = lat,
            longitude = lng,
            timeZoneId = resolvedTz,
            calculationMethod = enumValues<CalculationMethod>()
                .firstOrNull { it.name == p[Keys.CALC_METHOD] } ?: CalculationMethod.EGYPT,
            asrMadhab = enumValues<AsrMadhab>()
                .firstOrNull { it.name == p[Keys.ASR_MADHAB] } ?: AsrMadhab.SHAFI,
            muezzinId = p[Keys.MUEZZIN_ID] ?: "alafasy",
            fajrMuezzinId = p[Keys.FAJR_MUEZZIN_ID] ?: "alafasy_day",
            dhuhrMuezzinId = p[Keys.DHUHR_MUEZZIN_ID] ?: "",
            asrMuezzinId = p[Keys.ASR_MUEZZIN_ID] ?: "",
            maghribMuezzinId = p[Keys.MAGHRIB_MUEZZIN_ID] ?: "",
            ishaMuezzinId = p[Keys.ISHA_MUEZZIN_ID] ?: "",
            adhkarReciterId = p[Keys.ADHKAR_RECITER_ID] ?: "alafasy",
            overlayEnabled = p[Keys.OVERLAY_ENABLED] ?: false,
            autoLocationEnabled = p[Keys.AUTO_LOCATION_ENABLED] ?: true,
            preAdhanReminderEnabled = p[Keys.PRE_ADHAN_REMINDER] ?: true,
            iqamaReminderEnabled = p[Keys.IQAMA_REMINDER] ?: true,
            checkIn40ReminderEnabled = p[Keys.CHECK_IN_40_REMINDER] ?: true,
            themeMode = enumValues<ThemeMode>()
                .firstOrNull { it.name == p[Keys.THEME_MODE] } ?: ThemeMode.SYSTEM,
            appLanguage = enumValues<AppLanguage>()
                .firstOrNull { it.name == p[Keys.APP_LANGUAGE] } ?: AppLanguage.ARABIC,
            fajrAlert = p[Keys.ALERT_FAJR] ?: true,
            sunriseAlert = p[Keys.ALERT_SUNRISE] ?: false,
            dhuhrAlert = p[Keys.ALERT_DHUHR] ?: true,
            asrAlert = p[Keys.ALERT_ASR] ?: true,
            maghribAlert = p[Keys.ALERT_MAGHRIB] ?: true,
            ishaAlert = p[Keys.ALERT_ISHA] ?: true,
            fajrOffsetMin = p[Keys.OFFSET_FAJR] ?: 0,
            sunriseOffsetMin = p[Keys.OFFSET_SUNRISE] ?: 0,
            dhuhrOffsetMin = p[Keys.OFFSET_DHUHR] ?: 0,
            asrOffsetMin = p[Keys.OFFSET_ASR] ?: 0,
            maghribOffsetMin = p[Keys.OFFSET_MAGHRIB] ?: 0,
            ishaOffsetMin = p[Keys.OFFSET_ISHA] ?: 0
        )
    }

    private fun resolveStoredCityTimeZone(p: androidx.datastore.preferences.core.Preferences): TimeZone {
        val cityName = p[Keys.CITY_NAME] ?: "القاهرة"
        val lat = p[Keys.LATITUDE] ?: 30.0444
        val lng = p[Keys.LONGITUDE] ?: 31.2357
        val rawTz = p[Keys.TIMEZONE_ID]
            ?: PresetCities.findByName(cityName)?.timeZoneId
            ?: TimeZone.getDefault().id
        val tzId = PrayerTimeCalculator.inferTimeZoneId(cityName, lat, lng, rawTz)
        return TimeZone.getTimeZone(tzId)
    }

    val todayLogFlow: Flow<DailyPrayerLog> = context.salatiDataStore.data.map { p ->
        val today = PrayerTimeCalculator.todayDateKey(System.currentTimeMillis(), resolveStoredCityTimeZone(p))
        if (p[Keys.LOG_DATE] != today) {
            DailyPrayerLog(dateKey = today)
        } else {
            DailyPrayerLog(
                dateKey = today,
                fajrDone = p[Keys.LOG_FAJR] ?: false,
                dhuhrDone = p[Keys.LOG_DHUHR] ?: false,
                asrDone = p[Keys.LOG_ASR] ?: false,
                maghribDone = p[Keys.LOG_MAGHRIB] ?: false,
                ishaDone = p[Keys.LOG_ISHA] ?: false,
                morningAdhkarDone = p[Keys.LOG_MORNING_ADHKAR] ?: false,
                eveningAdhkarDone = p[Keys.LOG_EVENING_ADHKAR] ?: false
            )
        }
    }

    val sebhaStateFlow: Flow<SebhaState> = context.salatiDataStore.data.map { p ->
        val cityName = p[Keys.CITY_NAME] ?: "القاهرة"
        val tzId = p[Keys.TIMEZONE_ID]
            ?: PresetCities.findByName(cityName)?.timeZoneId
            ?: "Africa/Cairo"
        val today = PrayerTimeCalculator.todayDateKey(System.currentTimeMillis(), TimeZone.getTimeZone(tzId))
        val isSameDay = p[Keys.SEBHA_DATE] == today
        val selectedId = p[Keys.SEBHA_SELECTED_ID] ?: SebhaCatalog.presets.first().id
        val customText = p[Keys.SEBHA_CUSTOM_TEXT]?.takeIf { it.isNotBlank() }
        val target = p[Keys.SEBHA_TARGET] ?: 33
        SebhaState(
            selectedId = selectedId,
            customText = customText,
            currentCount = p[Keys.SEBHA_CURRENT_COUNT] ?: 0,
            target = target,
            totalTodayCount = if (isSameDay) p[Keys.SEBHA_TOTAL_TODAY] ?: 0 else 0,
            roundsCompleted = if (isSameDay) p[Keys.SEBHA_ROUNDS] ?: 0 else 0
        )
    }

    suspend fun getPreferences(): UserPreferences = preferencesFlow.first()

    suspend fun updateLocation(
        cityName: String,
        lat: Double,
        lng: Double,
        timeZoneId: String,
        method: CalculationMethod? = null,
        autoLocationEnabled: Boolean? = null
    ) {
        context.salatiDataStore.edit { p ->
            p[Keys.CITY_NAME] = cityName
            p[Keys.LATITUDE] = lat
            p[Keys.LONGITUDE] = lng
            p[Keys.TIMEZONE_ID] = PrayerTimeCalculator.inferTimeZoneId(cityName, lat, lng, timeZoneId)
            if (method != null) {
                p[Keys.CALC_METHOD] = method.name
            }
            if (autoLocationEnabled != null) {
                p[Keys.AUTO_LOCATION_ENABLED] = autoLocationEnabled
            }
        }
    }

    suspend fun updateCalculationMethod(method: CalculationMethod) {
        context.salatiDataStore.edit { p -> p[Keys.CALC_METHOD] = method.name }
    }

    suspend fun updateAsrMadhab(madhab: AsrMadhab) {
        context.salatiDataStore.edit { p -> p[Keys.ASR_MADHAB] = madhab.name }
    }

    suspend fun updateMuezzin(id: String) {
        context.salatiDataStore.edit { p -> p[Keys.MUEZZIN_ID] = id }
    }

    suspend fun updatePrayerMuezzin(type: PrayerType, id: String) {
        context.salatiDataStore.edit { p ->
            when (type) {
                PrayerType.FAJR -> p[Keys.FAJR_MUEZZIN_ID] = id
                PrayerType.DHUHR -> p[Keys.DHUHR_MUEZZIN_ID] = id
                PrayerType.ASR -> p[Keys.ASR_MUEZZIN_ID] = id
                PrayerType.MAGHRIB -> p[Keys.MAGHRIB_MUEZZIN_ID] = id
                PrayerType.ISHA -> p[Keys.ISHA_MUEZZIN_ID] = id
                PrayerType.SUNRISE -> p[Keys.MUEZZIN_ID] = id
            }
        }
    }

    suspend fun updateAdhkarReciter(id: String) {
        context.salatiDataStore.edit { p -> p[Keys.ADHKAR_RECITER_ID] = id }
    }

    suspend fun updateOverlayEnabled(enabled: Boolean) {
        context.salatiDataStore.edit { p -> p[Keys.OVERLAY_ENABLED] = enabled }
    }

    suspend fun updateAutoLocationEnabled(enabled: Boolean) {
        context.salatiDataStore.edit { p -> p[Keys.AUTO_LOCATION_ENABLED] = enabled }
    }

    suspend fun updatePreAdhanReminderEnabled(enabled: Boolean) {
        context.salatiDataStore.edit { p -> p[Keys.PRE_ADHAN_REMINDER] = enabled }
    }

    suspend fun updateIqamaReminderEnabled(enabled: Boolean) {
        context.salatiDataStore.edit { p -> p[Keys.IQAMA_REMINDER] = enabled }
    }

    suspend fun updateCheckIn40ReminderEnabled(enabled: Boolean) {
        context.salatiDataStore.edit { p -> p[Keys.CHECK_IN_40_REMINDER] = enabled }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.salatiDataStore.edit { p -> p[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateAppLanguage(language: AppLanguage) {
        context.salatiDataStore.edit { p -> p[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun updatePrayerAlert(type: PrayerType, enabled: Boolean) {
        context.salatiDataStore.edit { p ->
            when (type) {
                PrayerType.FAJR -> p[Keys.ALERT_FAJR] = enabled
                PrayerType.SUNRISE -> p[Keys.ALERT_SUNRISE] = enabled
                PrayerType.DHUHR -> p[Keys.ALERT_DHUHR] = enabled
                PrayerType.ASR -> p[Keys.ALERT_ASR] = enabled
                PrayerType.MAGHRIB -> p[Keys.ALERT_MAGHRIB] = enabled
                PrayerType.ISHA -> p[Keys.ALERT_ISHA] = enabled
            }
        }
    }

    suspend fun updatePrayerOffset(type: PrayerType, minutes: Int) {
        val clamped = minutes.coerceIn(-30, 30)
        context.salatiDataStore.edit { p ->
            when (type) {
                PrayerType.FAJR -> p[Keys.OFFSET_FAJR] = clamped
                PrayerType.SUNRISE -> p[Keys.OFFSET_SUNRISE] = clamped
                PrayerType.DHUHR -> p[Keys.OFFSET_DHUHR] = clamped
                PrayerType.ASR -> p[Keys.OFFSET_ASR] = clamped
                PrayerType.MAGHRIB -> p[Keys.OFFSET_MAGHRIB] = clamped
                PrayerType.ISHA -> p[Keys.OFFSET_ISHA] = clamped
            }
        }
    }

    suspend fun resetAllOffsets() {
        context.salatiDataStore.edit { p ->
            p[Keys.OFFSET_FAJR] = 0
            p[Keys.OFFSET_SUNRISE] = 0
            p[Keys.OFFSET_DHUHR] = 0
            p[Keys.OFFSET_ASR] = 0
            p[Keys.OFFSET_MAGHRIB] = 0
            p[Keys.OFFSET_ISHA] = 0
        }
    }

    suspend fun applySyncedPreferences(
        cityName: String,
        lat: Double,
        lng: Double,
        method: CalculationMethod,
        madhab: AsrMadhab,
        muezzinId: String,
        reciterId: String,
        overlayEnabled: Boolean,
        themeMode: ThemeMode
    ) {
        val tz = PrayerTimeCalculator.inferTimeZoneId(cityName, lat, lng, TimeZone.getDefault().id)
        context.salatiDataStore.edit { p ->
            p[Keys.CITY_NAME] = cityName
            p[Keys.LATITUDE] = lat
            p[Keys.LONGITUDE] = lng
            p[Keys.TIMEZONE_ID] = tz
            p[Keys.CALC_METHOD] = method.name
            p[Keys.ASR_MADHAB] = madhab.name
            p[Keys.MUEZZIN_ID] = muezzinId
            p[Keys.ADHKAR_RECITER_ID] = reciterId
            p[Keys.OVERLAY_ENABLED] = overlayEnabled
            p[Keys.THEME_MODE] = themeMode.name
        }
    }

    suspend fun setPrayerCompleted(type: PrayerType, done: Boolean): DailyPrayerLog {
        context.salatiDataStore.edit { p ->
            val today = PrayerTimeCalculator.todayDateKey(System.currentTimeMillis(), resolveStoredCityTimeZone(p))
            if (p[Keys.LOG_DATE] != today) {
                p[Keys.LOG_DATE] = today
                p[Keys.LOG_FAJR] = false
                p[Keys.LOG_DHUHR] = false
                p[Keys.LOG_ASR] = false
                p[Keys.LOG_MAGHRIB] = false
                p[Keys.LOG_ISHA] = false
                p[Keys.LOG_MORNING_ADHKAR] = false
                p[Keys.LOG_EVENING_ADHKAR] = false
            }
            when (type) {
                PrayerType.FAJR -> p[Keys.LOG_FAJR] = done
                PrayerType.DHUHR -> p[Keys.LOG_DHUHR] = done
                PrayerType.ASR -> p[Keys.LOG_ASR] = done
                PrayerType.MAGHRIB -> p[Keys.LOG_MAGHRIB] = done
                PrayerType.ISHA -> p[Keys.LOG_ISHA] = done
                PrayerType.SUNRISE -> Unit
            }
        }
        return todayLogFlow.first()
    }

    suspend fun setAdhkarCompleted(isMorning: Boolean, done: Boolean): DailyPrayerLog {
        context.salatiDataStore.edit { p ->
            val today = PrayerTimeCalculator.todayDateKey(System.currentTimeMillis(), resolveStoredCityTimeZone(p))
            if (p[Keys.LOG_DATE] != today) {
                p[Keys.LOG_DATE] = today
                p[Keys.LOG_FAJR] = false
                p[Keys.LOG_DHUHR] = false
                p[Keys.LOG_ASR] = false
                p[Keys.LOG_MAGHRIB] = false
                p[Keys.LOG_ISHA] = false
                p[Keys.LOG_MORNING_ADHKAR] = false
                p[Keys.LOG_EVENING_ADHKAR] = false
            }
            if (isMorning) p[Keys.LOG_MORNING_ADHKAR] = done
            else p[Keys.LOG_EVENING_ADHKAR] = done
        }
        return todayLogFlow.first()
    }

    suspend fun applySyncedLog(log: DailyPrayerLog) {
        context.salatiDataStore.edit { p ->
            val today = PrayerTimeCalculator.todayDateKey(System.currentTimeMillis(), resolveStoredCityTimeZone(p))
            if (log.dateKey != today) return@edit
            p[Keys.LOG_DATE] = today
            p[Keys.LOG_FAJR] = log.fajrDone
            p[Keys.LOG_DHUHR] = log.dhuhrDone
            p[Keys.LOG_ASR] = log.asrDone
            p[Keys.LOG_MAGHRIB] = log.maghribDone
            p[Keys.LOG_ISHA] = log.ishaDone
            p[Keys.LOG_MORNING_ADHKAR] = log.morningAdhkarDone
            p[Keys.LOG_EVENING_ADHKAR] = log.eveningAdhkarDone
        }
    }

    suspend fun saveSebhaState(state: SebhaState, timeZone: TimeZone) {
        val today = PrayerTimeCalculator.todayDateKey(System.currentTimeMillis(), timeZone)
        context.salatiDataStore.edit { p ->
            p[Keys.SEBHA_DATE] = today
            p[Keys.SEBHA_SELECTED_ID] = state.selectedId
            if (state.customText.isNullOrBlank()) {
                p.remove(Keys.SEBHA_CUSTOM_TEXT)
            } else {
                p[Keys.SEBHA_CUSTOM_TEXT] = state.customText.take(160)
            }
            p[Keys.SEBHA_CURRENT_COUNT] = state.currentCount
            p[Keys.SEBHA_TARGET] = state.target
            p[Keys.SEBHA_TOTAL_TODAY] = state.totalTodayCount
            p[Keys.SEBHA_ROUNDS] = state.roundsCompleted
        }
    }
}
