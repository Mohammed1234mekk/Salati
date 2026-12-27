package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.auth.isValidEmailFormat
import com.example.auth.mapFirebaseAuthError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.Date
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class PasswordResetRequestDoc(
    @DocumentId val id: String = "",
    val requestId: String = "",
    val email: String = "",
    val adminName: String = "",
    val adminUid: String? = null,
    val photoUrl: String? = null,
    val reason: String = REASON_FORGOT_PASSWORD,
    val status: String = STATUS_PENDING,
    val resetLinkSent: Boolean = false,
    val reviewedByUid: String? = null,
    val reviewedByEmail: String? = null,
    val rejectionNote: String? = null,
    val requestedAt: Timestamp? = null,
    val reviewedAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun effectiveStatus(nowMillis: Long = System.currentTimeMillis()): String {
        val raw = status.uppercase()
        if (raw == STATUS_PENDING || raw == STATUS_APPROVED) {
            val expMs = expiresAt?.toDate()?.time
            if (expMs != null && nowMillis > expMs) {
                return STATUS_EXPIRED
            }
        }
        return raw
    }

    companion object {
        const val REASON_FORGOT_PASSWORD = "FORGOT_PASSWORD"
        const val STATUS_PENDING = "PENDING"
        const val STATUS_APPROVED = "APPROVED"
        const val STATUS_REJECTED = "REJECTED"
        const val STATUS_EXPIRED = "EXPIRED"
    }
}

@Keep
@IgnoreExtraProperties
data class SecurityAuditLogDoc(
    @DocumentId val id: String = "",
    val action: String = "",
    val requestId: String = "",
    val targetEmail: String = "",
    val targetName: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val actorRole: String = "",
    val details: String = "",
    val createdAt: Timestamp? = null
)

/**
 * Remembers the device's latest submitted password reset request ID (128-bit random token)
 * so the requesting admin can track Owner approval status across app restarts without exposing
 * any other user's requests.
 */
class LocalPasswordResetStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveActiveRequest(requestId: String, email: String) {
        prefs.edit()
            .putString(KEY_REQUEST_ID, requestId)
            .putString(KEY_EMAIL, email.trim().lowercase())
            .apply()
    }

    fun getActiveRequestId(): String? = prefs.getString(KEY_REQUEST_ID, null)?.takeIf {
        it.matches(REQUEST_ID_REGEX)
    }

    fun getActiveEmail(): String? = prefs.getString(KEY_EMAIL, null)?.takeIf { it.isNotBlank() }

    fun getLastNotifiedStatus(requestId: String): String? =
        prefs.getString("${KEY_LAST_STATUS_PREFIX}$requestId", null)

    fun setLastNotifiedStatus(requestId: String, status: String) {
        prefs.edit().putString("${KEY_LAST_STATUS_PREFIX}$requestId", status.uppercase()).apply()
    }

    fun clearActiveRequest() {
        prefs.edit()
            .remove(KEY_REQUEST_ID)
            .remove(KEY_EMAIL)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "salati_admin_password_reset_tracker"
        private const val KEY_REQUEST_ID = "active_request_id"
        private const val KEY_EMAIL = "active_email"
        private const val KEY_LAST_STATUS_PREFIX = "last_status_"
        private val REQUEST_ID_REGEX = Regex("^pwr_[a-f0-9]{32}$")
    }
}

/**
 * Repository enforcing Primary Owner approval before an Admin can reset their password
 * via Firebase Authentication's secure email verification link.
 *
 * Security invariants:
 * - Zero plaintext passwords are ever collected, sent, or stored in Firestore.
 * - Unauthenticated admins can ONLY submit a PENDING request (never approve/reject).
 * - Only the Primary Owner can list requests, view security audit logs, and Approve/Reject.
 * - Approval alone does NOT change the password; the admin MUST still prove email ownership
 *   via Firebase Auth's single-use password reset link within the expiration window (15 min).
 */
class PasswordResetApprovalRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requirePrimaryOwner(): Pair<String, String> {
        val user = auth.currentUser
            ?: throw IllegalStateException("تسجيل دخول المالك الأساسي مطلوب.")
        val email = user.email?.trim()?.lowercase().orEmpty()
        return user.uid to email
    }

    private fun generateRequestId(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        val hex = bytes.joinToString("") { "%02x".format(it) }
        return "pwr_$hex"
    }

    private fun generateLogId(): String =
        "log_${UUID.randomUUID().toString().replace("-", "").take(20)}"

    suspend fun submitForgotPasswordRequest(
        context: Context,
        rawEmail: String,
        cachedAdminName: String = "",
        cachedPhotoUrl: String? = null
    ): Result<PasswordResetRequestDoc> {
        val cleanEmail = rawEmail.trim().lowercase()
        val requestId = generateRequestId()
        val path = "$COLLECTION_REQUESTS/$requestId"
        return try {
            require(isValidEmailFormat(cleanEmail)) { "أدخل بريداً إلكترونياً صحيحاً." }
            require(cleanEmail != SupportChatRepository.PRIMARY_OWNER_EMAIL.lowercase()) {
                "هذا البريد خاص بالمالك الأساسي. استخدم استعادة حساب Google أو تواصل عبر لوحة Firebase."
            }

            val fallbackName = cachedAdminName.trim().ifBlank {
                cleanEmail.substringBefore("@").take(40)
            }.take(80)
            val safePhoto = cachedPhotoUrl?.trim()
                ?.takeIf { it.startsWith("https://") && it.length <= 500 }

            val expiresAt = Timestamp(Date(System.currentTimeMillis() + PENDING_TTL_MILLIS))
            val payload = mutableMapOf<String, Any>(
                "requestId" to requestId,
                "email" to cleanEmail,
                "adminName" to fallbackName,
                "reason" to PasswordResetRequestDoc.REASON_FORGOT_PASSWORD,
                "status" to PasswordResetRequestDoc.STATUS_PENDING,
                "resetLinkSent" to false,
                "requestedAt" to FieldValue.serverTimestamp(),
                "expiresAt" to expiresAt,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safePhoto != null) {
                payload["photoUrl"] = safePhoto
            }

            db.collection(COLLECTION_REQUESTS).document(requestId).set(payload).await()

            // Append immutable audit record (best-effort after request creation)
            runCatching {
                db.collection(COLLECTION_AUDIT_LOGS).document(generateLogId()).set(
                    mapOf(
                        "action" to ACTION_RESET_REQUESTED,
                        "requestId" to requestId,
                        "targetEmail" to cleanEmail,
                        "targetName" to fallbackName,
                        "actorUid" to (auth.currentUser?.uid.orEmpty()),
                        "actorEmail" to cleanEmail,
                        "actorRole" to "ADMIN_APPLICANT",
                        "details" to "طلب إعادة تعيين كلمة المرور (نسيان كلمة المرور) بانتظار موافقة المالك",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            LocalPasswordResetStore(context).saveActiveRequest(requestId, cleanEmail)

            Result.success(
                PasswordResetRequestDoc(
                    id = requestId,
                    requestId = requestId,
                    email = cleanEmail,
                    adminName = fallbackName,
                    photoUrl = safePhoto,
                    reason = PasswordResetRequestDoc.REASON_FORGOT_PASSWORD,
                    status = PasswordResetRequestDoc.STATUS_PENDING,
                    resetLinkSent = false,
                    requestedAt = Timestamp.now(),
                    expiresAt = expiresAt,
                    updatedAt = Timestamp.now()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeOwnResetRequest(requestId: String): Flow<PasswordResetRequestDoc?> = flow {
        require(requestId.matches(Regex("^pwr_[a-f0-9]{32}$"))) { "Invalid request ID" }
        val path = "$COLLECTION_REQUESTS/$requestId"
        emitAll(
            db.collection(COLLECTION_REQUESTS)
                .document(requestId)
                .snapshots()
                .map { doc ->
                    if (!doc.exists()) null
                    else doc.toObject(
                        PasswordResetRequestDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(null)
                }
        )
    }

    /**
     * Sends Firebase Auth's secure email verification reset link ONLY after:
     * 1) Authoritative server check confirms status == APPROVED.
     * 2) Request has NOT expired (within Owner's 15-minute window).
     * 3) Reset link has NOT already been issued (single-use enforcement).
     */
    suspend fun sendApprovedResetLink(requestId: String): Result<String> {
        val path = "$COLLECTION_REQUESTS/$requestId"
        return try {
            val ref = db.collection(COLLECTION_REQUESTS).document(requestId)
            val snap = ref.get(Source.SERVER).await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("لم يتم العثور على طلب إعادة التعيين."))
            }
            val doc = snap.toObject(
                PasswordResetRequestDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("بيانات الطلب غير صالحة."))

            val now = System.currentTimeMillis()
            val status = doc.effectiveStatus(now)
            when (status) {
                PasswordResetRequestDoc.STATUS_PENDING ->
                    return Result.failure(IllegalStateException("الطلب لا يزال قيد انتظار موافقة المالك."))
                PasswordResetRequestDoc.STATUS_REJECTED ->
                    return Result.failure(IllegalStateException("تم رفض هذا الطلب من قِبل المالك الأساسي."))
                PasswordResetRequestDoc.STATUS_EXPIRED -> {
                    markExpiredIfNeeded(doc)
                    return Result.failure(IllegalStateException("انتهت صلاحية الموافقة. يرجى إرسال طلب جديد."))
                }
            }
            if (doc.resetLinkSent) {
                return Result.failure(IllegalStateException("تم إرسال رابط إعادة التعيين مسبقاً لهذا الطلب."))
            }

            // Lock single-use flag in Firestore BEFORE/WITH dispatching Firebase Auth reset link
            ref.update(
                mapOf(
                    "resetLinkSent" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            try {
                auth.sendPasswordResetEmail(doc.email).await()
            } catch (mailErr: Exception) {
                throw IllegalStateException(mapFirebaseAuthError(mailErr, isEnglish = false), mailErr)
            }

            runCatching {
                db.collection(COLLECTION_AUDIT_LOGS).document(generateLogId()).set(
                    mapOf(
                        "action" to ACTION_RESET_LINK_SENT,
                        "requestId" to requestId,
                        "targetEmail" to doc.email,
                        "targetName" to doc.adminName,
                        "actorUid" to (auth.currentUser?.uid.orEmpty()),
                        "actorEmail" to doc.email,
                        "actorRole" to "ADMIN_APPLICANT",
                        "details" to "تم إرسال رابط إعادة التعيين الآمن عبر Firebase Auth بعد موافقة المالك",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(doc.email)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markExpiredIfNeeded(request: PasswordResetRequestDoc): Result<Unit> {
        val docId = request.requestId.ifBlank { request.id }
        if (docId.isBlank()) return Result.success(Unit)
        val rawStatus = request.status.uppercase()
        val expMs = request.expiresAt?.toDate()?.time ?: return Result.success(Unit)
        if ((rawStatus == PasswordResetRequestDoc.STATUS_PENDING || rawStatus == PasswordResetRequestDoc.STATUS_APPROVED) &&
            System.currentTimeMillis() > expMs
        ) {
            val path = "$COLLECTION_REQUESTS/$docId"
            return try {
                db.collection(COLLECTION_REQUESTS).document(docId).update(
                    mapOf(
                        "status" to PasswordResetRequestDoc.STATUS_EXPIRED,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                runCatching {
                    db.collection(COLLECTION_AUDIT_LOGS).document(generateLogId()).set(
                        mapOf(
                            "action" to ACTION_RESET_EXPIRED,
                            "requestId" to docId,
                            "targetEmail" to request.email,
                            "targetName" to request.adminName,
                            "actorUid" to (auth.currentUser?.uid.orEmpty()),
                            "actorEmail" to (auth.currentUser?.email?.trim()?.lowercase().orEmpty()),
                            "actorRole" to "SYSTEM",
                            "details" to "انتهت صلاحية طلب إعادة تعيين كلمة المرور تلقائياً",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, path)
                Result.failure(e)
            }
        }
        return Result.success(Unit)
    }

    fun observeAllPasswordResetRequests(): Flow<List<PasswordResetRequestDoc>> = flow {
        val (ownerUid, _) = requirePrimaryOwner()
        emitAll(
            db.collection(COLLECTION_REQUESTS)
                .orderBy("requestedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            PasswordResetRequestDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == ownerUid) {
                        handleFirestoreError(toLog, OperationType.LIST, COLLECTION_REQUESTS)
                    }
                    throw error
                }
        )
    }

    fun observeSecurityAuditLogs(): Flow<List<SecurityAuditLogDoc>> = flow {
        val (ownerUid, _) = requirePrimaryOwner()
        emitAll(
            db.collection(COLLECTION_AUDIT_LOGS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            SecurityAuditLogDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == ownerUid) {
                        handleFirestoreError(toLog, OperationType.LIST, COLLECTION_AUDIT_LOGS)
                    }
                    throw error
                }
        )
    }

    suspend fun approvePasswordResetRequest(
        request: PasswordResetRequestDoc,
        approvalTtlMinutes: Int = DEFAULT_APPROVAL_TTL_MINUTES
    ): Result<Unit> {
        val docId = request.requestId.ifBlank { request.id }
        val path = "$COLLECTION_REQUESTS/$docId"
        return try {
            val (ownerUid, ownerEmail) = requirePrimaryOwner()
            require(request.email.lowercase() != ownerEmail) {
                "لا يمكن الموافقة على طلب لنفس الحساب."
            }
            val safeMinutes = approvalTtlMinutes.coerceIn(5, 60)
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + safeMinutes * 60_000L))

            db.collection(COLLECTION_REQUESTS).document(docId).update(
                mapOf(
                    "status" to PasswordResetRequestDoc.STATUS_APPROVED,
                    "reviewedByUid" to ownerUid,
                    "reviewedByEmail" to ownerEmail,
                    "reviewedAt" to FieldValue.serverTimestamp(),
                    "expiresAt" to expiresAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val isOwnerActor = ownerEmail == SupportChatRepository.PRIMARY_OWNER_EMAIL.lowercase()
            val actorRole = if (isOwnerActor) "OWNER" else "MANAGER"
            val actorLabel = if (isOwnerActor) "المالك الأساسي" else "المدير"

            db.collection(COLLECTION_AUDIT_LOGS).document(generateLogId()).set(
                mapOf(
                    "action" to ACTION_RESET_APPROVED,
                    "requestId" to docId,
                    "targetEmail" to request.email.trim().lowercase(),
                    "targetName" to request.adminName.take(80),
                    "actorUid" to ownerUid,
                    "actorEmail" to ownerEmail,
                    "actorRole" to actorRole,
                    "details" to "وافق $actorLabel على إعادة التعيين (صلاحية $safeMinutes دقيقة)",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectPasswordResetRequest(
        request: PasswordResetRequestDoc,
        rejectionNote: String = ""
    ): Result<Unit> {
        val docId = request.requestId.ifBlank { request.id }
        val path = "$COLLECTION_REQUESTS/$docId"
        return try {
            val (ownerUid, ownerEmail) = requirePrimaryOwner()
            val cleanNote = rejectionNote.trim().take(200)
            val updates = mutableMapOf<String, Any>(
                "status" to PasswordResetRequestDoc.STATUS_REJECTED,
                "reviewedByUid" to ownerUid,
                "reviewedByEmail" to ownerEmail,
                "reviewedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanNote.isNotEmpty()) {
                updates["rejectionNote"] = cleanNote
            }

            db.collection(COLLECTION_REQUESTS).document(docId).update(updates).await()

            val isOwnerActor = ownerEmail == SupportChatRepository.PRIMARY_OWNER_EMAIL.lowercase()
            val actorRole = if (isOwnerActor) "OWNER" else "MANAGER"
            val actorLabel = if (isOwnerActor) "المالك الأساسي" else "المدير"

            val detail = if (cleanNote.isNotEmpty()) {
                "رفض $actorLabel الطلب: $cleanNote"
            } else {
                "رفض $actorLabel طلب إعادة تعيين كلمة المرور"
            }.take(300)

            db.collection(COLLECTION_AUDIT_LOGS).document(generateLogId()).set(
                mapOf(
                    "action" to ACTION_RESET_REJECTED,
                    "requestId" to docId,
                    "targetEmail" to request.email.trim().lowercase(),
                    "targetName" to request.adminName.take(80),
                    "actorUid" to ownerUid,
                    "actorEmail" to ownerEmail,
                    "actorRole" to actorRole,
                    "details" to detail,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_REQUESTS = "passwordResetRequests"
        const val COLLECTION_AUDIT_LOGS = "securityAuditLogs"
        const val DEFAULT_APPROVAL_TTL_MINUTES = 15
        private const val PENDING_TTL_MILLIS = 24L * 60L * 60L * 1000L

        const val ACTION_RESET_REQUESTED = "RESET_REQUESTED"
        const val ACTION_RESET_APPROVED = "RESET_APPROVED"
        const val ACTION_RESET_REJECTED = "RESET_REJECTED"
        const val ACTION_RESET_EXPIRED = "RESET_EXPIRED"
        const val ACTION_RESET_LINK_SENT = "RESET_LINK_SENT"
    }
}
