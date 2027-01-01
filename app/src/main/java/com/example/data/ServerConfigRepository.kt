package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.Source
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
data class ServerConfigDoc(
    // Legacy kill-switch field read by older pre-V1.0.0 builds as their maintenance gate.
    @get:PropertyName("isMaintenanceMode")
    val isMaintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val forumEnabled: Boolean = true,
    val supportEnabled: Boolean = true,
    val broadcastMessage: String = "",
    // V1.0.0+ maintenance mode so legacy builds can be stopped without blocking new releases.
    val maintenanceV2Enabled: Boolean = false,
    val maintenanceV2Message: String = "",
    val minAppVersionCode: Int = 0,
    val minManagementVersionCode: Int = 0,
    val minAppVersionName: String = "",
    val minManagementVersionName: String = "",
    val forceUpdateMessage: String = "",
    val forceUpdateUrl: String = "",
    val updatedByUid: String = "",
    val updatedAt: Timestamp? = null
) {
    /**
     * True when maintenance mode is active for ALL versions (modern + legacy).
     * Toggling global maintenance ON/OFF in Management writes both `maintenanceV2Enabled`
     * and legacy `isMaintenanceMode`. Checking `maintenanceV2Enabled` here ensures that
     * updated builds are never falsely locked out by a legacy pre-V1.0.0 block flag.
     */
    fun isGlobalMaintenanceActive(): Boolean = maintenanceV2Enabled

    /** Unified maintenance message preferring the newer field and falling back to the legacy one. */
    fun effectiveMaintenanceMessage(): String = maintenanceV2Message.ifBlank { maintenanceMessage }

    /** Optional HTTPS link displayed beneath the maintenance message. */
    fun effectiveMaintenanceUrl(): String = forceUpdateUrl.trim().takeIf { it.startsWith("https://") }.orEmpty()
}

private fun DocumentSnapshot.toServerConfigDoc(): ServerConfigDoc {
    if (!exists()) return ServerConfigDoc()
    return ServerConfigDoc(
        // Read raw field name explicitly so Kotlin's JavaBean `is*` getter naming
        // can never silently reset isMaintenanceMode back to false.
        isMaintenanceMode = getBoolean("isMaintenanceMode") ?: getBoolean("maintenanceMode") ?: false,
        maintenanceMessage = getString("maintenanceMessage").orEmpty(),
        forumEnabled = getBoolean("forumEnabled") ?: true,
        supportEnabled = getBoolean("supportEnabled") ?: true,
        broadcastMessage = getString("broadcastMessage").orEmpty(),
        maintenanceV2Enabled = getBoolean("maintenanceV2Enabled") ?: false,
        maintenanceV2Message = getString("maintenanceV2Message").orEmpty(),
        minAppVersionCode = (getLong("minAppVersionCode") ?: 0L).toInt().coerceAtLeast(0),
        minManagementVersionCode = (getLong("minManagementVersionCode") ?: 0L).toInt().coerceAtLeast(0),
        minAppVersionName = getString("minAppVersionName").orEmpty(),
        minManagementVersionName = getString("minManagementVersionName").orEmpty(),
        forceUpdateMessage = getString("forceUpdateMessage").orEmpty(),
        forceUpdateUrl = getString("forceUpdateUrl").orEmpty(),
        updatedByUid = getString("updatedByUid").orEmpty(),
        updatedAt = getTimestamp("updatedAt")
    )
}

/**
 * Live real-time cloud server configuration repository backed by Firestore
 * document /appConfig/serverStatus. Publicly readable by Salati; writable
 * strictly by verified admins from Salati Management.
 */
class ServerConfigRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun configRef() = db.collection(COLLECTION_NAME).document(DOC_ID)

    fun observeConfig(): Flow<ServerConfigDoc> = flow {
        val path = "$COLLECTION_NAME/$DOC_ID"
        emitAll(
            configRef()
                .snapshots()
                .map { snapshot -> snapshot.toServerConfigDoc() }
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

    suspend fun fetchConfigFromServer(): Result<ServerConfigDoc> {
        return try {
            val snap = configRef().get(Source.SERVER).await()
            Result.success(snap.toServerConfigDoc())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateConfig(
        isMaintenanceMode: Boolean,
        maintenanceMessage: String,
        forumEnabled: Boolean,
        supportEnabled: Boolean,
        broadcastMessage: String,
        maintenanceV2Enabled: Boolean = false,
        maintenanceV2Message: String = "",
        minAppVersionCode: Int = 0,
        minManagementVersionCode: Int = 0,
        minAppVersionName: String = "",
        minManagementVersionName: String = "",
        forceUpdateMessage: String = "",
        forceUpdateUrl: String = ""
    ): Result<Unit> {
        val path = "$COLLECTION_NAME/$DOC_ID"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("تسجيل دخول المشرف مطلوب للتحكم في السيرفر")

            val trimmedUrl = forceUpdateUrl.trim().take(500)
            val safeUrl = if (trimmedUrl.matches(Regex("^https://[^\\s]+\\.[^\\s]+$"))) trimmedUrl else ""

            val payload = mapOf(
                "isMaintenanceMode" to isMaintenanceMode,
                "maintenanceMessage" to maintenanceMessage.trim().take(400),
                "forumEnabled" to forumEnabled,
                "supportEnabled" to supportEnabled,
                "broadcastMessage" to broadcastMessage.trim().take(400),
                "maintenanceV2Enabled" to maintenanceV2Enabled,
                "maintenanceV2Message" to maintenanceV2Message.trim().take(400),
                "minAppVersionCode" to 0,
                "minManagementVersionCode" to 0,
                "minAppVersionName" to "",
                "minManagementVersionName" to "",
                "forceUpdateMessage" to "",
                "forceUpdateUrl" to safeUrl,
                "updatedByUid" to user.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            configRef().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Measures real round-trip latency (milliseconds) to the live Cloud Firestore server.
     */
    suspend fun pingServerMillis(): Result<Long> {
        return try {
            val start = System.currentTimeMillis()
            configRef().get(Source.SERVER).await()
            Result.success((System.currentTimeMillis() - start).coerceAtLeast(1L))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_NAME = "appConfig"
        const val DOC_ID = "serverStatus"
    }
}
