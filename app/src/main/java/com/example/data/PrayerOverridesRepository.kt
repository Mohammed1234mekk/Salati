package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.domain.model.AsrMadhab
import com.example.domain.model.CalculationMethod
import com.example.domain.model.PrayerType
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

@Keep
@IgnoreExtraProperties
data class PrayerOverridesDoc(
    val fajrOffsetMin: Int = 0,
    val sunriseOffsetMin: Int = 0,
    val dhuhrOffsetMin: Int = 0,
    val asrOffsetMin: Int = 0,
    val maghribOffsetMin: Int = 0,
    val ishaOffsetMin: Int = 0,
    val fajrFixedTime: String = "",
    val sunriseFixedTime: String = "",
    val dhuhrFixedTime: String = "",
    val asrFixedTime: String = "",
    val maghribFixedTime: String = "",
    val ishaFixedTime: String = "",
    val hijriDayOffset: Int = 0,
    val gregorianDayOffset: Int = 0,
    val autoUpdateEnabled: Boolean = true,
    val defaultCityName: String = "",
    val defaultCountryName: String = "",
    val defaultCalculationMethod: String = "",
    val defaultAsrMadhab: String = "",
    val manualRefreshSeq: Long = 0L,
    val updatedByUid: String = "",
    val updatedByEmail: String = "",
    val updatedAt: Timestamp? = null
) {
    fun offsetMinutes(type: PrayerType): Int = when (type) {
        PrayerType.FAJR -> fajrOffsetMin
        PrayerType.SUNRISE -> sunriseOffsetMin
        PrayerType.DHUHR -> dhuhrOffsetMin
        PrayerType.ASR -> asrOffsetMin
        PrayerType.MAGHRIB -> maghribOffsetMin
        PrayerType.ISHA -> ishaOffsetMin
    }

    fun fixedTime(type: PrayerType): String = when (type) {
        PrayerType.FAJR -> fajrFixedTime
        PrayerType.SUNRISE -> sunriseFixedTime
        PrayerType.DHUHR -> dhuhrFixedTime
        PrayerType.ASR -> asrFixedTime
        PrayerType.MAGHRIB -> maghribFixedTime
        PrayerType.ISHA -> ishaFixedTime
    }.trim()

    fun effectiveCalculationMethod(userFallback: CalculationMethod): CalculationMethod {
        val code = defaultCalculationMethod.trim()
        if (code.isEmpty()) return userFallback
        return enumValues<CalculationMethod>().firstOrNull { it.name == code } ?: userFallback
    }

    fun effectiveAsrMadhab(userFallback: AsrMadhab): AsrMadhab {
        val code = defaultAsrMadhab.trim()
        if (code.isEmpty()) return userFallback
        return enumValues<AsrMadhab>().firstOrNull { it.name == code } ?: userFallback
    }

    fun withOffset(type: PrayerType, minutes: Int): PrayerOverridesDoc {
        val clamped = minutes.coerceIn(MIN_PRAYER_OFFSET, MAX_PRAYER_OFFSET)
        return when (type) {
            PrayerType.FAJR -> copy(fajrOffsetMin = clamped)
            PrayerType.SUNRISE -> copy(sunriseOffsetMin = clamped)
            PrayerType.DHUHR -> copy(dhuhrOffsetMin = clamped)
            PrayerType.ASR -> copy(asrOffsetMin = clamped)
            PrayerType.MAGHRIB -> copy(maghribOffsetMin = clamped)
            PrayerType.ISHA -> copy(ishaOffsetMin = clamped)
        }
    }

    fun withFixedTime(type: PrayerType, hhMm: String): PrayerOverridesDoc {
        val clean = sanitizeFixedTime(hhMm)
        return when (type) {
            PrayerType.FAJR -> copy(fajrFixedTime = clean)
            PrayerType.SUNRISE -> copy(sunriseFixedTime = clean)
            PrayerType.DHUHR -> copy(dhuhrFixedTime = clean)
            PrayerType.ASR -> copy(asrFixedTime = clean)
            PrayerType.MAGHRIB -> copy(maghribFixedTime = clean)
            PrayerType.ISHA -> copy(ishaFixedTime = clean)
        }
    }

    fun hasPrayerAdjustments(): Boolean =
        fajrOffsetMin != 0 || sunriseOffsetMin != 0 || dhuhrOffsetMin != 0 ||
            asrOffsetMin != 0 || maghribOffsetMin != 0 || ishaOffsetMin != 0 ||
            fajrFixedTime.isNotBlank() || sunriseFixedTime.isNotBlank() ||
            dhuhrFixedTime.isNotBlank() || asrFixedTime.isNotBlank() ||
            maghribFixedTime.isNotBlank() || ishaFixedTime.isNotBlank()

    fun withoutPrayerAdjustments(): PrayerOverridesDoc = copy(
        fajrOffsetMin = 0,
        sunriseOffsetMin = 0,
        dhuhrOffsetMin = 0,
        asrOffsetMin = 0,
        maghribOffsetMin = 0,
        ishaOffsetMin = 0,
        fajrFixedTime = "",
        sunriseFixedTime = "",
        dhuhrFixedTime = "",
        asrFixedTime = "",
        maghribFixedTime = "",
        ishaFixedTime = ""
    )

    fun hasAnyOverride(): Boolean =
        hasPrayerAdjustments() ||
            hijriDayOffset != 0 ||
            gregorianDayOffset != 0 ||
            !autoUpdateEnabled ||
            defaultCalculationMethod.isNotBlank() ||
            defaultAsrMadhab.isNotBlank()

    fun hasSameSettingsAs(other: PrayerOverridesDoc): Boolean =
        fajrOffsetMin == other.fajrOffsetMin &&
            sunriseOffsetMin == other.sunriseOffsetMin &&
            dhuhrOffsetMin == other.dhuhrOffsetMin &&
            asrOffsetMin == other.asrOffsetMin &&
            maghribOffsetMin == other.maghribOffsetMin &&
            ishaOffsetMin == other.ishaOffsetMin &&
            fajrFixedTime == other.fajrFixedTime &&
            sunriseFixedTime == other.sunriseFixedTime &&
            dhuhrFixedTime == other.dhuhrFixedTime &&
            asrFixedTime == other.asrFixedTime &&
            maghribFixedTime == other.maghribFixedTime &&
            ishaFixedTime == other.ishaFixedTime &&
            hijriDayOffset == other.hijriDayOffset &&
            gregorianDayOffset == other.gregorianDayOffset &&
            autoUpdateEnabled == other.autoUpdateEnabled &&
            defaultCityName == other.defaultCityName &&
            defaultCountryName == other.defaultCountryName &&
            defaultCalculationMethod == other.defaultCalculationMethod &&
            defaultAsrMadhab == other.defaultAsrMadhab

    companion object {
        const val MIN_PRAYER_OFFSET = -180
        const val MAX_PRAYER_OFFSET = 180
        const val MIN_HIJRI_QUICK_OFFSET = -3
        const val MAX_HIJRI_QUICK_OFFSET = 3
        const val MIN_HIJRI_OFFSET = -30
        const val MAX_HIJRI_OFFSET = 30
        const val MIN_GREGORIAN_OFFSET = -365
        const val MAX_GREGORIAN_OFFSET = 365

        private val TIME_REGEX = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")

        fun isValidFixedTime(value: String): Boolean {
            val trimmed = value.trim()
            return trimmed.isEmpty() || TIME_REGEX.matches(trimmed)
        }

        fun sanitizeFixedTime(value: String): String {
            val trimmed = value.trim()
            return if (TIME_REGEX.matches(trimmed)) trimmed else ""
        }

        fun parseFixedTime(value: String): Pair<Int, Int>? {
            val clean = sanitizeFixedTime(value)
            if (clean.isEmpty()) return null
            val parts = clean.split(":")
            val hour = parts.getOrNull(0)?.toIntOrNull() ?: return null
            val minute = parts.getOrNull(1)?.toIntOrNull() ?: return null
            return hour to minute
        }
    }
}

