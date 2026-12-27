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
}

/**
 * SemVer-aware version comparator where any pre-release label (e.g. `(Beta)`, `-beta`,
 * `-alpha`, `-rc1`) sorts strictly below the matching stable release:
 * `V1.0.0(Beta)` < `1.0.0` == `V1.0.0` < `1.0.1`.
 */
object VersionComparator {
    private val VERSION_REGEX = Regex(
        """^[vV]?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:\.(\d+))?(?:[\s\-_.]*\(([^)]+)\)|[\s\-_.]*([A-Za-z][A-Za-z0-9._\-]*))?$"""
    )
    private val NUMBER_REGEX = Regex("""\d+""")

    private data class ParsedVersion(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val build: Int,
        val prereleaseRank: Int,
        val prereleaseLabel: String,
        val prereleaseNumber: Int
    ) : Comparable<ParsedVersion> {
        override fun compareTo(other: ParsedVersion): Int {
            if (major != other.major) return major.compareTo(other.major)
            if (minor != other.minor) return minor.compareTo(other.minor)
            if (patch != other.patch) return patch.compareTo(other.patch)
            if (build != other.build) return build.compareTo(other.build)
            if (prereleaseRank != other.prereleaseRank) return prereleaseRank.compareTo(other.prereleaseRank)
            if (prereleaseRank == STABLE_RANK) return 0
            if (prereleaseNumber != other.prereleaseNumber) return prereleaseNumber.compareTo(other.prereleaseNumber)
            return prereleaseLabel.compareTo(other.prereleaseLabel)
        }
    }

    private const val STABLE_RANK = 4

    private fun parse(raw: String): ParsedVersion? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        val match = VERSION_REGEX.matchEntire(cleaned) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: 0
        val patch = match.groupValues[3].toIntOrNull() ?: 0
        val build = match.groupValues[4].toIntOrNull() ?: 0
        val preRaw = match.groupValues[5].ifEmpty { match.groupValues[6] }.trim().lowercase()
        if (preRaw.isEmpty()) {
            return ParsedVersion(major, minor, patch, build, STABLE_RANK, "", 0)
        }
        val rank = when {
            preRaw.startsWith("dev") || preRaw.startsWith("nightly") || preRaw.startsWith("canary") -> 0
            preRaw.startsWith("alpha") -> 1
            preRaw.startsWith("beta") -> 2
            preRaw.startsWith("rc") || preRaw.startsWith("pre") -> 3
            preRaw.startsWith("release") || preRaw.startsWith("stable") ||
                preRaw.startsWith("official") || preRaw.startsWith("final") ||
                preRaw == "رسمي" -> STABLE_RANK
            else -> 0
        }
        val preNum = NUMBER_REGEX.find(preRaw)?.value?.toIntOrNull() ?: 0
        return ParsedVersion(major, minor, patch, build, rank, preRaw, preNum)
    }

    /** Empty/blank input is valid (means no restriction). */
    fun isValidVersionInput(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.isEmpty() || parse(trimmed) != null
    }

    /** Returns negative if [a] < [b], zero if equal, positive if [a] > [b]. Returns null if either is unparseable. */
    fun compareVersions(a: String, b: String): Int? {
        val pa = parse(a) ?: return null
        val pb = parse(b) ?: return null
        return pa.compareTo(pb)
    }

    /**
     * Checks whether the installed version is blocked by the server minimum.
     * When [minVersionName] is non-blank it is authoritative; otherwise falls back to legacy [minVersionCode].
     */
    fun isOutdated(
        currentVersionName: String,
        currentVersionCode: Int,
        minVersionName: String,
        minVersionCode: Int
    ): Boolean {
        val targetName = minVersionName.trim()
        if (targetName.isNotEmpty()) {
            val cmp = compareVersions(currentVersionName, targetName)
            if (cmp != null) return cmp < 0
        }
        return minVersionCode > 0 && currentVersionCode < minVersionCode
    }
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
            val safeUrl = if (trimmedUrl.startsWith("https://")) trimmedUrl else ""

            val payload = mapOf(
                "isMaintenanceMode" to isMaintenanceMode,
                "maintenanceMessage" to maintenanceMessage.trim().take(400),
                "forumEnabled" to forumEnabled,
                "supportEnabled" to supportEnabled,
                "broadcastMessage" to broadcastMessage.trim().take(400),
                "maintenanceV2Enabled" to maintenanceV2Enabled,
                "maintenanceV2Message" to maintenanceV2Message.trim().take(400),
                "minAppVersionCode" to minAppVersionCode.coerceIn(0, 1_000_000),
                "minManagementVersionCode" to minManagementVersionCode.coerceIn(0, 1_000_000),
                "minAppVersionName" to minAppVersionName.trim().take(40),
                "minManagementVersionName" to minManagementVersionName.trim().take(40),
                "forceUpdateMessage" to forceUpdateMessage.trim().take(400),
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
