package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AdhkarData
import com.example.domain.model.AdhkarCategory
import com.example.domain.model.AdhkarReciter
import com.example.domain.model.AudioCatalog
import com.example.domain.model.DhikrItem
import com.example.domain.model.UserPreferences
import com.example.service.AudioDownloadState
import com.example.service.AudioPlaybackState
import com.example.service.DownloadStatus
import com.example.service.OfflineAudioManager
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.displayName
import com.example.ui.i18n.displayStyle
import com.example.ui.i18n.displayTitle
import com.example.ui.i18n.tr
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.DeepMosqueEmerald
import com.example.ui.theme.DuskPlum
import com.example.ui.theme.SoftCream
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.SunsetAmber
import com.example.ui.theme.WarmGoldGlow

@Composable
fun AdhkarScreen(
    prefs: UserPreferences,
    dhikrCounts: Map<String, Int>,
    audioState: AudioPlaybackState,
    offlineDownloads: Map<String, AudioDownloadState> = emptyMap(),
    onSelectReciter: (String) -> Unit,
    onPlayMorningEvening: (Boolean) -> Unit,
    onStopAudio: () -> Unit,
    onIncrementDhikr: (String, Int, Boolean?) -> Unit,
    onResetDhikr: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by rememberSaveable { mutableStateOf(AdhkarCategory.MORNING) }
    val lang = LocalAppLanguage.current
    val selectedReciter = AudioCatalog.findReciter(prefs.adhkarReciterId)
    val items = AdhkarData.byCategory(selectedCategory)
    val completedInCat = items.count { (dhikrCounts[it.id] ?: 0) >= it.targetCount }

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
            item {
                Text(
                    text = tr("أذكار المسلم", "Daily Adhkar"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = tr(
                        "استمع بأصوات متعددة منها مشاري راشد العفاسي واقرأ مع العداد التفاعلي",
                        "Listen to multiple reciters including Mishary Alafasy and count interactively"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Two editorial art cards for instant Morning / Evening audio playback
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val morningKey = "${selectedReciter.id}_morning"
                    val eveningKey = "${selectedReciter.id}_evening"
                    val morningOffline = offlineDownloads[OfflineAudioManager.adhkarKey(selectedReciter.id, true)]?.status == DownloadStatus.DOWNLOADED
                    val eveningOffline = offlineDownloads[OfflineAudioManager.adhkarKey(selectedReciter.id, false)]?.status == DownloadStatus.DOWNLOADED

                    FeaturedAdhkarArtCard(
                        title = tr(stringResource(R.string.adhkar_morning), "Morning Adhkar"),
                        reciterName = selectedReciter.displayName(lang),
                        imageRes = R.drawable.img_adhkar_morning,
                        imageDesc = stringResource(R.string.cd_morning_art),
                        overlayColor = SunsetAmber.copy(alpha = 0.78f),
                        isPlaying = audioState.activeKey == morningKey && audioState.isPlaying,
                        isBuffering = audioState.activeKey == morningKey && audioState.isBuffering,
                        isOfflineReady = morningOffline,
                        onCardClick = { selectedCategory = AdhkarCategory.MORNING },
                        onPlayClick = { onPlayMorningEvening(true) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("featured_morning_card")
                    )

                    FeaturedAdhkarArtCard(
                        title = tr(stringResource(R.string.adhkar_evening), "Evening Adhkar"),
                        reciterName = selectedReciter.displayName(lang),
                        imageRes = R.drawable.img_adhkar_evening,
                        imageDesc = stringResource(R.string.cd_evening_art),
                        overlayColor = DuskPlum.copy(alpha = 0.85f),
                        isPlaying = audioState.activeKey == eveningKey && audioState.isPlaying,
                        isBuffering = audioState.activeKey == eveningKey && audioState.isBuffering,
                        isOfflineReady = eveningOffline,
                        onCardClick = { selectedCategory = AdhkarCategory.EVENING },
                        onPlayClick = { onPlayMorningEvening(false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("featured_evening_card")
                    )
                }
            }

            // Error notice if audio streaming fails
            item {
                AnimatedVisibility(visible = audioState.errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = audioState.errorMessage ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onStopAudio) {
                                Icon(
                                    imageVector = Icons.Filled.Stop,
                                    contentDescription = stringResource(R.string.cd_stop),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Reciter selector row
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = tr("اختر صوت القارئ للأذكار", "Choose Adhkar reciter"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(AudioCatalog.adhkarReciters, key = { it.id }) { reciter ->
                            ReciterChip(
                                reciter = reciter,
                                selected = reciter.id == selectedReciter.id,
                                onClick = { onSelectReciter(reciter.id) }
                            )
                        }
                    }
                }
            }

            // Category chips
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    items(AdhkarCategory.entries, key = { it.name }) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = {
                                Text(
                                    text = cat.displayTitle(lang),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("category_chip_${cat.routeKey}")
                        )
                    }
                }
            }

            // Category progress bar
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = selectedCategory.displayTitle(lang),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = tr("$completedInCat من ${items.size}", "$completedInCat of ${items.size}"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    LinearProgressIndicator(
                        progress = {
                            if (items.isEmpty()) 0f
                            else completedInCat.toFloat() / items.size.toFloat()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50.dp)),
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }

            // Dhikr interactive counter cards
            val isMorningFlag = when (selectedCategory) {
                AdhkarCategory.MORNING -> true
                AdhkarCategory.EVENING -> false
                else -> null
            }
            items(items, key = { it.id }) { dhikr ->
                DhikrCounterCard(
                    item = dhikr,
                    currentCount = dhikrCounts[dhikr.id] ?: 0,
                    onIncrement = { onIncrementDhikr(dhikr.id, dhikr.targetCount, isMorningFlag) },
                    onReset = { onResetDhikr(dhikr.id) }
                )
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun FeaturedAdhkarArtCard(
    title: String,
    reciterName: String,
    imageRes: Int,
    imageDesc: String,
    overlayColor: Color,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isOfflineReady: Boolean = false,
    onCardClick: () -> Unit,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier
            .height(152.dp)
            .clickable(onClick = onCardClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(imageRes),
                contentDescription = imageDesc,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, overlayColor)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    if (isOfflineReady) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.48f),
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.OfflinePin,
                                    contentDescription = tr("محمّل بدون إنترنت", "Downloaded offline"),
                                    tint = WarmGoldGlow,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = tr("بدون نت", "Offline"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SoftCream
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.45f),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onPlayClick)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            when {
                                isBuffering -> CircularProgressIndicator(
                                    color = SoftCream,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                isPlaying -> Icon(
                                    imageVector = Icons.Filled.Pause,
                                    contentDescription = stringResource(R.string.cd_pause),
                                    tint = SoftCream,
                                    modifier = Modifier.size(24.dp)
                                )
                                else -> Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play),
                                    tint = SoftCream,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = SoftCream
                    )
                    Text(
                        text = reciterName,
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftCream.copy(alpha = 0.88f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ReciterChip(
    reciter: AdhkarReciter,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surface,
        label = "reciterBg"
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = Modifier
            .border(
                width = if (selected) 1.5.dp else 0.8.dp,
                color = if (selected) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp)
            )
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("reciter_chip_${reciter.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            val lang = LocalAppLanguage.current
            Text(
                text = reciter.displayName(lang),
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = reciter.displayStyle(lang),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DhikrCounterCard(
    item: DhikrItem,
    currentCount: Int,
    onIncrement: () -> Unit,
    onReset: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val isDone = currentCount >= item.targetCount
    val progress = (currentCount.toFloat() / item.targetCount.coerceAtLeast(1)).coerceIn(0f, 1f)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isDone) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDone) 0.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isDone) 1.dp else 0.8.dp,
                color = if (isDone) SuccessJade.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(22.dp)
            )
            .clip(RoundedCornerShape(22.dp))
            .clickable {
                if (!isDone) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onIncrement()
                }
            }
            .testTag("dhikr_card_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = item.text,
                fontFamily = AmiriFontFamily,
                fontSize = 21.sp,
                lineHeight = 36.sp,
                textAlign = TextAlign.Start,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = item.virtue,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50.dp)),
                color = if (isDone) SuccessJade else MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.reference,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (currentCount > 0) {
                        IconButton(
                            onClick = onReset,
                            modifier = Modifier.testTag("reset_dhikr_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.reset_counter),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        color = if (isDone) SuccessJade else DeepMosqueEmerald,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("counter_badge_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isDone) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = SoftCream,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = tr("تم", "Done"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SoftCream
                                )
                            } else {
                                Text(
                                    text = "$currentCount / ${item.targetCount}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = WarmGoldGlow
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
