package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.MediaController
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
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ForumPostDoc
import com.example.data.ForumRepository
import com.example.data.LocalForumPost
import com.example.data.SupportChatRepository
import com.example.domain.model.AppLanguage
import com.example.ui.components.VerifiedAdminBadge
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
    val localMediaFile: File? = null,
    val videoUrl: String? = null,
    val createdAtMillis: Long,
    val isLocalOnly: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForumScreen(
    onBack: () -> Unit,
    verifiedAdminUids: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val repo = remember(context) { runCatching { ForumRepository(context) }.getOrNull() }
    val supportRepo = remember(context) { runCatching { SupportChatRepository(context) }.getOrNull() }
    var liveVerifiedAdminUids by remember { mutableStateOf(verifiedAdminUids) }
    var hasLiveBadgesEmission by remember { mutableStateOf(false) }
    LaunchedEffect(supportRepo) {
        supportRepo?.observeVerifiedAdminUids()
            ?.catch { }
            ?.collect {
                liveVerifiedAdminUids = it
                hasLiveBadgesEmission = true
            }
    }
    val activeVerifiedUids = if (hasLiveBadgesEmission) liveVerifiedAdminUids else verifiedAdminUids

    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }
    var cloudPosts by remember { mutableStateOf<List<ForumPostDoc>>(emptyList()) }
    var localPosts by remember { mutableStateOf<List<LocalForumPost>>(emptyList()) }
    var isLoading by remember { mutableStateOf(repo != null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewVideoPath by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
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
            ForumDisplayPost(
                id = "cloud_${doc.id}",
                authorId = doc.authorId,
                authorName = doc.authorName.ifBlank { "إدارة صلاتي" },
                text = doc.text,
                mediaKind = doc.mediaKind,
                mediaPreviewBase64 = doc.mediaPreviewBase64,
                localMediaFile = ForumRepository.resolveForumMediaFile(context, doc.mediaFileName),
                videoUrl = doc.videoUrl?.takeIf { ForumRepository.isSafeHttpsVideoUrl(it) },
                createdAtMillis = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                isLocalOnly = false
            )
        }
        val fromLocal = localPosts.map { local ->
            ForumDisplayPost(
                id = "local_${local.id}",
                authorName = local.authorName.ifBlank { "إدارة صلاتي" },
                text = local.text,
                mediaKind = local.mediaKind,
                localMediaFile = ForumRepository.resolveForumMediaFile(context, local.mediaFileName),
                videoUrl = local.videoUrl?.takeIf { ForumRepository.isSafeHttpsVideoUrl(it) },
                createdAtMillis = local.createdAtMillis,
                isLocalOnly = true
            )
        }
        (fromCloud + fromLocal).sortedByDescending { it.createdAtMillis }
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
                                "ستظهر هنا الكلمات والصور والفيديوهات التي تنشرها الإدارة من تطبيق إدارة صلاتي.",
                                "Announcements, photos, and videos published by Salati admins will appear here."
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
                                formattedTime = timeFmt.format(Date(post.createdAtMillis)),
                                onOpenImage = { previewBitmap = it },
                                onOpenLocalVideo = { previewVideoPath = it },
                                onOpenVideoUrl = { url ->
                                    if (ForumRepository.isSafeHttpsVideoUrl(url)) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                            )
                                        }
                                    }
                                },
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

    previewBitmap?.let { bmp ->
        Dialog(
            onDismissRequest = { previewBitmap = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { previewBitmap = null }
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = tr("معاينة الصورة", "Image preview"),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
                IconButton(
                    onClick = { previewBitmap = null },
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

    previewVideoPath?.let { path ->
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
                            setVideoPath(path)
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
    formattedTime: String,
    onOpenImage: (Bitmap) -> Unit,
    onOpenLocalVideo: (String) -> Unit,
    onOpenVideoUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val decodedBitmap = remember(post.mediaPreviewBase64, post.localMediaFile) {
        when {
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
                            VerifiedAdminBadge(
                                size = 16.dp,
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

            if (decodedBitmap != null) {
                Image(
                    bitmap = decodedBitmap.asImageBitmap(),
                    contentDescription = tr("صورة منشور", "Forum post photo"),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenImage(decodedBitmap) }
                )
            }

            if (post.mediaKind == "VIDEO" && post.localMediaFile != null) {
                ForumVideoThumbnail(
                    path = post.localMediaFile.absolutePath,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenLocalVideo(post.localMediaFile.absolutePath) }
                )
            }

            if (!post.videoUrl.isNullOrBlank()) {
                FilledTonalButton(
                    onClick = { onOpenVideoUrl(post.videoUrl) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("forum_open_video_url_${post.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = tr("مشاهدة الفيديو", "Watch Video"),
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
}

@Composable
private fun ForumVideoThumbnail(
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
                contentDescription = tr("فيديو منشور", "Forum post video"),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Videocam,
                contentDescription = null,
                tint = WarmGoldGlow.copy(alpha = 0.7f),
                modifier = Modifier.size(36.dp)
            )
        }
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.6f),
            modifier = Modifier
                .size(48.dp)
                .border(1.5.dp, WarmGoldGlow.copy(alpha = 0.8f), CircleShape)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = tr("تشغيل الفيديو", "Play video"),
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}
