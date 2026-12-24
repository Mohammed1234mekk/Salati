package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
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
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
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
import java.util.Locale
import java.util.UUID

enum class ForumUrlKind {
    DIRECT_VIDEO,
    EXTERNAL_LINK,
    INVALID
}

data class UploadedForumMedia(
    val downloadUrl: String,
    val storagePath: String
)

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
    val mediaUrl: String? = null,
    val mediaStoragePath: String? = null,
    val thumbnailUrl: String? = null,
    val videoDurationMs: Long = 0L,
    val linkUrl: String? = null,
    val linkTitle: String? = null,
    val createdAt: Timestamp? = null
)

data class LocalForumPost(
    val id: String,
    val authorName: String,
    val text: String,
    val mediaKind: String = "NONE",
    val mediaFileName: String? = null,
    val videoUrl: String? = null,
    val videoDurationMs: Long = 0L,
    val linkUrl: String? = null,
    val linkTitle: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

/**
 * Cloud Firestore + Firebase Storage repository for the Salati community forum (/forumPosts).
 * Publicly readable by all users; publishing, uploading, and deletion are restricted strictly
 * to verified admins (owner or owner-appointed co-admins) via Firestore & Storage rules.
 *
 * Legacy fields (`mediaPreviewBase64`, `mediaFileName`, `videoUrl`) remain supported so older
 * posts continue rendering cleanly without losing any data.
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

    suspend fun uploadMediaToStorage(
        file: File,
        isVideo: Boolean,
        isThumbnail: Boolean = false,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedForumMedia> {
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("تسجيل دخول المشرف مطلوب لرفع الملفات")
            val ext = file.extension.lowercase().ifBlank { if (isVideo) "mp4" else "jpg" }
            val folder = when {
                isThumbnail -> "forum/thumbnails"
                isVideo -> "forum/videos"
                else -> "forum/images"
            }
            val contentType = when {
                isVideo && ext == "webm" -> "video/webm"
                isVideo && ext == "mov" -> "video/quicktime"
                isVideo -> "video/mp4"
                ext == "png" -> "image/png"
                ext == "webp" -> "image/webp"
                else -> "image/jpeg"
            }
            val storagePath = "$folder/${user.uid}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext"
            val storageRef = Firebase.storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType(contentType)
                .build()

            val uploadTask = storageRef.putFile(Uri.fromFile(file), metadata)
            uploadTask.addOnProgressListener { snap ->
                val total = snap.totalByteCount
                if (total > 0L) {
                    val pct = (snap.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    onProgress(pct)
                }
            }
            uploadTask.await()
            val downloadUrl = storageRef.downloadUrl.await().toString()
            onProgress(1f)
            Result.success(UploadedForumMedia(downloadUrl = downloadUrl, storagePath = storagePath))
        } catch (e: CancellationException) {
            throw e
        } catch (e: StorageException) {
            val friendly = when (e.errorCode) {
                StorageException.ERROR_BUCKET_NOT_FOUND,
                StorageException.ERROR_PROJECT_NOT_FOUND,
                StorageException.ERROR_OBJECT_NOT_FOUND ->
                    "لم يتم تفعيل Firebase Storage في لوحة Firebase بعد. يرجى تفعيله ثم إعادة المحاولة."
                StorageException.ERROR_NOT_AUTHENTICATED,
                StorageException.ERROR_NOT_AUTHORIZED ->
                    "لا تملك صلاحية الرفع إلى Firebase Storage. تأكد من صلاحية الأدمن ونشر قواعد Storage."
                StorageException.ERROR_QUOTA_EXCEEDED ->
                    "تم تجاوز المساحة المتاحة في Firebase Storage."
                StorageException.ERROR_RETRY_LIMIT_EXCEEDED ->
                    "انقطع الاتصال أثناء الرفع. تحقق من الإنترنت وأعد المحاولة."
                else -> e.localizedMessage ?: "تعذّر رفع الملف إلى السحابة. أعد المحاولة."
            }
            Result.failure(IllegalStateException(friendly, e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteStoragePathIfPresent(storagePath: String?) {
        val clean = storagePath?.trim().orEmpty()
        if (!clean.startsWith("forum/")) return
        runCatching {
            Firebase.storage.reference.child(clean).delete().await()
        }
    }

    suspend fun publishPost(
        text: String,
        mediaKind: String,
        mediaPreviewBase64: String? = null,
        mediaFileName: String? = null,
        videoUrl: String? = null,
        mediaUrl: String? = null,
        mediaStoragePath: String? = null,
        thumbnailUrl: String? = null,
        videoDurationMs: Long = 0L,
        linkUrl: String? = null,
        linkTitle: String? = null
    ): Result<Unit> {
        var path = COLLECTION_PATH
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("تسجيل دخول المشرف مطلوب للنشر في المنتدى")

            val safeText = text.trim().take(2000)
            val safeKind = mediaKind.takeIf { it in ALLOWED_MEDIA_KINDS } ?: "NONE"
            val cleanVideoUrl = videoUrl?.trim().orEmpty()
            val cleanMediaUrl = mediaUrl?.trim().orEmpty()
            val cleanThumbUrl = thumbnailUrl?.trim().orEmpty()
            val cleanLinkUrl = linkUrl?.trim().orEmpty()
            val cleanLinkTitle = linkTitle?.trim()?.take(120).orEmpty()
            val cleanStoragePath = mediaStoragePath?.trim().orEmpty()

            if (cleanVideoUrl.isNotEmpty() && !isValidHttpsUrl(cleanVideoUrl)) {
                throw IllegalArgumentException("رابط الفيديو يجب أن يبدأ بـ https:// ويكون صحيحاً")
            }
            if (cleanMediaUrl.isNotEmpty() && !isValidHttpsUrl(cleanMediaUrl, maxLen = 1000)) {
                throw IllegalArgumentException("رابط الوسائط غير صحيح")
            }
            if (cleanThumbUrl.isNotEmpty() && !isValidHttpsUrl(cleanThumbUrl, maxLen = 1000)) {
                throw IllegalArgumentException("رابط الصورة المصغرة غير صحيح")
            }
            if (cleanLinkUrl.isNotEmpty() && !isValidHttpsUrl(cleanLinkUrl)) {
                throw IllegalArgumentException("الرابط الخارجي يجب أن يبدأ بـ https:// ويكون صحيحاً")
            }

            val hasAnyMedia = safeKind != "NONE" ||
                cleanMediaUrl.isNotEmpty() ||
                cleanVideoUrl.isNotEmpty() ||
                cleanLinkUrl.isNotEmpty() ||
                !mediaPreviewBase64.isNullOrBlank()
            require(safeText.isNotEmpty() || hasAnyMedia) {
                "اكتب نصاً أو أرفق صورة أو فيديو أو رابطاً قبل النشر"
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
            if (cleanVideoUrl.isNotEmpty()) {
                payload["videoUrl"] = cleanVideoUrl.take(500)
            }
            if (cleanMediaUrl.isNotEmpty()) {
                payload["mediaUrl"] = cleanMediaUrl.take(1000)
            }
            if (cleanStoragePath.startsWith("forum/")) {
                payload["mediaStoragePath"] = cleanStoragePath.take(300)
            }
            if (cleanThumbUrl.isNotEmpty()) {
                payload["thumbnailUrl"] = cleanThumbUrl.take(1000)
            }
            if (videoDurationMs > 0L) {
                payload["videoDurationMs"] = videoDurationMs.coerceIn(0L, 86_400_000L)
            }
            if (cleanLinkUrl.isNotEmpty()) {
                payload["linkUrl"] = cleanLinkUrl.take(500)
            }
            if (cleanLinkTitle.isNotEmpty()) {
                payload["linkTitle"] = cleanLinkTitle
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

    suspend fun deletePost(postId: String, mediaStoragePath: String? = null): Result<Unit> {
        val path = "$COLLECTION_PATH/$postId"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("تسجيل دخول المشرف مطلوب لحذف المنشور")
            require(postId.matches(Regex("^[a-zA-Z0-9_-]{1,128}$"))) { "معرف منشور غير صالح" }
            db.collection(COLLECTION_PATH).document(postId).delete().await()
            deleteStoragePathIfPresent(mediaStoragePath)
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
        private const val CAMERA_CACHE_DIR = "forum_camera"
        private val ALLOWED_MEDIA_KINDS = setOf("NONE", "IMAGE", "VIDEO", "LINK")
        private val HTTPS_URL_REGEX = Regex("^https://[^\\s]+\\.[^\\s]+$")
        private val DIRECT_VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "m3u8", "mkv", "3gp")

        fun isValidHttpsUrl(rawUrl: String, maxLen: Int = 500): Boolean {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty() || trimmed.length > maxLen || !HTTPS_URL_REGEX.matches(trimmed)) {
                return false
            }
            val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
            val host = parsed.host.orEmpty()
            return parsed.scheme.equals("https", ignoreCase = true) && host.contains('.') && host.length >= 4
        }

        fun isSafeHttpsVideoUrl(rawUrl: String): Boolean = isValidHttpsUrl(rawUrl)

        /**
         * Strictly separates direct playable video files/streams (.mp4, .webm, .mov, .m3u8, etc.)
         * from ordinary external webpage links (websites, articles, YouTube/Facebook pages, etc.).
         */
        fun classifyUrl(rawUrl: String): ForumUrlKind {
            val trimmed = rawUrl.trim()
            if (!isValidHttpsUrl(trimmed, maxLen = 1000)) return ForumUrlKind.INVALID
            val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return ForumUrlKind.INVALID
            val pathLower = parsed.encodedPath.orEmpty().lowercase(Locale.ROOT)
            val ext = pathLower.substringAfterLast('/', "").substringAfterLast('.', "")
            val isFirebaseVideo = parsed.host.orEmpty().contains("firebasestorage.googleapis.com") &&
                (pathLower.contains("/forum%2fvideos%2f") || pathLower.contains("/forum/videos/"))
            return if (ext in DIRECT_VIDEO_EXTENSIONS || isFirebaseVideo) {
                ForumUrlKind.DIRECT_VIDEO
            } else {
                ForumUrlKind.EXTERNAL_LINK
            }
        }

        fun extractHostLabel(rawUrl: String): String {
            val host = runCatching { Uri.parse(rawUrl.trim()).host.orEmpty() }.getOrDefault("")
            return host.removePrefix("www.").ifBlank { rawUrl.trim() }
        }

        fun formatDurationMs(durationMs: Long): String {
            if (durationMs <= 0L) return ""
            val totalSec = durationMs / 1000L
            val hrs = totalSec / 3600L
            val mins = (totalSec % 3600L) / 60L
            val secs = totalSec % 60L
            return if (hrs > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
            } else {
                String.format(Locale.US, "%d:%02d", mins, secs)
            }
        }

        fun createCameraCaptureFile(context: Context): File {
            val dir = File(context.cacheDir, CAMERA_CACHE_DIR).apply { if (!exists()) mkdirs() }
            return File(dir, "cam_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        }

        suspend fun copyUriToForumMedia(context: Context, uri: Uri, forceVideo: Boolean): File? =
            withContext(Dispatchers.IO) {
                try {
                    val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
                    val isVideo = forceVideo || mime.startsWith("video/")
                    val ext = when {
                        mime.contains("mp4") -> "mp4"
                        mime.contains("webm") -> "webm"
                        mime.contains("quicktime") -> "mov"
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

        suspend fun prepareCompressedImageForUpload(source: File, maxDimensionPx: Int = 1600): File? =
            withContext(Dispatchers.IO) {
                try {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(source.absolutePath, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext source

                    var sampleSize = 1
                    var w = bounds.outWidth
                    var h = bounds.outHeight
                    while (w / 2 >= maxDimensionPx || h / 2 >= maxDimensionPx) {
                        w /= 2
                        h /= 2
                        sampleSize *= 2
                    }
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    val decoded = BitmapFactory.decodeFile(source.absolutePath, decodeOpts)
                        ?: return@withContext source

                    val scale = minOf(
                        1f,
                        maxDimensionPx.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
                    )
                    val scaled = if (scale < 1f) {
                        Bitmap.createScaledBitmap(
                            decoded,
                            (decoded.width * scale).toInt().coerceAtLeast(1),
                            (decoded.height * scale).toInt().coerceAtLeast(1),
                            true
                        )
                    } else {
                        decoded
                    }

                    val outFile = File(source.parentFile ?: source.absoluteFile.parentFile, "up_${UUID.randomUUID().toString().take(8)}.jpg")
                    FileOutputStream(outFile).use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                    if (scaled !== decoded) scaled.recycle()
                    decoded.recycle()
                    outFile
                } catch (_: Exception) {
                    source
                }
            }

        suspend fun extractVideoDurationMs(file: File): Long =
            withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                } catch (_: Exception) {
                    0L
                } finally {
                    runCatching { retriever.release() }
                }
            }

        suspend fun extractVideoThumbnailFile(context: Context, videoFile: File): File? =
            withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(videoFile.absolutePath)
                    val frame = retriever.getFrameAtTime(0) ?: return@withContext null
                    val dir = File(context.cacheDir, CAMERA_CACHE_DIR).apply { if (!exists()) mkdirs() }
                    val thumbFile = File(dir, "thumb_${UUID.randomUUID().toString().take(8)}.jpg")
                    FileOutputStream(thumbFile).use { out ->
                        frame.compress(Bitmap.CompressFormat.JPEG, 80, out)
                    }
                    frame.recycle()
                    thumbFile
                } catch (_: Exception) {
                    null
                } finally {
                    runCatching { retriever.release() }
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
                                    videoDurationMs = obj.optLong("videoDurationMs", 0L),
                                    linkUrl = obj.optString("linkUrl").takeIf { it.isNotBlank() },
                                    linkTitle = obj.optString("linkTitle").takeIf { it.isNotBlank() },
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
                                put("videoDurationMs", post.videoDurationMs)
                                put("linkUrl", post.linkUrl ?: "")
                                put("linkTitle", post.linkTitle ?: "")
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
