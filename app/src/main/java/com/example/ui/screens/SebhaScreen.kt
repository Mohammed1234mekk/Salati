package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.domain.model.SebhaCatalog
import com.example.domain.model.SebhaDhikrOption
import com.example.domain.model.SebhaState
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.displayVirtue
import com.example.ui.i18n.tr
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.DeepMosqueEmerald
import com.example.ui.theme.SoftCream
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.WarmGoldGlow
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SebhaScreen(
    state: SebhaState,
    onTap: () -> Boolean, // returns true when a round finishes
    onReset: () -> Unit,
    onSelectPreset: (SebhaDhikrOption) -> Unit,
    onSelectTarget: (Int) -> Unit,
    onSetCustomDhikr: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val orbScale = remember { Animatable(1f) }
    var showCustomDialog by remember { mutableStateOf(false) }

    val soundPool = remember {
        SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
    }
    val completeSoundId = remember(soundPool) {
        runCatching { soundPool.load(context, R.raw.sebha_complete, 1) }.getOrDefault(0)
    }
    DisposableEffect(soundPool) {
        onDispose {
            runCatching { soundPool.release() }
        }
    }

    val active = state.activeDhikr
    val beadCount = 33
    val effectiveProgress = if (state.target > 0) {
        (state.currentCount.toFloat() / state.target.toFloat()).coerceIn(0f, 1f)
    } else {
        ((state.currentCount % beadCount).toFloat() / beadCount.toFloat())
    }
    val litBeads = if (state.target > 0) {
        (effectiveProgress * beadCount).toInt()
    } else {
        state.currentCount % (beadCount + 1)
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val isRoundDone = state.target > 0 && state.currentCount >= state.target

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header + Add custom button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = tr("السبحة الإلكترونية", "Digital Tasbih"),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = tr(
                                "اختر ذكراً مكتوباً وابدأ التسبيح بلمس الدائرة",
                                "Pick a written dhikr and tap the beads to count"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { showCustomDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("add_custom_dhikr_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("مخصص", "Custom"), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Stats Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SebhaStatPill(
                        label = tr("الإجمالي اليوم", "Today"),
                        value = "${state.totalTodayCount}",
                        modifier = Modifier.weight(1f)
                    )
                    SebhaStatPill(
                        label = tr("الدورات", "Rounds"),
                        value = "${state.roundsCompleted}",
                        modifier = Modifier.weight(1f)
                    )
                    SebhaStatPill(
                        label = tr("الهدف", "Target"),
                        value = if (state.target == 0) tr("مفتوح", "Open") else "${state.target}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Active Written Dhikr Banner Card
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f),
                            RoundedCornerShape(24.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = active.arabicText,
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (active.arabicText.length > 50) 20.sp else 27.sp,
                            lineHeight = 36.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = active.displayVirtue(LocalAppLanguage.current),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Interactive Beaded Tasbih Orb
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(258.dp)
                            .scale(orbScale.value)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                val finishedRound = onTap()
                                haptics.performHapticFeedback(
                                    if (finishedRound) HapticFeedbackType.LongPress
                                    else HapticFeedbackType.TextHandleMove
                                )
                                if (finishedRound && completeSoundId != 0) {
                                    runCatching {
                                        soundPool.play(completeSoundId, 0.95f, 0.95f, 1, 0, 1f)
                                    }
                                }
                                scope.launch {
                                    orbScale.snapTo(0.93f)
                                    orbScale.animateTo(
                                        1f,
                                        spring(dampingRatio = 0.55f, stiffness = 420f)
                                    )
                                }
                            }
                            .testTag("sebha_tap_orb"),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val beadRadius = size.minDimension * 0.45f
                            val ringRadius = size.minDimension * 0.37f

                            // 33 luminous beads around outer ring
                            for (i in 0 until beadCount) {
                                val angle = Math.toRadians((i * (360.0 / beadCount)) - 90.0)
                                val bx = center.x + beadRadius * cos(angle).toFloat()
                                val by = center.y + beadRadius * sin(angle).toFloat()
                                val isLit = i < litBeads
                                drawCircle(
                                    color = if (isLit) WarmGoldGlow
                                    else surfaceVariant,
                                    radius = if (isLit) 5.5.dp.toPx() else 4.dp.toPx(),
                                    center = Offset(bx, by)
                                )
                            }

                            // Inner progress track
                            drawCircle(
                                color = surfaceVariant,
                                radius = ringRadius,
                                center = center,
                                style = Stroke(width = 8.dp.toPx())
                            )
                            drawArc(
                                color = if (isRoundDone) SuccessJade else WarmGoldGlow,
                                startAngle = -90f,
                                sweepAngle = 360f * effectiveProgress,
                                useCenter = false,
                                topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                                size = androidx.compose.ui.geometry.Size(ringRadius * 2f, ringRadius * 2f),
                                style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                            )

                            // Inner emerald jewel orb
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = if (isRoundDone) {
                                        listOf(SuccessJade, Color(0xFF0E4D3B))
                                    } else {
                                        listOf(Color(0xFF14664D), DeepMosqueEmerald)
                                    },
                                    center = Offset(center.x - 24f, center.y - 24f),
                                    radius = ringRadius * 1.15f
                                ),
                                radius = ringRadius - 12.dp.toPx(),
                                center = center
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${state.currentCount}",
                                style = MaterialTheme.typography.displayMedium,
                                fontSize = 52.sp,
                                fontWeight = FontWeight.Bold,
                                color = SoftCream
                            )
                            if (state.target > 0) {
                                Text(
                                    text = tr("من ${state.target}", "of ${state.target}"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = WarmGoldGlow
                                )
                            } else {
                                Text(
                                    text = tr("تسبيح مفتوح", "Open count"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = WarmGoldGlow
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Icon(
                                imageVector = if (isRoundDone) Icons.Filled.CheckCircle else Icons.Filled.TouchApp,
                                contentDescription = null,
                                tint = SoftCream.copy(alpha = 0.72f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = isRoundDone) {
                        Surface(
                            color = SuccessJade.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Text(
                                text = tr(
                                    "تقبل الله — اضغط لبدء دورة جديدة أو تصفير العداد",
                                    "Round complete — tap to start again or reset"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = SuccessJade,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Target chips + reset icon
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(SebhaCatalog.targets, key = { it }) { t ->
                                FilterChip(
                                    selected = state.target == t,
                                    onClick = { onSelectTarget(t) },
                                    label = {
                                        Text(
                                            text = if (t == 0) tr("مفتوح", "Open") else "$t",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = primaryColor,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("sebha_target_$t")
                                )
                            }
                        }

                        IconButton(
                            onClick = onReset,
                            modifier = Modifier.testTag("sebha_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = tr("تصفير العداد", "Reset counter"),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Written Adhkar picker list
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = tr("أذكار مكتوبة اختر منها", "Written Adhkar to choose from"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = tr("${SebhaCatalog.presets.size} ذكراً", "${SebhaCatalog.presets.size} items"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(SebhaCatalog.presets, key = { it.id }) { option ->
                val isSelected = state.customText.isNullOrBlank() && state.selectedId == option.id
                WrittenDhikrOptionCard(
                    option = option,
                    selected = isSelected,
                    onClick = { onSelectPreset(option) }
                )
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showCustomDialog) {
        var customText by remember { mutableStateOf("") }
        var customTarget by remember { mutableStateOf(33) }

        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = { Text(tr("إضافة ذكر مخصص", "Add custom dhikr")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { if (it.length <= 160) customText = it },
                        label = { Text(tr("اكتب الذكر أو الدعاء", "Write dhikr or dua")) },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_dhikr_input")
                    )
                    Text(tr("اختر العدد المستهدف:", "Select target count:"), style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SebhaCatalog.targets) { t ->
                            FilterChip(
                                selected = customTarget == t,
                                onClick = { customTarget = t },
                                label = { Text(if (t == 0) tr("مفتوح", "Open") else "$t") }
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) { Text(tr("إلغاء", "Cancel")) }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (customText.isNotBlank()) {
                            onSetCustomDhikr(customText.trim(), customTarget)
                            showCustomDialog = false
                        }
                    },
                    enabled = customText.isNotBlank()
                ) { Text(tr("حفظ واختيار", "Save & select")) }
            }
        )
    }
}

@Composable
private fun SebhaStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier.border(0.8.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WrittenDhikrOptionCard(
    option: SebhaDhikrOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surface,
        label = "dhikrOptionBg"
    )
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (selected) 1.5.dp else 0.8.dp,
                color = if (selected) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp)
            )
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("sebha_preset_${option.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.arabicText,
                    fontFamily = AmiriFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = option.displayVirtue(LocalAppLanguage.current),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "${option.defaultTarget}×",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
