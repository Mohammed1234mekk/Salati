package com.example.admin

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.ForumPostDoc
import com.example.data.ForumRepository
import com.example.data.ForumUrlKind
import com.example.data.LocalForumPost
import com.example.data.PickedForumFile
import com.example.data.SupportChatRepository
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.WarmGoldGlow
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Publisher and manager for the Salati community forum inside «إدارة صلاتي».
 * Supports text, gallery photos, camera capture (FileProvider, zero storage permissions),
 * gallery videos with thumbnail & duration preview, Firebase Storage upload progress + retry,
 * and strict distinction between direct playable video URLs vs external web links.
 */
@Composable
fun AdminForumPanel(
    cloudRepository: ForumRepository?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isCloudMode = cloudRepository != null
    val timeFmt = remember { SimpleDateFormat("d MMM · h:mm a", Locale("ar")) }

    var postText by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var linkTitleInput by remember { mutableStateOf("") }
    var pickedMediaFile by remember { mutableStateOf<File?>(null) }
    var pickedForumFile by remember { mutableStateOf<PickedForumFile?>(null) }
    var pickedMediaKind by remember { mutableStateOf("NONE") }
    var pickedVideoDurationMs by remember { mutableLongStateOf(0L) }

    var isPreparingMedia by remember { mutableStateOf(false) }
    var isPublishing by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableFloatStateOf(0f) }
    var uploadStageLabel by remember { mutableStateOf("") }
    var canRetryUpload by remember { mutableStateOf(false) }
    var feedbackError by remember { mutableStateOf<String?>(null) }
    var feedbackSuccess by remember { mutableStateOf<String?>(null) }

    var cloudPosts by remember { mutableStateOf<List<ForumPostDoc>>(emptyList()) }
    var localPosts by remember { mutableStateOf<List<LocalForumPost>>(emptyList()) }
    var deleteTargetCloud by remember { mutableStateOf<ForumPostDoc?>(null) }
    var deleteTargetLocal by remember { mutableStateOf<LocalForumPost?>(null) }
    var previewVideoSource by remember { mutableStateOf<String?>(null) }

    val classifiedUrlKind = remember(urlInput) {
        val clean = urlInput.trim()
        if (clean.isEmpty()) null else ForumRepository.classifyUrl(clean)
    }

    LaunchedEffect(cloudRepository) {
        if (cloudRepository != null) {
            cloudRepository.observePosts()
                .catch { feedbackError = it.localizedMessage ?: "تعذّر تحميل منشورات المنتدى" }
                .collect { cloudPosts = it }
        } else {
            localPosts = ForumRepository.loadLocalPosts(context)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isPreparingMedia = true
            feedbackError = null
            feedbackSuccess = null
            canRetryUpload = false
            val file = ForumRepository.copyUriToForumMedia(context, uri, forceVideo = false)
            isPreparingMedia = false
            if (file != null) {
                pickedMediaFile = file
                pickedForumFile = null
                pickedMediaKind = "IMAGE"
                pickedVideoDurationMs = 0L
            } else {
                feedbackError = "تعذّر تجهيز الصورة"
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isPreparingMedia = true
            feedbackError = null
            feedbackSuccess = null
            canRetryUpload = false
            uploadStageLabel = "جاري تجهيز الملف..."
            try {
                val res = ForumRepository.copyUriToForumFile(context, uri)
                res.onSuccess { picked ->
                    val ext = picked.displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    if (ForumRepository.isVideoExtensionOrMime(ext, picked.mimeType)) {
                        pickedForumFile = null
                        pickedMediaFile = picked.file
                        pickedMediaKind = "VIDEO"
                        pickedVideoDurationMs = ForumRepository.extractVideoDurationMs(picked.file)
                    } else if (picked.mimeType.startsWith("image/") && ext in setOf("jpg", "jpeg", "png", "webp")) {
                        pickedForumFile = null
                        pickedMediaFile = picked.file
                        pickedMediaKind = "IMAGE"
                        pickedVideoDurationMs = 0L
                    } else {
                        pickedForumFile = picked
                        pickedMediaFile = picked.file
                        pickedMediaKind = "FILE"
                        pickedVideoDurationMs = 0L
                    }
                }.onFailure { err ->
                    Log.e("ForumUpload", "Failed preparing picked file: ${err.message}", err)
                    feedbackError = err.localizedMessage ?: "تعذّر تجهيز الملف المحدد"
                }
            } finally {
                isPreparingMedia = false
                uploadStageLabel = ""
            }
        }
    }

    val handlePublish: () -> Unit = {
        val cleanText = postText.trim()
        val cleanUrl = urlInput.trim()
        val cleanLinkTitle = linkTitleInput.trim()
        val mediaFile = pickedMediaFile
        val attachedFile = pickedForumFile
        val urlKind = if (cleanUrl.isNotEmpty()) ForumRepository.classifyUrl(cleanUrl) else null

        val effectiveKind = when {
            pickedMediaKind == "FILE" && attachedFile != null -> "FILE"
            pickedMediaKind == "IMAGE" && mediaFile != null -> "IMAGE"
            pickedMediaKind == "VIDEO" && mediaFile != null -> "VIDEO"
            urlKind == ForumUrlKind.DIRECT_VIDEO -> "VIDEO"
            urlKind == ForumUrlKind.EXTERNAL_LINK -> "LINK"
            else -> "NONE"
        }

        when {
            cleanText.isEmpty() && mediaFile == null && attachedFile == null && cleanUrl.isEmpty() ->
                feedbackError = "اكتب نصاً أو اختر صورة أو فيديو أو ملفاً أو رابطاً قبل النشر"
            cleanUrl.isNotEmpty() && urlKind == ForumUrlKind.INVALID ->
                feedbackError = "الرابط غير صحيح — يجب أن يبدأ بـ https:// ويحتوي على نطاق صالح"
            cloudRepository != null && runCatching { Firebase.auth.currentUser }.getOrNull() == null ->
                feedbackError = "يجب تسجيل الدخول أولاً لرفع الصور والملفات والنشر في المنتدى."
            else -> {
                feedbackError = null
                feedbackSuccess = null
                canRetryUpload = false
                isPublishing = true
                uploadProgress = 0f
                uploadStageLabel = "جاري تجهيز الملف..."

                scope.launch {
                    try {
                        if (cloudRepository != null) {
                            var uploadedMediaUrl: String? = null
                            var uploadedStoragePath: String? = null
                            var uploadedThumbUrl: String? = null
                            var uploadedFileUrl: String? = null
                            var legacyPreviewB64: String? = null
                            var usedImageFallback = false

                            // Upload attached photo, video, or document file to Firebase Storage
                            if (effectiveKind == "FILE" && attachedFile != null) {
                                uploadStageLabel = "جاري رفع الملف..."
                                val fileRes = cloudRepository.uploadFileToStorage(
                                    file = attachedFile.file,
                                    mimeType = attachedFile.mimeType,
                                    originalFileName = attachedFile.displayName,
                                    onProgress = { uploadProgress = it }
                                )
                                val uploaded = fileRes.getOrElse { err ->
                                    Log.e("ForumUpload", "Document upload failed: ${err.message}", err)
                                    canRetryUpload = true
                                    feedbackError = "فشل رفع الملف: ${err.localizedMessage ?: "تحقق من الاتصال وصلاحيات Firebase Storage"}"
                                    return@launch
                                }
                                uploadedFileUrl = uploaded.downloadUrl
                                uploadedStoragePath = uploaded.storagePath
                            } else if (mediaFile != null && effectiveKind == "VIDEO") {
                                uploadStageLabel = "جاري رفع الفيديو..."
                                val vidRes = cloudRepository.uploadMediaToStorage(
                                    file = mediaFile,
                                    isVideo = true,
                                    onProgress = { uploadProgress = it * 0.9f }
                                )
                                val uploaded = vidRes.getOrElse { err ->
                                    Log.e("ForumUpload", "Video upload failed: ${err.message}", err)
                                    canRetryUpload = true
                                    feedbackError = "فشل رفع الفيديو: ${err.localizedMessage ?: "تحقق من الاتصال وصلاحيات Firebase Storage"}"
                                    return@launch
                                }
                                uploadedMediaUrl = uploaded.downloadUrl
                                uploadedStoragePath = uploaded.storagePath

                                uploadStageLabel = "جاري رفع الصورة المصغرة..."
                                val thumbFile = ForumRepository.extractVideoThumbnailFile(context, mediaFile)
                                if (thumbFile != null) {
                                    cloudRepository.uploadMediaToStorage(
                                        file = thumbFile,
                                        isVideo = false,
                                        isThumbnail = true,
                                        onProgress = { uploadProgress = 0.9f + it * 0.1f }
                                    ).onSuccess { uploadedThumbUrl = it.downloadUrl }
                                        .onFailure { Log.w("ForumUpload", "Thumbnail upload skipped: ${it.message}") }
                                    runCatching { thumbFile.delete() }
                                }
                            } else if (mediaFile != null && effectiveKind == "IMAGE") {
                                uploadStageLabel = "جاري تجهيز الصورة..."
                                val prepared = ForumRepository.prepareCompressedImageForUpload(mediaFile) ?: mediaFile
                                uploadStageLabel = "جاري رفع الصورة..."
                                val upRes = cloudRepository.uploadMediaToStorage(
                                    file = prepared,
                                    isVideo = false,
                                    onProgress = { uploadProgress = it }
                                )
                                val uploaded = upRes.getOrNull()
                                if (uploaded != null) {
                                    uploadedMediaUrl = uploaded.downloadUrl
                                    uploadedStoragePath = uploaded.storagePath
                                } else {
                                    val storageErr = upRes.exceptionOrNull()
                                    Log.e("ForumUpload", "Image Storage upload failed, trying Firestore fallback: ${storageErr?.message}", storageErr)
                                    uploadStageLabel = "جاري ضغط الصورة وحفظها في قاعدة البيانات..."
                                    uploadProgress = 0.65f
                                    val b64 = ForumRepository.encodeCompressedImageBase64(prepared)
                                    if (b64.isNullOrBlank()) {
                                        if (prepared !== mediaFile) runCatching { prepared.delete() }
                                        canRetryUpload = true
                                        feedbackError = "فشل رفع الصورة: ${storageErr?.localizedMessage ?: "تعذّر ضغط الصورة أو رفعها"}"
                                        return@launch
                                    }
                                    legacyPreviewB64 = b64
                                    usedImageFallback = true
                                    uploadProgress = 0.9f
                                }
                                if (prepared !== mediaFile) runCatching { prepared.delete() }
                            }

                            uploadStageLabel = "جاري حفظ المنشور في المنتدى..."
                            val directVideoUrlParam = if (urlKind == ForumUrlKind.DIRECT_VIDEO) cleanUrl else null
                            val externalLinkUrlParam = if (urlKind == ForumUrlKind.EXTERNAL_LINK) cleanUrl else null

                            cloudRepository.publishPost(
                                text = cleanText,
                                mediaKind = effectiveKind,
                                mediaPreviewBase64 = legacyPreviewB64,
                                mediaFileName = null,
                                videoUrl = directVideoUrlParam,
                                mediaUrl = uploadedMediaUrl,
                                mediaStoragePath = uploadedStoragePath,
                                thumbnailUrl = uploadedThumbUrl,
                                videoDurationMs = if (effectiveKind == "VIDEO") pickedVideoDurationMs else 0L,
                                linkUrl = externalLinkUrlParam,
                                linkTitle = if (externalLinkUrlParam != null) cleanLinkTitle.ifBlank { null } else null,
                                fileUrl = uploadedFileUrl,
                                fileName = attachedFile?.takeIf { effectiveKind == "FILE" }?.displayName,
                                fileMimeType = attachedFile?.takeIf { effectiveKind == "FILE" }?.mimeType,
                                fileSizeBytes = attachedFile?.takeIf { effectiveKind == "FILE" }?.sizeBytes ?: 0L
                            ).onSuccess {
                                postText = ""
                                urlInput = ""
                                linkTitleInput = ""
                                pickedMediaFile = null
                                pickedForumFile = null
                                pickedMediaKind = "NONE"
                                pickedVideoDurationMs = 0L
                                uploadProgress = 0f
                                feedbackSuccess = if (usedImageFallback) {
                                    "اكتمل الرفع بنجاح — تم نشر الصورة للجميع (نسخة مضغوطة عبر قاعدة البيانات لتعذّر الوصول إلى Storage)"
                                } else {
                                    "اكتمل الرفع بنجاح — تم النشر في المنتدى للجميع"
                                }
                            }.onFailure { err ->
                                Log.e("ForumUpload", "Firestore publishPost failed: ${err.message}", err)
                                canRetryUpload = mediaFile != null || attachedFile != null
                                feedbackError = "فشل حفظ المنشور: ${err.localizedMessage ?: "أعد المحاولة"}"
                            }
                        } else {
                            val newPost = LocalForumPost(
                                id = "lp_${UUID.randomUUID().toString().replace("-", "").take(14)}",
                                authorName = "إدارة صلاتي",
                                text = cleanText,
                                mediaKind = effectiveKind,
                                mediaFileName = mediaFile?.name,
                                videoUrl = if (urlKind == ForumUrlKind.DIRECT_VIDEO) cleanUrl else null,
                                videoDurationMs = if (effectiveKind == "VIDEO") pickedVideoDurationMs else 0L,
                                linkUrl = if (urlKind == ForumUrlKind.EXTERNAL_LINK) cleanUrl else null,
                                linkTitle = if (urlKind == ForumUrlKind.EXTERNAL_LINK) cleanLinkTitle.ifBlank { null } else null,
                                fileName = attachedFile?.takeIf { effectiveKind == "FILE" }?.displayName,
                                fileMimeType = attachedFile?.takeIf { effectiveKind == "FILE" }?.mimeType,
                                fileSizeBytes = attachedFile?.takeIf { effectiveKind == "FILE" }?.sizeBytes ?: 0L,
                                createdAtMillis = System.currentTimeMillis()
                            )
                            val updated = listOf(newPost) + localPosts
                            ForumRepository.saveLocalPosts(context, updated)
                            localPosts = updated
                            postText = ""
                            urlInput = ""
                            linkTitleInput = ""
                            pickedMediaFile = null
                            pickedForumFile = null
                            pickedMediaKind = "NONE"
                            pickedVideoDurationMs = 0L
                            feedbackSuccess = "تم الحفظ — سيظهر المنشور في المنتدى على هذا الجهاز"
                        }
                    } finally {
                        isPublishing = false
                        uploadStageLabel = ""
                    }
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isCloudMode) {
            item {
                Surface(
                    color = WarmGoldGlow.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, WarmGoldGlow.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudQueue,
                            contentDescription = null,
                            tint = WarmGoldGlow,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "أنت في الوضع المحلي — المنشورات هنا تظهر على هذا الجهاز فقط. سجّل دخولك بالأعلى لرفع الوسائط والنشر للجميع.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Composer card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        0.8.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(20.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Forum, contentDescription = null, tint = WarmGoldGlow)
                        Text(
                            text = "نشر منشور جديد في المنتدى",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = postText,
                        onValueChange = { if (it.length <= 2000) postText = it; feedbackError = null },
                        placeholder = { Text("اكتب كلاماً أو رسالة لأعضاء المنتدى...") },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_forum_text_input")
                    )

                    // Clean 1x2 attachment picker row: Photo & File only (camera & video upload removed)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isPublishing && !isPreparingMedia,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_forum_pick_photo_button")
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("رفع صورة", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            enabled = !isPublishing && !isPreparingMedia,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_forum_pick_file_button")
                        ) {
                            Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("رفع ملف", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    // Smart URL field distinguishing direct videos vs external links
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { if (it.length <= 500) urlInput = it; feedbackError = null },
                        label = { Text("رابط خارجي أو فيديو مباشر (https://)") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (classifiedUrlKind == ForumUrlKind.DIRECT_VIDEO) {
                                    Icons.Filled.Videocam
                                } else {
                                    Icons.Filled.Link
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_forum_video_url_input")
                    )

                    AnimatedVisibility(visible = classifiedUrlKind != null) {
                        val (chipText, chipColor) = when (classifiedUrlKind) {
                            ForumUrlKind.DIRECT_VIDEO ->
                                "رابط فيديو مباشر — سيعمل داخل مشغل الفيديو في المنشور" to SuccessJade
                            ForumUrlKind.EXTERNAL_LINK ->
                                "رابط خارجي (${ForumRepository.extractHostLabel(urlInput)}) — سيظهر بزر «فتح الرابط»" to VerifiedBlue
                            else ->
                                "رابط غير صالح — يجب أن يبدأ بـ https://" to MaterialTheme.colorScheme.error
                        }
                        Surface(
                            color = chipColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = chipText,
                                style = MaterialTheme.typography.labelSmall,
                                color = chipColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = classifiedUrlKind == ForumUrlKind.EXTERNAL_LINK) {
                        OutlinedTextField(
                            value = linkTitleInput,
                            onValueChange = { if (it.length <= 120) linkTitleInput = it },
                            label = { Text("عنوان الرابط (اختياري)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_forum_link_title_input")
                        )
                    }

                    // Rich preview card before publishing (with delete button)
                    AnimatedVisibility(visible = isPreparingMedia || pickedMediaFile != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isPreparingMedia) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        Text("جارٍ تجهيز الملف...", style = MaterialTheme.typography.bodySmall)
                                    }
                                } else if (pickedMediaFile != null) {
                                    val file = pickedMediaFile!!
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        val durationLabel = ForumRepository.formatDurationMs(pickedVideoDurationMs)
                                        Text(
                                            text = when (pickedMediaKind) {
                                                "FILE" -> "معاينة الملف قبل النشر"
                                                "VIDEO" -> if (durationLabel.isNotEmpty()) "معاينة الفيديو ($durationLabel)" else "معاينة الفيديو"
                                                else -> "معاينة الصورة قبل النشر"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        TextButton(
                                            onClick = {
                                                pickedMediaFile = null
                                                pickedForumFile = null
                                                pickedMediaKind = "NONE"
                                                pickedVideoDurationMs = 0L
                                                canRetryUpload = false
                                            },
                                            enabled = !isPublishing,
                                            modifier = Modifier.testTag("admin_forum_remove_media_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "حذف المرفق",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = when (pickedMediaKind) {
                                                    "FILE" -> "حذف الملف"
                                                    "VIDEO" -> "حذف الفيديو"
                                                    else -> "حذف الصورة"
                                                },
                                                color = MaterialTheme.colorScheme.error,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }

                                    when (pickedMediaKind) {
                                        "FILE" -> {
                                            val pf = pickedForumFile
                                            if (pf != null) {
                                                val extBadge = ForumRepository.fileExtensionLabel(pf.displayName, pf.mimeType)
                                                val sizeLabel = ForumRepository.formatFileSize(pf.sizeBytes)
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = MaterialTheme.colorScheme.surface,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .border(0.7.dp, WarmGoldGlow.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Surface(
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = WarmGoldGlow.copy(alpha = 0.16f),
                                                            modifier = Modifier.size(42.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = Icons.Filled.Description,
                                                                    contentDescription = null,
                                                                    tint = WarmGoldGlow,
                                                                    modifier = Modifier.size(22.dp)
                                                                )
                                                            }
                                                        }
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = pf.displayName,
                                                                style = MaterialTheme.typography.titleSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = listOf(extBadge, sizeLabel).filter { it.isNotBlank() }.joinToString(" · "),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        "IMAGE" -> {
                                            val bmp = remember(file.absolutePath) {
                                                runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                                            }
                                            if (bmp != null) {
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = "معاينة الصورة",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(16f / 9f)
                                                        .clip(RoundedCornerShape(12.dp))
                                                )
                                            }
                                        }
                                        else -> {
                                            AdminVideoThumb(
                                                path = file.absolutePath,
                                                durationMs = pickedVideoDurationMs,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(16f / 9f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { previewVideoSource = file.absolutePath }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Upload progress indicator for Firebase Storage
                    AnimatedVisibility(visible = isPublishing) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = uploadStageLabel.ifBlank { "جارٍ النشر..." },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarmGoldGlow,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${(uploadProgress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { uploadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .testTag("admin_forum_upload_progress")
                            )
                        }
                    }

                    feedbackError?.let { err ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = err,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (canRetryUpload && !isPublishing) {
                                    OutlinedButton(
                                        onClick = handlePublish,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("إعادة المحاولة")
                                    }
                                }
                            }
                        }
                    }

                    feedbackSuccess?.let { ok ->
                        Text(
                            text = ok,
                            color = SuccessJade,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Button(
                        onClick = handlePublish,
                        enabled = !isPublishing && !isPreparingMedia,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("admin_forum_publish_button")
                    ) {
                        if (isPublishing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isCloudMode) "نشر في المنتدى للجميع" else "حفظ منشور محلي")
                        }
                    }
                }
            }
        }

        // Published posts list
        item {
            Text(
                text = if (isCloudMode) {
                    "المنشورات الحالية (${cloudPosts.size})"
                } else {
                    "المنشورات المحلية (${localPosts.size})"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (isCloudMode) {
            if (cloudPosts.isEmpty()) {
                item {
                    Text(
                        text = "لم تنشر أي منشور في المنتدى بعد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(cloudPosts, key = { it.id }) { doc ->
                    val bmp = remember(doc.mediaPreviewBase64) {
                        doc.mediaPreviewBase64?.takeIf { it.isNotBlank() }?.let {
                            SupportChatRepository.decodeBase64Bitmap(it)
                        }
                    }
                    val resolvedUrlKind = remember(doc.linkUrl, doc.videoUrl, doc.mediaUrl) {
                        val extLink = doc.linkUrl?.takeIf { ForumRepository.isValidHttpsUrl(it) }
                        val legUrl = doc.videoUrl?.takeIf { ForumRepository.isValidHttpsUrl(it) }
                        when {
                            extLink != null -> extLink to ForumUrlKind.EXTERNAL_LINK
                            legUrl != null -> legUrl to ForumRepository.classifyUrl(legUrl)
                            else -> null
                        }
                    }
                    AdminForumPostRow(
                        text = doc.text,
                        mediaKind = doc.mediaKind,
                        remoteImageUrl = if (doc.mediaKind == "IMAGE") doc.mediaUrl else null,
                        remoteVideoUrl = if (doc.mediaKind == "VIDEO") {
                            doc.mediaUrl ?: doc.videoUrl?.takeIf { ForumRepository.classifyUrl(it) == ForumUrlKind.DIRECT_VIDEO }
                        } else null,
                        thumbnailUrl = doc.thumbnailUrl,
                        videoDurationMs = doc.videoDurationMs,
                        externalLinkUrl = resolvedUrlKind?.takeIf { it.second == ForumUrlKind.EXTERNAL_LINK }?.first,
                        externalLinkTitle = doc.linkTitle,
                        fileUrl = doc.fileUrl?.takeIf { ForumRepository.isValidHttpsUrl(it, maxLen = 1000) },
                        fileName = doc.fileName,
                        fileMimeType = doc.fileMimeType,
                        fileSizeBytes = doc.fileSizeBytes,
                        localAttachmentFile = if (doc.mediaKind == "FILE") ForumRepository.resolveForumMediaFile(context, doc.mediaFileName) else null,
                        timeText = doc.createdAt?.toDate()?.let { timeFmt.format(it) }.orEmpty(),
                        imageBitmap = bmp,
                        localVideoFile = if (doc.mediaKind == "VIDEO") ForumRepository.resolveForumMediaFile(context, doc.mediaFileName) else null,
                        onPlayVideo = { previewVideoSource = it },
                        onOpenExternalLink = { url ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }.onFailure {
                                Toast.makeText(context, "تعذّر فتح الرابط", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenLocalFile = { f, mime ->
                            ForumRepository.openLocalFile(context, f, mime).onFailure {
                                Toast.makeText(context, "لا يوجد تطبيق لفتح هذا الملف", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDelete = { deleteTargetCloud = doc }
                    )
                }
            }
        } else {
            if (localPosts.isEmpty()) {
                item {
                    Text(
                        text = "لم تنشر أي منشور محلي بعد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(localPosts, key = { it.id }) { local ->
                    val safeFile = remember(local.mediaFileName) {
                        ForumRepository.resolveForumMediaFile(context, local.mediaFileName)
                    }
                    val bmp = remember(safeFile, local.mediaKind) {
                        if (local.mediaKind == "IMAGE" && safeFile != null) {
                            runCatching { BitmapFactory.decodeFile(safeFile.absolutePath) }.getOrNull()
                        } else null
                    }
                    val extUrl = local.linkUrl?.takeIf { ForumRepository.isValidHttpsUrl(it) }
                        ?: local.videoUrl?.takeIf { ForumRepository.classifyUrl(it) == ForumUrlKind.EXTERNAL_LINK }
                    val directVidUrl = local.videoUrl?.takeIf { ForumRepository.classifyUrl(it) == ForumUrlKind.DIRECT_VIDEO }
                    AdminForumPostRow(
                        text = local.text,
                        mediaKind = local.mediaKind,
                        remoteImageUrl = null,
                        remoteVideoUrl = directVidUrl,
                        thumbnailUrl = null,
                        videoDurationMs = local.videoDurationMs,
                        externalLinkUrl = extUrl,
                        externalLinkTitle = local.linkTitle,
                        fileUrl = null,
                        fileName = local.fileName,
                        fileMimeType = local.fileMimeType,
                        fileSizeBytes = local.fileSizeBytes,
                        localAttachmentFile = if (local.mediaKind == "FILE") safeFile else null,
                        timeText = timeFmt.format(Date(local.createdAtMillis)),
                        imageBitmap = bmp,
                        localVideoFile = if (local.mediaKind == "VIDEO") safeFile else null,
                        onPlayVideo = { previewVideoSource = it },
                        onOpenExternalLink = { url ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }.onFailure {
                                Toast.makeText(context, "تعذّر فتح الرابط", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenLocalFile = { f, mime ->
                            ForumRepository.openLocalFile(context, f, mime).onFailure {
                                Toast.makeText(context, "لا يوجد تطبيق لفتح هذا الملف", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDelete = { deleteTargetLocal = local }
                    )
                }
            }
        }
    }

    deleteTargetCloud?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTargetCloud = null },
            title = { Text("حذف المنشور؟") },
            text = { Text("سيتم حذف هذا المنشور من المنتدى نهائياً لدى جميع المستخدمين.") },
            dismissButton = {
                TextButton(onClick = { deleteTargetCloud = null }) { Text("إلغاء") }
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTargetCloud = null
                    scope.launch {
                        cloudRepository?.deletePost(target.id, target.mediaStoragePath)
                            ?.onFailure { feedbackError = it.localizedMessage ?: "تعذّر حذف المنشور" }
                    }
                }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            }
        )
    }

    deleteTargetLocal?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTargetLocal = null },
            title = { Text("حذف المنشور المحلي؟") },
            text = { Text("سيتم حذف هذا المنشور من جهازك.") },
            dismissButton = {
                TextButton(onClick = { deleteTargetLocal = null }) { Text("إلغاء") }
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTargetLocal = null
                    scope.launch {
                        ForumRepository.deleteLocalPostAndMedia(context, target)
                        localPosts = ForumRepository.loadLocalPosts(context)
                    }
                }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            }
        )
    }

    previewVideoSource?.let { source ->
        Dialog(
            onDismissRequest = { previewVideoSource = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            if (source.startsWith("https://")) {
                                setVideoURI(Uri.parse(source))
                            } else {
                                setVideoPath(source)
                            }
                            setOnPreparedListener { start() }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                )
                IconButton(
                    onClick = { previewVideoSource = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(18.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun AdminForumPostRow(
    text: String,
    mediaKind: String,
    remoteImageUrl: String?,
    remoteVideoUrl: String?,
    thumbnailUrl: String?,
    videoDurationMs: Long,
    externalLinkUrl: String?,
    externalLinkTitle: String?,
    fileUrl: String?,
    fileName: String?,
    fileMimeType: String?,
    fileSizeBytes: Long,
    localAttachmentFile: File?,
    timeText: String,
    imageBitmap: Bitmap?,
    localVideoFile: File?,
    onPlayVideo: (String) -> Unit,
    onOpenExternalLink: (String) -> Unit,
    onOpenLocalFile: (File, String?) -> Unit,
    onDelete: () -> Unit
) {
    val hasFile = !fileUrl.isNullOrBlank() || localAttachmentFile != null
    val badgeText = when {
        hasFile || mediaKind == "FILE" -> "ملف"
        externalLinkUrl != null && remoteImageUrl == null && imageBitmap == null && remoteVideoUrl == null && localVideoFile == null -> "رابط"
        mediaKind == "VIDEO" || remoteVideoUrl != null || localVideoFile != null -> "فيديو"
        mediaKind == "IMAGE" || remoteImageUrl != null || imageBitmap != null -> "صورة"
        mediaKind == "LINK" -> "رابط"
        else -> null
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = timeText.ifBlank { "الآن" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (badgeText != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(50.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "حذف المنشور",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (text.isNotBlank()) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!remoteImageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = remoteImageUrl,
                    contentDescription = "صورة المنشور",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap.asImageBitmap(),
                    contentDescription = "صورة المنشور",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                )
            }

            val playableVideo = localVideoFile?.absolutePath ?: remoteVideoUrl
            if (playableVideo != null) {
                AdminVideoThumb(
                    path = localVideoFile?.absolutePath,
                    remoteThumbnailUrl = thumbnailUrl,
                    durationMs = videoDurationMs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPlayVideo(playableVideo) }
                )
            }

            if (!externalLinkUrl.isNullOrBlank()) {
                val host = ForumRepository.extractHostLabel(externalLinkUrl)
                Surface(
                    color = VerifiedBlue.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.7.dp, VerifiedBlue.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .clickable { onOpenExternalLink(externalLinkUrl) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Link,
                            contentDescription = null,
                            tint = VerifiedBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = externalLinkTitle?.takeIf { it.isNotBlank() } ?: host,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = host,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "فتح الرابط",
                            style = MaterialTheme.typography.labelMedium,
                            color = VerifiedBlue,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = VerifiedBlue,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (hasFile) {
                val extLabel = ForumRepository.fileExtensionLabel(fileName ?: localAttachmentFile?.name, fileMimeType)
                val sizeLabel = ForumRepository.formatFileSize(
                    if (fileSizeBytes > 0L) fileSizeBytes else localAttachmentFile?.length() ?: 0L
                )
                val displayName = fileName?.takeIf { it.isNotBlank() } ?: localAttachmentFile?.name ?: "ملف مرفق"
                Surface(
                    color = WarmGoldGlow.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.7.dp, WarmGoldGlow.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .clickable {
                            when {
                                !fileUrl.isNullOrBlank() -> onOpenExternalLink(fileUrl)
                                localAttachmentFile != null -> onOpenLocalFile(localAttachmentFile, fileMimeType)
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Description,
                            contentDescription = null,
                            tint = WarmGoldGlow,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOf(extLabel, sizeLabel).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "فتح الملف",
                            style = MaterialTheme.typography.labelMedium,
                            color = WarmGoldGlow,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            tint = WarmGoldGlow,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminVideoThumb(
    path: String?,
    remoteThumbnailUrl: String? = null,
    durationMs: Long = 0L,
    modifier: Modifier = Modifier
) {
    val thumb by produceState<Bitmap?>(initialValue = null, path) {
        if (path.isNullOrBlank()) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(path)
                retriever.getFrameAtTime(0)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }
    val durationLabel = remember(durationMs) { ForumRepository.formatDurationMs(durationMs) }

    Box(
        modifier = modifier.background(Color(0xFF0E2A22)),
        contentAlignment = Alignment.Center
    ) {
        when {
            !remoteThumbnailUrl.isNullOrBlank() -> {
                AsyncImage(
                    model = remoteThumbnailUrl,
                    contentDescription = "صورة مصغرة للفيديو",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            thumb != null -> {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = "فيديو",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.25f))
        )
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.58f),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "تشغيل الفيديو",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        if (durationLabel.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            ) {
                Text(
                    text = durationLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
