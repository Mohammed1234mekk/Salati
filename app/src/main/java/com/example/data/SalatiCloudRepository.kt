package com.example.data

import android.content.Context
import com.example.R
import com.example.domain.model.DailyPrayerLog
import com.example.domain.model.SyncedUserSettings
import com.example.domain.model.UserPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Optional cloud sync repository backed by Firebase Firestore.
 * Only called when the user explicitly opts in via Google Sign-In.
 */
class SalatiCloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeUserSettings(userId: String): Flow<SyncedUserSettings?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        SyncedUserSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeTodayLog(userId: String, dateKey: String): Flow<DailyPrayerLog?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/prayerLogs/$dateKey"
        emitAll(
            db.collection("users").document(uid)
                .collection("prayerLogs").document(dateKey)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        DailyPrayerLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchSavedDisplayName(userId: String): String? {
        return try {
            val uid = requireUserId()
            if (uid != userId) return null
            val docRef = db.collection("users").document(uid)
            val snap = runCatching { docRef.get(com.google.firebase.firestore.Source.SERVER).await() }
                .getOrElse { docRef.get().await() }
            if (!snap.exists()) null
            else snap.getString("displayName")?.trim()?.takeIf { it.length >= 2 }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveUserSettings(prefs: UserPreferences, displayName: String?): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path

            val cloudMuezzinId = prefs.muezzinId
                .takeIf { it.isNotBlank() && !com.example.domain.model.AudioCatalog.isCustomMuezzinId(it) }
                ?.take(60)
                ?: "alafasy"
            val safeName = displayName?.take(100)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "cityName" to prefs.cityName.ifBlank { "القاهرة" }.take(100),
                    "latitude" to prefs.latitude.coerceIn(-90.0, 90.0),
                    "longitude" to prefs.longitude.coerceIn(-180.0, 180.0),
                    "calculationMethod" to prefs.calculationMethod.name,
                    "asrMadhab" to prefs.asrMadhab.name,
                    "muezzinId" to cloudMuezzinId,
                    "adhkarReciterId" to prefs.adhkarReciterId.ifBlank { "alafasy" }.take(60),
                    "overlayEnabled" to prefs.overlayEnabled,
                    "themeMode" to prefs.themeMode.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!safeName.isNullOrBlank()) {
                    createPayload["displayName"] = safeName
                }
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "cityName" to prefs.cityName.ifBlank { "القاهرة" }.take(100),
                    "latitude" to prefs.latitude.coerceIn(-90.0, 90.0),
                    "longitude" to prefs.longitude.coerceIn(-180.0, 180.0),
                    "calculationMethod" to prefs.calculationMethod.name,
                    "asrMadhab" to prefs.asrMadhab.name,
                    "muezzinId" to cloudMuezzinId,
                    "adhkarReciterId" to prefs.adhkarReciterId.ifBlank { "alafasy" }.take(60),
                    "overlayEnabled" to prefs.overlayEnabled,
                    "themeMode" to prefs.themeMode.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!safeName.isNullOrBlank()) {
                    updatePayload["displayName"] = safeName
                }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun savePrayerLog(log: DailyPrayerLog): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/prayerLogs/${log.dateKey}"
        return try {
            val uid = requireUserId()
            require(Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(log.dateKey)) {
                "Invalid dateKey format"
            }
            val docRef = db.collection("users").document(uid)
                .collection("prayerLogs").document(log.dateKey)
            docPath = docRef.path

            val existing = docRef.get().await()
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "dateKey" to log.dateKey,
                        "fajrDone" to log.fajrDone,
                        "dhuhrDone" to log.dhuhrDone,
                        "asrDone" to log.asrDone,
                        "maghribDone" to log.maghribDone,
                        "ishaDone" to log.ishaDone,
                        "morningAdhkarDone" to log.morningAdhkarDone,
                        "eveningAdhkarDone" to log.eveningAdhkarDone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "fajrDone" to log.fajrDone,
                        "dhuhrDone" to log.dhuhrDone,
                        "asrDone" to log.asrDone,
                        "maghribDone" to log.maghribDone,
                        "ishaDone" to log.ishaDone,
                        "morningAdhkarDone" to log.morningAdhkarDone,
                        "eveningAdhkarDone" to log.eveningAdhkarDone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
