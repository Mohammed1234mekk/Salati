package com.example.admin

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.PrayerOverridesDoc
import com.example.data.PrayerOverridesRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.PrayerType
import com.example.domain.prayer.HijriDateHelper
import com.example.domain.prayer.PrayerTimeCalculator
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.WarmGoldGlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Primary Owner-only control center to adjust global prayer times (minute offsets or
 * exact fixed clock times) as well as the displayed Hijri and Gregorian days across
 * all users in real time. Double-gated in UI (isPrimaryOwner) and Firestore Rules.
 */
@Composable
fun OwnerPrayerAndDatePanel(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember(context) { runCatching { PrayerOverridesRepository(context) }.getOrNull() }

    var serverDoc by remember { mutableStateOf(PrayerOverridesDoc()) }
    var draft by remember { mutableStateOf(PrayerOverridesDoc()) }
    var hasLoadedOnce by remember { mutableStateOf(false) }
    var hasUnsavedChanges by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var feedbackError by remember { mutableStateOf<String?>(null) }
    var feedbackSuccess by remember { mutableStateOf<String?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(repo) {
        if (repo == null) return@LaunchedEffect
        repo.observeOverrides()
            .catch { feedbackError = it.localizedMessage ?: "تعذّر قراءة إعدادات المواقيت والتاريخ" }
            .collect { remote ->
                serverDoc = remote
                if (!hasLoadedOnce || !hasUnsavedChanges) {
                    draft = remote
                    hasLoadedOnce = true
                }
            }
    }

    val now = System.currentTimeMillis()
    val displayTz = remember { TimeZone.getDefault() }
    val previewHijri = remember(now, draft.hijriDayOffset) {
        HijriDateHelper.formatTodayArabic(
            nowMillis = now,
            lang = AppLanguage.ARABIC,
            dayOffset = draft.hijriDayOffset,
            timeZone = displayTz
        )
    }
    val previewGregorian = remember(now, draft.gregorianDayOffset) {
        PrayerTimeCalculator.formatGregorianArabic(
            nowMillis = now,
            timeZone = displayTz,
            english = false,
            dayOffset = draft.gregorianDayOffset
        )
    }

    val updateDraft: (PrayerOverridesDoc) -> Unit = { next ->
        draft = next
        hasUnsavedChanges = true
        feedbackError = null
        feedbackSuccess = null
    }

    val saveToServer: (PrayerOverridesDoc, String) -> Unit = { target, okMsg ->
        if (repo != null && !isSaving) {
            isSaving = true
            feedbackError = null
            feedbackSuccess = null
            scope.launch {
                repo.saveOverrides(target)
                    .onSuccess {
                        serverDoc = target
                        draft = target
                        hasUnsavedChanges = false
                        feedbackSuccess = okMsg
                    }
                    .onFailure {
                        feedbackError = it.localizedMessage ?: "تعذّر حفظ التعديلات (تأكد من صلاحية المالك)"
                    }
                isSaving = false
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("owner_prayer_date_panel"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Owner-only header & live preview
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (draft.hasAnyOverride()) WarmGoldGlow.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(22.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = WarmGoldGlow.copy(alpha = 0.16f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    tint = WarmGoldGlow,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تحكم المالك في المواقيت والتاريخ",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "أي تعديل يُطبّق فوراً على جميع المستخدمين ومنبهات الأذان",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = if (draft.hasAnyOverride()) WarmGoldGlow.copy(alpha = 0.18f)
                            else SuccessJade.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Text(
                                text = if (draft.hasAnyOverride()) "معدّل" else "تلقائي",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (draft.hasAnyOverride()) WarmGoldGlow else SuccessJade,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الهجري الحالي:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = previewHijri,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = WarmGoldGlow
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الميلادي الحالي:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = previewGregorian,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Hijri day adjustment card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    .testTag("owner_hijri_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.NightsStay, contentDescription = null, tint = WarmGoldGlow)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تعديل اليوم الهجري",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = formatSignedDays(draft.hijriDayOffset),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (draft.hijriDayOffset != 0) WarmGoldGlow else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = previewHijri,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = WarmGoldGlow,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(vertical = 10.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DayStepChip(
                            label = "-5",
                            onClick = {
                                updateDraft(
                                    draft.copy(
                                        hijriDayOffset = (draft.hijriDayOffset - 5).coerceIn(
                                            PrayerOverridesDoc.MIN_HIJRI_OFFSET,
                                            PrayerOverridesDoc.MAX_HIJRI_OFFSET
                                        )
                                    )
                                )
                            },
                            testTag = "owner_hijri_minus5",
                            modifier = Modifier.weight(1f)
                        )
                        DayStepChip(
                            label = "-1 يوم",
                            onClick = {
                                updateDraft(
                                    draft.copy(
                                        hijriDayOffset = (draft.hijriDayOffset - 1).coerceIn(
                                            PrayerOverridesDoc.MIN_HIJRI_OFFSET,
                                            PrayerOverridesDoc.MAX_HIJRI_OFFSET
                                        )
                                    )
                                )
                            },
                            testTag = "owner_hijri_minus1",
                            modifier = Modifier.weight(1.2f)
                        )
                        DayStepChip(
                            label = "تلقائي",
                            onClick = { updateDraft(draft.copy(hijriDayOffset = 0)) },
                            highlighted = draft.hijriDayOffset == 0,
                            testTag = "owner_hijri_reset",
                            modifier = Modifier.weight(1.1f)
                        )
                        DayStepChip(
                            label = "+1 يوم",
                            onClick = {
                                updateDraft(
                                    draft.copy(
                                        hijriDayOffset = (draft.hijriDayOffset + 1).coerceIn(
                                            PrayerOverridesDoc.MIN_HIJRI_OFFSET,
                                            PrayerOverridesDoc.MAX_HIJRI_OFFSET
                                        )
                                    )
                                )
                            },
                            testTag = "owner_hijri_plus1",
                            modifier = Modifier.weight(1.2f)
                        )
                        DayStepChip(
                            label = "+5",
                            onClick = {
                                updateDraft(
                                    draft.copy(
                                        hijriDayOffset = (draft.hijriDayOffset + 5).coerceIn(
                                            PrayerOverridesDoc.MIN_HIJRI_OFFSET,
                                            PrayerOverridesDoc.MAX_HIJRI_OFFSET
                                        )
                                    )
                                )
                            },
                            testTag = "owner_hijri_plus5",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Gregorian day adjustment card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    .testTag("owner_gregorian_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = WarmGoldGlow)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تعديل اليوم الميلادي",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = formatSignedDays(draft.gregorianDayOffset),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (draft.gregorianDayOffset != 0) WarmGoldGlow else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = previewGregorian,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(vertical = 10.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DayStepChip(
                            label = "-1 يوم",
                            onClick = {
                                updateDraft(
                                    draft.copy(
                                        gregorianDayOffset = (draft.gregorianDayOffset - 1).coerceIn(
                                            PrayerOverridesDoc.MIN_GREGORIAN_OFFSET,
                                            PrayerOverridesDoc.MAX_GREGORIAN_OFFSET
                                        )
                                    )
                                )
                            },
                            testTag = "owner_gregorian_minus1",
                            modifier = Modifier.weight(1f)
                        )
                        DayStepChip(
                            label = "تلقائي",
                            onClick = { updateDraft(draft.copy(gregorianDayOffset = 0)) },
                            highlighted = draft.gregorianDayOffset == 0,
                            testTag = "owner_gregorian_reset",
                            modifier = Modifier.weight(1f)
                        )
                        DayStepChip(
                            label = "+1 يوم",
                            onClick = {
                                updateDraft(
                                    draft.copy(
                                        gregorianDayOffset = (draft.gregorianDayOffset + 1).coerceIn(
                                            PrayerOverridesDoc.MIN_GREGORIAN_OFFSET,
                                            PrayerOverridesDoc.MAX_GREGORIAN_OFFSET
                                        )
                                    )
                                )
                            },
                            testTag = "owner_gregorian_plus1",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val currentCal = Calendar.getInstance(displayTz).apply {
                                timeInMillis = now
                                add(Calendar.DAY_OF_YEAR, draft.gregorianDayOffset)
                            }
                            DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    val todayStart = Calendar.getInstance(displayTz).apply {
                                        timeInMillis = now
                                        set(Calendar.HOUR_OF_DAY, 12)
                                        set(Calendar.MINUTE, 0)
                                        set(Calendar.SECOND, 0)
                                        set(Calendar.MILLISECOND, 0)
                                    }
                                    val picked = Calendar.getInstance(displayTz).apply {
                                        set(year, month, dayOfMonth, 12, 0, 0)
                                        set(Calendar.MILLISECOND, 0)
                                    }
                                    val diffDays = ((picked.timeInMillis - todayStart.timeInMillis) / 86_400_000.0)
                                        .roundToInt()
                                        .coerceIn(
                                            PrayerOverridesDoc.MIN_GREGORIAN_OFFSET,
                                            PrayerOverridesDoc.MAX_GREGORIAN_OFFSET
                                        )
                                    updateDraft(draft.copy(gregorianDayOffset = diffDays))
                                },
                                currentCal.get(Calendar.YEAR),
                                currentCal.get(Calendar.MONTH),
                                currentCal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("owner_gregorian_pick_date_button")
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("اختيار تاريخ ميلادي محدد")
                    }
                }
            }
        }

        // Per-prayer time controls
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    .testTag("owner_prayer_times_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = WarmGoldGlow)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تعديل مواقيت الصلاة",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "قدّم أو أخّر بالدقائق، أو حدد وقتاً ثابتاً لأي صلاة",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    PrayerType.entries.forEachIndexed { index, type ->
                        if (index > 0) HorizontalDivider()
                        val offset = draft.offsetMinutes(type)
                        val fixed = draft.fixedTime(type)
                        PrayerOverrideRow(
                            type = type,
                            offsetMinutes = offset,
                            fixedTime = fixed,
                            onChangeOffset = { nextOffset ->
                                updateDraft(draft.withOffset(type, nextOffset))
                            },
                            onPickFixedTime = {
                                val parsed = PrayerOverridesDoc.parseFixedTime(fixed)
                                val defaultHour = parsed?.first ?: defaultHourFor(type)
                                val defaultMinute = parsed?.second ?: 0
                                TimePickerDialog(
                                    context,
                                    { _, hourOfDay, minute ->
                                        val hhMm = String.format(Locale.US, "%02d:%02d", hourOfDay, minute)
                                        updateDraft(draft.withFixedTime(type, hhMm))
                                    },
                                    defaultHour,
                                    defaultMinute,
                                    false
                                ).show()
                            },
                            onClearFixedTime = {
                                updateDraft(draft.withFixedTime(type, ""))
                            }
                        )
                    }
                }
            }
        }

        if (feedbackError != null) {
            item {
                Text(
                    text = feedbackError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
        if (feedbackSuccess != null) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = SuccessJade,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = feedbackSuccess!!,
                        color = SuccessJade,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Save & Reset actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        saveToServer(draft, "تم حفظ وتطبيق المواقيت والتاريخ لجميع المستخدمين")
                    },
                    enabled = repo != null && !isSaving && (hasUnsavedChanges || draft != serverDoc),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("owner_save_prayer_overrides_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(
                            text = if (hasUnsavedChanges) "حفظ وتطبيق للجميع الآن *" else "حفظ وتطبيق للجميع الآن",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    enabled = repo != null && !isSaving && (draft.hasAnyOverride() || serverDoc.hasAnyOverride()),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("owner_reset_prayer_overrides_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إعادة الكل إلى التلقائي")
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("إعادة المواقيت والتاريخ للتلقائي", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "سيتم مسح جميع تعديلات الدقائق والأوقات الثابتة وإرجاع التاريخ الهجري والميلادي إلى الوضع التلقائي لجميع المستخدمين.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("إلغاء") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        saveToServer(
                            PrayerOverridesDoc(),
                            "تمت إعادة جميع المواقيت والتواريخ إلى الوضع التلقائي"
                        )
                    },
                    modifier = Modifier.testTag("owner_reset_prayer_confirm_button")
                ) {
                    Text("إعادة للتلقائي")
                }
            }
        )
    }
}

@Composable
private fun PrayerOverrideRow(
    type: PrayerType,
    offsetMinutes: Int,
    fixedTime: String,
    onChangeOffset: (Int) -> Unit,
    onPickFixedTime: () -> Unit,
    onClearFixedTime: () -> Unit
) {
    val hasFixed = fixedTime.isNotBlank()
    val statusText = when {
        hasFixed -> "وقت ثابت: ${formatHhMmArabic(fixedTime)}"
        offsetMinutes > 0 -> "تقديم/تأخير: +$offsetMinutes دقيقة"
        offsetMinutes < 0 -> "تقديم/تأخير: $offsetMinutes دقيقة"
        else -> "تلقائي (0 دقيقة)"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("owner_prayer_row_${type.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = type.arabicName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasFixed || offsetMinutes != 0) WarmGoldGlow else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (hasFixed) {
                OutlinedButton(
                    onClick = onClearFixedTime,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("owner_prayer_clear_fixed_${type.name.lowercase()}")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "إلغاء الوقت الثابت", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("تلقائي", style = MaterialTheme.typography.labelMedium)
                }
            }

            OutlinedButton(
                onClick = onPickFixedTime,
                contentPadding = PaddingValues(horizontal = 12.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("owner_prayer_pick_fixed_${type.name.lowercase()}")
            ) {
                Text(
                    text = if (hasFixed) formatHhMmArabic(fixedTime) else "ضبط وقت",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (!hasFixed) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DayStepChip(
                    label = "-5 د",
                    onClick = { onChangeOffset(offsetMinutes - 5) },
                    testTag = "owner_prayer_m5_${type.name.lowercase()}",
                    modifier = Modifier.weight(1f)
                )
                DayStepChip(
                    label = "-1 د",
                    onClick = { onChangeOffset(offsetMinutes - 1) },
                    testTag = "owner_prayer_m1_${type.name.lowercase()}",
                    modifier = Modifier.weight(1f)
                )
                DayStepChip(
                    label = "0",
                    onClick = { onChangeOffset(0) },
                    highlighted = offsetMinutes == 0,
                    testTag = "owner_prayer_reset_${type.name.lowercase()}",
                    modifier = Modifier.weight(0.8f)
                )
                DayStepChip(
                    label = "+1 د",
                    onClick = { onChangeOffset(offsetMinutes + 1) },
                    testTag = "owner_prayer_p1_${type.name.lowercase()}",
                    modifier = Modifier.weight(1f)
                )
                DayStepChip(
                    label = "+5 د",
                    onClick = { onChangeOffset(offsetMinutes + 5) },
                    testTag = "owner_prayer_p5_${type.name.lowercase()}",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DayStepChip(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) WarmGoldGlow.copy(alpha = 0.2f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = modifier
            .height(48.dp)
            .border(
                width = if (highlighted) 1.dp else 0.5.dp,
                color = if (highlighted) WarmGoldGlow else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(10.dp)
            )
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                color = if (highlighted) WarmGoldGlow else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun formatSignedDays(offset: Int): String = when {
    offset > 0 -> "مقدّم بمقدار +$offset يوم"
    offset < 0 -> "مؤخّر بمقدار $offset يوم"
    else -> "التاريخ التلقائي (بدون تعديل)"
}

private fun formatHhMmArabic(hhMm: String): String {
    val parsed = PrayerOverridesDoc.parseFixedTime(hhMm) ?: return hhMm
    val hour24 = parsed.first
    val minute = parsed.second
    val isPm = hour24 >= 12
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    return String.format(Locale.US, "%02d:%02d %s", hour12, minute, if (isPm) "م" else "ص")
}

private fun defaultHourFor(type: PrayerType): Int = when (type) {
    PrayerType.FAJR -> 5
    PrayerType.SUNRISE -> 6
    PrayerType.DHUHR -> 12
    PrayerType.ASR -> 15
    PrayerType.MAGHRIB -> 18
    PrayerType.ISHA -> 19
}
