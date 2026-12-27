package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.data.ForumPostDoc
import com.example.data.ForumRepository
import com.example.data.ForumUrlKind
import com.example.data.LocalForumPost
import com.example.data.SupportChatRepository
import com.example.domain.model.AppLanguage
import com.example.ui.components.VerifiedAdminRoleTag
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.WarmGoldGlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ForumDisplayPost(
    val id: String,
    val authorId: String = "",
    val authorName: String,
    val text: String,
    val mediaKind: String,
    val mediaPreviewBase64: String? = null,
    val remoteImageUrl: String? = null,
    val remoteVideoUrl: String? = null,
    val thumbnailUrl: String? = null,
    val videoDurationMs: Long = 0L,
    val externalLinkUrl: String? = null,
    val externalLinkTitle: String? = null,
    val fileUrl: String? = null,
    val fileName: String? = null,
    val fileMimeType: String? = null,
    val fileSizeBytes: Long = 0L,
    val localMediaFile: File? = null,
    val createdAtMillis: Long,
    val isLocalOnly: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForumScreen(
    onBack: () -> Unit,
    verifiedAdminUids: Set<String> = emptySet(),
    verifiedAdminRoles: Map<String, String> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val repo = remember(context) { runCatching { ForumRepository(context) }.getOrNull() }
    val supportRepo = remember(context) { runCatching { SupportChatRepository(context) }.getOrNull() }
    var liveVerifiedAdminRoles by remember { mutableStateOf(verifiedAdminRoles) }
    var hasLiveBadgesEmission by remember { mutableStateOf(false) }
    LaunchedEffect(supportRepo) {
        supportRepo?.observeVerifiedAdminRoles()
            ?.catch { }
            ?.collect {
                liveVerifiedAdminRoles = it
                hasLiveBadgesEmission = true
            }
    }
    val activeVerifiedRoles = if (hasLiveBadgesEmission) liveVerifiedAdminRoles else verifiedAdminRoles
    val activeVerifiedUids = if (hasLiveBadgesEmission) activeVerifiedRoles.keys else verifiedAdminUids

    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }
    var cloudPosts by remember { mutableStateOf<List<ForumPostDoc>>(emptyList()) }
    var localPosts by remember { mutableStateOf<List<LocalForumPost>>(emptyList()) }
    var isLoading by remember { mutableStateOf(repo != null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewImageUrl by remember { mutableStateOf<String?>(null) }
    var fullscreenVideoSource by remember { mutableStateOf<String?>(null) }
    var activeInlineVideoPostId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                activeInlineVideoPostId = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(context, refreshTick) {
        localPosts = ForumRepository.loadLocalPosts(context)
    }

    LaunchedEffect(repo, refreshTick) {
        if (repo == null) {
            isLoading = false
            return@LaunchedEffect
        }
        repo.observePosts()
            .catch {
                isLoading = false
                errorMessage = if (lang == AppLanguage.ENGLISH) {
                    "Showing device posts only — unable to refresh cloud forum."
                } else {
                    "تعذّر تحديث المنتدى السحابي الآن، يتم عرض المنشورات المحلية."
                }
            }
            .collect { docs ->
                cloudPosts = docs
                isLoading = false
                errorMessage = null
            }
    }

    val combinedPosts = remember(cloudPosts, localPosts, context) {
        val fromCloud = cloudPosts.map { doc ->
            val explicitLink = doc.linkUrl?.takeIf { ForumRepository.isValidHttpsUrl(it) }
            val legacyUrl = doc.videoUrl?.takeIf { ForumRepository.isValidHttpsUrl(it) }
            val legacyKind = legacyUrl?.let { ForumRepository.classifyUrl(it) }

            val resolvedExternalLink = explicitLink
                ?: legacyUrl?.takeIf { legacyKind == ForumUrlKind.EXTERNAL_LINK }
            val resolvedRemoteVideo = when {
                doc.mediaKind == "VIDEO" && !doc.mediaUrl.isNullOrBlank() &&
                    ForumRepository.isValidHttpsUrl(doc.mediaUrl, maxLen = 1000) -> doc.mediaUrl
                legacyUrl != null && legacyKind == ForumUrlKind.DIRECT_VIDEO -> legacyUrl
                else -> null
            }
            val resolvedRemoteImage = if (doc.mediaKind == "IMAGE" && !doc.mediaUrl.isNullOrBlank() &&
                ForumRepository.isValidHttpsUrl(doc.mediaUrl, maxLen = 1000)
            ) doc.mediaUrl else null

            ForumDisplayPost(
                id = "cloud_${doc.id}",
                authorId = doc.authorId,
                authorName = doc.authorName.ifBlank { "إدارة صلاتي" },
                text = doc.text,
                mediaKind = doc.mediaKind,
                mediaPreviewBase64 = doc.mediaPreviewBase64,
                remoteImageUrl = resolvedRemoteImage,
                remoteVideoUrl = resolvedRemoteVideo,
                thumbnailUrl = doc.thumbnailUrl?.takeIf { ForumRepository.isValidHttpsUrl(it, maxLen = 1000) },
                videoDurationMs = doc.videoDurationMs,
                externalLinkUrl = resolvedExternalLink,
                externalLinkTitle = doc.linkTitle,
                fileUrl = doc.fileUrl?.takeIf { ForumRepository.isValidHttpsUrl(it, maxLen = 1000) },
                fileName = doc.fileName,
                fileMimeType = doc.fileMimeType,
                fileSizeBytes = doc.fileSizeBytes,
                localMediaFile = ForumRepository.resolveForumMediaFile(context, doc.mediaFileName),
                createdAtMillis = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                isLocalOnly = false
            )
        }
        val fromLocal = localPosts.map { local ->
            val explicitLink = local.linkUrl?.takeIf { ForumRepository.isValidHttpsUrl(it) }
            val legacyUrl = local.videoUrl?.takeIf { ForumRepository.isValidHttpsUrl(it) }
            val legacyKind = legacyUrl?.let { ForumRepository.classifyUrl(it) }
            ForumDisplayPost(
                id = "local_${local.id}",
                authorName = local.authorName.ifBlank { "إدارة صلاتي" },
                text = local.text,
                mediaKind = local.mediaKind,
                remoteVideoUrl = legacyUrl?.takeIf { legacyKind == ForumUrlKind.DIRECT_VIDEO },
                videoDurationMs = local.videoDurationMs,
                externalLinkUrl = explicitLink
                    ?: legacyUrl?.takeIf { legacyKind == ForumUrlKind.EXTERNAL_LINK },
                externalLinkTitle = local.linkTitle,
                fileUrl = null,
                fileName = local.fileName,
                fileMimeType = local.fileMimeType,
                fileSizeBytes = local.fileSizeBytes,
                localMediaFile = ForumRepository.resolveForumMediaFile(context, local.mediaFileName),
                createdAtMillis = local.createdAtMillis,
                isLocalOnly = true
            )
        }
        (fromCloud + fromLocal).sortedByDescending { it.createdAtMillis }
    }

    val openExternalLink: (String) -> Unit = { rawUrl ->
        val clean = rawUrl.trim()
        if (!ForumRepository.isValidHttpsUrl(clean)) {
            Toast.makeText(
                context,
                if (lang == AppLanguage.ENGLISH) "Invalid link address." else "هذا الرابط غير صالح.",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean))
                context.startActivity(intent)
            }.onFailure {
                Toast.makeText(
                    context,
                    if (lang == AppLanguage.ENGLISH) "Unable to open this link." else "تعذّر فتح هذا الرابط على جهازك.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val openLocalAttachment: (File, String?) -> Unit = { file, mimeType ->
        ForumRepository.openLocalFile(context, file, mimeType).onFailure {
            Toast.makeText(
                context,
                if (lang == AppLanguage.ENGLISH) "No app found to open this file." else "لا يوجد تطبيق على جهازك لفتح هذا الملف.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val timeFmt = remember(lang) {
        SimpleDateFormat("d MMM · h:mm a", if (lang == AppLanguage.ENGLISH) Locale.ENGLISH else Locale("ar"))
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("forum_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("رجوع", "Back")
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Forum,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = tr("المنتدى", "Forum"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudDone,
                                    contentDescription = null,
                                    tint = if (repo != null && errorMessage == null) SuccessJade else WarmGoldGlow,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (repo != null && errorMessage == null) {
                                        tr("متزامن مباشرة مع الإدارة", "Synced live with Admin")
                                    } else {
                                        tr("عرض محلي", "Local view")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (repo != null && errorMessage == null) SuccessJade else WarmGoldGlow
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { refreshTick++ },
                        modifier = Modifier.testTag("forum_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = tr("تحديث", "Refresh")
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                isLoading && combinedPosts.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                combinedPosts.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.size(72.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Forum,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = tr("لا توجد منشورات في المنتدى بعد", "No forum posts yet"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = tr(
                                "ستظهر هنا الكلمات والصور والفيديوهات والروابط التي تنشرها الإدارة من تطبيق إدارة صلاتي.",
                                "Announcements, photos, videos, and links published by Salati admins will appear here."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 640.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (errorMessage != null) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = errorMessage!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        items(combinedPosts, key = { it.id }) { post ->
                            val enterProgress = remember(post.id) { Animatable(0f) }
                            LaunchedEffect(post.id) {
                                enterProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                                )
                            }
                            ForumPostCard(
                                post = post,
                                isAuthorVerified = !post.isLocalOnly &&
                                    post.authorId.isNotBlank() &&
                                    post.authorId in activeVerifiedUids,
                                authorRole = activeVerifiedRoles[post.authorId],
                                formattedTime = timeFmt.format(Date(post.createdAtMillis)),
                                isInlinePlaying = activeInlineVideoPostId == post.id,
                                onToggleInlinePlay = {
                                    activeInlineVideoPostId =
                                        if (activeInlineVideoPostId == post.id) null else post.id
                                },
                                onOpenImageBitmap = {
                                    previewImageUrl = null
                                    previewBitmap = it
                                },
                                onOpenImageUrl = {
                                    previewBitmap = null
                                    previewImageUrl = it
                                },
                                onOpenFullscreenVideo = { src ->
                                    activeInlineVideoPostId = null
                                    fullscreenVideoSource = src
                                },
                                onOpenExternalLink = openExternalLink,
                                onOpenLocalFile = openLocalAttachment,
                                modifier = Modifier
                                    .animateItem()
                                    .graphicsLayer {
                                        alpha = enterProgress.value
                                        translationY = (1f - enterProgress.value) * 28f
                                    }
                            )
                        }

                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }

    if (previewBitmap != null || previewImageUrl != null) {
        Dialog(
            onDismissRequest = {
                previewBitmap = null
                previewImageUrl = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable {
                        previewBitmap = null
                        previewImageUrl = null
                    }
            ) {
                if (previewImageUrl != null) {
                    AsyncImage(
                        model = previewImageUrl,
                        contentDescription = tr("معاينة الصورة", "Image preview"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                } else if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap!!.asImageBitmap(),
                        contentDescription = tr("معاينة الصورة", "Image preview"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                }
                IconButton(
                    onClick = {
                        previewBitmap = null
                        previewImageUrl = null
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(18.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = tr("إغلاق", "Close"),
                        tint = Color.White
                    )
                }
            }
        }
    }

    fullscreenVideoSource?.let { src ->
        Dialog(
            onDismissRequest = { fullscreenVideoSource = null },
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
                            if (src.startsWith("https://")) {
                                setVideoURI(Uri.parse(src))
                            } else {
                                setVideoPath(src)
                            }
                            setOnPreparedListener { start() }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                )
                IconButton(
                    onClick = { fullscreenVideoSource = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(18.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = tr("إغلاق", "Close"),
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun ForumPostCard(
    post: ForumDisplayPost,
    isAuthorVerified: Boolean,
    authorRole: String? = null,
    formattedTime: String,
    isInlinePlaying: Boolean,
    onToggleInlinePlay: () -> Unit,
    onOpenImageBitmap: (Bitmap) -> Unit,
    onOpenImageUrl: (String) -> Unit,
    onOpenFullscreenVideo: (String) -> Unit,
    onOpenExternalLink: (String) -> Unit,
    onOpenLocalFile: (File, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val decodedBitmap = remember(post.mediaPreviewBase64, post.localMediaFile, post.remoteImageUrl) {
        when {
            !post.remoteImageUrl.isNullOrBlank() -> null
            post.mediaKind == "IMAGE" && !post.mediaPreviewBase64.isNullOrBlank() ->
                SupportChatRepository.decodeBase64Bitmap(post.mediaPreviewBase64)
            post.mediaKind == "IMAGE" && post.localMediaFile != null ->
                runCatching { BitmapFactory.decodeFile(post.localMediaFile.absolutePath) }.getOrNull()
            else -> null
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(22.dp)
            )
            .testTag("forum_post_card_${post.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = post.authorName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isAuthorVerified) {
                            VerifiedAdminRoleTag(
                                role = authorRole ?: "ADMIN",
                                size = 15.dp,
                                testTag = "forum_admin_verified_badge_${post.id}"
                            )
                        }
                    }
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (post.isLocalOnly) {
                    Surface(
                        color = WarmGoldGlow.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50.dp)
                    ) {
                        Text(
                            text = tr("محلي", "Local"),
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmGoldGlow,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (post.text.isNotBlank()) {
                Text(
                    text = post.text,
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = 24.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // High-quality Firebase Storage image (or legacy base64/local fallback)
            if (!post.remoteImageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = post.remoteImageUrl,
                    contentDescription = tr("صورة منشور", "Forum post photo"),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenImageUrl(post.remoteImageUrl) }
                        .testTag("forum_image_${post.id}")
                )
            } else if (decodedBitmap != null) {
                Image(
                    bitmap = decodedBitmap.asImageBitmap(),
                    contentDescription = tr("صورة منشور", "Forum post photo"),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenImageBitmap(decodedBitmap) }
                        .testTag("forum_image_${post.id}")
                )
            }

            // Inline video player (local file OR Firebase Storage/direct video stream URL)
            val playableVideo = when {
                post.mediaKind == "VIDEO" && post.localMediaFile != null -> post.localMediaFile.absolutePath
                !post.remoteVideoUrl.isNullOrBlank() -> post.remoteVideoUrl
                else -> null
            }
            if (playableVideo != null) {
                InlineForumVideoCard(
                    source = playableVideo,
                    localPath = post.localMediaFile?.absolutePath,
                    remoteThumbnailUrl = post.thumbnailUrl,
                    durationMs = post.videoDurationMs,
                    isPlaying = isInlinePlaying,
                    onTogglePlay = onToggleInlinePlay,
                    onFullscreen = { onOpenFullscreenVideo(playableVideo) },
                    modifier = Modifier.testTag("forum_video_${post.id}")
                )
            }

            // External web link card — ALWAYS labeled "فتح الرابط" (never "مشاهدة الفيديو")
            if (!post.externalLinkUrl.isNullOrBlank()) {
                val hostLabel = remember(post.externalLinkUrl) {
                    ForumRepository.extractHostLabel(post.externalLinkUrl)
                }
                val displayTitle = post.externalLinkTitle?.takeIf { it.isNotBlank() } ?: hostLabel
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = VerifiedBlue.copy(alpha = 0.08f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.8.dp, VerifiedBlue.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .clickable { onOpenExternalLink(post.externalLinkUrl) }
                        .testTag("forum_external_link_${post.id}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = VerifiedBlue.copy(alpha = 0.16f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Link,
                                        contentDescription = tr("رابط خارجي", "External link"),
                                        tint = VerifiedBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = hostLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = { onOpenExternalLink(post.externalLinkUrl) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = VerifiedBlue.copy(alpha = 0.16f),
                                contentColor = VerifiedBlue
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("forum_open_link_button_${post.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Link,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = tr("فتح الرابط", "Open Link"),
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Attached downloadable/openable file card
            val hasAttachedFile = !post.fileUrl.isNullOrBlank() ||
                (post.mediaKind == "FILE" && post.localMediaFile != null)
            if (hasAttachedFile) {
                val displayName = post.fileName?.takeIf { it.isNotBlank() }
                    ?: post.localMediaFile?.name
                    ?: tr("ملف مرفق", "Attached file")
                val extLabel = remember(displayName, post.fileMimeType) {
                    ForumRepository.fileExtensionLabel(displayName, post.fileMimeType)
                }
                val sizeLabel = remember(post.fileSizeBytes, post.localMediaFile) {
                    val bytes = if (post.fileSizeBytes > 0L) post.fileSizeBytes else post.localMediaFile?.length() ?: 0L
                    ForumRepository.formatFileSize(bytes)
                }
                val openAction: () -> Unit = {
                    when {
                        !post.fileUrl.isNullOrBlank() -> onOpenExternalLink(post.fileUrl)
                        post.localMediaFile != null -> onOpenLocalFile(post.localMediaFile, post.fileMimeType)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = WarmGoldGlow.copy(alpha = 0.08f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.8.dp, WarmGoldGlow.copy(alpha = 0.38f), RoundedCornerShape(16.dp))
                        .clickable(onClick = openAction)
                        .testTag("forum_file_card_${post.id}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = WarmGoldGlow.copy(alpha = 0.16f),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Description,
                                        contentDescription = tr("ملف مرفق", "Attached file"),
                                        tint = WarmGoldGlow,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = listOf(extLabel, sizeLabel).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = openAction,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = WarmGoldGlow.copy(alpha = 0.16f),
                                contentColor = WarmGoldGlow
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("forum_open_file_button_${post.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = tr("فتح / تحميل الملف", "Open / Download File"),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineForumVideoCard(
    source: String,
    localPath: String?,
    remoteThumbnailUrl: String?,
    durationMs: Long,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val thumb by produceState<Bitmap?>(initialValue = null, localPath) {
        if (localPath.isNullOrBlank()) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(localPath)
                retriever.getFrameAtTime(0)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }
    var isPausedInside by remember(source, isPlaying) { mutableStateOf(false) }
    var isBuffering by remember(source, isPlaying) { mutableStateOf(isPlaying && source.startsWith("https://")) }
    var videoViewRef by remember(source, isPlaying) { mutableStateOf<VideoView?>(null) }
    val durationLabel = remember(durationMs) { ForumRepository.formatDurationMs(durationMs) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0E2A22)),
        contentAlignment = Alignment.Center
    ) {
        if (isPlaying) {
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
                        setOnPreparedListener {
                            isBuffering = false
                            start()
                            isPausedInside = false
                        }
                        setOnCompletionListener {
                            onTogglePlay()
                        }
                        setOnErrorListener { _, _, _ ->
                            isBuffering = false
                            Toast.makeText(
                                ctx,
                                "تعذّر تشغيل هذا الفيديو حالياً.",
                                Toast.LENGTH_SHORT
                            ).show()
                            onTogglePlay()
                            true
                        }
                        videoViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (isBuffering) {
                CircularProgressIndicator(
                    color = WarmGoldGlow,
                    modifier = Modifier.size(34.dp)
                )
            }

            // Compact inline controls overlay (pause/resume + fullscreen)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f)
                ) {
                    IconButton(
                        onClick = {
                            val vv = videoViewRef
                            if (vv != null) {
                                if (vv.isPlaying) {
                                    vv.pause()
                                    isPausedInside = true
                                } else {
                                    vv.start()
                                    isPausedInside = false
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (isPausedInside) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = if (isPausedInside) tr("تشغيل", "Play") else tr("إيقاف مؤقت", "Pause"),
                            tint = Color.White
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f)
                ) {
                    IconButton(onClick = onFullscreen) {
                        Icon(
                            imageVector = Icons.Filled.Fullscreen,
                            contentDescription = tr("ملء الشاشة", "Fullscreen"),
                            tint = Color.White
                        )
                    }
                }
            }
        } else {
            when {
                !remoteThumbnailUrl.isNullOrBlank() -> {
                    AsyncImage(
                        model = remoteThumbnailUrl,
                        contentDescription = tr("صورة مصغرة للفيديو", "Video thumbnail"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(onClick = onTogglePlay)
                    )
                }
                thumb != null -> {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = tr("فيديو منشور", "Forum post video"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(onClick = onTogglePlay)
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(onClick = onTogglePlay),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = null,
                            tint = WarmGoldGlow.copy(alpha = 0.6f),
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(onClick = onTogglePlay)
            )

            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .size(52.dp)
                    .border(1.5.dp, WarmGoldGlow.copy(alpha = 0.85f), CircleShape)
                    .clickable(onClick = onTogglePlay)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = tr("تشغيل الفيديو", "Play video"),
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            if (durationLabel.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = durationLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