private fun DocumentSnapshot.toPrayerOverridesDoc(): PrayerOverridesDoc {
    if (!exists()) return PrayerOverridesDoc()
    return PrayerOverridesDoc(
        fajrOffsetMin = (getLong("fajrOffsetMin") ?: 0L).toInt()
            .coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET),
        sunriseOffsetMin = (getLong("sunriseOffsetMin") ?: 0L).toInt()
            .coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET),
        dhuhrOffsetMin = (getLong("dhuhrOffsetMin") ?: 0L).toInt()
            .coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET),
        asrOffsetMin = (getLong("asrOffsetMin") ?: 0L).toInt()
            .coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET),
        maghribOffsetMin = (getLong("maghribOffsetMin") ?: 0L).toInt()
            .coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET),
        ishaOffsetMin = (getLong("ishaOffsetMin") ?: 0L).toInt()
            .coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET),
        fajrFixedTime = PrayerOverridesDoc.sanitizeFixedTime(getString("fajrFixedTime").orEmpty()),
        sunriseFixedTime = PrayerOverridesDoc.sanitizeFixedTime(getString("sunriseFixedTime").orEmpty()),
        dhuhrFixedTime = PrayerOverridesDoc.sanitizeFixedTime(getString("dhuhrFixedTime").orEmpty()),
        asrFixedTime = PrayerOverridesDoc.sanitizeFixedTime(getString("asrFixedTime").orEmpty()),
        maghribFixedTime = PrayerOverridesDoc.sanitizeFixedTime(getString("maghribFixedTime").orEmpty()),
        ishaFixedTime = PrayerOverridesDoc.sanitizeFixedTime(getString("ishaFixedTime").orEmpty()),
        hijriDayOffset = (getLong("hijriDayOffset") ?: 0L).toInt()
            .coerceIn(PrayerOverridesDoc.MIN_HIJRI_OFFSET, PrayerOverridesDoc.MAX_HIJRI_OFFSET),
        gregorianDayOffset = (getLong("gregorianDayOffset") ?: 0L).toInt()
            .coerceIn(PrayerOverridesDoc.MIN_GREGORIAN_OFFSET, PrayerOverridesDoc.MAX_GREGORIAN_OFFSET),
        autoUpdateEnabled = getBoolean("autoUpdateEnabled") ?: true,
        defaultCityName = getString("defaultCityName").orEmpty().trim().take(80),
        defaultCountryName = getString("defaultCountryName").orEmpty().trim().take(80),
        defaultCalculationMethod = getString("defaultCalculationMethod").orEmpty().trim(),
        defaultAsrMadhab = getString("defaultAsrMadhab").orEmpty().trim(),
        manualRefreshSeq = (getLong("manualRefreshSeq") ?: 0L).coerceAtLeast(0L),
        updatedByUid = getString("updatedByUid").orEmpty(),
        updatedByEmail = getString("updatedByEmail").orEmpty(),
        updatedAt = getTimestamp("updatedAt")
    )
}

