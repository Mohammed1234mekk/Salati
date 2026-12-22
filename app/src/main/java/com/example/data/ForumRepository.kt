package com.example.data

import android.content.Context
import android.net.Uri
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class ForumPostDoc(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val text: String = "",
    val mediaKind: String = "NONE",
    val mediaPreviewBase64: String? = null,
    val mediaFileName: String? = null,
    val videoUrl: String? = null,
    val createdAt: Timestamp? = null
)

data class LocalForumPost(
    val id: String,
    val authorName: String,
    val text: String,
    val mediaKind: String = "NONE",
    val mediaFileName: String? = null,
    val videoUrl: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

/**
 * Cloud Firestore repository for the Salati community forum (/forumPosts).
 * Publicly readable by all users; publishing and deletion are restricted strictly
 * to verified admins (owner or owner-appointed co-admins) via Firestore rules.
 */
class ForumRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    fun observePosts(): Flow<List<ForumPostDoc>> = flow {
        val path = COLLECTION_PATH
        emitAll(
            db.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            ForumPostDoc::class.java,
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
                    if (toLog != null) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun publishPost(
        text: String,
        mediaKind: String,
        mediaPreviewBase64: String? = null,
        mediaFileName: String? = null,
        videoUrl: String? = null
    ): Result<Unit> {
        var path = COLLECTION_PATH
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("تسجيل دخول المشرف مطلوب للنشر في المنتدى")

            val safeText = text.trim().take(2000)
            val safeKind = mediaKind.takeIf { it in ALLOWED_MEDIA_KINDS } ?: "NONE"
            val cleanUrl = videoUrl?.trim().orEmpty()
            if (cleanUrl.isNotEmpty() && !isSafeHttpsVideoUrl(cleanUrl)) {
                throw IllegalArgumentException("رابط الفيديو يجب أن يبدأ بـ https:// ويكون صحيحاً")
            }

            val hasImage = safeKind == "IMAGE" && !mediaPreviewBase64.isNullOrBlank()
            val hasVideo = safeKind == "VIDEO" && (cleanUrl.isNotEmpty() || !mediaFileName.isNullOrBlank())
            require(safeText.isNotEmpty() || hasImage || hasVideo || cleanUrl.isNotEmpty()) {
                "اكتب نصاً أو أرفق صورة أو فيديو قبل النشر"
            }

            val postId = "p_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val docRef = db.collection(COLLECTION_PATH).document(postId)
            path = docRef.path

            val safeAuthorName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: "إدارة صلاتي").take(80)

            val payload = mutableMapOf<String, Any>(
                "authorId" to user.uid,
                "authorName" to safeAuthorName,
                "text" to safeText,
                "mediaKind" to safeKind,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (!mediaPreviewBase64.isNullOrBlank() && mediaPreviewBase64.length <= 260_000) {
                payload["mediaPreviewBase64"] = mediaPreviewBase64
            }
            if (!mediaFileName.isNullOrBlank()) {
                payload["mediaFileName"] = mediaFileName.take(120)
            }
            if (cleanUrl.isNotEmpty()) {
                payload["videoUrl"] = cleanUrl.take(500)
            }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> {
        val path = "$COLLECTION_PATH/$postId"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("تسجيل دخول المشرف مطلوب لحذف المنشور")
            require(postId.matches(Regex("^[a-zA-Z0-9_-]{1,128}$"))) { "معرف منشور غير صالح" }
            db.collection(COLLECTION_PATH).document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_PATH = "forumPosts"
        private const val LOCAL_POSTS_FILE = "forum_posts.json"
        private const val LOCAL_MEDIA_DIR = "forum_media"
        private val ALLOWED_MEDIA_KINDS = setOf("NONE", "IMAGE", "VIDEO")
        private val HTTPS_URL_REGEX = Regex("^https://[^\\s]+\\.[^\\s]+$")

        fun isSafeHttpsVideoUrl(rawUrl: String): Boolean {
            val trimmed = rawUrl.trim()
            if (trimmed.length > 500 || !HTTPS_URL_REGEX.matches(trimmed)) return false
            val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
            return parsed.scheme.equals("https", ignoreCase = true) && !parsed.host.isNullOrBlank()
        }

        suspend fun copyUriToForumMedia(context: Context, uri: Uri, forceVideo: Boolean): File? =
            withContext(Dispatchers.IO) {
                try {
                    val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
                    val isVideo = forceVideo || mime.startsWith("video/")
                    val ext = when {
                        mime.contains("mp4") -> "mp4"
                        mime.contains("webm") -> "webm"
                        mime.contains("png") -> "png"
                        mime.contains("webp") -> "webp"
                        isVideo -> "mp4"
                        else -> "jpg"
                    }
                    val dir = File(context.filesDir, LOCAL_MEDIA_DIR).apply { if (!exists()) mkdirs() }
                    val fileName = "forum_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$ext"
                    val outFile = File(dir, fileName)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output)
                        }
                    } ?: return@withContext null
                    outFile
                } catch (_: Exception) {
                    null
                }
            }

        /**
         * Safely resolves a filename strictly inside app-private forum_media/ directory
         * to prevent path traversal attacks.
         */
        fun resolveForumMediaFile(context: Context, rawFileName: String?): File? {
            val safeName = rawFileName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            if (safeName.contains('/') || safeName.contains('\\') || safeName.contains("..")) {
                return null
            }
            return try {
                val baseDir = File(context.filesDir, LOCAL_MEDIA_DIR).canonicalFile
                val candidate = File(baseDir, safeName).canonicalFile
                val basePrefix = baseDir.path + File.separator
                if (candidate.path.startsWith(basePrefix) && candidate.exists() && candidate.isFile) {
                    candidate
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }

        suspend fun loadLocalPosts(context: Context): List<LocalForumPost> =
            withContext(Dispatchers.IO) {
                val file = File(context.filesDir, LOCAL_POSTS_FILE)
                if (!file.exists()) return@withContext emptyList()
                return@withContext try {
                    val arr = JSONArray(file.readText())
                    buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            add(
                                LocalForumPost(
                                    id = obj.getString("id"),
                                    authorName = obj.optString("authorName", "إدارة صلاتي"),
                                    text = obj.optString("text", ""),
                                    mediaKind = obj.optString("mediaKind", "NONE"),
                                    mediaFileName = obj.optString("mediaFileName").takeIf { it.isNotBlank() },
                                    videoUrl = obj.optString("videoUrl").takeIf { it.isNotBlank() },
                                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                                )
                            )
                        }
                    }.sortedByDescending { it.createdAtMillis }
                } catch (_: Exception) {
                    emptyList()
                }
            }

        suspend fun saveLocalPosts(context: Context, items: List<LocalForumPost>) =
            withContext(Dispatchers.IO) {
                try {
                    val arr = JSONArray()
                    items.sortedByDescending { it.createdAtMillis }.take(100).forEach { post ->
                        arr.put(
                            JSONObject().apply {
                                put("id", post.id)
                                put("authorName", post.authorName)
                                put("text", post.text)
                                put("mediaKind", post.mediaKind)
                                put("mediaFileName", post.mediaFileName ?: "")
                                put("videoUrl", post.videoUrl ?: "")
                                put("createdAtMillis", post.createdAtMillis)
                            }
                        )
                    }
                    File(context.filesDir, LOCAL_POSTS_FILE).writeText(arr.toString())
                } catch (_: Exception) {
                }
            }

        suspend fun deleteLocalPostAndMedia(context: Context, post: LocalForumPost) =
            withContext(Dispatchers.IO) {
                val current = loadLocalPosts(context).filterNot { it.id == post.id }
                saveLocalPosts(context, current)
                resolveForumMediaFile(context, post.mediaFileName)?.let { file ->
                    runCatching { file.delete() }
                }
            }
    }
}
