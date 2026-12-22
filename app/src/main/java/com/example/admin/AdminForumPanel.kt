package com.example.admin

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.MediaController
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.data.ForumPostDoc
import com.example.data.ForumRepository
import com.example.data.LocalForumPost
import com.example.data.SupportChatRepository
import com.example.ui.theme.WarmGoldGlow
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
 * In cloud mode (verified admin), posts publish directly to Firestore /forumPosts.
 * In local mode (no Google account), posts save strictly to this device for preview.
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
    var videoUrlInput by remember { mutableStateOf("") }
    var pickedMediaFile by remember { mutableStateOf<File?>(null) }
    var pickedMediaKind by remember { mutableStateOf("NONE") }
    var isPreparingMedia by remember { mutableStateOf(false) }
    var isPublishing by remember { mutableStateOf(false) }
    var feedbackError by remember { mutableStateOf<String?>(null) }
    var feedbackSuccess by remember { mutableStateOf<String?>(null) }

    var cloudPosts by remember { mutableStateOf<List<ForumPostDoc>>(emptyList()) }
    var localPosts by remember { mutableStateOf<List<LocalForumPost>>(emptyList()) }
    var deleteTargetCloud by remember { mutableStateOf<ForumPostDoc?>(null) }
    var deleteTargetLocal by remember { mutableStateOf<LocalForumPost?>(null) }
    var previewVideoPath by remember { mutableStateOf<String?>(null) }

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
            val file = ForumRepository.copyUriToForumMedia(context, uri, forceVideo = false)
            isPreparingMedia = false
            if (file != null) {
                pickedMediaFile = file
                pickedMediaKind = "IMAGE"
            } else {
                feedbackError = "تعذّر تجهيز الصورة"
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isPreparingMedia = true
            feedbackError = null
            feedbackSuccess = null
            val file = ForumRepository.copyUriToForumMedia(context, uri, forceVideo = true)
            isPreparingMedia = false
            if (file != null) {
                pickedMediaFile = file
                pickedMediaKind = "VIDEO"
            } else {
                feedbackError = "تعذّر تجهيز الفيديو"
            }
        }
    }

    val handlePublish: () -> Unit = {
        val cleanText = postText.trim()
        val cleanUrl = videoUrlInput.trim()
        val mediaFile = pickedMediaFile
        val effectiveKind = when {
            pickedMediaKind == "IMAGE" && mediaFile != null -> "IMAGE"
            pickedMediaKind == "VIDEO" && mediaFile != null -> "VIDEO"
            cleanUrl.isNotEmpty() -> "VIDEO"
            else -> "NONE"
        }

        when {
            cleanText.isEmpty() && mediaFile == null && cleanUrl.isEmpty() ->
                feedbackError = "اكتب نصاً أو اختر صورة أو فيديو قبل النشر"
            cleanUrl.isNotEmpty() && !ForumRepository.isSafeHttpsVideoUrl(cleanUrl) ->
                feedbackError = "رابط الفيديو يجب أن يبدأ بـ https:// ويكون صحيحاً"
            else -> {
                feedbackError = null
                feedbackSuccess = null
                isPublishing = true
                scope.launch {
                    if (cloudRepository != null) {
                        val b64 = if (effectiveKind == "IMAGE" && mediaFile != null) {
                            SupportChatRepository.compressFileToBase64(mediaFile)
                        } else {
                            null
                        }
                        cloudRepository.publishPost(
                            text = cleanText,
                            mediaKind = effectiveKind,
                            mediaPreviewBase64 = b64,
                            mediaFileName = mediaFile?.name,
                            videoUrl = cleanUrl.ifBlank { null }
                        ).onSuccess {
                            postText = ""
                            videoUrlInput = ""
                            pickedMediaFile = null
                            pickedMediaKind = "NONE"
                            feedbackSuccess = "تم النشر في المنتدى — سيظهر الآن داخل التطبيق"
                        }.onFailure {
                            feedbackError = it.localizedMessage ?: "تعذّر النشر في المنتدى"
                        }
                    } else {
                        val newPost = LocalForumPost(
                            id = "lp_${UUID.randomUUID().toString().replace("-", "").take(14)}",
                            authorName = "إدارة صلاتي",
                            text = cleanText,
                            mediaKind = effectiveKind,
                            mediaFileName = mediaFile?.name,
                            videoUrl = cleanUrl.ifBlank { null },
                            createdAtMillis = System.currentTimeMillis()
                        )
                        val updated = listOf(newPost) + localPosts
                        ForumRepository.saveLocalPosts(context, updated)
                        localPosts = updated
                        postText = ""
                        videoUrlInput = ""
                        pickedMediaFile = null
                        pickedMediaKind = "NONE"
                        feedbackSuccess = "تم الحفظ — سيظهر المنشور في المنتدى على هذا الجهاز"
                    }
                    isPublishing = false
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
                            text = "أنت في الوضع المحلي — المنشورات هنا تظهر على هذا الجهاز فقط. سجّل دخولك بالأعلى للنشر لجميع المستخدمين.",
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
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("admin_forum_pick_photo_button")
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("صورة", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                videoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            enabled = !isPublishing && !isPreparingMedia,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("admin_forum_pick_video_button")
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("فيديو", maxLines = 1)
                        }
                    }

                    OutlinedTextField(
                        value = videoUrlInput,
                        onValueChange = { if (it.length <= 500) videoUrlInput = it; feedbackError = null },
                        label = { Text("رابط فيديو (اختياري https://)") },
                        leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_forum_video_url_input")
                    )

                    AnimatedVisibility(visible = isPreparingMedia || pickedMediaFile != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (isPreparingMedia) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Text("جارٍ تجهيز الملف...", style = MaterialTheme.typography.bodySmall)
                                } else if (pickedMediaFile != null) {
                                    val file = pickedMediaFile!!
                                    if (pickedMediaKind == "IMAGE") {
                                        val bmp = remember(file.absolutePath) {
                                            runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                                        }
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "معاينة الصورة",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(52.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                            )
                                        }
                                    } else {
                                        AdminVideoThumb(
                                            path = file.absolutePath,
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { previewVideoPath = file.absolutePath }
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (pickedMediaKind == "VIDEO") "فيديو جاهز للنشر" else "صورة جاهزة للنشر",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        if (pickedMediaKind == "VIDEO" && isCloudMode) {
                                            Text(
                                                text = "للمشاهدة على جميع الأجهزة أضف رابط فيديو https:// بالأعلى أيضاً",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            pickedMediaFile = null
                                            pickedMediaKind = "NONE"
                                        }
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "إزالة المرفق")
                                    }
                                }
                            }
                        }
                    }

                    feedbackError?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    feedbackSuccess?.let { ok ->
                        Text(
                            text = ok,
                            color = WarmGoldGlow,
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
                            .height(50.dp)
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
                    AdminForumPostRow(
                        text = doc.text,
                        mediaKind = doc.mediaKind,
                        videoUrl = doc.videoUrl,
                        timeText = doc.createdAt?.toDate()?.let { timeFmt.format(it) }.orEmpty(),
                        imageBitmap = bmp,
                        localVideoFile = ForumRepository.resolveForumMediaFile(context, doc.mediaFileName),
                        onPlayVideo = { previewVideoPath = it },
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
                        } else {
                            null
                        }
                    }
                    AdminForumPostRow(
                        text = local.text,
                        mediaKind = local.mediaKind,
                        videoUrl = local.videoUrl,
                        timeText = timeFmt.format(Date(local.createdAtMillis)),
                        imageBitmap = bmp,
                        localVideoFile = if (local.mediaKind == "VIDEO") safeFile else null,
                        onPlayVideo = { previewVideoPath = it },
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
                        cloudRepository?.deletePost(target.id)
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

    previewVideoPath?.let { vidPath ->
        Dialog(
            onDismissRequest = { previewVideoPath = null },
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
                            setVideoPath(vidPath)
                            setOnPreparedListener { start() }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                )
                IconButton(
                    onClick = { previewVideoPath = null },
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
    videoUrl: String?,
    timeText: String,
    imageBitmap: Bitmap?,
    localVideoFile: File?,
    onPlayVideo: (String) -> Unit,
    onDelete: () -> Unit
) {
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
                if (mediaKind != "NONE") {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(50.dp)
                    ) {
                        Text(
                            text = if (mediaKind == "VIDEO") "فيديو" else "صورة",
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

            if (imageBitmap != null) {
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

            if (localVideoFile != null && mediaKind == "VIDEO") {
                AdminVideoThumb(
                    path = localVideoFile.absolutePath,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPlayVideo(localVideoFile.absolutePath) }
                )
            }

            if (!videoUrl.isNullOrBlank()) {
                Text(
                    text = videoUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = WarmGoldGlow,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AdminVideoThumb(
    path: String,
    modifier: Modifier = Modifier
) {
    val thumb by produceState<Bitmap?>(initialValue = null, path) {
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

    Box(
        modifier = modifier.background(Color(0xFF0E2A22)),
        contentAlignment = Alignment.Center
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb!!.asImageBitmap(),
                contentDescription = "فيديو",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
            )
        }
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.58f),
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "تشغيل الفيديو",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
