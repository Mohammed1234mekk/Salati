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
import java.security.MessageDigest
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class SupportThreadDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val userEmail: String = "",
    val userPhone: String = "",
    val userPhotoUrl: String? = null,
    val lastMessage: String = "",
    val lastMediaKind: String = "NONE",
    val lastSenderRole: String = "USER",
    val hasUnreadForAdmin: Boolean = false,
    val hasUnreadForUser: Boolean = false,
    val unreadCountForAdmin: Long = 0L,
    val unreadCountForUser: Long = 0L,
    val status: String = STATUS_OPEN,
    val assignedAdminUid: String = "",
    val assignedAdminName: String = "",
    val closedAt: Timestamp? = null,
    val closedByUid: String = "",
    val closedByName: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun effectiveStatus(): String = when (status.uppercase()) {
        STATUS_CLOSED -> STATUS_CLOSED
        STATUS_REPLIED -> STATUS_REPLIED
        STATUS_WAITING -> STATUS_WAITING
        else -> if (lastSenderRole == "ADMIN") STATUS_REPLIED else if (hasUnreadForAdmin) STATUS_WAITING else STATUS_OPEN
    }

    fun isClosed(): Boolean = effectiveStatus() == STATUS_CLOSED

    fun effectiveUnreadAdminCount(): Int =
        if (unreadCountForAdmin > 0L) unreadCountForAdmin.toInt()
        else if (hasUnreadForAdmin) 1
        else 0

    fun effectiveUnreadUserCount(): Int =
        if (unreadCountForUser > 0L) unreadCountForUser.toInt()
        else if (hasUnreadForUser) 1
        else 0

    companion object {
        const val STATUS_OPEN = "OPEN"
        const val STATUS_WAITING = "WAITING"
        const val STATUS_REPLIED = "REPLIED"
        const val STATUS_CLOSED = "CLOSED"
    }
}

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
data class SupportBlockDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val userEmail: String = "",
    val reason: String = "",
    val blockedByUid: String = "",
    val blockedByName: String = "",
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
    val role: String = ROLE_ADMIN,
    val suspended: Boolean = false,
    val accountCreated: Boolean = false,
    val activatedUid: String = "",
    val firstSignInAt: Timestamp? = null,
    val addedByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun effectiveRole(): String =
        if (role.equals(ROLE_MANAGER, ignoreCase = true)) ROLE_MANAGER else ROLE_ADMIN

    fun isManager(): Boolean = effectiveRole() == ROLE_MANAGER

    companion object {
        const val ROLE_ADMIN = "ADMIN"
        const val ROLE_MANAGER = "MANAGER"
    }
}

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
    data class VerifiedAdmin(
        val isPrimaryOwner: Boolean,
        val isManager: Boolean = false
    ) : AdminAccessCheck() {
        val hasManagementPrivileges: Boolean get() = isPrimaryOwner || isManager
        val roleLabelAr: String
            get() = when {
                isPrimaryOwner -> "المالك الأساسي"
                isManager -> "مدير"
                else -> "مشرف"
            }
    }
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

    fun observeUserConversations(userId: String): Flow<List<SupportThreadDoc>> = flow {
        val uid = requireUserId()
        val path = "supportThreads"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            SupportThreadDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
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

    fun newConversationId(userId: String): String {
        val cleanUid = userId.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(40)
        val rand = UUID.randomUUID().toString().replace("-", "").take(12)
        return "conv_${cleanUid}_$rand"
    }

    suspend fun sendUserMessage(
        text: String,
        mediaKind: String,
        mediaPreviewBase64: String? = null,
        mediaFileName: String? = null,
        overrideName: String? = null,
        conversationId: String? = null
    ): Result<String> {
        var path = "supportThreads"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Not signed in")
            val uid = user.uid
            val isBlockedNow = try {
                db.collection("supportBlocks").document(uid).get(Source.SERVER).await().exists()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (isBlockedNow) {
                throw IllegalStateException("تم حظرك من إرسال رسائل إلى الدعم الفني فقط. باقي مميزات التطبيق تعمل بشكل طبيعي.")
            }
            val safeText = sanitizeSupportText(text)
            val safeKind = mediaKind.takeIf { it in listOf("NONE", "IMAGE", "VIDEO") } ?: "NONE"
            require(safeText.isNotEmpty() || safeKind != "NONE") { "لا يمكن إرسال رسالة فارغة" }

            val targetId = conversationId?.takeIf { it.isNotBlank() } ?: uid
            val threadRef = db.collection("supportThreads").document(targetId)
            val msgId = "m_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val msgRef = threadRef.collection("messages").document(msgId)
            path = msgRef.path

            val safeName = (overrideName?.trim()?.takeIf { it.length >= 2 }
                ?: user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "مستخدم صلاتي").take(100)
            val safeEmail = user.email.orEmpty().take(160)
            val safePhone = user.phoneNumber.orEmpty().trim()
                .takeIf { it.matches(Regex("^\\+?[0-9\\s\\-]{7,24}$")) }.orEmpty()
            val safePhoto = user.photoUrl?.toString()?.trim()
                ?.takeIf { it.startsWith("https://") && it.length <= 500 }.orEmpty()
            val preview = safeText.ifBlank {
                when (safeKind) {
                    "IMAGE" -> "📷 صورة مرفقة"
                    "VIDEO" -> "🎥 فيديو مرفق"
                    else -> ""
                }
            }.take(500)

            val existing = threadRef.get().await()
            if (!existing.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "userName" to safeName,
                    "userEmail" to safeEmail,
                    "userPhone" to safePhone,
                    "userPhotoUrl" to safePhoto,
                    "lastMessage" to preview,
                    "lastMediaKind" to safeKind,
                    "lastSenderRole" to "USER",
                    "hasUnreadForAdmin" to true,
                    "hasUnreadForUser" to false,
                    "unreadCountForAdmin" to 1L,
                    "unreadCountForUser" to 0L,
                    "status" to SupportThreadDoc.STATUS_WAITING,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                threadRef.set(payload).await()
            } else {
                if (existing.getString("status") == SupportThreadDoc.STATUS_CLOSED) {
                    throw IllegalStateException("تم إنهاء هذه المحادثة. افتح محادثة جديدة للتواصل مع الدعم.")
                }
                val prevUnread = existing.getLong("unreadCountForAdmin")
                    ?: if (existing.getBoolean("hasUnreadForAdmin") == true) 1L else 0L
                threadRef.update(
                    mapOf(
                        "userName" to safeName,
                        "userEmail" to safeEmail,
                        "userPhone" to safePhone,
                        "userPhotoUrl" to safePhoto,
                        "lastMessage" to preview,
                        "lastMediaKind" to safeKind,
                        "lastSenderRole" to "USER",
                        "hasUnreadForAdmin" to true,
                        "hasUnreadForUser" to false,
                        "unreadCountForAdmin" to (prevUnread + 1L).coerceAtMost(9999L),
                        "unreadCountForUser" to 0L,
                        "status" to SupportThreadDoc.STATUS_WAITING,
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
            Result.success(targetId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun markRepliesReadByUser(conversationId: String? = null): Result<Unit> {
        var path = "supportThreads"
        return try {
            val uid = requireUserId()
            val targetId = conversationId?.takeIf { it.isNotBlank() } ?: uid
            val threadRef = db.collection("supportThreads").document(targetId)
            path = threadRef.path
            val snap = threadRef.get().await()
            if (snap.exists() && (snap.getBoolean("hasUnreadForUser") == true || (snap.getLong("unreadCountForUser") ?: 0L) > 0L)) {
                threadRef.update(
                    mapOf(
                        "hasUnreadForUser" to false,
                        "unreadCountForUser" to 0L,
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
            if (snap.exists() && (snap.getBoolean("hasUnreadForAdmin") == true || (snap.getLong("unreadCountForAdmin") ?: 0L) > 0L)) {
                threadRef.update(
                    mapOf(
                        "hasUnreadForAdmin" to false,
                        "unreadCountForAdmin" to 0L,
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
        text: String,
        adminName: String = ""
    ): Result<Unit> {
        var path = "supportThreads/$threadId/messages"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Not signed in")
            val adminUid = user.uid
            val safeText = sanitizeSupportText(text)
            require(safeText.isNotEmpty()) { "لا يمكن إرسال رد فارغ" }

            val threadRef = db.collection("supportThreads").document(threadId)
            val threadSnap = threadRef.get().await()
            val currentAssignedUid = threadSnap.getString("assignedAdminUid").orEmpty()
            val prevUserUnread = threadSnap.getLong("unreadCountForUser")
                ?: if (threadSnap.getBoolean("hasUnreadForUser") == true) 1L else 0L
            val safeAdminName = adminName.trim().ifBlank {
                user.displayName?.trim().orEmpty().ifBlank { "إدارة صلاتي" }
            }.take(80)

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

            val updates = mutableMapOf<String, Any>(
                "lastMessage" to safeText.take(500),
                "lastMediaKind" to "NONE",
                "lastSenderRole" to "ADMIN",
                "hasUnreadForAdmin" to false,
                "hasUnreadForUser" to true,
                "unreadCountForAdmin" to 0L,
                "unreadCountForUser" to (prevUserUnread + 1L).coerceAtMost(9999L),
                "status" to SupportThreadDoc.STATUS_REPLIED,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (currentAssignedUid.isBlank()) {
                updates["assignedAdminUid"] = adminUid
                updates["assignedAdminName"] = safeAdminName
            }
            threadRef.update(updates).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun endConversation(
        threadId: String,
        adminName: String = ""
    ): Result<Unit> {
        val path = "supportThreads/$threadId"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Not signed in")
            val safeAdminName = adminName.trim().ifBlank {
                user.displayName?.trim().orEmpty().ifBlank { "إدارة صلاتي" }
            }.take(80)
            db.collection("supportThreads").document(threadId).update(
                mapOf(
                    "status" to SupportThreadDoc.STATUS_CLOSED,
                    "hasUnreadForAdmin" to false,
                    "unreadCountForAdmin" to 0L,
                    "closedAt" to FieldValue.serverTimestamp(),
                    "closedByUid" to user.uid,
                    "closedByName" to safeAdminName,
                    "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun deleteConversation(threadId: String): Result<Unit> {
        val cleanId = threadId.trim()
        val path = "supportThreads/$cleanId"
        return try {
            requireUserId()
            require(cleanId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) { "معرّف المحادثة غير صالح" }
            val threadRef = db.collection("supportThreads").document(cleanId)
            val messagesSnap = threadRef.collection("messages").get().await()
            for (chunk in messagesSnap.documents.chunked(400)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }
            threadRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversations(threadIds: Collection<String>): Result<Int> {
        val uniqueIds = threadIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return try {
            requireUserId()
            var deletedCount = 0
            for (id in uniqueIds) {
                deleteConversation(id).getOrThrow()
                deletedCount++
            }
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeUserSupportBlock(userId: String): Flow<SupportBlockDoc?> = flow {
        val cleanId = userId.trim()
        if (cleanId.isEmpty()) {
            emit(null)
            return@flow
        }
        emitAll(
            db.collection("supportBlocks")
                .document(cleanId)
                .snapshots()
                .map { doc ->
                    if (!doc.exists()) null
                    else doc.toObject(
                        SupportBlockDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(null)
                }
        )
    }

    fun observeAllSupportBlocks(): Flow<Map<String, SupportBlockDoc>> = flow {
        requireUserId()
        emitAll(
            db.collection("supportBlocks")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        val item = doc.toObject(
                            SupportBlockDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: return@mapNotNull null
                        val key = item.userId.ifBlank { doc.id }
                        key to item
                    }.toMap()
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(emptyMap())
                }
        )
    }

    suspend fun blockUserFromSupport(
        userId: String,
        userName: String,
        userEmail: String,
        reason: String = "",
        adminName: String = ""
    ): Result<Unit> {
        val cleanUserId = userId.trim()
        val path = "supportBlocks/$cleanUserId"
        return try {
            val admin = auth.currentUser ?: throw IllegalStateException("تسجيل دخول الإدارة مطلوب")
            require(cleanUserId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) { "معرّف المستخدم غير صالح" }
            val safeUserName = userName.trim().take(100).ifBlank { "مستخدم صلاتي" }
            val safeUserEmail = userEmail.trim().take(160)
            val safeReason = reason.trim().take(300)
            val safeAdminName = adminName.trim().ifBlank {
                admin.displayName?.trim().orEmpty().ifBlank { "إدارة صلاتي" }
            }.take(100)
            val payload = mutableMapOf<String, Any>(
                "userId" to cleanUserId,
                "userName" to safeUserName,
                "userEmail" to safeUserEmail,
                "blockedByUid" to admin.uid,
                "blockedByName" to safeAdminName,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (safeReason.isNotEmpty()) {
                payload["reason"] = safeReason
            }
            db.collection("supportBlocks").document(cleanUserId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUserFromSupport(userId: String): Result<Unit> {
        val cleanUserId = userId.trim()
        val path = "supportBlocks/$cleanUserId"
        return try {
            requireUserId()
            require(cleanUserId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) { "معرّف المستخدم غير صالح" }
            db.collection("supportBlocks").document(cleanUserId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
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
            val cachedToken = runCatching { user.getIdToken(false).await() }.getOrNull()
            var claims = cachedToken?.claims.orEmpty()
            var hasOwnerClaim = claims["owner"] == true
            var hasAdminClaim = claims["admin"] == true || claims["role"] == "admin"
            var isEmailVerified = user.isEmailVerified

            // Only perform extra server reload + forced token refresh if not yet verified or missing claims
            if (!hasOwnerClaim && !hasAdminClaim && !isEmailVerified) {
                user.reload().await()
                val refreshedUser = auth.currentUser ?: return AdminAccessCheck.NotAuthorized
                val freshToken = runCatching { refreshedUser.getIdToken(true).await() }.getOrNull()
                claims = freshToken?.claims.orEmpty()
                hasOwnerClaim = claims["owner"] == true
                hasAdminClaim = claims["admin"] == true || claims["role"] == "admin"
                isEmailVerified = refreshedUser.isEmailVerified
                if (!hasOwnerClaim && !hasAdminClaim && !isEmailVerified) {
                    return AdminAccessCheck.EmailVerificationRequired
                }
            }

            val currentUser = auth.currentUser ?: return AdminAccessCheck.NotAuthorized
            val email = currentUser.email?.trim()?.lowercase().orEmpty()
            val isVerifiedOwnerEmail = isEmailVerified && email == PRIMARY_OWNER_EMAIL.lowercase()

            // Authoritative probe against admin-only collection on the server (rules reject any non-admin)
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
                        .document(currentUser.uid).get(Source.SERVER).await()
                    ownAdminDoc?.getBoolean("suspended") == true ||
                        ownReqDoc.getString("status") == "SUSPENDED"
                } catch (_: Exception) {
                    false
                }
                return if (isSuspendedOnServer) AdminAccessCheck.Suspended else AdminAccessCheck.NotAuthorized
            }

            val isOwnerOnServer = hasOwnerClaim || isVerifiedOwnerEmail
            val hasManagerClaim = claims["role"] == "manager" || claims["manager"] == true
            val isManagerOnServer = if (isOwnerOnServer) {
                false
            } else if (hasManagerClaim) {
                true
            } else if (isEmailVerified && email.isNotBlank()) {
                try {
                    val ownDoc = db.collection("admins").document(email).get(Source.SERVER).await()
                    ownDoc.exists() &&
                        ownDoc.getBoolean("suspended") != true &&
                        ownDoc.getString("role").equals(AdminMemberDoc.ROLE_MANAGER, ignoreCase = true)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
            } else {
                false
            }

            AdminAccessCheck.VerifiedAdmin(
                isPrimaryOwner = isOwnerOnServer,
                isManager = isManagerOnServer
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AdminAccessCheck.Error(
                e.localizedMessage ?: "تعذّر التحقق من صلاحيات الإدارة من الخادم."
            )
        }
    }

    /** Runs non-blocking activation metadata and custom-claim sync after entry succeeds. */
    suspend fun syncVerifiedAdminMetadataInBackground(
        isPrimaryOwner: Boolean,
        isManager: Boolean
    ) {
        val user = auth.currentUser ?: return
        val email = user.email?.trim()?.lowercase().orEmpty()
        if (!isPrimaryOwner && email.isNotBlank() && email != PRIMARY_OWNER_EMAIL.lowercase()) {
            runCatching { recordSelfAdminActivation(user.uid, email) }
        }
        val claims = runCatching { user.getIdToken(false).await().claims }.getOrNull().orEmpty()
        val hasOwnerClaim = claims["owner"] == true
        val hasManagerClaim = claims["role"] == "manager" || claims["manager"] == true
        val hasAdminClaim = claims["admin"] == true || claims["role"] == "admin"
        if ((isPrimaryOwner && !hasOwnerClaim) ||
            (isManager && !hasManagerClaim) ||
            (!isPrimaryOwner && !isManager && !hasAdminClaim)
        ) {
            runCatching { trySyncAdminCustomClaims() }
        }
    }

    suspend fun trySyncAdminCustomClaims(): Boolean = try {
        val user = auth.currentUser ?: return false
        val functions = com.google.firebase.functions.FirebaseFunctions.getInstance()
        val result = functions.getHttpsCallable("claimApprovedAdminRole").call().await()
        val map = result.data as? Map<*, *>
        val activated = map?.get("activated") == true
        if (activated) {
            user.getIdToken(true).await()
        }
        activated
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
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

    /**
     * Privacy-safe SHA-256 lookup against /approvedAdminEmails/{emailHash}.
     * Exposes zero PII prior to authentication.
     */
    suspend fun isEmailPreApproved(rawEmail: String): Result<Boolean> {
        val email = rawEmail.trim().lowercase()
        if (!email.matches(Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$"))) {
            return Result.failure(IllegalArgumentException("أدخل بريداً إلكترونياً صحيحاً."))
        }
        if (email == PRIMARY_OWNER_EMAIL.lowercase()) return Result.success(true)
        return try {
            val hash = sha256Hex(email)
            val snap = db.collection("approvedAdminEmails").document(hash).get(Source.SERVER).await()
            Result.success(snap.exists() && snap.getBoolean("active") == true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun recordSelfAdminActivation(uid: String, email: String) {
        val ref = db.collection("admins").document(email)
        val snap = ref.get(Source.SERVER).await()
        if (!snap.exists() || snap.getBoolean("suspended") == true) return
        val user = auth.currentUser ?: return
        val updates = mutableMapOf<String, Any>(
            "accountCreated" to true,
            "activatedUid" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (snap.getTimestamp("firstSignInAt") == null) {
            updates["firstSignInAt"] = FieldValue.serverTimestamp()
        }
        val cleanPhoto = user.photoUrl?.toString()?.trim()
            ?.takeIf { it.startsWith("https://") && it.length <= 500 }
        if (!cleanPhoto.isNullOrBlank()) {
            updates["photoUrl"] = cleanPhoto
        }
        val existingName = snap.getString("displayName").orEmpty()
        val authName = user.displayName?.trim()?.take(80).orEmpty()
        if (existingName.isBlank() && authName.isNotBlank()) {
            updates["displayName"] = authName
        }
        ref.update(updates).await()
    }

    private suspend fun syncApprovedEmailHash(email: String, active: Boolean) {
        val hash = sha256Hex(email)
        db.collection("approvedAdminEmails").document(hash).set(
            mapOf(
                "active" to active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun addOrUpdateAdmin(
        displayName: String,
        rawEmail: String,
        rawPhone: String,
        photoUrl: String? = null,
        suspended: Boolean = false,
        role: String = AdminMemberDoc.ROLE_ADMIN,
        updateRole: Boolean = false
    ): Result<Unit> {
        val email = rawEmail.trim().lowercase()
        val path = "admins/$email"
        return try {
            val ownerUid = requirePrimaryOwner()
            val cleanName = displayName.trim().take(80).ifBlank { email.substringBefore("@") }
            val cleanPhone = rawPhone.trim().replace(Regex("\\s+"), " ")
            val cleanPhoto = photoUrl?.trim().orEmpty()
                .takeIf { it.startsWith("https://") && it.length <= 500 }.orEmpty()
            val safeRole = if (role.equals(AdminMemberDoc.ROLE_MANAGER, ignoreCase = true)) {
                AdminMemberDoc.ROLE_MANAGER
            } else {
                AdminMemberDoc.ROLE_ADMIN
            }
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
                        "role" to safeRole,
                        "suspended" to suspended,
                        "accountCreated" to false,
                        "addedByUid" to ownerUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "phone" to cleanPhone,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (updateRole) updates["role"] = safeRole
                if (suspended != (existing.getBoolean("suspended") == true)) {
                    updates["suspended"] = suspended
                }
                if (cleanPhoto.isNotEmpty()) updates["photoUrl"] = cleanPhoto
                ref.update(updates).await()
            }
            syncApprovedEmailHash(email, active = !suspended)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAdminRole(
        rawEmail: String,
        newRole: String,
        targetUid: String? = null
    ): Result<Unit> {
        val email = rawEmail.trim().lowercase()
        val path = "admins/$email"
        return try {
            requirePrimaryOwner()
            require(email != PRIMARY_OWNER_EMAIL.lowercase()) { "لا يمكن تغيير صلاحية المالك الرئيسي" }
            val safeRole = if (newRole.equals(AdminMemberDoc.ROLE_MANAGER, ignoreCase = true)) {
                AdminMemberDoc.ROLE_MANAGER
            } else {
                AdminMemberDoc.ROLE_ADMIN
            }
            val ref = db.collection("admins").document(email)
            val snap = ref.get(Source.SERVER).await()
            if (!snap.exists()) throw IllegalStateException("حساب الإدارة غير موجود")

            ref.update(
                mapOf(
                    "role" to safeRole,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val resolvedUid = targetUid?.trim()?.takeIf { it.isNotBlank() }
                ?: snap.getString("activatedUid")?.trim()?.takeIf { it.isNotBlank() }
                ?: findAdminRequestUidByEmail(email)
            if (!resolvedUid.isNullOrBlank()) {
                runCatching { grantVerifiedBadge(resolvedUid, safeRole) }
            }
            runCatching {
                val roleLabel = if (safeRole == AdminMemberDoc.ROLE_MANAGER) "مدير" else "مشرف"
                writeAdminAuditLog(
                    action = "ADMIN_ROLE_CHANGED",
                    targetEmail = email,
                    targetName = snap.getString("displayName").orEmpty().ifBlank { email.substringBefore("@") },
                    details = "عدّل المالك صلاحية الحساب إلى $roleLabel"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateApprovedAdminEmail(
        oldRawEmail: String,
        newRawEmail: String,
        displayName: String,
        rawPhone: String,
        role: String? = null
    ): Result<Unit> {
        val oldEmail = oldRawEmail.trim().lowercase()
        val newEmail = newRawEmail.trim().lowercase()
        val path = "admins/$newEmail"
        return try {
            val ownerUid = requirePrimaryOwner()
            require(newEmail.matches(Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$"))) { "بريد إلكتروني غير صحيح" }
            require(oldEmail != PRIMARY_OWNER_EMAIL.lowercase() && newEmail != PRIMARY_OWNER_EMAIL.lowercase()) {
                "لا يمكن تعديل بريد المالك الأساسي"
            }
            val cleanName = displayName.trim().take(80).ifBlank { newEmail.substringBefore("@") }
            val cleanPhone = rawPhone.trim().replace(Regex("\\s+"), " ")
            require(cleanPhone.isEmpty() || cleanPhone.matches(Regex("^\\+?[0-9\\s\\-]{7,24}$"))) { "رقم هاتف غير صحيح" }

            val oldRef = db.collection("admins").document(oldEmail)
            val oldSnap = oldRef.get().await()
            if (!oldSnap.exists()) throw IllegalStateException("البريد الإلكتروني غير موجود")

            val effectiveRole = when {
                role != null && role.equals(AdminMemberDoc.ROLE_MANAGER, ignoreCase = true) -> AdminMemberDoc.ROLE_MANAGER
                role != null -> AdminMemberDoc.ROLE_ADMIN
                oldSnap.getString("role").equals(AdminMemberDoc.ROLE_MANAGER, ignoreCase = true) -> AdminMemberDoc.ROLE_MANAGER
                else -> AdminMemberDoc.ROLE_ADMIN
            }

            if (oldEmail == newEmail) {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "phone" to cleanPhone,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (role != null) {
                    updates["role"] = effectiveRole
                }
                oldRef.update(updates).await()
                if (role != null) {
                    val targetUid = oldSnap.getString("activatedUid")?.takeIf { it.isNotBlank() }
                        ?: findAdminRequestUidByEmail(oldEmail)
                    if (!targetUid.isNullOrBlank()) {
                        runCatching { grantVerifiedBadge(targetUid, effectiveRole) }
                    }
                }
                return Result.success(Unit)
            }

            val suspended = oldSnap.getBoolean("suspended") == true
            val photoUrl = oldSnap.getString("photoUrl").orEmpty()
            val payload = mutableMapOf<String, Any>(
                "email" to newEmail,
                "displayName" to cleanName,
                "phone" to cleanPhone,
                "photoUrl" to photoUrl,
                "role" to effectiveRole,
                "suspended" to suspended,
                "accountCreated" to false,
                "addedByUid" to ownerUid,
                "createdAt" to (oldSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("admins").document(newEmail).set(payload).await()
            syncApprovedEmailHash(newEmail, active = !suspended)
            oldRef.delete().await()
            db.collection("approvedAdminEmails").document(sha256Hex(oldEmail)).delete().await()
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
            syncApprovedEmailHash(email, active = !suspended)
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
                    runCatching {
                        writeAdminAuditLog(
                            action = "ADMIN_SUSPENDED",
                            targetEmail = email,
                            targetName = email.substringBefore("@"),
                            details = "أوقف المالك حساب الأدمن مؤقتاً وسحب شارة التوثيق"
                        )
                    }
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

    suspend fun countOpenThreadsAssignedTo(adminUid: String?): Int {
        val cleanUid = adminUid?.trim().orEmpty()
        if (cleanUid.isEmpty()) return 0
        return try {
            val snap = db.collection("supportThreads")
                .whereEqualTo("assignedAdminUid", cleanUid)
                .get()
                .await()
            snap.documents.count { it.getString("status") != "CLOSED" }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Owner-only revocation of an approved admin:
     * 1) Calls Cloud Function `revokeAdminRole` when deployed (clears custom claims + revokes refresh tokens).
     * 2) Falls back cleanly to direct Firestore revocation (enforced by Primary Owner security rules)
     *    so revocation, conversation reassignment, badge removal, and audit logging work immediately.
     * Never deletes support threads or messages.
     */
    suspend fun removeAdmin(
        rawEmail: String,
        reassignToUid: String? = null,
        reassignToName: String? = null
    ): Result<Int> {
        val email = rawEmail.trim().lowercase()
        val path = "admins/$email"
        return try {
            requirePrimaryOwner()
            require(email != PRIMARY_OWNER_EMAIL.lowercase()) { "لا يمكن إلغاء حساب المالك الأساسي" }

            val cleanTargetReassignUid = reassignToUid?.trim().orEmpty()
            val cleanTargetReassignName = if (cleanTargetReassignUid.isNotEmpty()) {
                reassignToName?.trim()?.take(80).orEmpty().ifBlank { "أدمن" }
            } else ""

            // Try server-side Cloud Function first to clear custom claims & revoke active refresh tokens
            val cfResult = tryInvokeRevokeAdminFunction(email, cleanTargetReassignUid, cleanTargetReassignName)
            if (cfResult != null) {
                return Result.success(cfResult)
            }

            // Direct Owner-authenticated Firestore fallback (also handles immediate UI revocation)
            val adminRef = db.collection("admins").document(email)
            val existing = adminRef.get().await()
            val displayName = existing.getString("displayName")?.takeIf { it.isNotBlank() }
                ?: email.substringBefore("@")
            val activatedUid = existing.getString("activatedUid")?.takeIf { it.isNotBlank() }

            val matchingReqs = runCatching {
                db.collection("adminRequests").whereEqualTo("email", email).get().await().documents
            }.getOrDefault(emptyList()).toMutableList()
            val targetUid = activatedUid ?: matchingReqs.firstOrNull()?.id
            if (!targetUid.isNullOrBlank() && matchingReqs.none { it.id == targetUid }) {
                runCatching {
                    val directReq = db.collection("adminRequests").document(targetUid).get().await()
                    if (directReq.exists()) matchingReqs.add(directReq)
                }
            }

            val safeReassignUid = if (cleanTargetReassignUid.isNotEmpty() && cleanTargetReassignUid != targetUid) {
                cleanTargetReassignUid
            } else ""
            val safeReassignName = if (safeReassignUid.isNotEmpty()) cleanTargetReassignName else ""

            var reassignedCount = 0
            if (!targetUid.isNullOrBlank()) {
                val assignedThreads = runCatching {
                    db.collection("supportThreads")
                        .whereEqualTo("assignedAdminUid", targetUid)
                        .get()
                        .await()
                        .documents
                        .filter { it.getString("status") != "CLOSED" }
                }.getOrDefault(emptyList())

                for (chunk in assignedThreads.chunked(400)) {
                    val batch = db.batch()
                    for (doc in chunk) {
                        batch.update(
                            doc.reference,
                            mapOf(
                                "assignedAdminUid" to safeReassignUid,
                                "assignedAdminName" to safeReassignName,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                    reassignedCount += chunk.size
                }
            }

            val revokeBatch = db.batch()
            if (existing.exists()) revokeBatch.delete(adminRef)
            revokeBatch.delete(db.collection("approvedAdminEmails").document(sha256Hex(email)))
            if (!targetUid.isNullOrBlank()) {
                revokeBatch.delete(db.collection("verifiedAdmins").document(targetUid))
                revokeBatch.delete(db.collection("adminProfiles").document(targetUid))
            }
            for (reqDoc in matchingReqs) {
                revokeBatch.delete(reqDoc.reference)
            }
            revokeBatch.commit().await()

            val reassignSummary = if (safeReassignUid.isNotEmpty()) {
                "نقل $reassignedCount محادثة مفتوحة إلى $safeReassignName"
            } else {
                "نقل $reassignedCount محادثة مفتوحة إلى قائمة غير معيّنة"
            }
            runCatching {
                writeAdminAuditLog(
                    action = "ADMIN_REVOKED",
                    targetEmail = email,
                    targetName = displayName,
                    details = "ألغى المالك صلاحية الأدمن وسحب التوثيق ($reassignSummary)"
                )
            }
            Result.success(reassignedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Permanently removes a non-approved admin waitlist request document (Owner only).
     */
    suspend fun deleteAdminRequest(userId: String): Result<Unit> {
        val cleanUid = userId.trim()
        val path = "adminRequests/$cleanUid"
        return try {
            requirePrimaryOwner()
            require(cleanUid.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) { "Invalid userId" }
            db.collection("adminRequests").document(cleanUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Restores the signed-in admin or Primary Owner's saved name & phone from Firestore
     * so they never have to re-enter it on subsequent sign-ins or reinstalls.
     */
    suspend fun fetchOwnAdminProfile(): Pair<String, String>? {
        val user = auth.currentUser ?: return null
        val uid = user.uid
        val email = user.email?.trim()?.lowercase().orEmpty()
        var foundName = ""
        var foundPhone = ""

        runCatching {
            val ref = db.collection("adminProfiles").document(uid)
            val snap = runCatching { ref.get(Source.SERVER).await() }
                .getOrElse { ref.get().await() }
            if (snap.exists()) {
                foundName = snap.getString("displayName")?.trim().orEmpty()
                foundPhone = snap.getString("phone")?.trim().orEmpty()
            }
        }

        if ((foundName.length < 2 || foundPhone.length < 7) &&
            email.isNotEmpty() &&
            email != PRIMARY_OWNER_EMAIL.lowercase()
        ) {
            runCatching {
                val snap = db.collection("admins").document(email).get().await()
                if (snap.exists()) {
                    if (foundName.length < 2) foundName = snap.getString("displayName")?.trim().orEmpty()
                    if (foundPhone.length < 7) foundPhone = snap.getString("phone")?.trim().orEmpty()
                }
            }
        }

        if (foundName.length < 2 || foundPhone.length < 7) {
            runCatching {
                val snap = db.collection("adminRequests").document(uid).get().await()
                if (snap.exists()) {
                    if (foundName.length < 2) foundName = snap.getString("displayName")?.trim().orEmpty()
                    if (foundPhone.length < 7) foundPhone = snap.getString("phone")?.trim().orEmpty()
                }
            }
        }

        return if (foundName.isNotBlank() || foundPhone.isNotBlank()) {
            foundName to foundPhone
        } else null
    }

    /**
     * Persists the signed-in admin or Primary Owner's name & phone to Firestore /adminProfiles/{uid}.
     */
    suspend fun saveOwnAdminProfile(fullName: String, phoneE164: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("غير مسجّل الدخول"))
        val uid = user.uid
        val email = user.email?.trim()?.lowercase().orEmpty()
        val cleanName = fullName.trim().take(80)
        val cleanPhone = phoneE164.trim().take(24)
        val path = "adminProfiles/$uid"
        return try {
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "displayName" to cleanName,
                "phone" to cleanPhone,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (email.isNotEmpty()) {
                payload["email"] = email.take(160)
            }
            val ref = db.collection("adminProfiles").document(uid)
            val snap = runCatching { ref.get().await() }.getOrNull()
            if (snap?.exists() == true) {
                ref.update(
                    mapOf(
                        "displayName" to cleanName,
                        "phone" to cleanPhone,
                        "email" to email.take(160),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(payload).await()
            }
            // Best-effort sync displayName on admins/{email} for co-admins
            if (email.isNotEmpty() && email != PRIMARY_OWNER_EMAIL.lowercase()) {
                runCatching {
                    val adminRef = db.collection("admins").document(email)
                    val adminSnap = adminRef.get().await()
                    if (adminSnap.exists() && adminSnap.getBoolean("suspended") != true) {
                        adminRef.update(
                            mapOf(
                                "accountCreated" to true,
                                "activatedUid" to uid,
                                "displayName" to cleanName,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun tryInvokeRevokeAdminFunction(
        email: String,
        reassignToUid: String,
        reassignToName: String
    ): Int? = try {
        val functions = com.google.firebase.functions.FirebaseFunctions.getInstance()
        val payload = hashMapOf<String, Any>(
            "email" to email,
            "reassignToUid" to reassignToUid,
            "reassignToName" to reassignToName
        )
        val result = functions.getHttpsCallable("revokeAdminRole").call(payload).await()
        val map = result.data as? Map<*, *>
        if (map?.get("ok") == true) {
            (map["reassignedCount"] as? Number)?.toInt() ?: 0
        } else {
            null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Cloud Functions may not be deployed yet — allow direct Firestore owner revocation
        null
    }

    private suspend fun writeAdminAuditLog(
        action: String,
        targetEmail: String,
        targetName: String,
        details: String
    ) {
        val owner = auth.currentUser ?: return
        val randHex = java.util.UUID.randomUUID().toString().replace("-", "").take(24).lowercase()
        val logId = "log_$randHex"
        val revId = "rev_$randHex"
        db.collection("securityAuditLogs").document(logId).set(
            mapOf(
                "action" to action,
                "requestId" to revId,
                "targetEmail" to targetEmail.trim().lowercase(),
                "targetName" to targetName.trim().take(80),
                "actorUid" to owner.uid,
                "actorEmail" to owner.email.orEmpty().trim().lowercase(),
                "actorRole" to "OWNER",
                "details" to details.take(300),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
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
     * Streams the privacy-safe public verified-admin role map (`uid -> OWNER | MANAGER | ADMIN`)
     * in real time. Only the Primary Owner (or Manager for ADMIN) can write `/verifiedAdmins`.
     */
    fun observeVerifiedAdminRoles(): Flow<Map<String, String>> = flow {
        val path = "verifiedAdmins"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    buildMap {
                        snapshot.documents.forEach { doc ->
                            val role = doc.getString("role")?.trim()?.uppercase().orEmpty()
                            if (role == "OWNER" || role == "MANAGER" || role == "ADMIN") {
                                put(doc.id, role)
                            }
                        }
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(emptyMap())
                }
        )
    }

    /**
     * Streams the privacy-safe public verified-admin UID set in real time.
     * Only the Primary Owner can create/update/delete documents in /verifiedAdmins.
     */
    fun observeVerifiedAdminUids(): Flow<Set<String>> =
        observeVerifiedAdminRoles().map { it.keys }

    suspend fun grantVerifiedBadge(userId: String, role: String = "ADMIN"): Result<Unit> {
        val cleanUid = userId.trim()
        val safeRole = when (role.trim().uppercase()) {
            "OWNER" -> "OWNER"
            AdminMemberDoc.ROLE_MANAGER -> AdminMemberDoc.ROLE_MANAGER
            else -> AdminMemberDoc.ROLE_ADMIN
        }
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
     * Reconciles /verifiedAdmins with adminRequests so pre-existing approved admins/managers
     * receive the blue badge matching their role and any rejected/suspended/pending accounts have it removed.
     */
    suspend fun syncVerifiedBadgesWithRequests(requests: List<AdminRequestDoc>) {
        val ownerUid = runCatching { requirePrimaryOwner() }.getOrNull() ?: return
        val existingSnap = runCatching { db.collection("verifiedAdmins").get().await() }.getOrNull() ?: return
        val existingRoles = existingSnap.documents.associate { it.id to it.getString("role").orEmpty().uppercase() }
        val adminsSnap = runCatching { db.collection("admins").get().await() }.getOrNull()
        val adminRoleByEmail = adminsSnap?.documents?.associate { doc ->
            doc.id.trim().lowercase() to if (doc.getString("role").equals(AdminMemberDoc.ROLE_MANAGER, ignoreCase = true)) {
                AdminMemberDoc.ROLE_MANAGER
            } else {
                AdminMemberDoc.ROLE_ADMIN
            }
        }.orEmpty()
        for (req in requests) {
            val uid = req.userId.trim()
            if (uid.isBlank() || uid == ownerUid) continue
            val isApproved = req.status.equals("APPROVED", ignoreCase = true)
            val desiredRole = adminRoleByEmail[req.email.trim().lowercase()]
                ?: existingRoles[uid]?.takeIf { it == AdminMemberDoc.ROLE_MANAGER || it == AdminMemberDoc.ROLE_ADMIN }
                ?: AdminMemberDoc.ROLE_ADMIN
            if (isApproved && existingRoles[uid] != desiredRole) {
                runCatching { grantVerifiedBadge(uid, desiredRole) }
            } else if (!isApproved && uid in existingRoles) {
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

    suspend fun approveAdminRequest(
        request: AdminRequestDoc,
        role: String = AdminMemberDoc.ROLE_ADMIN
    ): Result<Unit> {
        val path = "adminRequests/${request.userId}"
        return try {
            requirePrimaryOwner()
            val safeRole = if (role.equals(AdminMemberDoc.ROLE_MANAGER, ignoreCase = true)) {
                AdminMemberDoc.ROLE_MANAGER
            } else {
                AdminMemberDoc.ROLE_ADMIN
            }
            val addResult = addOrUpdateAdmin(
                displayName = request.displayName,
                rawEmail = request.email,
                rawPhone = request.phone,
                photoUrl = request.photoUrl,
                suspended = false,
                role = safeRole,
                updateRole = (safeRole == AdminMemberDoc.ROLE_MANAGER)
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
            grantVerifiedBadge(request.userId, safeRole)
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
        private val INVISIBLE_BLANK_REGEX = Regex(
            "[\\p{Z}\\p{Cc}\\p{Cf}\\u061C\\u180E\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F\\u2800\\u3164\\uFEFF]+"
        )

        /**
         * Returns trimmed message text (max 1000 chars), or empty string if the input
         * contains only spaces, newlines, tabs, or invisible Unicode blank characters.
         */
        fun sanitizeSupportText(raw: String): String {
            val trimmed = raw.trim()
            val visibleOnly = INVISIBLE_BLANK_REGEX.replace(trimmed, "")
            return if (visibleOnly.isEmpty()) "" else trimmed.take(1000)
        }

        fun sha256Hex(raw: String): String {
            val normalized = raw.trim().lowercase()
            val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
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
