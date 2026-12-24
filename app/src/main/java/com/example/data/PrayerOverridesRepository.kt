package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.domain.model.PrayerType
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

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
    val updatedByUid: String = "",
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

    fun hasAnyOverride(): Boolean =
        fajrOffsetMin != 0 || sunriseOffsetMin != 0 || dhuhrOffsetMin != 0 ||
            asrOffsetMin != 0 || maghribOffsetMin != 0 || ishaOffsetMin != 0 ||
            fajrFixedTime.isNotBlank() || sunriseFixedTime.isNotBlank() ||
            dhuhrFixedTime.isNotBlank() || asrFixedTime.isNotBlank() ||
            maghribFixedTime.isNotBlank() || ishaFixedTime.isNotBlank() ||
            hijriDayOffset != 0 || gregorianDayOffset != 0

    companion object {
        const val MIN_PRAYER_OFFSET = -180
        const val MAX_PRAYER_OFFSET = 180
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

/**
 * Lightweight local cache for the latest Owner prayer/date overrides so background
 * receivers (BootReceiver, AdhanAlarmReceiver) reschedule alarms accurately offline.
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
            )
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
            .apply()
    }
}

/**
 * Real-time global prayer times and Hijri/Gregorian date overrides backed by
 * Firestore /appConfig/prayerOverrides. Publicly readable by all users;
 * writable STRICTLY by the Primary Owner (enforced in Firestore Security Rules).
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
                .map { snapshot ->
                    snapshot.toObject(PrayerOverridesDoc::class.java) ?: PrayerOverridesDoc()
                }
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

    suspend fun fetchOverridesFromServer(): Result<PrayerOverridesDoc> {
        val path = "$COLLECTION_NAME/$DOC_ID"
        return try {
            val snap = docRef().get(com.google.firebase.firestore.Source.SERVER).await()
            val doc = snap.toObject(PrayerOverridesDoc::class.java) ?: PrayerOverridesDoc()
            Result.success(doc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun saveOverrides(doc: PrayerOverridesDoc): Result<Unit> {
        val path = "$COLLECTION_NAME/$DOC_ID"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("تسجيل دخول المالك مطلوب لتعديل المواقيت والتاريخ")

            val payload = mapOf(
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
                "updatedByUid" to user.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_NAME = "appConfig"
        const val DOC_ID = "prayerOverrides"
    }
}
