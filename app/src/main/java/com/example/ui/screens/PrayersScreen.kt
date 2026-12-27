package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.ForumPostDoc
import com.example.data.ForumRepository
import com.example.data.ForumUrlKind
import com.example.data.LocalForumPost
import com.example.data.ServerConfigDoc
import com.example.data.ServerConfigRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.AudioCatalog
import kotlinx.coroutines.flow.catch
import com.example.domain.model.DailyPrayerLog
import com.example.domain.model.PrayerTimeItem
import com.example.domain.model.PrayerType
import com.example.domain.model.PresetCities
import com.example.domain.model.UserPreferences
import com.example.ui.PrayerScheduleUi
import com.example.ui.components.VerifiedAdminRoleTag
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.displayName
import com.example.ui.i18n.tr
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.DeepMosqueEmerald
import com.example.ui.theme.SoftCream
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.WarmGoldGlow

@Composable
fun PrayersScreen(
    prefs: UserPreferences,
    schedule: PrayerScheduleUi,
    todayLog: DailyPrayerLog,
    isRefreshingLocation: Boolean,
    onRefreshLocation: () -> Unit,
    onTogglePrayerAlert: (PrayerType) -> Unit,
    onTogglePrayerDone: (PrayerType) -> Unit,
    onPreviewAdhan: () -> Unit,
    isVerifiedAdmin: Boolean = false,
    verifiedAdminRole: String? = null,
    onOpenForum: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val muezzin = AudioCatalog.findMuezzin(prefs.muezzinId)
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val forumRepo = remember(context) { runCatching { ForumRepository(context) }.getOrNull() }
    val serverRepo = remember(context) { runCatching { ServerConfigRepository(context) }.getOrNull() }
    var serverConfig by remember { mutableStateOf(ServerConfigDoc()) }
    var forumRefreshTick by remember { mutableIntStateOf(0) }
    var cloudForumPosts by remember { mutableStateOf<List<ForumPostDoc>>(emptyList()) }
    var localForumPosts by remember { mutableStateOf<List<LocalForumPost>>(emptyList()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                forumRefreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(serverRepo) {
        serverRepo?.observeConfig()
            ?.catch { }
            ?.collect { serverConfig = it }
    }

    LaunchedEffect(context, forumRefreshTick) {
        localForumPosts = ForumRepository.loadLocalPosts(context)
    }

    LaunchedEffect(forumRepo, forumRefreshTick) {
        forumRepo?.observePosts()
            ?.catch { /* keep showing local posts smoothly */ }
            ?.collect { cloudForumPosts = it }
    }

    val totalForumCount = cloudForumPosts.size + localForumPosts.size
    val latestForumSnippet = remember(cloudForumPosts, localForumPosts) {
        val newestCloud = cloudForumPosts.firstOrNull()
        val newestLocal = localForumPosts.firstOrNull()
        val cloudTime = newestCloud?.createdAt?.toDate()?.time ?: Long.MIN_VALUE
        val localTime = newestLocal?.createdAtMillis ?: Long.MIN_VALUE
        when {
            newestCloud == null && newestLocal == null -> null
            cloudTime >= localTime && newestCloud != null -> {
                val explicitLink = newestCloud.linkUrl?.takeIf { ForumRepository.isValidHttpsUrl(it) }
                val legacyUrl = newestCloud.videoUrl?.takeIf { ForumRepository.isValidHttpsUrl(it) }
                val legacyKind = legacyUrl?.let { ForumRepository.classifyUrl(it) }
                ForumPreviewSnippet(
                    text = newestCloud.text,
                    mediaKind = newestCloud.mediaKind,
                    authorName = newestCloud.authorName.ifBlank { "إدارة صلاتي" },
                    externalLinkUrl = explicitLink
                        ?: legacyUrl?.takeIf { legacyKind == ForumUrlKind.EXTERNAL_LINK },
                    externalLinkTitle = newestCloud.linkTitle,
                    fileUrl = newestCloud.fileUrl?.takeIf { ForumRepository.isValidHttpsUrl(it, maxLen = 1000) },
                    fileName = newestCloud.fileName
                )
            }
            newestLocal != null -> {
                val explicitLink = newestLocal.linkUrl?.takeIf { ForumRepository.isValidHttpsUrl(it) }
                val legacyUrl = newestLocal.videoUrl?.takeIf { ForumRepository.isValidHttpsUrl(it) }
                val legacyKind = legacyUrl?.let { ForumRepository.classifyUrl(it) }
                ForumPreviewSnippet(
                    text = newestLocal.text,
                    mediaKind = newestLocal.mediaKind,
                    authorName = newestLocal.authorName.ifBlank { "إدارة صلاتي" },
                    externalLinkUrl = explicitLink
                        ?: legacyUrl?.takeIf { legacyKind == ForumUrlKind.EXTERNAL_LINK },
                    externalLinkTitle = newestLocal.linkTitle,
                    fileUrl = null,
                    fileName = newestLocal.fileName
                )
            }
            else -> null
        }
    }

    val openForumExternalLink: (String) -> Unit = { rawUrl ->
        val clean = rawUrl.trim()
        if (!ForumRepository.isValidHttpsUrl(clean)) {
            Toast.makeText(
                context,
                if (lang == AppLanguage.ENGLISH) "Invalid link address." else "هذا الرابط غير صالح.",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(clean)))
            }.onFailure {
                Toast.makeText(
                    context,
                    if (lang == AppLanguage.ENGLISH) "Unable to open this link." else "تعذّر فتح هذا الرابط على جهازك.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar: city + date + GPS refresh
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = PresetCities.displayCityName(prefs.cityName, lang),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (isVerifiedAdmin) {
                                Spacer(Modifier.width(6.dp))
                                VerifiedAdminRoleTag(
                                    role = verifiedAdminRole ?: "ADMIN",
                                    size = 18.dp,
                                    testTag = "prayers_admin_verified_badge"
                                )
                            }
                            if (schedule.cityLocalClock.isNotBlank()) {
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(50.dp)
                                ) {
                                    Text(
                                        text = schedule.cityLocalClock,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${schedule.hijriDate}  ·  ${schedule.gregorianDate}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (prefs.autoLocationEnabled) {
                            Text(
                                text = tr("تحديث تلقائي للمواقيت", "Auto-updating prayer times"),
                                style = MaterialTheme.typography.labelSmall,
                                color = SuccessJade
                            )
                        }
                        if (schedule.hasOwnerPrayerAdjustments) {
                            Text(
                                text = tr("توجد تعديلات يدوية على المواقيت من الإدارة", "Manual admin prayer time adjustments active"),
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmGoldGlow
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = onOpenForum,
                            modifier = Modifier.testTag("open_forum_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Forum,
                                contentDescription = tr("المنتدى", "Forum"),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onRefreshLocation,
                            modifier = Modifier.testTag("refresh_gps_button")
                        ) {
                        if (isRefreshingLocation) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.MyLocation,
                                contentDescription = tr(stringResource(R.string.cd_refresh_location), "Refresh location"),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    }
                }
            }

            // Hero Mosque Countdown Banner
            item {
                NextPrayerHeroCard(
                    schedule = schedule,
                    muezzinName = muezzin.displayName(lang),
                    completedCount = todayLog.completedPrayersCount(),
                    onPreviewAdhan = onPreviewAdhan
                )
            }

            // Live Server Maintenance or Broadcast Announcement Banners
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimatedVisibility(visible = serverConfig.isGlobalMaintenanceActive()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_maintenance_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = serverConfig.effectiveMaintenanceMessage().ifBlank {
                                        tr("التطبيق قيد تحديث سريع الآن.", "The app is undergoing a quick update.")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = serverConfig.broadcastMessage.isNotBlank()) {
                        Surface(
                            color = WarmGoldGlow.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, WarmGoldGlow.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                .testTag("live_broadcast_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Campaign,
                                    contentDescription = null,
                                    tint = WarmGoldGlow,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = serverConfig.broadcastMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Live Forum Preview Banner (respects remote server switch)
            if (serverConfig.forumEnabled) {
                item {
                    ForumPreviewBanner(
                        totalCount = totalForumCount,
                        latestSnippet = latestForumSnippet,
                        onOpenExternalLink = openForumExternalLink,
                        onClick = onOpenForum
                    )
                }
            }

            // Section Title
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("مواقيت اليوم", "Today's times"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = prefs.calculationMethod.displayName(lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 6 Prayer Time Cards
            items(schedule.items, key = { it.type.name }) { item ->
                PrayerRowCard(
                    item = item,
                    onToggleAlert = { onTogglePrayerAlert(item.type) },
                    onToggleDone = { onTogglePrayerDone(item.type) }
                )
            }

            item {
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

private data class ForumPreviewSnippet(
    val text: String,
    val mediaKind: String,
    val authorName: String,
    val externalLinkUrl: String? = null,
    val externalLinkTitle: String? = null,
    val fileUrl: String? = null,
    val fileName: String? = null
)

@Composable
private fun ForumPreviewBanner(
    totalCount: Int,
    latestSnippet: ForumPreviewSnippet?,
    onOpenExternalLink: (String) -> Unit,
    onClick: () -> Unit
) {
    val externalLinkUrl = latestSnippet?.externalLinkUrl?.takeIf { it.isNotBlank() }
    val remoteFileUrl = latestSnippet?.fileUrl?.takeIf { it.isNotBlank() }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (latestSnippet != null) 1.dp else 0.7.dp,
                color = if (latestSnippet != null) WarmGoldGlow.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp)
            )
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("prayers_forum_preview_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Forum,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                AnimatedContent(
                    targetState = latestSnippet,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    modifier = Modifier.weight(1f),
                    label = "forumBannerPreview"
                ) { snippet ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = tr("المنتدى", "Forum"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (totalCount > 0) {
                                Surface(
                                    color = WarmGoldGlow.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(50.dp)
                                ) {
                                    Text(
                                        text = "$totalCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = WarmGoldGlow,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        if (snippet == null) {
                            Text(
                                text = tr(
                                    "تابع منشورات وفيديوهات إدارة صلاتي",
                                    "Follow posts & videos from Salati admins"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            val linkUrl = snippet.externalLinkUrl?.takeIf { it.isNotBlank() }
                            val linkLabel = snippet.externalLinkTitle?.takeIf { it.isNotBlank() }
                                ?: linkUrl?.let { ForumRepository.extractHostLabel(it) }
                            val hasFilePreview = !snippet.fileUrl.isNullOrBlank() || snippet.mediaKind == "FILE"
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                when {
                                    hasFilePreview -> Icon(
                                        imageVector = Icons.Filled.AttachFile,
                                        contentDescription = null,
                                        tint = WarmGoldGlow,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    linkUrl != null -> Icon(
                                        imageVector = Icons.Filled.Link,
                                        contentDescription = null,
                                        tint = VerifiedBlue,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    snippet.mediaKind == "VIDEO" -> Icon(
                                        imageVector = Icons.Filled.Videocam,
                                        contentDescription = null,
                                        tint = WarmGoldGlow,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    snippet.mediaKind == "IMAGE" -> Icon(
                                        imageVector = Icons.Filled.Image,
                                        contentDescription = null,
                                        tint = WarmGoldGlow,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = snippet.text.ifBlank {
                                        when {
                                            hasFilePreview -> snippet.fileName?.takeIf { it.isNotBlank() }
                                                ?: tr("ملف جديد في المنتدى", "New file in forum")
                                            !linkLabel.isNullOrBlank() -> linkLabel
                                            linkUrl != null -> tr("رابط جديد في المنتدى", "New link in forum")
                                            snippet.mediaKind == "VIDEO" -> tr("فيديو جديد في المنتدى", "New video in forum")
                                            snippet.mediaKind == "IMAGE" -> tr("صورة جديدة في المنتدى", "New photo in forum")
                                            else -> tr("منشور جديد", "New post")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = tr("فتح المنتدى", "Open forum"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (externalLinkUrl != null) {
                FilledTonalButton(
                    onClick = { onOpenExternalLink(externalLinkUrl) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = VerifiedBlue.copy(alpha = 0.14f),
                        contentColor = VerifiedBlue
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("prayers_forum_open_link_button")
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

            if (remoteFileUrl != null) {
                FilledTonalButton(
                    onClick = { onOpenExternalLink(remoteFileUrl) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = WarmGoldGlow.copy(alpha = 0.16f),
                        contentColor = WarmGoldGlow
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("prayers_forum_open_file_button")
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

@Composable
private fun NextPrayerHeroCard(
    schedule: PrayerScheduleUi,
    muezzinName: String,
    completedCount: Int,
    onPreviewAdhan: () -> Unit
) {
    val next = schedule.nextPrayer
    val isSunrise = next?.type == PrayerType.SUNRISE
    val lang = LocalAppLanguage.current
    Card(
        shape = RoundedCornerShape(28.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(232.dp)
            .testTag("next_prayer_hero_card")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(R.drawable.img_hero_mosque),
                contentDescription = stringResource(R.string.cd_mosque_hero),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Gradient veil ensuring high text legibility
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                DeepMosqueEmerald.copy(alpha = 0.35f),
                                DeepMosqueEmerald.copy(alpha = 0.72f),
                                DeepMosqueEmerald.copy(alpha = 0.94f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top chip row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.32f),
                        shape = RoundedCornerShape(50.dp)
                    ) {
                        Text(
                            text = if (isSunrise) {
                                tr("الموعد القادم", "Next")
                            } else {
                                tr(stringResource(R.string.next_prayer), "Next prayer")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = WarmGoldGlow,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.32f),
                        shape = RoundedCornerShape(50.dp)
                    ) {
                        Text(
                            text = tr("أُتمّت $completedCount / 5", "Done $completedCount / 5"),
                            style = MaterialTheme.typography.labelMedium,
                            color = SoftCream,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                // Main countdown + progress ring
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = next?.type?.displayName(lang) ?: "--",
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 38.sp,
                            color = SoftCream
                        )
                        Text(
                            text = if (isSunrise) {
                                tr(
                                    "الشروق الساعة ${next?.formattedTime ?: "--:--"}",
                                    "Sunrise at ${next?.formattedTime ?: "--:--"}"
                                )
                            } else {
                                tr(
                                    "الأذان الساعة ${next?.formattedTime ?: "--:--"}",
                                    "Adhan at ${next?.formattedTime ?: "--:--"}"
                                )
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = SoftCream.copy(alpha = 0.88f)
                        )
                    }

                    // Gold progress arc ring with timer
                    Box(
                        modifier = Modifier.size(92.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawArc(
                                color = Color.White.copy(alpha = 0.18f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                            )
                            val elapsedFraction = schedule.progressToNext.coerceIn(0f, 1f)
                            drawArc(
                                color = WarmGoldGlow,
                                startAngle = -90f,
                                sweepAngle = 360f * elapsedFraction,
                                useCenter = false,
                                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = tr(stringResource(R.string.remaining_time), "Left"),
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftCream.copy(alpha = 0.78f)
                            )
                            Text(
                                text = schedule.countdownFormatted,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = WarmGoldGlow
                            )
                        }
                    }
                }

                // Bottom action row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isSunrise) {
                            tr("إشعار وقت الشروق فقط", "Sunrise notification only")
                        } else {
                            tr("المؤذن: $muezzinName", "Muezzin: $muezzinName")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftCream.copy(alpha = 0.82f)
                    )
                    if (!isSunrise) {
                        FilledTonalButton(
                            onClick = onPreviewAdhan,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = WarmGoldGlow,
                                contentColor = DeepMosqueEmerald
                            ),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.testTag("preview_adhan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = tr(stringResource(R.string.test_adhan), "Test Adhan"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerRowCard(
    item: PrayerTimeItem,
    onToggleAlert: () -> Unit,
    onToggleDone: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (item.isNext) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        label = "prayerBg"
    )
    val borderColor = if (item.isNext) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        tonalElevation = if (item.isNext) 2.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (item.isNext) 1.5.dp else 0.8.dp,
                color = borderColor,
                shape = RoundedCornerShape(18.dp)
            )
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = item.type.isObligatory, onClick = onToggleDone)
            .testTag("prayer_card_${item.type.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Prayer icon badge
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (item.isNext) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = prayerIcon(item.type),
                    contentDescription = null,
                    tint = if (item.isNext) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                val lang = LocalAppLanguage.current
                Text(
                    text = item.type.displayName(lang),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (item.isNext) {
                    Text(
                        text = if (item.type == PrayerType.SUNRISE) {
                            tr("الموعد القادم", "Next")
                        } else {
                            tr("الصلاة القادمة", "Next prayer")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                } else if (item.completed) {
                    Text(
                        text = tr("تمت الصلاة ✓", "Completed ✓"),
                        style = MaterialTheme.typography.labelSmall,
                        color = SuccessJade
                    )
                }
            }

            Text(
                text = item.formattedTime,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (item.isNext) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.width(6.dp))

            if (item.type.isObligatory) {
                IconButton(
                    onClick = onToggleDone,
                    modifier = Modifier.testTag("done_prayer_${item.type.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = if (item.completed) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                        contentDescription = if (item.completed) tr("تمت الصلاة", "Completed") else tr("تحديد كمؤداة", "Mark completed"),
                        tint = if (item.completed) SuccessJade else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (item.type != PrayerType.SUNRISE) {
                IconButton(
                    onClick = onToggleAlert,
                    modifier = Modifier.testTag("alert_toggle_${item.type.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = if (item.alertEnabled) {
                            Icons.Filled.NotificationsActive
                        } else {
                            Icons.Filled.NotificationsOff
                        },
                        contentDescription = if (item.alertEnabled) tr("كتم التنبيه", "Mute alert") else tr("تفعيل التنبيه", "Enable alert"),
                        tint = if (item.alertEnabled) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

private fun prayerIcon(type: PrayerType): ImageVector = when (type) {
    PrayerType.FAJR -> Icons.Filled.WbTwilight
    PrayerType.SUNRISE -> Icons.Filled.WbSunny
    PrayerType.DHUHR -> Icons.Filled.WbSunny
    PrayerType.ASR -> Icons.Filled.WbTwilight
    PrayerType.MAGHRIB -> Icons.Filled.WbTwilight
    PrayerType.ISHA -> Icons.Filled.Bedtime
}