/**
 * Lightweight local cache for the latest Owner prayer/date overrides so background
 * receivers (BootReceiver, DailyPrayerRefreshReceiver, AdhanAlarmReceiver) reschedule
 * alarms accurately even while offline.
 */
object PrayerOverridesStore {
    private const val PREFS_NAME = "salati_owner_overrides"

    private const val KEY_FAJR_OFF = "fajr_off"
    private const val KEY_SUNRISE_OFF = "sunrise_off"
    private const val KEY_DHUHR_OFF = "dhuhr_off"
    private const val KEY_ASR_OFF = "asr_off"
    private const val KEY_MAGHRIB_OFF = "maghrib_off"
    private const val KEY_ISHA_OFF = "isha_off"

    private const val KEY_FAJR_FIX = "fajr_fix"
    private const val KEY_SUNRISE_FIX = "sunrise_fix"
    private const val KEY_DHUHR_FIX = "dhuhr_fix"
    private const val KEY_ASR_FIX = "asr_fix"
    private const val KEY_MAGHRIB_FIX = "maghrib_fix"
    private const val KEY_ISHA_FIX = "isha_fix"

    private const val KEY_HIJRI_OFF = "hijri_off"
    private const val KEY_GREG_OFF = "greg_off"

    private const val KEY_AUTO_UPDATE = "auto_update_enabled"
    private const val KEY_DEF_CITY = "default_city_name"
    private const val KEY_DEF_COUNTRY = "default_country_name"
    private const val KEY_DEF_METHOD = "default_calc_method"
    private const val KEY_DEF_MADHAB = "default_asr_madhab"
    private const val KEY_REFRESH_SEQ = "manual_refresh_seq"

