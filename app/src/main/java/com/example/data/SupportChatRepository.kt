package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.annotation.Keep
import com.example.R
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class SupportThreadDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val userEmail: String = "",
    val lastMessage: String = "",
    val lastMediaKind: String = "NONE",
    val lastSenderRole: String = "USER",
    val hasUnreadForAdmin: Boolean = false,
    val hasUnreadForUser: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportMessageDoc(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderRole: String = "USER",
    val text: String = "",
    val mediaKind: String = "NONE",
    val mediaPreviewBase64: String? = null,
    val mediaFileName: String? = null,
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminMemberDoc(
    @DocumentId val id: String = "",
    val email: String = "",
    val displayName: String = "",
    val phone: String = "",
    val photoUrl: String? = null,
    val suspended: Boolean = false,
    val addedByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminRequestDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val phone: String = "",
    val photoUrl: String? = null,
    val status: String = "PENDING",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

sealed class AdminAccessCheck {
    data class VerifiedAdmin(val isPrimaryOwner: Boolean) : AdminAccessCheck()
    data object EmailVerificationRequired : AdminAccessCheck()
    data object Suspended : AdminAccessCheck()
    data object NotAuthorized : AdminAccessCheck()
    data class Error(val message: String) : AdminAccessCheck()
}

/**
 * Cloud Firestore repository connecting the user's Contact Us chat with the
 * owner-only Salati Admin Inbox app.
 */
class SupportChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Google sign-in required for live support chat.")

    fun observeAllThreads(): Flow<List<SupportThreadDoc>> = flow {
        val uid = requireUserId()
        val path = "supportThreads"
        emitAll(
            db.collection(path)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            SupportThreadDoc::class.java,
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
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeThreadMessages(threadId: String): Flow<List<SupportMessageDoc>> = flow {
        val uid = requireUserId()
        val path = "supportThreads/$threadId/messages"
        emitAll(
            db.collection("supportThreads")
                .document(threadId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            SupportMessageDoc::class.java,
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
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun sendUserMessage(
        text: String,
        mediaKind: String,
        mediaPreviewBase64: String? = null,
        mediaFileName: String? = null,
        overrideName: String? = null
    ): Result<Unit> {
        var path = "supportThreads"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Not signed in")
            val uid = user.uid
            val safeText = text.trim().take(1000)
            val safeKind = mediaKind.takeIf { it in listOf("NONE", "IMAGE", "VIDEO") } ?: "NONE"
            require(safeText.isNotEmpty() || safeKind != "NONE") { "Empty message" }

            val threadRef = db.collection("supportThreads").document(uid)
            val msgId = "m_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val msgRef = threadRef.collection("messages").document(msgId)
            path = msgRef.path

            val safeName = (overrideName?.trim()?.takeIf { it.length >= 2 }
                ?: user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "مستخدم صلاتي").take(100)
            val safeEmail = user.email.orEmpty().take(160)
            val preview = safeText.ifBlank {
                when (safeKind) {
                    "IMAGE" -> "📷 صورة مرفقة"
                    "VIDEO" -> "🎥 فيديو مرفق"
                    else -> ""
                }
            }.take(500)

            val existing = threadRef.get().await()
            if (!existing.exists()) {
                threadRef.set(
                    mapOf(
                        "userId" to uid,
                        "userName" to safeName,
                        "userEmail" to safeEmail,
                        "lastMessage" to preview,
                        "lastMediaKind" to safeKind,
                        "lastSenderRole" to "USER",
                        "hasUnreadForAdmin" to true,
                        "hasUnreadForUser" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                threadRef.update(
                    mapOf(
                        "userName" to safeName,
                        "userEmail" to safeEmail,
                        "lastMessage" to preview,
                        "lastMediaKind" to safeKind,
                        "lastSenderRole" to "USER",
                        "hasUnreadForAdmin" to true,
                        "hasUnreadForUser" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val msgPayload = mutableMapOf<String, Any>(
                "senderId" to uid,
                "senderRole" to "USER",
                "text" to safeText,
                "mediaKind" to safeKind,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (!mediaPreviewBase64.isNullOrBlank() && mediaPreviewBase64.length <= 250_000) {
                msgPayload["mediaPreviewBase64"] = mediaPreviewBase64
            }
            if (!mediaFileName.isNullOrBlank()) {
                msgPayload["mediaFileName"] = mediaFileName.take(120)
            }
            msgRef.set(msgPayload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun markRepliesReadByUser(): Result<Unit> {
        var path = "supportThreads"
        return try {
            val uid = requireUserId()
            val threadRef = db.collection("supportThreads").document(uid)
            path = threadRef.path
            val snap = threadRef.get().await()
            if (snap.exists() && snap.getBoolean("hasUnreadForUser") == true) {
                threadRef.update(
                    mapOf(
                        "hasUnreadForUser" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun markThreadReadByAdmin(threadId: String): Result<Unit> {
        val path = "supportThreads/$threadId"
        return try {
            requireUserId()
            val threadRef = db.collection("supportThreads").document(threadId)
            val snap = threadRef.get().await()
            if (snap.exists() && snap.getBoolean("hasUnreadForAdmin") == true) {
                threadRef.update(
                    mapOf(
                        "hasUnreadForAdmin" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun sendAdminReply(
        threadId: String,
        text: String
    ): Result<Unit> {
        var path = "supportThreads/$threadId/messages"
        return try {
            val adminUid = requireUserId()
            val safeText = text.trim().take(1000)
            require(safeText.isNotEmpty()) { "Empty reply" }

            val threadRef = db.collection("supportThreads").document(threadId)
            val msgId = "r_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val msgRef = threadRef.collection("messages").document(msgId)
            path = msgRef.path

            msgRef.set(
                mapOf(
                    "senderId" to adminUid,
                    "senderRole" to "ADMIN",
                    "text" to safeText,
                    "mediaKind" to "NONE",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            threadRef.update(
                mapOf(
                    "lastMessage" to safeText.take(500),
                    "lastMediaKind" to "NONE",
                    "lastSenderRole" to "ADMIN",
                    "hasUnreadForAdmin" to false,
                    "hasUnreadForUser" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Authoritative server-side verification for the standalone Admin app:
     * 1) Reloads the Firebase user profile from the server.
     * 2) Forces an ID token refresh to pick up server-issued custom claims (`owner`, `admin`, `role`).
     * 3) Requires a verified email unless an explicit server custom claim is already present.
     * 4) Probes Firestore with [Source.SERVER] so security rules remain the final authority.
     */
    suspend fun verifyAdminAccessOnServer(): AdminAccessCheck {
        val user = auth.currentUser ?: return AdminAccessCheck.NotAuthorized
        return try {
            user.reload().await()
            val refreshedUser = auth.currentUser ?: return AdminAccessCheck.NotAuthorized
            val tokenResult = refreshedUser.getIdToken(true).await()
            val claims = tokenResult.claims

            val hasOwnerClaim = claims["owner"] == true
            val hasAdminClaim = claims["admin"] == true || claims["role"] == "admin"
            val email = refreshedUser.email?.trim()?.lowercase().orEmpty()
            val isVerifiedOwnerEmail = refreshedUser.isEmailVerified && email == PRIMARY_OWNER_EMAIL.lowercase()

            if (!hasOwnerClaim && !hasAdminClaim && !refreshedUser.isEmailVerified) {
                return AdminAccessCheck.EmailVerificationRequired
            }

            // Probe admin-only collection on the server (rules reject any non-admin)
            val canReadThreadsOnServer = try {
                db.collection("supportThreads").limit(1).get(Source.SERVER).await()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) false
                else throw e
            }

            if (!canReadThreadsOnServer) {
                val isSuspendedOnServer = try {
                    val ownAdminDoc = if (email.isNotBlank()) {
                        db.collection("admins").document(email).get(Source.SERVER).await()
                    } else null
                    val ownReqDoc = db.collection("adminRequests")
                        .document(refreshedUser.uid).get(Source.SERVER).await()
                    ownAdminDoc?.getBoolean("suspended") == true ||
                        ownReqDoc.getString("status") == "SUSPENDED"
                } catch (_: Exception) {
                    false
                }
                return if (isSuspendedOnServer) AdminAccessCheck.Suspended else AdminAccessCheck.NotAuthorized
            }

            val isOwnerOnServer = if (hasOwnerClaim || isVerifiedOwnerEmail) {
                try {
                    db.collection("admins").limit(1).get(Source.SERVER).await()
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) false
                    else throw e
                }
            } else {
                false
            }

            AdminAccessCheck.VerifiedAdmin(isPrimaryOwner = isOwnerOnServer)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AdminAccessCheck.Error(
                e.localizedMessage ?: "تعذّر التحقق من صلاحيات الإدارة من الخادم."
            )
        }
    }

    suspend fun isCurrentUserCoAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        if (!user.isEmailVerified) return false
        val email = user.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            ?: return false
        return try {
            val snap = db.collection("admins").document(email).get(Source.SERVER).await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Checks whether the currently signed-in verified user belongs to the Salati Admin team
     * (primary owner, custom-claim admin, or explicitly appointed co-admin). Used strictly for UI
     * badge display; real access control is always enforced server-side in Firestore security rules.
     */
    suspend fun isCurrentUserAdmin(): Boolean {
        return verifyAdminAccessOnServer() is AdminAccessCheck.VerifiedAdmin
    }

    private fun requirePrimaryOwner(): String {
        val user = auth.currentUser
            ?: throw IllegalStateException("تسجيل دخول المالك الرئيسي مطلوب")
        return user.uid
    }

    fun observeAdmins(): Flow<List<AdminMemberDoc>> = flow {
        val uid = requirePrimaryOwner()
        val path = "admins"
        emitAll(
            db.collection(path)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            AdminMemberDoc::class.java,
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
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addOrUpdateAdmin(
        displayName: String,
        rawEmail: String,
        rawPhone: String,
        photoUrl: String? = null,
        suspended: Boolean = false
    ): Result<Unit> {
        val email = rawEmail.trim().lowercase()
        val path = "admins/$email"
        return try {
            val ownerUid = requirePrimaryOwner()
            val cleanName = displayName.trim().take(80)
            val cleanPhone = rawPhone.trim().replace(Regex("\\s+"), " ")
            val cleanPhoto = photoUrl?.trim().orEmpty()
                .takeIf { it.startsWith("https://") && it.length <= 500 }.orEmpty()
            require(cleanName.isNotEmpty()) { "أدخل اسم المشرف" }
            require(email.matches(Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$"))) { "بريد إلكتروني غير صحيح" }
            require(email != PRIMARY_OWNER_EMAIL.lowercase()) { "هذا الحساب هو المالك الرئيسي بالفعل" }
            require(cleanPhone.isEmpty() || cleanPhone.matches(Regex("^\\+?[0-9\\s\\-]{7,24}$"))) { "رقم هاتف غير صحيح" }

            val ref = db.collection("admins").document(email)
            val existing = ref.get().await()
            if (!existing.exists()) {
                ref.set(
                    mapOf(
                        "email" to email,
                        "displayName" to cleanName,
                        "phone" to cleanPhone,
                        "photoUrl" to cleanPhoto,
                        "suspended" to suspended,
                        "addedByUid" to ownerUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "phone" to cleanPhone,
                    "suspended" to suspended,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanPhoto.isNotEmpty()) updates["photoUrl"] = cleanPhoto
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun setAdminSuspended(
        rawEmail: String,
        suspended: Boolean,
        requestUserId: String? = null
    ): Result<Unit> {
        val email = rawEmail.trim().lowercase()
        val path = "admins/$email"
        return try {
            requirePrimaryOwner()
            require(email != PRIMARY_OWNER_EMAIL.lowercase()) { "لا يمكن إيقاف حساب المالك الرئيسي" }
            db.collection("admins").document(email).update(
                mapOf(
                    "suspended" to suspended,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val targetUid = if (!requestUserId.isNullOrBlank()) {
                requestUserId
            } else {
                findAdminRequestUidByEmail(email)
            }
            if (!targetUid.isNullOrBlank()) {
                val reqRef = db.collection("adminRequests").document(targetUid)
                val reqSnap = reqRef.get().await()
                if (reqSnap.exists()) {
                    reqRef.update(
                        mapOf(
                            "status" to if (suspended) "SUSPENDED" else "APPROVED",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                if (suspended) {
                    revokeVerifiedBadge(targetUid)
                } else {
                    grantVerifiedBadge(targetUid, "ADMIN")
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeAdmin(rawEmail: String): Result<Unit> {
        val email = rawEmail.trim().lowercase()
        val path = "admins/$email"
        return try {
            requirePrimaryOwner()
            db.collection("admins").document(email).delete().await()
            val targetUid = findAdminRequestUidByEmail(email)
            if (!targetUid.isNullOrBlank()) {
                revokeVerifiedBadge(targetUid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun findAdminRequestUidByEmail(email: String): String? = try {
        db.collection("adminRequests")
            .whereEqualTo("email", email)
            .get()
            .await()
            .documents
            .firstOrNull()
            ?.id
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /**
     * Streams the privacy-safe public verified-admin UID set in real time.
     * Only the Primary Owner can create/update/delete documents in /verifiedAdmins.
     */
    fun observeVerifiedAdminUids(): Flow<Set<String>> = flow {
        val path = "verifiedAdmins"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .filter { doc ->
                            val role = doc.getString("role")
                            role == "OWNER" || role == "ADMIN"
                        }
                        .map { it.id }
                        .toSet()
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(emptySet())
                }
        )
    }

    suspend fun grantVerifiedBadge(userId: String, role: String = "ADMIN"): Result<Unit> {
        val cleanUid = userId.trim()
        val safeRole = if (role == "OWNER") "OWNER" else "ADMIN"
        val path = "verifiedAdmins/$cleanUid"
        return try {
            requirePrimaryOwner()
            require(cleanUid.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) { "Invalid userId" }
            db.collection("verifiedAdmins").document(cleanUid).set(
                mapOf(
                    "userId" to cleanUid,
                    "role" to safeRole,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeVerifiedBadge(userId: String): Result<Unit> {
        val cleanUid = userId.trim()
        val path = "verifiedAdmins/$cleanUid"
        return try {
            requirePrimaryOwner()
            require(cleanUid.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) { "Invalid userId" }
            db.collection("verifiedAdmins").document(cleanUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncPrimaryOwnerVerifiedBadge(): Result<Unit> {
        return try {
            val ownerUid = requirePrimaryOwner()
            grantVerifiedBadge(ownerUid, "OWNER")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Reconciles /verifiedAdmins with adminRequests so pre-existing approved admins
     * receive the blue badge and any rejected/suspended/pending accounts have it removed.
     */
    suspend fun syncVerifiedBadgesWithRequests(requests: List<AdminRequestDoc>) {
        val ownerUid = runCatching { requirePrimaryOwner() }.getOrNull() ?: return
        val existingSnap = runCatching { db.collection("verifiedAdmins").get().await() }.getOrNull() ?: return
        val existingIds = existingSnap.documents.map { it.id }.toSet()
        for (req in requests) {
            val uid = req.userId.trim()
            if (uid.isBlank() || uid == ownerUid) continue
            val isApproved = req.status.equals("APPROVED", ignoreCase = true)
            if (isApproved && uid !in existingIds) {
                runCatching { grantVerifiedBadge(uid, "ADMIN") }
            } else if (!isApproved && uid in existingIds) {
                runCatching { revokeVerifiedBadge(uid) }
            }
        }
    }

    fun observeOwnAdminRequest(): Flow<AdminRequestDoc?> = flow {
        val uid = requireUserId()
        val path = "adminRequests/$uid"
        emitAll(
            db.collection("adminRequests")
                .document(uid)
                .snapshots()
                .map { doc ->
                    if (!doc.exists()) null
                    else doc.toObject(
                        AdminRequestDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Automatically creates a PENDING admin request in Firestore the first time a newly
     * authenticated user opens the Admin app, so the owner sees them immediately.
     */
    suspend fun autoSubmitPendingAdminRequestIfMissing(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!user.isEmailVerified) return Result.success(Unit)
        val email = user.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: return Result.success(Unit)
        if (email == PRIMARY_OWNER_EMAIL.lowercase()) return Result.success(Unit)

        val ref = db.collection("adminRequests").document(user.uid)
        return try {
            val snap = ref.get(Source.SERVER).await()
            if (snap.exists()) return Result.success(Unit)
            val safeName = (user.displayName?.trim()?.takeIf { it.isNotBlank() }
                ?: email.substringBefore("@")).take(80)
            val safePhoto = user.photoUrl?.toString()?.trim()
                ?.takeIf { it.startsWith("https://") && it.length <= 500 }.orEmpty()
            ref.set(
                mapOf(
                    "userId" to user.uid,
                    "email" to email,
                    "displayName" to safeName,
                    "phone" to "",
                    "photoUrl" to safePhoto,
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitAdminRequest(
        displayName: String,
        rawPhone: String
    ): Result<Unit> {
        var path = "adminRequests"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("سجّل الدخول أولاً")
            if (!user.isEmailVerified) {
                throw SecurityException("يجب توثيق البريد الإلكتروني لإرسال طلب الانضمام")
            }
            val uid = user.uid
            val email = user.email?.trim()?.lowercase()
                ?: throw IllegalStateException("تعذّر قراءة البريد الإلكتروني للحساب")
            require(email != PRIMARY_OWNER_EMAIL.lowercase()) { "هذا الحساب هو المالك الرئيسي بالفعل" }
            val cleanName = displayName.trim().take(80)
            val cleanPhone = rawPhone.trim().replace(Regex("\\s+"), " ")
            val safePhoto = user.photoUrl?.toString()?.trim()
                ?.takeIf { it.startsWith("https://") && it.length <= 500 }.orEmpty()
            require(cleanName.length >= 2) { "أدخل الاسم الكامل (حرفين على الأقل)" }
            require(cleanPhone.isEmpty() || cleanPhone.matches(Regex("^\\+?[0-9\\s\\-]{7,24}$"))) { "أدخل رقم هاتف صحيح" }

            val ref = db.collection("adminRequests").document(uid)
            path = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "email" to email,
                        "displayName" to cleanName,
                        "phone" to cleanPhone,
                        "photoUrl" to safePhoto,
                        "status" to "PENDING",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                if (existing.getString("status") == "SUSPENDED") {
                    throw SecurityException("تم إيقاف هذا الحساب من قِبل المالك الأساسي.")
                }
                ref.update(
                    mapOf(
                        "displayName" to cleanName,
                        "phone" to cleanPhone,
                        "photoUrl" to safePhoto,
                        "status" to "PENDING",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeAdminRequests(): Flow<List<AdminRequestDoc>> = flow {
        val uid = requirePrimaryOwner()
        val path = "adminRequests"
        emitAll(
            db.collection(path)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            AdminRequestDoc::class.java,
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
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun approveAdminRequest(request: AdminRequestDoc): Result<Unit> {
        val path = "adminRequests/${request.userId}"
        return try {
            requirePrimaryOwner()
            val addResult = addOrUpdateAdmin(
                displayName = request.displayName,
                rawEmail = request.email,
                rawPhone = request.phone,
                photoUrl = request.photoUrl,
                suspended = false
            )
            if (addResult.isFailure) return addResult

            db.collection("adminRequests")
                .document(request.userId)
                .update(
                    mapOf(
                        "status" to "APPROVED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            grantVerifiedBadge(request.userId, "ADMIN")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectAdminRequest(request: AdminRequestDoc): Result<Unit> {
        val path = "adminRequests/${request.userId}"
        return try {
            requirePrimaryOwner()
            db.collection("adminRequests")
                .document(request.userId)
                .update(
                    mapOf(
                        "status" to "REJECTED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            revokeVerifiedBadge(request.userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val PRIMARY_OWNER_EMAIL = "mohammedemad14112012@gmail.com"
        /**
         * Compresses an image file down to a small JPEG thumbnail (<= ~180 KB base64)
         * so it can be delivered directly to the owner's Admin Inbox via Firestore.
         */
        suspend fun compressFileToBase64(file: File): String? = withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val maxSide = 640
                var sample = 1
                while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@withContext null

                var quality = 65
                var encoded = ""
                val baos = ByteArrayOutputStream()
                while (quality >= 25) {
                    baos.reset()
                    bmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    if (b64.length <= 220_000) {
                        encoded = b64
                        break
                    }
                    quality -= 15
                }
                bmp.recycle()
                encoded.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }
        }

        fun decodeBase64Bitmap(b64: String): Bitmap? = try {
            val bytes = Base64.decode(b64, Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }
}