    fun load(context: Context): PrayerOverridesDoc {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return PrayerOverridesDoc(
            fajrOffsetMin = sp.getInt(KEY_FAJR_OFF, 0).coerceIn(
                PrayerOverridesDoc.MIN_PRAYER_OFFSET,
                PrayerOverridesDoc.MAX_PRAYER_OFFSET
            ),
            sunriseOffsetMin = sp.getInt(KEY_SUNRISE_OFF, 0).coerceIn(
                PrayerOverridesDoc.MIN_PRAYER_OFFSET,
                PrayerOverridesDoc.MAX_PRAYER_OFFSET
            ),
            dhuhrOffsetMin = sp.getInt(KEY_DHUHR_OFF, 0).coerceIn(
                PrayerOverridesDoc.MIN_PRAYER_OFFSET,
                PrayerOverridesDoc.MAX_PRAYER_OFFSET
            ),
            asrOffsetMin = sp.getInt(KEY_ASR_OFF, 0).coerceIn(
                PrayerOverridesDoc.MIN_PRAYER_OFFSET,
                PrayerOverridesDoc.MAX_PRAYER_OFFSET
            ),
            maghribOffsetMin = sp.getInt(KEY_MAGHRIB_OFF, 0).coerceIn(
                PrayerOverridesDoc.MIN_PRAYER_OFFSET,
                PrayerOverridesDoc.MAX_PRAYER_OFFSET
            ),
            ishaOffsetMin = sp.getInt(KEY_ISHA_OFF, 0).coerceIn(
                PrayerOverridesDoc.MIN_PRAYER_OFFSET,
                PrayerOverridesDoc.MAX_PRAYER_OFFSET
            ),
            fajrFixedTime = PrayerOverridesDoc.sanitizeFixedTime(sp.getString(KEY_FAJR_FIX, "").orEmpty()),
            sunriseFixedTime = PrayerOverridesDoc.sanitizeFixedTime(sp.getString(KEY_SUNRISE_FIX, "").orEmpty()),
            dhuhrFixedTime = PrayerOverridesDoc.sanitizeFixedTime(sp.getString(KEY_DHUHR_FIX, "").orEmpty()),
            asrFixedTime = PrayerOverridesDoc.sanitizeFixedTime(sp.getString(KEY_ASR_FIX, "").orEmpty()),
            maghribFixedTime = PrayerOverridesDoc.sanitizeFixedTime(sp.getString(KEY_MAGHRIB_FIX, "").orEmpty()),
            ishaFixedTime = PrayerOverridesDoc.sanitizeFixedTime(sp.getString(KEY_ISHA_FIX, "").orEmpty()),
            hijriDayOffset = sp.getInt(KEY_HIJRI_OFF, 0).coerceIn(
                PrayerOverridesDoc.MIN_HIJRI_OFFSET,
                PrayerOverridesDoc.MAX_HIJRI_OFFSET
            ),
            gregorianDayOffset = sp.getInt(KEY_GREG_OFF, 0).coerceIn(
                PrayerOverridesDoc.MIN_GREGORIAN_OFFSET,
                PrayerOverridesDoc.MAX_GREGORIAN_OFFSET
            ),
            autoUpdateEnabled = sp.getBoolean(KEY_AUTO_UPDATE, true),
            defaultCityName = sp.getString(KEY_DEF_CITY, "").orEmpty(),
            defaultCountryName = sp.getString(KEY_DEF_COUNTRY, "").orEmpty(),
            defaultCalculationMethod = sp.getString(KEY_DEF_METHOD, "").orEmpty(),
            defaultAsrMadhab = sp.getString(KEY_DEF_MADHAB, "").orEmpty(),
            manualRefreshSeq = sp.getLong(KEY_REFRESH_SEQ, 0L).coerceAtLeast(0L)
        )
    }

    fun save(context: Context, doc: PrayerOverridesDoc) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit()
            .putInt(KEY_FAJR_OFF, doc.fajrOffsetMin.coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET))
            .putInt(KEY_SUNRISE_OFF, doc.sunriseOffsetMin.coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET))
            .putInt(KEY_DHUHR_OFF, doc.dhuhrOffsetMin.coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET))
            .putInt(KEY_ASR_OFF, doc.asrOffsetMin.coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET))
            .putInt(KEY_MAGHRIB_OFF, doc.maghribOffsetMin.coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET))
            .putInt(KEY_ISHA_OFF, doc.ishaOffsetMin.coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET))
            .putString(KEY_FAJR_FIX, PrayerOverridesDoc.sanitizeFixedTime(doc.fajrFixedTime))
            .putString(KEY_SUNRISE_FIX, PrayerOverridesDoc.sanitizeFixedTime(doc.sunriseFixedTime))
            .putString(KEY_DHUHR_FIX, PrayerOverridesDoc.sanitizeFixedTime(doc.dhuhrFixedTime))
            .putString(KEY_ASR_FIX, PrayerOverridesDoc.sanitizeFixedTime(doc.asrFixedTime))
            .putString(KEY_MAGHRIB_FIX, PrayerOverridesDoc.sanitizeFixedTime(doc.maghribFixedTime))
            .putString(KEY_ISHA_FIX, PrayerOverridesDoc.sanitizeFixedTime(doc.ishaFixedTime))
            .putInt(KEY_HIJRI_OFF, doc.hijriDayOffset.coerceIn(PrayerOverridesDoc.MIN_HIJRI_OFFSET, PrayerOverridesDoc.MAX_HIJRI_OFFSET))
            .putInt(KEY_GREG_OFF, doc.gregorianDayOffset.coerceIn(PrayerOverridesDoc.MIN_GREGORIAN_OFFSET, PrayerOverridesDoc.MAX_GREGORIAN_OFFSET))
            .putBoolean(KEY_AUTO_UPDATE, doc.autoUpdateEnabled)
            .putString(KEY_DEF_CITY, doc.defaultCityName.trim().take(80))
            .putString(KEY_DEF_COUNTRY, doc.defaultCountryName.trim().take(80))
            .putString(KEY_DEF_METHOD, doc.defaultCalculationMethod.trim())
            .putString(KEY_DEF_MADHAB, doc.defaultAsrMadhab.trim())
            .putLong(KEY_REFRESH_SEQ, doc.manualRefreshSeq.coerceAtLeast(0L))
            .apply()
    }
}

/**
 * Real-time global prayer times and Hijri/Gregorian date overrides backed by
 * Firestore /appConfig/prayerOverrides. Publicly readable by all users;
 * writable STRICTLY by the Primary Owner (enforced in Cloud Functions & Security Rules).
 */
class PrayerOverridesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun docRef() = db.collection(COLLECTION_NAME).document(DOC_ID)

    fun observeOverrides(): Flow<PrayerOverridesDoc> = flow {
        val path = "$COLLECTION_NAME/$DOC_ID"
        emitAll(
            docRef()
                .snapshots()
                .map { snapshot -> snapshot.toPrayerOverridesDoc() }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeChangeHistory(limit: Long = 30L): Flow<List<SecurityAuditLogDoc>> = flow {
        emitAll(
            db.collection(AUDIT_COLLECTION)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(SecurityAuditLogDoc::class.java)?.copy(id = doc.id)
                    }.filter { it.action in PRAYER_AUDIT_ACTIONS }
                        .take(limit.toInt().coerceAtLeast(1))
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    suspend fun fetchOverridesFromServer(): Result<PrayerOverridesDoc> {
        val path = "$COLLECTION_NAME/$DOC_ID"
        return try {
            val snap = docRef().get(Source.SERVER).await()
            Result.success(snap.toPrayerOverridesDoc())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun saveOverrides(
        doc: PrayerOverridesDoc,
        auditAction: String = ACTION_PRAYER_SETTINGS_UPDATED,
        auditSummary: String = "تحديث إعدادات مواقيت الصلاة والتاريخ الهجري"
    ): Result<Unit> {
        val path = "$COLLECTION_NAME/$DOC_ID"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("تسجيل دخول المالك مطلوب لتعديل المواقيت والتاريخ")
            val ownerEmail = user.email.orEmpty().trim().lowercase()
            val safeSummary = auditSummary.trim().take(280)
            val safeAction = auditAction.takeIf { it in PRAYER_AUDIT_ACTIONS }
                ?: ACTION_PRAYER_SETTINGS_UPDATED

            // 1) Try Owner-verified Cloud Function first (atomic write + server audit log)
            val savedViaFunction = trySaveViaCloudFunction(doc, safeAction, safeSummary)
            if (savedViaFunction) {
                return Result.success(Unit)
            }

            // 2) Secure Owner-authenticated direct Firestore fallback (enforced by firestore.rules)
            val payload = hashMapOf<String, Any>(
                "fajrOffsetMin" to doc.fajrOffsetMin.coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET),
                "sunriseOffsetMin" to doc.sunriseOffsetMin.coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET),
                "dhuhrOffsetMin" to doc.dhuhrOffsetMin.coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET),
                "asrOffsetMin" to doc.asrOffsetMin.coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET),
                "maghribOffsetMin" to doc.maghribOffsetMin.coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET),
                "ishaOffsetMin" to doc.ishaOffsetMin.coerceIn(PrayerOverridesDoc.MIN_PRAYER_OFFSET, PrayerOverridesDoc.MAX_PRAYER_OFFSET),
                "fajrFixedTime" to PrayerOverridesDoc.sanitizeFixedTime(doc.fajrFixedTime),
                "sunriseFixedTime" to PrayerOverridesDoc.sanitizeFixedTime(doc.sunriseFixedTime),
                "dhuhrFixedTime" to PrayerOverridesDoc.sanitizeFixedTime(doc.dhuhrFixedTime),
                "asrFixedTime" to PrayerOverridesDoc.sanitizeFixedTime(doc.asrFixedTime),
                "maghribFixedTime" to PrayerOverridesDoc.sanitizeFixedTime(doc.maghribFixedTime),
                "ishaFixedTime" to PrayerOverridesDoc.sanitizeFixedTime(doc.ishaFixedTime),
                "hijriDayOffset" to doc.hijriDayOffset.coerceIn(PrayerOverridesDoc.MIN_HIJRI_OFFSET, PrayerOverridesDoc.MAX_HIJRI_OFFSET),
                "gregorianDayOffset" to doc.gregorianDayOffset.coerceIn(PrayerOverridesDoc.MIN_GREGORIAN_OFFSET, PrayerOverridesDoc.MAX_GREGORIAN_OFFSET),
                "autoUpdateEnabled" to doc.autoUpdateEnabled,
                "defaultCityName" to doc.defaultCityName.trim().take(80),
                "defaultCountryName" to doc.defaultCountryName.trim().take(80),
                "defaultCalculationMethod" to doc.defaultCalculationMethod.trim(),
                "defaultAsrMadhab" to doc.defaultAsrMadhab.trim(),
                "manualRefreshSeq" to doc.manualRefreshSeq.coerceAtLeast(0L),
                "updatedByUid" to user.uid,
                "updatedByEmail" to ownerEmail.take(160),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef().set(payload).await()
            writeSettingsAuditLog(user.uid, ownerEmail, safeAction, safeSummary)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun trySaveViaCloudFunction(
        doc: PrayerOverridesDoc,
        auditAction: String,
        auditSummary: String
    ): Boolean = try {
        val functions = FirebaseFunctions.getInstance()
        val payload = hashMapOf<String, Any>(
            "fajrOffsetMin" to doc.fajrOffsetMin,
            "sunriseOffsetMin" to doc.sunriseOffsetMin,
            "dhuhrOffsetMin" to doc.dhuhrOffsetMin,
            "asrOffsetMin" to doc.asrOffsetMin,
            "maghribOffsetMin" to doc.maghribOffsetMin,
            "ishaOffsetMin" to doc.ishaOffsetMin,
            "fajrFixedTime" to PrayerOverridesDoc.sanitizeFixedTime(doc.fajrFixedTime),
            "sunriseFixedTime" to PrayerOverridesDoc.sanitizeFixedTime(doc.sunriseFixedTime),
            "dhuhrFixedTime" to PrayerOverridesDoc.sanitizeFixedTime(doc.dhuhrFixedTime),
            "asrFixedTime" to PrayerOverridesDoc.sanitizeFixedTime(doc.asrFixedTime),
            "maghribFixedTime" to PrayerOverridesDoc.sanitizeFixedTime(doc.maghribFixedTime),
            "ishaFixedTime" to PrayerOverridesDoc.sanitizeFixedTime(doc.ishaFixedTime),
            "hijriDayOffset" to doc.hijriDayOffset,
            "gregorianDayOffset" to doc.gregorianDayOffset,
            "autoUpdateEnabled" to doc.autoUpdateEnabled,
            "defaultCityName" to doc.defaultCityName.trim().take(80),
            "defaultCountryName" to doc.defaultCountryName.trim().take(80),
            "defaultCalculationMethod" to doc.defaultCalculationMethod.trim(),
            "defaultAsrMadhab" to doc.defaultAsrMadhab.trim(),
            "manualRefreshSeq" to doc.manualRefreshSeq.coerceAtLeast(0L),
            "auditAction" to auditAction,
            "auditSummary" to auditSummary
        )
        val res = functions.getHttpsCallable("updatePrayerAndHijriSettings").call(payload).await()
        (res.data as? Map<*, *>)?.get("ok") == true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private suspend fun writeSettingsAuditLog(
        actorUid: String,
        actorEmail: String,
        action: String,
        details: String
    ) {
        runCatching {
            val bytes = ByteArray(10)
            SecureRandom().nextBytes(bytes)
            val hex = bytes.joinToString("") { "%02x".format(it) }
            val cfgId = "cfg_$hex"
            val logId = "log_cfg_$hex"
            val safeEmail = actorEmail.takeIf { it.contains("@") } ?: "owner@salati.app"
            val actorRole = if (safeEmail.equals(SupportChatRepository.PRIMARY_OWNER_EMAIL, ignoreCase = true)) {
                "OWNER"
            } else {
                "MANAGER"
            }
            db.collection(AUDIT_COLLECTION).document(logId).set(
                hashMapOf(
                    "action" to action,
                    "requestId" to cfgId,
                    "targetEmail" to safeEmail,
                    "targetName" to "إعدادات المواقيت والتاريخ",
                    "actorUid" to actorUid,
                    "actorEmail" to safeEmail,
                    "actorRole" to actorRole,
                    "details" to details.take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    companion object {
        const val COLLECTION_NAME = "appConfig"
        const val DOC_ID = "prayerOverrides"
        const val AUDIT_COLLECTION = "securityAuditLogs"

        const val ACTION_PRAYER_SETTINGS_UPDATED = "PRAYER_SETTINGS_UPDATED"
        const val ACTION_HIJRI_DATE_UPDATED = "HIJRI_DATE_UPDATED"
        const val ACTION_PRAYER_TIMES_RESET = "PRAYER_TIMES_RESET"
        const val ACTION_PRAYER_MANUAL_REFRESH = "PRAYER_MANUAL_REFRESH"

        val PRAYER_AUDIT_ACTIONS = listOf(
            ACTION_PRAYER_SETTINGS_UPDATED,
            ACTION_HIJRI_DATE_UPDATED,
            ACTION_PRAYER_TIMES_RESET,
            ACTION_PRAYER_MANUAL_REFRESH
        )
    }
}
